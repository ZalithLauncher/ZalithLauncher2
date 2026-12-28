// Reference AAMC: https://github.com/AngelAuraMC/Amethyst-Android/blob/360d708262ff703d9b52782d20cd348410a33df5/app_pojavlauncher/src/main/jni/native_hooks/sdl_hook.c

#include <stdbool.h>
#include <stdint.h>

#include "environ/environ.h"
#include "ctxbridges/renderer_config.h"
#include "ctxbridges/virgl_bridge.h"
#include "utils.h"
#include "logger/logger.h"
#include "sdl_hook.h"

#include <bytehook.h>
#include <dlfcn.h>
#include <jni.h>
#include <stdlib.h>
#include <string.h>

// 仅声明 hook 所需的 SDL3 类型和函数
typedef uint32_t SDL_InitFlags;
typedef struct SDL_Window SDL_Window;
typedef struct SDL_Rect { int x, y, w, h; } SDL_Rect;

bool SDL_InitSubSystem(SDL_InitFlags flags);
bool SDL_SetHint(const char *name, const char *value);
bool SDL_SetTextInputArea(SDL_Window *window, const SDL_Rect *rect, int cursor);
void SDL_SetError(const char *fmt, ...);
const char *SDL_GetError(void);
SDL_Window *SDL_GetWindowFromEvent(const void *event);
SDL_Window *SDL_GetWindowFromID(uint32_t id);
bool SDL_GL_SetAttribute(int attr, int value);
bool SDL_GL_GetAttribute(int attr, int *value);
void *SDL_LoadObject(const char *path);
void SDL_UnloadObject(void *handle);
void *SDL_LoadFunction(void *handle, const char *name);
SDL_Window *SDL_CreateWindow(const char *title, int w, int h, uint32_t flags);
SDL_Window *SDL_CreateWindowWithProperties(uint32_t props);
void SDL_DestroyWindow(SDL_Window *window);
void *SDL_EGL_GetProcAddress(const char *proc);

// SDL 路径下通过 EGL 交换代理统计帧率
void calculateFPS(void);

// 同步 SDL 主窗口指针，供文本输入通道判断渲染路径
void sdlBridgeSetPrimaryWindow(struct SDL_Window *window);

DECL_DLSYM(SDL_InitSubSystem)
DECL_DLSYM(SDL_SetHint);
DECL_DLSYM(SDL_SetTextInputArea);
DECL_DLSYM(SDL_SetError);
DECL_DLSYM(SDL_GetError);
DECL_DLSYM(SDL_GetWindowFromEvent)
DECL_DLSYM(SDL_GetWindowFromID)
DECL_DLSYM(SDL_GL_SetAttribute)
DECL_DLSYM(SDL_GL_GetAttribute)
DECL_DLSYM(SDL_LoadObject)
DECL_DLSYM(SDL_UnloadObject)
DECL_DLSYM(SDL_LoadFunction)
DECL_DLSYM(SDL_CreateWindow)
DECL_DLSYM(SDL_CreateWindowWithProperties)
DECL_DLSYM(SDL_DestroyWindow)
DECL_DLSYM(SDL_EGL_GetProcAddress)

typedef void *EGLDisplay;
typedef void *EGLConfig;
typedef int EGLint;
typedef int EGLBoolean;
typedef EGLBoolean (*eglChooseConfig_t)(EGLDisplay dpy, const EGLint *attrib_list, EGLConfig *configs,
                                        EGLint config_size, EGLint *num_config);
typedef void *(*eglCreateContext_t)(EGLDisplay dpy, EGLConfig config, void *share, const EGLint *attrib_list);
typedef EGLBoolean (*eglSwapBuffers_t)(EGLDisplay dpy, void *surface);

// EGL/egl.h 与 EGL/eglext.h 中 hook 所需的常量
#define EGL_NONE              0x3038
#define EGL_RENDERABLE_TYPE   0x3040
#define EGL_OPENGL_BIT        0x0008
#define EGL_OPENGL_ES2_BIT    0x0004
#define EGL_OPENGL_ES3_BIT    0x0040
#define EGL_CONTEXT_CLIENT_VERSION    0x3098
#define EGL_CONTEXT_MAJOR_VERSION_KHR 0x3098
#define EGL_CONTEXT_MINOR_VERSION_KHR 0x30FB

#define SDL_GL_CONTEXT_MAJOR_VERSION 17
#define SDL_GL_CONTEXT_MINOR_VERSION 18
#define SDL_GL_CONTEXT_FLAGS 19
#define SDL_GL_CONTEXT_PROFILE_MASK 20
#define SDL_GL_CONTEXT_PROFILE_ES 0x0004
#define SDL_GL_CONTEXT_FORWARD_COMPATIBLE_FLAG 0x0002



// --- SDL 事件窗口解析 ---

// 坐标越界可能清除鼠标焦点；事件解析失败时回退到最近成功解析的窗口
static SDL_Window *sdlLastEventWindow = NULL;

static SDL_Window *custom_SDL_GetWindowFromEvent_Func(const void *event) {
    SDL_Window *window = BYTEHOOK_CALL_PREV(custom_SDL_GetWindowFromEvent_Func, SDL_GetWindowFromEvent_t, event);
    if (window != NULL) {
        sdlLastEventWindow = window;
    } else if (sdlLastEventWindow != NULL) {
        window = sdlLastEventWindow;
    }
    BYTEHOOK_POP_STACK();
    return window;
}

static SDL_Window *custom_SDL_GetWindowFromID_Func(uint32_t id) {
    SDL_Window *window = BYTEHOOK_CALL_PREV(custom_SDL_GetWindowFromID_Func, SDL_GetWindowFromID_t, id);
    if (window != NULL) {
        sdlLastEventWindow = window;
    } else if (sdlLastEventWindow != NULL) {
        window = sdlLastEventWindow;
    }
    BYTEHOOK_POP_STACK();
    return window;
}

// --- 移动 ES 渲染器的 EGL 兼容 ---

// 宿主拒绝原始 config 后，将不兼容的 renderable type 归一化为 ES2
static EGLBoolean normalizeEglChooseConfigList(const EGLint *attrib_list, EGLint *fixed, int cap) {
    if (attrib_list == NULL) return 0;
    int n = 0;
    for (int i = 0; n < cap - 2; i += 2) {
        EGLint attr = attrib_list[i];
        EGLint val = attrib_list[i + 1];
        if (attr == EGL_NONE) {
            fixed[n] = EGL_NONE;
            fixed[n + 1] = 0;
            n += 2;
            break;
        }
        if (attr == EGL_RENDERABLE_TYPE) {
            if ((val & (EGL_OPENGL_ES3_BIT | EGL_OPENGL_BIT)) != 0 && (val & EGL_OPENGL_ES2_BIT) == 0) {
                val = (val & ~(EGL_OPENGL_ES3_BIT | EGL_OPENGL_BIT)) | EGL_OPENGL_ES2_BIT;
            }
        }
        fixed[n] = attr;
        fixed[n + 1] = val;
        n += 2;
    }
    return n > 0;
}

// 生成去除 KHR 版本属性的兼容重试表，并返回请求的主版本号
static int normalizeEglContextAttribs(const EGLint *attrib_list, EGLint *fixed, int cap, bool esSemantics) {
    int version = 0;
    if (attrib_list == NULL) return 0;
    int n = 0;
    for (int i = 0; n < cap - 2; i += 2) {
        EGLint attr = attrib_list[i];
        EGLint val = attrib_list[i + 1];
        if (attr == EGL_NONE) break;
        if (attr == EGL_CONTEXT_MAJOR_VERSION_KHR) { // MAJOR 与 CLIENT_VERSION 同值，统一记录后剔除
            if (version == 0) version = val;
            continue;
        }
        if (attr == EGL_CONTEXT_MINOR_VERSION_KHR) continue;
        if (n >= cap - 2) return 0;
        fixed[n++] = attr;
        fixed[n++] = val;
    }
    // ES 使用 CLIENT_VERSION 补回主版本；桌面 GL 不使用该属性
    if (esSemantics && version > 0) {
        if (n >= cap - 2) return 0;
        fixed[n++] = EGL_CONTEXT_CLIENT_VERSION;
        fixed[n++] = version;
    }
    if (n >= cap - 2) return 0;
    fixed[n++] = EGL_NONE;
    fixed[n++] = 0;
    return version;
}

static bool isMobileGluesEgl(void) {
    const char *egl = getenv("POJAVEXEC_EGL");
    if (egl == NULL) return false;
    const char *base = strrchr(egl, '/');
    return strcmp(base != NULL ? base + 1 : egl, "libmobileglues.so") == 0;
}

// GLES 兼容仅用于移动 ES 渲染器，桌面 GL 和 OSMesa 保持原始请求
static bool sdlGlesCompatEnabled(void) {
    if (!pojav_environ->renderer_configured && pojavConfigureRenderer() != 0)
        return isMobileGluesEgl();
    return pojav_environ->gles || isMobileGluesEgl();
}

// 使用渲染器声明的 ES 主版本，避免桌面 GL 版本直接进入 ES 请求
static int sdlGlesMajorVersion(void) {
    const char *value = getenv("LIBGL_ES");
    int version = value != NULL ? (int) strtol(value, NULL, 0) : 2;
    return version >= 2 && version <= 3 ? version : 2;
}

static bool sForcedEsProfile = false;

static bool shouldReusePrimaryWindow(void) {
    const char *value = getenv("POJAV_SDL_REUSE_WINDOW");
    if (value != NULL) return strcmp(value, "1") == 0;
    return true;
}

// --- SDL 的 EGL 函数解析接管 ---
// 缓存首次解析成功的函数指针，供后续代理调用
static eglChooseConfig_t sOrigEglChooseConfig = NULL;
static eglCreateContext_t sOrigEglCreateContext = NULL;
static eglSwapBuffers_t sOrigEglSwapBuffers = NULL;

static bool sdlVirglEnabled(void) {
    if (!pojav_environ->renderer_configured && pojavConfigureRenderer() != 0) return false;
    return pojav_environ->config_renderer == RENDERER_MESA_GALLIUM_VIRGL;
}

static void *proxyVirglGetDisplay(void *nativeDisplay) {
    return virglEglGetDisplay();
}

static void *proxyVirglCreateWindowSurface(void *display, void *config, void *window,
                                           const EGLint *attrs) {
    return virglEglCreateSurface(display, config);
}

static EGLBoolean proxyVirglSwapInterval(void *display, EGLint interval) {
    virglEglSwapInterval(interval);
    return 1;
}

static void *proxyEglCreateContext(EGLDisplay dpy, EGLConfig config, void *share, const EGLint *attrib_list) {
    if (sOrigEglCreateContext == NULL) {
        LOG_TO_E("SDL_Hook: eglCreateContext was not resolved");
        return NULL;
    }

    void *ctx = sOrigEglCreateContext(dpy, config, share, attrib_list);
    if (ctx != NULL || !sdlGlesCompatEnabled()) return ctx;

    bool esSemantics = sForcedEsProfile;
    EGLint fixed[64];
    int version = normalizeEglContextAttribs(attrib_list, fixed, 64, esSemantics);
    if (version == 0) return ctx;

    LOG_TO_W("SDL_Hook: retrying eglCreateContext without KHR version attrs (CV=%d)", version);
    ctx = sOrigEglCreateContext(dpy, config, share, fixed);
    if (ctx != NULL || !esSemantics || version <= 2) return ctx;

    // 最后仅保留当前渲染器的 ES 主版本，避免 ES3 后端降为 ES2
    int fallbackVersion = sdlGlesMajorVersion();
    LOG_TO_W("SDL_Hook: retrying eglCreateContext with renderer ES version CV=%d after CV=%d failed", fallbackVersion, version);
    EGLint fallback[3] = {EGL_CONTEXT_CLIENT_VERSION, fallbackVersion, EGL_NONE};
    return sOrigEglCreateContext(dpy, config, share, fallback);
}

static EGLBoolean proxyEglChooseConfig(EGLDisplay dpy, const EGLint *attrib_list, EGLConfig *configs,
                                       EGLint config_size, EGLint *num_config) {
    if (sOrigEglChooseConfig == NULL) {
        LOG_TO_E("SDL_Hook: eglChooseConfig was not resolved");
        return 0;
    }

    EGLint virglAttrs[128];
    if (sdlVirglEnabled() && attrib_list) {
        int n = 0;
        while (attrib_list[n] != EGL_NONE) {
            if (n >= 126) return 0;
            virglAttrs[n] = attrib_list[n];
            // Virpipe renders into a pbuffer; vtest presents it on the Android window.
            virglAttrs[n + 1] = attrib_list[n] == 0x3033 /* EGL_SURFACE_TYPE */
                    ? 0x0001 /* EGL_PBUFFER_BIT */ : attrib_list[n + 1];
            n += 2;
        }
        virglAttrs[n] = EGL_NONE;
        attrib_list = virglAttrs;
    }
    EGLBoolean result = sOrigEglChooseConfig(dpy, attrib_list, configs, config_size, num_config);
    if (result && num_config != NULL && *num_config > 0) return result;
    if (!sdlGlesCompatEnabled()) return result; // 兼容重试仅用于移动 ES 渲染器

    EGLint fixed[64];
    if (!normalizeEglChooseConfigList(attrib_list, fixed, 64)) return result;
    EGLint fallbackCount = 0;
    EGLBoolean fallbackResult = sOrigEglChooseConfig(dpy, fixed, configs, config_size, &fallbackCount);
    if (fallbackResult && num_config != NULL) *num_config = fallbackCount;
    LOG_TO_W("SDL_Hook: eglChooseConfig compatibility fallback result=%d count=%d", fallbackResult, fallbackCount);
    return fallbackResult;
}

static EGLBoolean proxyEglSwapBuffers(EGLDisplay dpy, void *surface) {
    if (sdlVirglEnabled()) {
        calculateFPS();
        return virglEglPresentSurface(dpy, surface);
    }
    if (sOrigEglSwapBuffers == NULL) {
        LOG_TO_E("SDL_Hook: eglSwapBuffers was not resolved");
        return 0;
    }
    calculateFPS();
    return sOrigEglSwapBuffers(dpy, surface);
}

// bytehook 与 dlsym 两条解析路径共用 EGL 代理
static void *injectEglProxy(const char *name, void *resolved) {
    if (name == NULL) return resolved;
    if (sdlVirglEnabled()) {
        if (!strcmp(name, "eglGetDisplay")) return (void *)proxyVirglGetDisplay;
        if (!strcmp(name, "eglCreateWindowSurface")) return (void *)proxyVirglCreateWindowSurface;
        if (!strcmp(name, "eglSwapInterval")) return (void *)proxyVirglSwapInterval;
    }
    if (strcmp(name, "eglChooseConfig") == 0) {
        if (resolved != NULL && sOrigEglChooseConfig == NULL) sOrigEglChooseConfig = (eglChooseConfig_t) resolved;
        if (sOrigEglChooseConfig != NULL && resolved != (void *) proxyEglChooseConfig) resolved = (void *) proxyEglChooseConfig;
    } else if (strcmp(name, "eglCreateContext") == 0) {
        if (resolved != NULL && sOrigEglCreateContext == NULL) sOrigEglCreateContext = (eglCreateContext_t) resolved;
        if (sOrigEglCreateContext != NULL && resolved != (void *) proxyEglCreateContext) resolved = (void *) proxyEglCreateContext;
    } else if (strcmp(name, "eglSwapBuffers") == 0) {
        if (resolved != NULL && sOrigEglSwapBuffers == NULL) sOrigEglSwapBuffers = (eglSwapBuffers_t) resolved;
        if (sOrigEglSwapBuffers != NULL && resolved != (void *) proxyEglSwapBuffers) resolved = (void *) proxyEglSwapBuffers;
    }
    return resolved;
}

// SDL_LoadFunction 解析出的 EGL 函数统一经过兼容代理
static void *custom_SDL_LoadFunction_Func(void *handle, const char *name) {
    void *r = BYTEHOOK_CALL_PREV(custom_SDL_LoadFunction_Func, SDL_LoadFunction_t, handle, name);
    BYTEHOOK_POP_STACK();
    return injectEglProxy(name, r);
}

// SDL_EGL_GetProcAddress 可能绕过 SDL_LoadFunction，因此单独注入代理
static void *custom_SDL_EGLGetProcAddress_Func(const char *proc) {
    void *r = BYTEHOOK_CALL_PREV(custom_SDL_EGLGetProcAddress_Func, SDL_EGL_GetProcAddress_t, proc);
    BYTEHOOK_POP_STACK();
    return injectEglProxy(proc, r);
}

// --- Vulkan 加载器一致性 ---
// RenderPearl 要求 SDL 与 LWJGL 共用 Vulkan loader。
// 私有命名空间中的 loader 无法由 SDL 按路径取得，因此改用 VULKAN_PTR 句柄；
// 句柄生命周期由启动器管理，SDL 卸载时跳过。
static void *custom_SDL_LoadObject_Func(const char *path) {
    if (path != NULL && strstr(path, "libvulkan") != NULL) {
        const char *vkptr = getenv("VULKAN_PTR");
        if (vkptr != NULL && vkptr[0] != '\0') {
            void *handle = (void *) (uintptr_t) strtoull(vkptr, NULL, 16);
            if (handle != NULL) return handle;
        }
    }
    void *r = BYTEHOOK_CALL_PREV(custom_SDL_LoadObject_Func, SDL_LoadObject_t, path);
    BYTEHOOK_POP_STACK();
    return r;
}

static void custom_SDL_UnloadObject_Func(void *handle) {
    const char *vkptr = getenv("VULKAN_PTR");
    if (vkptr != NULL && vkptr[0] != '\0') {
        void *vulkan_handle = (void *) (uintptr_t) strtoull(vkptr, NULL, 16);
        if (handle == vulkan_handle) return;
    }
    BYTEHOOK_CALL_PREV(custom_SDL_UnloadObject_Func, SDL_UnloadObject_t, handle);
    BYTEHOOK_POP_STACK();
}

// 首个真实 SDL 窗口，后续创建请求复用该窗口
static SDL_Window *sPrimaryWindow = NULL;
// 每次复用增加一个逻辑引用
static unsigned int sPrimaryWindowRefs = 0;

// 释放一个逻辑引用；返回 true 表示可以销毁真实窗口
static bool releasePrimaryWindow(SDL_Window *window) {
    if (window == sPrimaryWindow) {
        if (sPrimaryWindowRefs > 0) {
            sPrimaryWindowRefs--;
            LOG_TO_I("SDL_Hook: releasing logical window %p, refs=%u", window, sPrimaryWindowRefs);
            if (sPrimaryWindowRefs > 0) {
                if (window == sdlLastEventWindow) sdlLastEventWindow = NULL;
                return false;
            }
            sPrimaryWindow = NULL;
            pojav_environ->sdl_window = false;
            sdlBridgeSetPrimaryWindow(NULL);
        }
        if (window == sdlLastEventWindow) sdlLastEventWindow = NULL;
    } else if (window == sdlLastEventWindow) {
        sdlLastEventWindow = NULL;
    }
    return true;
}

static void custom_SDL_DestroyWindow_Func(SDL_Window *window) {
    if (releasePrimaryWindow(window)) {
        BYTEHOOK_CALL_PREV(custom_SDL_DestroyWindow_Func, SDL_DestroyWindow_t, window);
    }
    BYTEHOOK_POP_STACK();
}

// 准备 SDL 的启动器 JNI 集成，供 bytehook 与 dlsym 代理共用
static bool sdlInitSubSystemPrepare(SDL_InitFlags flags) {
    if (!pojav_environ->renderer_configured && pojavConfigureRenderer() != 0) return false;
    if (pojav_environ->zink) {
        extern void *maybe_load_vulkan(void);
        maybe_load_vulkan();
    }
    // Call notifyLauncher on SDL_InitSubSystem, this sets up all the JNI stuff needed by SDL.
    TRY_ATTACH_ENV(dvm_env, pojav_environ->dalvikJavaVMPtr, "SDL_InitSubSystem failed!",
            SET_DLSYM_PTR(dlopen("libSDL3.so", RTLD_NOLOAD), SDL_SetError);
            if (SDL_SetError_p) SDL_SetError_p("Failed to load SDL launcher integration android-side. This is not an SDL bug, please contact the launcher developer.");
            return false;
            );

    // 避免 SDL_InitFlags 转为 jint 时溢出
    jint safeFlags;
    if (flags > INT32_MAX) {
        safeFlags = -1;
    } else safeFlags = (jint)flags;

    notifyLauncher(dvm_env, NOTIF_TYPE_SDL, (int[]){ACTION_INIT_LAUNCHER_INTEGRATION, safeFlags}, 2);

    // 启动器需要返回键隐藏 IME，覆盖 SDL 默认行为
    SET_DLSYM_PTR(dlopen("libSDL3.so", RTLD_NOLOAD), SDL_SetHint);
    if (SDL_SetHint_p) SDL_SetHint_p("SDL_RETURN_KEY_HIDES_IME", "true");
    // FIXME: MobileGlues 的 EGL 参数处理与 sRGB framebuffer 不兼容
    if (isMobileGluesEgl()) {
        SDL_SetHint_p("SDL_OPENGL_FORCE_SRGB_FRAMEBUFFER", "0");
    }
    // MC 会禁用平台软键盘；SDL 初始化时重新启用，供移动端 IME 使用
    if (SDL_SetHint_p) SDL_SetHint_p("SDL_ENABLE_SCREEN_KEYBOARD", "1");
    return true;
}

static bool custom_SDL_InitSubSystem_Func(SDL_InitFlags flags) {
    if (!sdlInitSubSystemPrepare(flags)) return false;

    // JNI 准备完成后调用原始 SDL 初始化
    bool r = BYTEHOOK_CALL_PREV(custom_SDL_InitSubSystem_Func, SDL_InitSubSystem_t, flags);
    if (!r){
        SET_DLSYM_PTR(dlopen("libSDL3.so", RTLD_NOLOAD), SDL_GetError);
        LOG_TO_E("SDL_Hook: SDL_InitSubsystem Error: %s", SDL_GetError_p());
    }
    BYTEHOOK_POP_STACK();
    return r;
}

// 移动渲染器使用 ES
// 窗口创建前统一 profile、版本和 context flags
static void forceEglProfileEs(void) {
    if (!sdlGlesCompatEnabled()) return;
    SET_DLSYM_PTR(dlopen("libSDL3.so", RTLD_NOLOAD), SDL_GL_SetAttribute);
    SET_DLSYM_PTR(dlopen("libSDL3.so", RTLD_NOLOAD), SDL_GL_GetAttribute);
    if (SDL_GL_SetAttribute_p == NULL) return;

    int majorVersion = sdlGlesMajorVersion();
    SDL_GL_SetAttribute_p(SDL_GL_CONTEXT_PROFILE_MASK, SDL_GL_CONTEXT_PROFILE_ES);
    SDL_GL_SetAttribute_p(SDL_GL_CONTEXT_MAJOR_VERSION, majorVersion);

    if (majorVersion == 2) {
        SDL_GL_SetAttribute_p(SDL_GL_CONTEXT_MINOR_VERSION, 0);
    }

    // GLES 不使用桌面 core profile 的 forward-compatible 标志，其余请求保持不变
    if (SDL_GL_GetAttribute_p != NULL) {
        int flags = 0;
        if (SDL_GL_GetAttribute_p(SDL_GL_CONTEXT_FLAGS, &flags) &&
            (flags & SDL_GL_CONTEXT_FORWARD_COMPATIBLE_FLAG) != 0) {
            SDL_GL_SetAttribute_p(SDL_GL_CONTEXT_FLAGS, flags & ~SDL_GL_CONTEXT_FORWARD_COMPATIBLE_FLAG);
        }
    }
    sForcedEsProfile = true;
}

// --- Android 单窗口约束下的主窗口复用 ---

// RenderPearl 的隐藏工具窗口持有 GL 上下文，不能直接销毁；
// 后续创建请求复用首个真实窗口，并用逻辑引用计数延迟销毁。
// Surface 决定窗口尺寸，SDL_ORIENTATIONS 控制方向。
static SDL_Window *reusePrimaryWindow(void) {
    ++sPrimaryWindowRefs;
    LOG_TO_I("SDL_Hook: reusing primary window %p, refs=%u", sPrimaryWindow, sPrimaryWindowRefs);
    return sPrimaryWindow;
}

static SDL_Window *custom_SDL_CreateWindow_Func(const char *title, int w, int h, uint32_t flags) {
    forceEglProfileEs();
    const bool reuse = shouldReusePrimaryWindow();
    LOG_TO_I("SDL_Hook: primary window reuse=%s", reuse ? "enabled" : "disabled");
    if (reuse && sPrimaryWindow != NULL) {
        return reusePrimaryWindow();
    }
    SDL_Window *wnd = BYTEHOOK_CALL_PREV(custom_SDL_CreateWindow_Func, SDL_CreateWindow_t, title, w, h, flags);
    if (reuse && wnd != NULL) {
        sPrimaryWindow = wnd;
        pojav_environ->sdl_window = true;
        sPrimaryWindowRefs = 1;
        sdlBridgeSetPrimaryWindow(wnd);
    }
    BYTEHOOK_POP_STACK();
    return wnd;
}

static SDL_Window *custom_SDL_CreateWindowWithProperties_Func(uint32_t props) {
    forceEglProfileEs();
    const bool reuse = shouldReusePrimaryWindow();
    LOG_TO_I("SDL_Hook: primary window reuse=%s", reuse ? "enabled" : "disabled");
    if (reuse && sPrimaryWindow != NULL) {
        return reusePrimaryWindow();
    }
    SDL_Window *wnd = BYTEHOOK_CALL_PREV(custom_SDL_CreateWindowWithProperties_Func, SDL_CreateWindowWithProperties_t, props);
    if (reuse && wnd != NULL) {
        sPrimaryWindow = wnd;
        pojav_environ->sdl_window = true;
        sPrimaryWindowRefs = 1;
        sdlBridgeSetPrimaryWindow(wnd);
    }
    BYTEHOOK_POP_STACK();
    return wnd;
}

// ---------- dlsym 层代理 ----------
// LWJGL 经 dlopen+dlsym 取得的函数不经过 GOT，bytehook 的 hook_all 无法覆盖。
// 这些代理直接调用缓存的真实函数，并复用窗口、引用计数和启动器集成状态。
// 参考 FCL-Team/FoldCraftLauncher（https://github.com/FCL-Team/FoldCraftLauncher/blob/e398181caaccf186247057dfa1ba0cf4e5cbc83e/FCL/src/main/jni/native_hooks/sdl_hook.c）

typedef bool (*sdlInitSubSystem_t)(SDL_InitFlags);
typedef SDL_Window *(*sdlCreateWindow_t)(const char *, int, int, uint32_t);
typedef SDL_Window *(*sdlCreateWindowWithProperties_t)(uint32_t);
typedef void (*sdlDestroyWindow_t)(SDL_Window *);
typedef SDL_Window *(*sdlGetWindowFromEvent_t)(const void *);
typedef SDL_Window *(*sdlGetWindowFromID_t)(uint32_t);
typedef void *(*sdlLoadObject_t)(const char *);
typedef void *(*sdlLoadFunction_t)(void *, const char *);
typedef void (*sdlUnloadObject_t)(void *);

static sdlInitSubSystem_t realSdlInitSubSystem = NULL;
static sdlCreateWindow_t realSdlCreateWindow = NULL;
static sdlCreateWindowWithProperties_t realSdlCreateWindowWithProperties = NULL;
static sdlDestroyWindow_t realSdlDestroyWindow = NULL;
static sdlGetWindowFromEvent_t realSdlGetWindowFromEvent = NULL;
static sdlGetWindowFromID_t realSdlGetWindowFromID = NULL;
static sdlLoadObject_t realSdlLoadObject = NULL;
static sdlLoadFunction_t realSdlLoadFunction = NULL;
static sdlUnloadObject_t realSdlUnloadObject = NULL;

static bool proxy_SDL_InitSubSystem(SDL_InitFlags flags) {
    if (!sdlInitSubSystemPrepare(flags)) return false;
    bool r = realSdlInitSubSystem(flags);
    if (!r) {
        SET_DLSYM_PTR(dlopen("libSDL3.so", RTLD_NOLOAD), SDL_GetError);
        LOG_TO_E("SDL_Hook: SDL_InitSubsystem Error: %s", SDL_GetError_p());
    }
    return r;
}

static SDL_Window *proxy_SDL_CreateWindow(const char *title, int w, int h, uint32_t flags) {
    forceEglProfileEs();
    if (shouldReusePrimaryWindow() && sPrimaryWindow != NULL) return reusePrimaryWindow();
    SDL_Window *window = realSdlCreateWindow(title, w, h, flags);
    if (window != NULL && shouldReusePrimaryWindow()) {
        sPrimaryWindow = window;
        pojav_environ->sdl_window = true;
        sPrimaryWindowRefs = 1;
        sdlBridgeSetPrimaryWindow(window);
    }
    return window;
}

static SDL_Window *proxy_SDL_CreateWindowWithProperties(uint32_t props) {
    forceEglProfileEs();
    if (shouldReusePrimaryWindow() && sPrimaryWindow != NULL) return reusePrimaryWindow();
    SDL_Window *window = realSdlCreateWindowWithProperties(props);
    if (window != NULL && shouldReusePrimaryWindow()) {
        sPrimaryWindow = window;
        pojav_environ->sdl_window = true;
        sPrimaryWindowRefs = 1;
        sdlBridgeSetPrimaryWindow(window);
    }
    return window;
}

static void proxy_SDL_DestroyWindow(SDL_Window *window) {
    if (releasePrimaryWindow(window)) realSdlDestroyWindow(window);
}

static SDL_Window *proxy_SDL_GetWindowFromEvent(const void *event) {
    SDL_Window *window = realSdlGetWindowFromEvent(event);
    if (window != NULL) {
        sdlLastEventWindow = window;
    } else if (sdlLastEventWindow != NULL) {
        window = sdlLastEventWindow;
    }
    return window;
}

static SDL_Window *proxy_SDL_GetWindowFromID(uint32_t id) {
    SDL_Window *window = realSdlGetWindowFromID(id);
    if (window != NULL) {
        sdlLastEventWindow = window;
    } else if (sdlLastEventWindow != NULL) {
        window = sdlLastEventWindow;
    }
    return window;
}

static void *proxy_SDL_LoadObject(const char *path) {
    if (path != NULL && strstr(path, "libvulkan") != NULL) {
        const char *vkptr = getenv("VULKAN_PTR");
        if (vkptr != NULL && vkptr[0] != '\0') {
            void *handle = (void *) (uintptr_t) strtoull(vkptr, NULL, 16);
            if (handle != NULL) return handle;
        }
    }
    return realSdlLoadObject(path);
}

static void *proxy_SDL_LoadFunction(void *handle, const char *name) {
    return injectEglProxy(name, realSdlLoadFunction(handle, name));
}

static void proxy_SDL_UnloadObject(void *handle) {
    const char *vkptr = getenv("VULKAN_PTR");
    if (vkptr != NULL && vkptr[0] != '\0') {
        void *vulkanHandle = (void *) (uintptr_t) strtoull(vkptr, NULL, 16);
        if (handle == vulkanHandle) return;
    }
    realSdlUnloadObject(handle);
}

void create_sdl_hooks(bytehook_stub_t (*bytehook_hook_all_p)(const char *callee_path_name, const char *sym_name, void *new_func,
                                                             bytehook_hooked_t hooked, void *hooked_arg)) {
    // NULL 使 hook_all 在所有依赖中查找 SDL 符号
    bytehook_stub_t stub_SDL_InitSubSystem = bytehook_hook_all_p(NULL, "SDL_InitSubSystem", &custom_SDL_InitSubSystem_Func, NULL, NULL);
    bytehook_stub_t stub_SDL_GetWindowFromEvent = bytehook_hook_all_p(NULL, "SDL_GetWindowFromEvent", &custom_SDL_GetWindowFromEvent_Func, NULL, NULL);
    bytehook_stub_t stub_SDL_GetWindowFromID = bytehook_hook_all_p(NULL, "SDL_GetWindowFromID", &custom_SDL_GetWindowFromID_Func, NULL, NULL);
    // 两种 SDL3 窗口创建入口都先应用 ES 配置
    bytehook_stub_t stub_SDL_CreateWindow = bytehook_hook_all_p(NULL, "SDL_CreateWindow", &custom_SDL_CreateWindow_Func, NULL, NULL);
    bytehook_stub_t stub_SDL_CreateWindowWithProperties = bytehook_hook_all_p(NULL, "SDL_CreateWindowWithProperties", &custom_SDL_CreateWindowWithProperties_Func, NULL, NULL);
    // SDL_LoadFunction 的 EGL 解析结果注入兼容代理
    bytehook_stub_t stub_SDL_LoadFunction = bytehook_hook_all_p(NULL, "SDL_LoadFunction", &custom_SDL_LoadFunction_Func, NULL, NULL);
    // 覆盖可能绕过 SDL_LoadFunction 的 EGL 解析入口
    bytehook_stub_t stub_SDL_EGLGetProcAddress = bytehook_hook_all_p(NULL, "SDL_EGL_GetProcAddress", &custom_SDL_EGLGetProcAddress_Func, NULL, NULL);
    // Vulkan 加载器一致性：SDL 侧改用启动器重定向的加载器句柄
    bytehook_stub_t stub_SDL_LoadObject = bytehook_hook_all_p(NULL, "SDL_LoadObject", &custom_SDL_LoadObject_Func, NULL, NULL);
    bytehook_stub_t stub_SDL_UnloadObject = bytehook_hook_all_p(NULL, "SDL_UnloadObject", &custom_SDL_UnloadObject_Func, NULL, NULL);
    // 跟踪主窗口销毁并配合逻辑引用计数
    bytehook_stub_t stub_SDL_DestroyWindow = bytehook_hook_all_p(NULL, "SDL_DestroyWindow", &custom_SDL_DestroyWindow_Func, NULL, NULL);
    LOG_TO_I("SDL_Hook: Successfully initialized SDL hooks, stubs: InitSubSystem=%p GetWindowFromEvent=%p GetWindowFromID=%p LoadFunction=%p CreateWindow=%p CreateWindowWithProps=%p LoadObject=%p UnloadObject=%p DestroyWindow=%p", stub_SDL_InitSubSystem, stub_SDL_GetWindowFromEvent, stub_SDL_GetWindowFromID, stub_SDL_LoadFunction, stub_SDL_CreateWindow, stub_SDL_CreateWindowWithProperties, stub_SDL_LoadObject, stub_SDL_UnloadObject, stub_SDL_DestroyWindow);
}

// 将 dlsym 解析出的 SDL 符号替换为代理；NULL 表示不拦截
void *sdlDlsymProxy(const char *symbol, void *real) {
    if (strcmp(symbol, "SDL_InitSubSystem") == 0) {
        if (realSdlInitSubSystem == NULL) realSdlInitSubSystem = (sdlInitSubSystem_t) real;
        return (void *) proxy_SDL_InitSubSystem;
    }
    if (strcmp(symbol, "SDL_CreateWindow") == 0) {
        if (realSdlCreateWindow == NULL) realSdlCreateWindow = (sdlCreateWindow_t) real;
        return (void *) proxy_SDL_CreateWindow;
    }
    if (strcmp(symbol, "SDL_CreateWindowWithProperties") == 0) {
        if (realSdlCreateWindowWithProperties == NULL) realSdlCreateWindowWithProperties = (sdlCreateWindowWithProperties_t) real;
        return (void *) proxy_SDL_CreateWindowWithProperties;
    }
    if (strcmp(symbol, "SDL_DestroyWindow") == 0) {
        if (realSdlDestroyWindow == NULL) realSdlDestroyWindow = (sdlDestroyWindow_t) real;
        return (void *) proxy_SDL_DestroyWindow;
    }
    if (strcmp(symbol, "SDL_GetWindowFromEvent") == 0) {
        if (realSdlGetWindowFromEvent == NULL) realSdlGetWindowFromEvent = (sdlGetWindowFromEvent_t) real;
        return (void *) proxy_SDL_GetWindowFromEvent;
    }
    if (strcmp(symbol, "SDL_GetWindowFromID") == 0) {
        if (realSdlGetWindowFromID == NULL) realSdlGetWindowFromID = (sdlGetWindowFromID_t) real;
        return (void *) proxy_SDL_GetWindowFromID;
    }
    if (strcmp(symbol, "SDL_LoadObject") == 0) {
        if (realSdlLoadObject == NULL) realSdlLoadObject = (sdlLoadObject_t) real;
        return (void *) proxy_SDL_LoadObject;
    }
    if (strcmp(symbol, "SDL_LoadFunction") == 0) {
        if (realSdlLoadFunction == NULL) realSdlLoadFunction = (sdlLoadFunction_t) real;
        return (void *) proxy_SDL_LoadFunction;
    }
    if (strcmp(symbol, "SDL_UnloadObject") == 0) {
        if (realSdlUnloadObject == NULL) realSdlUnloadObject = (sdlUnloadObject_t) real;
        return (void *) proxy_SDL_UnloadObject;
    }
    return NULL;
}
