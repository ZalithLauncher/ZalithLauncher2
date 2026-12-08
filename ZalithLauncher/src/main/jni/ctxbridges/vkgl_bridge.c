//
// Created by Vera-Firefly on 03.10.2026.
//

#include "vkgl_bridge.h"
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <android/native_window.h>
#include <dlfcn.h>
#include <pthread.h>
#include <stdlib.h>
#include "environ/environ.h"
#define TAG "VKGLBridge"
#include "logger/logger.h"

/* Use VKGL's resolver exclusively: the process also loads Android's GLES/EGL. */
#define EGL_FUNCTIONS(X) \
    X(GetDisplay) \
    X(Initialize) \
    X(BindAPI) \
    X(ChooseConfig) \
    X(GetConfigAttrib) \
    X(CreateContext) \
    X(CreateWindowSurface) \
    X(MakeCurrent) \
    X(GetCurrentContext) \
    X(SwapBuffers) \
    X(SwapInterval) \
    X(DestroySurface) \
    X(DestroyContext) \
    X(Terminate) \
    X(ReleaseThread) \
    X(GetError)
#define DECLARE(name) static __typeof__(&egl##name) v##name;
EGL_FUNCTIONS(DECLARE)
#undef DECLARE

typedef struct {
    basic_render_window_t base;
    EGLContext context;
    EGLSurface surface;
    unsigned long windowGeneration;
} vkgl_window_t;

static pthread_mutex_t mutex = PTHREAD_MUTEX_INITIALIZER;
static void *library;
static EGLDisplay display = EGL_NO_DISPLAY;
static EGLConfig config;
static EGLint format;
static vkgl_window_t *window;
static __thread basic_render_window_t *requestedContext;
static struct ANativeWindow *pendingWindow;
static unsigned long windowGeneration;

bool vkgl_init(void) {
    if (display != EGL_NO_DISPLAY) return true;
    const char *path = getenv("POJAV_VKGL_LIB");
    if (!path || !(library = dlopen(path, RTLD_NOW | RTLD_LOCAL))) {
        LOG_TO_E("Cannot load VKGL: %s", path ? dlerror() : "POJAV_VKGL_LIB is unset");
        return false;
    }
    void *(*resolve)(const char *) = dlsym(library, "vkglGetProcAddress");
    if (!resolve) {
        LOG_TO_E("VKGL resolver missing");
        return false;
    }
#define LOAD(name) \
    v##name = (__typeof__(v##name))resolve("egl" #name); \
    if (!v##name) { LOG_TO_E("VKGL missing egl%s", #name); return false; }
    EGL_FUNCTIONS(LOAD)
#undef LOAD
    EGLDisplay candidate = vGetDisplay(EGL_DEFAULT_DISPLAY);
    if (candidate == EGL_NO_DISPLAY || !vInitialize(candidate, NULL, NULL)) {
        LOG_TO_E("VKGL display initialization failed: %04x", vGetError());
        return false;
    }
    const EGLint attrs[] = {
            EGL_RENDERABLE_TYPE, EGL_OPENGL_BIT, EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
            EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8,
            EGL_DEPTH_SIZE, 0, EGL_STENCIL_SIZE, 0, EGL_NONE
    };
    EGLint count = 0;
    if (!vChooseConfig(candidate, attrs, &config, 1, &count) || count != 1 ||
        !vGetConfigAttrib(candidate, config, EGL_NATIVE_VISUAL_ID, &format)) {
        LOG_TO_E("VKGL window configuration failed: %04x", vGetError());
        vTerminate(candidate);
        return false;
    }
    display = candidate;
    LOG_TO_I("Experimental desktop OpenGL over Vulkan selected");
    return true;
}

basic_render_window_t *vkgl_init_context(basic_render_window_t *share) {
    pthread_mutex_lock(&mutex);
    /* VKGL currently has no sharing or offscreen contexts. */
    if (display == EGL_NO_DISPLAY || share || window) {
        LOG_TO_E("VKGL requires one window context; shared/secondary contexts are unsupported");
        pthread_mutex_unlock(&mutex);
        return NULL;
    }
    const EGLint attrs[] = {
            EGL_CONTEXT_MAJOR_VERSION_KHR, 3, EGL_CONTEXT_MINOR_VERSION_KHR, 2,
            EGL_CONTEXT_OPENGL_PROFILE_MASK_KHR, EGL_CONTEXT_OPENGL_CORE_PROFILE_BIT_KHR,
            EGL_NONE
    };
    EGLContext context = vBindAPI(EGL_OPENGL_API)
                         ? vCreateContext(display, config, EGL_NO_CONTEXT, attrs) : EGL_NO_CONTEXT;
    if (context == EGL_NO_CONTEXT) {
        LOG_TO_E("VKGL context creation failed: %04x", vGetError());
    } else {
        window = calloc(1, sizeof(*window));
        if (window) {
            window->context = context;
            pojav_environ->mainWindowBundle = &window->base;
        } else vDestroyContext(display, context);
    }
    basic_render_window_t *result = window ? &window->base : NULL;
    pthread_mutex_unlock(&mutex);
    return result;
}

/* Called on the rendering thread, with mutex held. Native windows queued by
 * the UI thread retain their own references until the renderer consumes them. */
static bool bind_window(void) {
    if (window->windowGeneration != windowGeneration) {
        /* Acquire the old binding before replacing it. EGL rejects this if
         * the context is still owned by another rendering thread. */
        if (window->surface != EGL_NO_SURFACE &&
            !vMakeCurrent(display, window->surface, window->surface, window->context)) return false;
        if (!vMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)) return false;
        if (window->surface != EGL_NO_SURFACE) vDestroySurface(display, window->surface);
        window->surface = EGL_NO_SURFACE;
        if (window->base.nativeSurface) ANativeWindow_release(window->base.nativeSurface);
        window->base.nativeSurface = pendingWindow;
        if (pendingWindow) ANativeWindow_acquire(pendingWindow);
        window->windowGeneration = windowGeneration;
    }
    if (!window->base.nativeSurface) return false;
    const int width = pojav_environ->savedWidth;
    const int height = pojav_environ->savedHeight;
    if (width > 0 && height > 0 &&
        (window->surface == EGL_NO_SURFACE ||
         ANativeWindow_getWidth(window->base.nativeSurface) != width ||
         ANativeWindow_getHeight(window->base.nativeSurface) != height)) {
        if (ANativeWindow_setBuffersGeometry(window->base.nativeSurface, width, height, format) != 0) {
            LOG_TO_E("VKGL window buffer resize failed: %dx%d", width, height);
            return false;
        }
    }
    if (window->surface == EGL_NO_SURFACE) {
        window->surface = vCreateWindowSurface(display, config, window->base.nativeSurface, NULL);
        if (window->surface == EGL_NO_SURFACE) {
            LOG_TO_E("VKGL window surface creation failed: %04x", vGetError());
            return false;
        }
    }
    if (!vBindAPI(EGL_OPENGL_API) ||
        !vMakeCurrent(display, window->surface, window->surface, window->context)) {
        LOG_TO_E("VKGL make current failed: %04x", vGetError());
        return false;
    }
    return true;
}

void vkgl_make_current(basic_render_window_t *bundle) {
    pthread_mutex_lock(&mutex);
    if (display != EGL_NO_DISPLAY) {
        if (!bundle) {
            if (vMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)) requestedContext = NULL;
        } else if (window && bundle == &window->base) {
            requestedContext = bundle;
            bind_window();
        }
    }
    pthread_mutex_unlock(&mutex);
}

basic_render_window_t *vkgl_get_current(void) {
    pthread_mutex_lock(&mutex);
    basic_render_window_t *result = window && vGetCurrentContext() == window->context ? &window->base : NULL;
    pthread_mutex_unlock(&mutex);
    return result;
}

static void queue_window(struct ANativeWindow *nativeWindow) {
    pthread_mutex_lock(&mutex);
    if (nativeWindow) ANativeWindow_acquire(nativeWindow);
    if (pendingWindow) ANativeWindow_release(pendingWindow);
    pendingWindow = nativeWindow;
    ++windowGeneration;
    pthread_mutex_unlock(&mutex);
}

void vkgl_setup_window(void) { queue_window(pojav_environ->pojavWindow); }
void vkgl_release_window(void) { queue_window(NULL); }

void vkgl_swap_buffers(void) {
    pthread_mutex_lock(&mutex);
    if (window && requestedContext == &window->base && bind_window() &&
        !vSwapBuffers(display, window->surface)) {
        LOG_TO_E("VKGL swap failed: %04x", vGetError());
        vMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        vDestroySurface(display, window->surface);
        window->surface = EGL_NO_SURFACE;
    }
    pthread_mutex_unlock(&mutex);
}

void vkgl_swap_interval(int interval) {
    (void)interval;
    pthread_mutex_lock(&mutex);
    /* VKGL currently presents using FIFO regardless of the requested interval. */
    if (window && vGetCurrentContext() == window->context) vSwapInterval(display, 1);
    pthread_mutex_unlock(&mutex);
}

void vkgl_terminate(void) {
    pthread_mutex_lock(&mutex);
    if (display != EGL_NO_DISPLAY) {
        vMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        if (window) {
            if (window->surface != EGL_NO_SURFACE) vDestroySurface(display, window->surface);
            vDestroyContext(display, window->context);
            if (window->base.nativeSurface) ANativeWindow_release(window->base.nativeSurface);
            free(window);
            window = NULL;
        }
        vTerminate(display);
        vReleaseThread();
        display = EGL_NO_DISPLAY;
    }
    requestedContext = NULL;
    if (pendingWindow) ANativeWindow_release(pendingWindow);
    pendingWindow = NULL;
    pojav_environ->mainWindowBundle = NULL;
    /* Keep the DSO loaded: LWJGL may still retain GL function pointers. */
    pthread_mutex_unlock(&mutex);
}
