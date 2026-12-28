#include <jni.h>
#include <assert.h>
#include <dlfcn.h>

#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <sys/types.h>
#include <unistd.h>

#include <EGL/egl.h>
#include <GL/osmesa.h>
#include "ctxbridges/egl_loader.h"
#include "ctxbridges/osmesa_loader.h"
#include "ctxbridges/renderer_config.h"
#include "ctxbridges/virgl_bridge.h"
#include "driver_helper/nsbypass.h"

#ifdef GLES_TEST
#include <GLES2/gl2.h>
#endif

#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/rect.h>
#include <string.h>
#include <environ/environ.h>
#include <android/dlext.h>
#include <time.h>
#include "utils.h"
#include "ctxbridges/bridge_tbl.h"
#include "ctxbridges/osm_bridge.h"

#define GLFW_CLIENT_API 0x22001
/* Consider GLFW_NO_API as Vulkan API */
#define GLFW_NO_API 0
#define GLFW_OPENGL_API 0x30001

// This means that the function is an external API and that it will be used
#define EXTERNAL_API __attribute__((used))
// This means that you are forced to have this function/variable for ABI compatibility
#define ABI_COMPAT __attribute__((unused))

// MC 最近一次请求的交换间隔；-1 表示尚未请求
static int lastSwapInterval = -1;

void* loadCustomVulkan(const char* driver_lib, const char* native_dir, const char* cache_dir, const char* gpu_family);
const char* getCustomDriverError(void);
void calculateFPS();

extern void updateMonitorSize(int width, int height);
extern jboolean ensureGlfwNativeBridgeInitialized(JNIEnv *env);
extern bool sdlBridgeIsRenderActive(void);

EXTERNAL_API void pojavTerminate() {
    printf("EGLBridge: Terminating\n");

    if (pojav_environ->config_renderer == RENDERER_MESA_GALLIUM_VIRGL) {
        virglEglTerminate();
    } else if (pojav_environ->mesa || pojav_environ->config_renderer == RENDERER_GL4ES) {
        gl_terminate();
    }
}

JNIEXPORT void JNICALL Java_com_movtery_zalithlauncher_bridge_ZLBridge_setupBridgeWindow(JNIEnv* env, ABI_COMPAT jclass clazz, jobject surface) {
    // 首个窗口由 pojavInit 应用交换间隔；此处处理窗口重建（旋转、分屏等）：
    // 生产者状态会随新窗口重置，若不重新应用，MC 不会再次发起交换间隔调用，帧率会退回锁定在屏幕刷新率
    bool windowRecreated = pojav_environ->pojavWindow != NULL;
    pojav_environ->pojavWindow = ANativeWindow_fromSurface(env, surface);
    if (windowRecreated && pojav_environ->config_renderer != RENDERER_VULKAN) {
        if (lastSwapInterval >= 0) setNativeWindowSwapInterval(pojav_environ->pojavWindow, lastSwapInterval);
        else if (!getenv("POJAV_VSYNC_IN_ZINK")) setNativeWindowSwapInterval(pojav_environ->pojavWindow, 0);
    }
    if (br_setup_window) br_setup_window();
}

JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_releaseBridgeWindow(ABI_COMPAT JNIEnv *env, ABI_COMPAT jclass clazz) {
    ANativeWindow_release(pojav_environ->pojavWindow);
}

EXTERNAL_API void* pojavGetCurrentContext() {
    if (pojav_environ->config_renderer == RENDERER_OSMESA_GALLIUM_VIRGL)
        return virglGetCurrentContext();
    if (pojav_environ->config_renderer == RENDERER_MESA_GALLIUM_VIRGL)
        return virglEglGetCurrentContext();
    return br_get_current ? br_get_current() : NULL;
}

static void set_vulkan_ptr(void* ptr) {
    char envval[64];
    sprintf(envval, "%"PRIxPTR, (uintptr_t)ptr);
    setenv("VULKAN_PTR", envval, 1);
}

void load_vulkan() {
    const char* zinkPreferSystemDriver = getenv("POJAV_ZINK_PREFER_SYSTEM_DRIVER");
    int deviceApiLevel = android_get_device_api_level();
    if ((zinkPreferSystemDriver == NULL || strcmp(zinkPreferSystemDriver, "1") != 0) && deviceApiLevel >= 28) {
#ifdef CUSTOM_VKDRIVER_POSSIBLE
        const char* driver_lib = getenv("DRIVER_LIB");
        const char* driver_gpu = getenv("DRIVER_GPU");
        const char* native_dir = getenv("DRIVER_PATH");
        const char* cache_dir = getenv("TMPDIR");

        void* result = loadCustomVulkan(driver_lib, native_dir, cache_dir, driver_gpu);
        if (result != NULL)
        {
            printf("DriverSupp: Loaded custom driver (%s), loader address: %p\n",
                   (driver_lib && *driver_lib) ? driver_lib : "libvulkan_freedreno.so", result);
            set_vulkan_ptr(result);
            return;
        }

        const char* driverError = getCustomDriverError();
        printf("DriverSupp: Custom driver was not used, falling back to the system loader: %s\n",
               (driverError && *driverError) ? driverError : "unknown reason");
#endif
    }

    printf("OSMDroid: Loading Vulkan regularly...\n");
    void* vulkanPtr = dlopen("libvulkan.so", RTLD_LAZY | RTLD_LOCAL);
    printf("OSMDroid: Loaded Vulkan, ptr=%p\n", vulkanPtr);
    set_vulkan_ptr(vulkanPtr);
}

int pojavConfigureRenderer(void) {
    const char *renderer = getenv("POJAV_RENDERER");
    pojav_environ->renderer_configured = false;
    pojav_environ->mesa = false;
    pojav_environ->osmesa = false;
    pojav_environ->desktop_gl = false;
    pojav_environ->gles = false;
    pojav_environ->zink = false;
    pojav_environ->config_renderer = 0;
    if (!renderer) return -1;

    bool custom = !strcmp(renderer, "mesa_custom") || !strcmp(renderer, "osmesa_custom");
    pojav_environ->mesa = !strcmp(renderer, "mesa_custom") || !strncmp(renderer, "mesa_gallium_", 13);
    pojav_environ->osmesa = !strcmp(renderer, "osmesa_custom") || !strncmp(renderer, "osmesa_gallium_", 15);
    const char *driver = NULL;
    if (custom) {
        driver = getenv("GALLIUM_DRIVER_PLUGIN");
        if (!driver || !*driver) {
            fprintf(stderr, "%s requires GALLIUM_DRIVER_PLUGIN\n", renderer);
            return -1;
        }
    } else if (pojav_environ->mesa) {
        driver = renderer + 13;
    } else if (pojav_environ->osmesa) {
        driver = renderer + 15;
    }
    if (driver && *driver) {
        pojav_environ->desktop_gl = true;
        if (!strcmp(driver, "virgl") || !strcmp(driver, "virpipe")) {
            pojav_environ->config_renderer = pojav_environ->mesa
                    ? RENDERER_MESA_GALLIUM_VIRGL : RENDERER_OSMESA_GALLIUM_VIRGL;
            setenv("GALLIUM_DRIVER", "virpipe", 1);
            if (pojav_environ->mesa) setenv("MESA_LOADER_DRIVER_OVERRIDE", "virpipe", 0);
        } else {
            pojav_environ->config_renderer = pojav_environ->mesa
                    ? RENDERER_MESA_CUSTOM : RENDERER_OSMESA_CUSTOM;
            setenv("GALLIUM_DRIVER", driver, 1);
            if (!strcmp(driver, "zink")) {
                pojav_environ->zink = true;
                if (pojav_environ->mesa) pojav_environ->config_renderer = RENDERER_MESA_GALLIUM_ZINK;
                setenv("MESA_LOADER_DRIVER_OVERRIDE", "zink", 0);
            } else if (!strcmp(driver, "freedreno")) {
                if (pojav_environ->mesa) pojav_environ->config_renderer = RENDERER_MESA_GALLIUM_FREEDRENO;
                setenv("MESA_LOADER_DRIVER_OVERRIDE", "kgsl", 0);
            }
        }
    } else if (!strncmp(renderer, "opengles", 8)) {
        pojav_environ->config_renderer = RENDERER_GL4ES;
        pojav_environ->desktop_gl = !strncmp(renderer, "opengles3_desktopgl", 19);
        pojav_environ->gles = !pojav_environ->desktop_gl;
    } else {
        fprintf(stderr, "Unsupported renderer: %s\n", renderer);
        return -1;
    }
    pojav_environ->renderer_configured = true;
    return 0;
}

int pojavInitOpenGL() {
    if (pojavConfigureRenderer() != 0) return -1;
    if (pojav_environ->config_renderer == RENDERER_MESA_GALLIUM_VIRGL)
        return virglEglInit() ? 0 : -1;
    if (pojav_environ->config_renderer == RENDERER_OSMESA_GALLIUM_VIRGL) {
        setenv("OSMESA_NO_FLUSH_FRONTBUFFER", "1", 0);
        setenv("MESA_GL_VERSION_OVERRIDE", "4.3", 0);
        setenv("MESA_GLSL_VERSION_OVERRIDE", "430", 0);
        if (!loadSymbolsVirGL()) return -1;
        return virglInit() ? 0 : -1;
    }
    if (pojav_environ->zink) load_vulkan();
    if (pojav_environ->osmesa) set_osm_bridge_tbl();
    else set_gl_bridge_tbl();
    if (!br_init || !br_init()) return -1;
    if (br_setup_window) br_setup_window();
    return 0;
}

// 获取当前线程的 JNIEnv（未附着则先 Attach，不 Detach，保留渲染线程的附着状态）
static JNIEnv *get_attached_env_for_renderer(JavaVM *jvm) {
    JNIEnv *jvm_env = NULL;
    jint env_result = (*jvm)->GetEnv(jvm, (void **) &jvm_env, JNI_VERSION_1_4);
    if (env_result == JNI_EDETACHED) {
        env_result = (*jvm)->AttachCurrentThread(jvm, &jvm_env, NULL);
    }
    if (env_result != JNI_OK) {
        printf("get_attached_env failed: %i\n", env_result);
        return NULL;
    }
    return jvm_env;
}

EXTERNAL_API int pojavInit() {
    pojav_environ->glfwThreadVmEnv = get_attached_env_for_renderer(pojav_environ->runtimeJavaVMPtr);
    if (pojav_environ->glfwThreadVmEnv == NULL) {
        printf("Failed to attach Java-side JNIEnv to GLFW thread\n");
        return 0;
    }
    // 桥初始化可能在其它线程上先行失败，此处于渲染线程兜底重试
    if (!ensureGlfwNativeBridgeInitialized(pojav_environ->glfwThreadVmEnv)) {
        printf("pojavInit: GLFW bridge is not initialized\n");
        return 0;
    }
    ANativeWindow_acquire(pojav_environ->pojavWindow);
    pojav_environ->savedWidth = ANativeWindow_getWidth(pojav_environ->pojavWindow);
    pojav_environ->savedHeight = ANativeWindow_getHeight(pojav_environ->pojavWindow);
    ANativeWindow_setBuffersGeometry(pojav_environ->pojavWindow,pojav_environ->savedWidth,pojav_environ->savedHeight,AHARDWAREBUFFER_FORMAT_R8G8B8X8_UNORM);
    updateMonitorSize(pojav_environ->savedWidth, pojav_environ->savedHeight);
    if (pojavInitOpenGL() != 0) return 0;
    // 垂直同步开关关闭时主动切入异步模式，解除帧率对屏幕刷新率的锁定；开启时交由 MC 的交换间隔调用决定
    if (pojav_environ->config_renderer != RENDERER_VULKAN && !getenv("POJAV_VSYNC_IN_ZINK")) {
        setNativeWindowSwapInterval(pojav_environ->pojavWindow, 0);
    }
    return 1;
}

EXTERNAL_API void pojavSetWindowHint(int hint, int value) {
    if (hint != GLFW_CLIENT_API) return;
    switch (value) {
        case GLFW_NO_API:
            pojav_environ->config_renderer = RENDERER_VULKAN;
            /* Nothing to do: initialization is handled in Java-side */
            // pojavInitVulkan();
            break;
        case GLFW_OPENGL_API: {
            if (pojav_environ->config_renderer == RENDERER_VULKAN)
                pojav_environ->config_renderer = 0;
            /* Nothing to do: initialization is called in pojavCreateContext */
            // pojavInitOpenGL();
            break;
        }
        default:
            printf("GLFW: Unimplemented API 0x%x\n", value);
            abort();
    }
}

EXTERNAL_API void pojavSwapBuffers() {
    calculateFPS();
    if (pojav_environ->config_renderer == RENDERER_MESA_GALLIUM_VIRGL) {
        virglEglSwapBuffers();
        return;
    }

    if (pojav_environ->config_renderer == RENDERER_OSMESA_CUSTOM
     || pojav_environ->config_renderer == RENDERER_GL4ES || pojav_environ->mesa)
    {
        if (br_swap_buffers) br_swap_buffers();
    }

    if (pojav_environ->config_renderer == RENDERER_OSMESA_GALLIUM_VIRGL)
    {
        virglSwapBuffers();
    }

}

EXTERNAL_API void pojavMakeCurrent(void* window) {
    // SDL 渲染期间由 SDL 管理当前 context，GLFW 不得切换或解绑
    if (sdlBridgeIsRenderActive()) return;
    if (pojav_environ->sdl_window) return;

    if (pojav_environ->config_renderer == RENDERER_MESA_GALLIUM_VIRGL) {
        virglEglMakeCurrent(window);
        return;
    }
    if (pojav_environ->config_renderer == RENDERER_OSMESA_CUSTOM
     || pojav_environ->config_renderer == RENDERER_GL4ES || pojav_environ->mesa)
    {
        if (br_make_current) br_make_current((basic_render_window_t*)window);
    }

    if (pojav_environ->config_renderer == RENDERER_OSMESA_GALLIUM_VIRGL)
    {
        virglMakeCurrent(window);
    }

}

EXTERNAL_API void* pojavCreateContext(void* contextSrc) {
    if (pojav_environ->config_renderer == RENDERER_VULKAN)
        return (void *) pojav_environ->pojavWindow;

    if (pojav_environ->config_renderer == RENDERER_OSMESA_GALLIUM_VIRGL)
        return virglCreateContext(contextSrc);

    if (pojav_environ->config_renderer == RENDERER_MESA_GALLIUM_VIRGL)
        return virglEglCreateContext(contextSrc);
    return br_init_context ? br_init_context((basic_render_window_t*)contextSrc) : NULL;
}

void* maybe_load_vulkan() {
    // We use the env var because
    // 1. it's easier to do that
    // 2. it won't break if something will try to load vulkan and osmesa simultaneously
    if(getenv("VULKAN_PTR") == NULL) load_vulkan();
    return (void*) strtoul(getenv("VULKAN_PTR"), NULL, 0x10);
}

static int frameCount = 0;
static int fps = 0;
static time_t lastTime = 0;

void calculateFPS() {
    frameCount++;
    time_t currentTime = time(NULL);

    if (currentTime != lastTime) {
        lastTime = currentTime;
        fps = frameCount;
        frameCount = 0;
    }

    if (!pojav_environ->hasGraphicOutput && pojav_environ->dalvikJavaVMPtr && pojav_environ->bridgeClazz && pojav_environ->method_onGraphicOutput) {
        pojav_environ->hasGraphicOutput = true;

        JNIEnv *dalvikEnv = NULL;
        jboolean detachedBefore = (*pojav_environ->dalvikJavaVMPtr)->GetEnv(pojav_environ->dalvikJavaVMPtr, (void **) &dalvikEnv, JNI_VERSION_1_4) == JNI_EDETACHED;
        if (detachedBefore) {
            (*pojav_environ->dalvikJavaVMPtr)->AttachCurrentThread(pojav_environ->dalvikJavaVMPtr, &dalvikEnv, NULL);
        }
        if (dalvikEnv != NULL) {
            (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, pojav_environ->bridgeClazz, pojav_environ->method_onGraphicOutput);
            if (detachedBefore) {
                (*pojav_environ->dalvikJavaVMPtr)->DetachCurrentThread(pojav_environ->dalvikJavaVMPtr);
            }
        }
    }
}

EXTERNAL_API JNIEXPORT void JNICALL
Java_org_lwjgl_vulkan_VK_updateFps(ABI_COMPAT JNIEnv *env, ABI_COMPAT jclass thiz) {
    calculateFPS();
}

EXTERNAL_API JNIEXPORT jint JNICALL
Java_org_lwjgl_glfw_CallbackBridge_getCurrentFps(JNIEnv *env, jclass clazz) {
    return fps;
}

EXTERNAL_API JNIEXPORT jlong JNICALL
Java_org_lwjgl_vulkan_VK_getVulkanDriverHandle(ABI_COMPAT JNIEnv *env, ABI_COMPAT jclass thiz) {
    printf("EGLBridge: LWJGL-side Vulkan loader requested the Vulkan handle\n");
    return (jlong) maybe_load_vulkan();
}

EXTERNAL_API void pojavSwapInterval(int interval) {
    lastSwapInterval = interval;
    if (pojav_environ->config_renderer == RENDERER_MESA_GALLIUM_VIRGL) {
        virglEglSwapInterval(interval);
        return;
    }

    if (pojav_environ->config_renderer == RENDERER_OSMESA_CUSTOM
     || pojav_environ->config_renderer == RENDERER_GL4ES || pojav_environ->mesa)
    {
        if (br_swap_interval) br_swap_interval(interval);
    }

    if (pojav_environ->config_renderer == RENDERER_OSMESA_GALLIUM_VIRGL)
    {
        virglSwapInterval(interval);
    }

}

