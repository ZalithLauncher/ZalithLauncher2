//
// Created by Vera-Firefly on 20.08.2024.
//

#include <android/native_window.h>
#include <stdio.h>
#include <unistd.h>
#include <pthread.h>
#include <dlfcn.h>
#include <assert.h>
#include <malloc.h>
#include <stdlib.h>
#include "environ/environ.h"
#include "virgl_bridge.h"
#include "egl_loader.h"
#include "osmesa_loader.h"
#include "renderer_config.h"

static EGLConfig config;
static struct {
    EGLDisplay eglDisplay;
    EGLSurface eglSurface;
} potatoBridge;

int (*vtest_main_p)(int argc, char **argv);
void (*vtest_swap_buffers_p)(void);

static OSMesaContext virgl_context;

// OSMesa 要求一块可写的用户缓冲区作为颜色缓冲（宽*高*4 字节）。
// 呈现实际由 vtest 服务端经自身 EGL surface 直出，不经这块内存，
// 但缓冲区必须真实可写，否则首帧 flush 会写入只读内存导致 SIGSEGV
static void *virgl_framebuffer = NULL;
static int virgl_fb_width = 0;
static int virgl_fb_height = 0;

// 分配失败时保留旧缓冲不动（返回 NULL），调用方据此跳过本次绑定
static void *virgl_ensure_framebuffer(int width, int height) {
    if (virgl_framebuffer != NULL && virgl_fb_width == width && virgl_fb_height == height) {
        return virgl_framebuffer;
    }
    void *buffer = calloc((size_t) width * (size_t) height, 4);
    if (buffer == NULL) {
        printf("VirGL: allocate %dx%d OSMesa color buffer failed\n", width, height);
        return NULL;
    }
    free(virgl_framebuffer);
    virgl_framebuffer = buffer;
    virgl_fb_width = width;
    virgl_fb_height = height;
    return virgl_framebuffer;
}

void *egl_make_current(void *window) {
    if (pojav_environ->config_renderer == RENDERER_OSMESA_GALLIUM_VIRGL)
    {
        EGLBoolean success = eglMakeCurrent_p(
                potatoBridge.eglDisplay,
                window==0 ? (EGLSurface *) 0 : potatoBridge.eglSurface,
                window==0 ? (EGLSurface *) 0 : potatoBridge.eglSurface,
                /* window==0 ? EGL_NO_CONTEXT : */ (EGLContext *) window
        );

        if (success == EGL_FALSE)
            printf("EGLBridge: Error: eglMakeCurrent() failed: %04x\n", eglGetError_p());
        else printf("EGLBridge: eglMakeCurrent() succeed!\n");

    
        printf("VirGL: vtest_main = %p\n", vtest_main_p);
        printf("VirGL: Calling VTest server's main function\n");
        vtest_main_p(3, (char*[]){"vtest", "--no-loop-or-fork", "--use-gles", NULL, NULL});
    } else {
        return NULL;
    }
    return NULL;
}

bool loadSymbolsVirGL() {
    dlsym_OSMesa();
    if (!dlsym_EGL()) return false;

    char *fileName = calloc(1, 1024);

    const char *server = getenv("VIRGL_TEST_SERVER");
    if (server && *server) snprintf(fileName, 1024, "%s", server);
    else snprintf(fileName, 1024, "%s/libvirgl_test_server_legacy.so", getenv("POJAV_NATIVEDIR"));
    void *handle = dlopen(fileName, RTLD_LAZY);
    printf("VirGL: libvirgl_test_server = %p\n", handle);
    if (!handle) {
        printf("VirGL: %s\n", dlerror());
        return false;
    }
    vtest_main_p = dlsym(handle, "vtest_main");
    vtest_swap_buffers_p = dlsym(handle, "vtest_swap_buffers");

    free(fileName);

    return vtest_main_p && vtest_swap_buffers_p;
}

int virglInit() {
    if (pojav_environ->config_renderer != RENDERER_OSMESA_GALLIUM_VIRGL)
        return 0;

    if (potatoBridge.eglDisplay == NULL || potatoBridge.eglDisplay == EGL_NO_DISPLAY)
    {
        potatoBridge.eglDisplay = eglGetDisplay_p(EGL_DEFAULT_DISPLAY);
        if (potatoBridge.eglDisplay == EGL_NO_DISPLAY)
        {
            printf("EGLBridge: Error eglGetDefaultDisplay() failed: %04x\n", eglGetError_p());
            return 0;
        }
    }

    printf("EGLBridge: Initializing\n");
    if (!eglInitialize_p(potatoBridge.eglDisplay, NULL, NULL))
    {
        printf("EGLBridge: Error eglInitialize() failed: %04x\n", eglGetError_p());
        return 0;
    }

    static const EGLint attribs[] = {
            EGL_RED_SIZE, 8,
            EGL_GREEN_SIZE, 8,
            EGL_BLUE_SIZE, 8,
            EGL_ALPHA_SIZE, 8,
            // Minecraft required on initial 24
            EGL_DEPTH_SIZE, 24,
            EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
            EGL_NONE
    };

    EGLint num_configs;
    EGLint vid;

    if (!eglChooseConfig_p(potatoBridge.eglDisplay, attribs, &config, 1, &num_configs))
    {
        printf("EGLBridge: Error couldn't get an EGL visual config: %04x\n", eglGetError_p());
        return 0;
    }

    assert(config);
    assert(num_configs > 0);

    if (!eglGetConfigAttrib_p(potatoBridge.eglDisplay, config, EGL_NATIVE_VISUAL_ID, &vid))
    {
        printf("EGLBridge: Error eglGetConfigAttrib() failed: %04x\n", eglGetError_p());
        return 0;
    }

    ANativeWindow_setBuffersGeometry(pojav_environ->pojavWindow, 0, 0, vid);

    eglBindAPI_p(EGL_OPENGL_ES_API);

    potatoBridge.eglSurface = eglCreateWindowSurface_p(potatoBridge.eglDisplay, config, pojav_environ->pojavWindow, NULL);

    if (!potatoBridge.eglSurface)
    {
        printf("EGLBridge: Error eglCreateWindowSurface failed: %04x\n", eglGetError_p());
        return 0;
    }

    {
        EGLint val;
        assert(eglGetConfigAttrib_p(potatoBridge.eglDisplay, config, EGL_SURFACE_TYPE, &val));
        assert(val & EGL_WINDOW_BIT);
    }

    printf("EGLBridge: Initialized!\n");
    printf("EGLBridge: ThreadID=%d\n", gettid());
    printf("EGLBridge: EGLDisplay=%p, EGLSurface=%p\n",
           potatoBridge.eglDisplay,
           potatoBridge.eglSurface
    );

    // Init EGL context and vtest server
    const EGLint ctx_attribs[] = {
            EGL_CONTEXT_CLIENT_VERSION, 3,
            EGL_NONE
    };

    EGLContext ctx = eglCreateContext_p(potatoBridge.eglDisplay, config, NULL, ctx_attribs);
    printf("VirGL: created EGL context %p\n", ctx);
    if (ctx == EGL_NO_CONTEXT) return 0;

    pthread_t t;
    if (pthread_create(&t, NULL, egl_make_current, ctx) != 0) return 0;
    pthread_detach(t);
    usleep(100*1000); // need enough time for the server to init

    if (OSMesaCreateContext_p == NULL)
    {
        printf("OSMDroid: %s\n",dlerror());
        return 0;
    }

    return 1;
}

void *virglCreateContext(void *contextSrc) {
    printf("OSMDroid: generating context\n");

    OSMesaContext osmesa_share = NULL;
    if (contextSrc != NULL) osmesa_share = contextSrc;

    OSMesaContext context = OSMesaCreateContext_p(OSMESA_RGBA, osmesa_share);
    if (context == NULL) {
        printf("[ VirGL Bridge ] OSMesaContext is Null!!!\n");
        return NULL;
    }

    virgl_context = context;
    printf("[ VirGL Bridge ] context = %p\n", context);

    return context;
}

void *virglGetCurrentContext() {
    return virgl_context;
}

static bool onMakeCurrent = false;

void virglMakeCurrent(void *window) {
    if (!onMakeCurrent)
        printf("OSMDroid: making current\n");

    void *framebuffer = virgl_ensure_framebuffer(pojav_environ->savedWidth, pojav_environ->savedHeight);
    if (framebuffer == NULL) return;

    OSMesaMakeCurrent_p(virgl_context, framebuffer, GL_UNSIGNED_BYTE, pojav_environ->savedWidth, pojav_environ->savedHeight);

    glClear_p(GL_COLOR_BUFFER_BIT);
    glClearColor_p(0.4f, 0.4f, 0.4f, 1.0f);

    int pixelsArr[4];
    glReadPixels_p(0, 0, 1, 1, GL_RGB, GL_INT, &pixelsArr);

    if (!onMakeCurrent)
    {
        onMakeCurrent = true;
        printf("OSMDroid: vendor: %s\n",glGetString_p(GL_VENDOR));
        printf("OSMDroid: renderer: %s\n",glGetString_p(GL_RENDERER));

        virglSwapBuffers();
    }
}

void virglSwapBuffers() {
    glFinish_p();
    vtest_swap_buffers_p();
}

void virglSwapInterval(int interval) {
    eglSwapInterval_p(potatoBridge.eglDisplay, interval);
}
