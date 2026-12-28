//
// Created by Vera-Firefly on 17.01.2025.
//
#include <EGL/egl.h>
#include <stdarg.h>
#include <stdbool.h>
#include <string.h>
#include <stdlib.h>
#include <stdio.h>
#include <dlfcn.h>
#include <android/dlext.h>
#include "nsbypass.h"
#include "GL/gl.h"

#define DEFAULT_DRIVER_LIB "libvulkan_freedreno.so"

/* 自定义驱动最近一次加载失败的原因，供调用方记录日志 */
static char g_driver_error[256];

static void setDriverError(const char* fmt, ...) {
    va_list args;
    va_start(args, fmt);
    vsnprintf(g_driver_error, sizeof(g_driver_error), fmt, args);
    va_end(args);
}

const char* getCustomDriverError(void) {
    return g_driver_error;
}

//#define CUSTOM_VKDRIVER_POSSIBLE
#ifdef CUSTOM_VKDRIVER_POSSIBLE

/* 门控当前设备是否为所选驱动适配的 GPU 家族
 * gpu_family 为 adreno / mali / any */
static bool checkDriverGpuFamily(const char* vendor, const char* renderer, const char* gpu_family) {
    if (!vendor || !renderer)
        return false;
    if (gpu_family && strcmp(gpu_family, "mali") == 0)
        return strcmp(vendor, "ARM") == 0 && strstr(renderer, "Mali") != NULL;
    if (gpu_family && strcmp(gpu_family, "any") == 0)
        return true;
    return strcmp(vendor, "Qualcomm") == 0 && strstr(renderer, "Adreno") != NULL;
}

static bool checkDriverGpu(const char* gpu_family) {
    EGLDisplay eglDisplay = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (eglDisplay == EGL_NO_DISPLAY || eglInitialize(eglDisplay, NULL, NULL) != EGL_TRUE) 
        return false;

    EGLint egl_attributes[] = {
        EGL_BLUE_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_RED_SIZE, 8,
        EGL_ALPHA_SIZE, 8, EGL_DEPTH_SIZE, 24, EGL_SURFACE_TYPE, EGL_PBUFFER_BIT,
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL_NONE
    };

    EGLint num_configs = 0;
    if (eglChooseConfig(eglDisplay, egl_attributes, NULL, 0, &num_configs) != EGL_TRUE || num_configs == 0) {
        eglTerminate(eglDisplay);
        return false;
    }

    EGLConfig eglConfig;
    eglChooseConfig(eglDisplay, egl_attributes, &eglConfig, 1, &num_configs);

    const EGLint egl_context_attributes[] = { EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE };
    EGLContext context = eglCreateContext(eglDisplay, eglConfig, EGL_NO_CONTEXT, egl_context_attributes);
    if (context == EGL_NO_CONTEXT) {
        eglTerminate(eglDisplay);
        return false;
    }

    if (eglMakeCurrent(eglDisplay, EGL_NO_SURFACE, EGL_NO_SURFACE, context) != EGL_TRUE) {
        eglDestroyContext(eglDisplay, context);
        eglTerminate(eglDisplay);
        return false;
    }

    const char* vendor = (const char*)glGetString(GL_VENDOR);
    const char* renderer = (const char*)glGetString(GL_RENDERER);

    bool gpuMatches = checkDriverGpuFamily(vendor, renderer, gpu_family);

    // vendor/renderer 指向驱动内部的静态字符串，上下文销毁后可能失效，先记录原因
    if (!gpuMatches) {
        setDriverError("device GPU (vendor: %s, renderer: %s) does not match the driver GPU family '%s'",
                       vendor ? vendor : "unknown", renderer ? renderer : "unknown",
                       (gpu_family && *gpu_family) ? gpu_family : "adreno");
    }

    eglMakeCurrent(eglDisplay, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    eglDestroyContext(eglDisplay, context);
    eglTerminate(eglDisplay);

    return gpuMatches;
}

void* loadCustomVulkan(const char* driver_lib, const char* native_dir, const char* cache_dir, const char* gpu_family) {
    g_driver_error[0] = '\0';

    if (!checkDriverGpu(gpu_family)) {
        if (g_driver_error[0] == '\0')
            setDriverError("unable to query the device GPU");
        return NULL;
    }

    if (!native_dir || !*native_dir) {
        setDriverError("driver path is empty");
        return NULL;
    }
    if (!linker_ns_load(native_dir)) {
        setDriverError("failed to create the driver namespace");
        return NULL;
    }

    void* linkerhook = linker_ns_dlopen("liblinkerhook.so", RTLD_LOCAL | RTLD_NOW);
    if (!linkerhook) {
        setDriverError("failed to load liblinkerhook.so");
        return NULL;
    }

    const char* target_driver = (driver_lib && strlen(driver_lib) > 0) ? driver_lib : DEFAULT_DRIVER_LIB;
    void* driver_handle = linker_ns_dlopen(target_driver, RTLD_LOCAL | RTLD_NOW);

    if (!driver_handle) {
        setDriverError("failed to load %s", target_driver);
        dlclose(linkerhook);
        return NULL;
    }

    void* dl_android = linker_ns_dlopen("libdl_android.so", RTLD_LOCAL | RTLD_LAZY);
    if (!dl_android) {
        setDriverError("failed to load libdl_android.so");
        dlclose(linkerhook);
        dlclose(driver_handle);
        return NULL;
    }

    void* android_get_exported_namespace = dlsym(dl_android, "android_get_exported_namespace");
    void (*linkerhookPassHandles)(void*, void*, void*) = dlsym(linkerhook, "linker_hook_set_handles");

    if (!linkerhookPassHandles || !android_get_exported_namespace) {
        setDriverError("required linkerhook symbols are missing");
        dlclose(dl_android);
        dlclose(linkerhook);
        dlclose(driver_handle);
        return NULL;
    }

    linkerhookPassHandles(driver_handle, android_dlopen_ext, android_get_exported_namespace);

    void* libvulkan = linker_ns_dlopen_unique(cache_dir, "libvulkan.so", RTLD_LOCAL | RTLD_NOW);
    if (!libvulkan) {
        setDriverError("failed to load the system libvulkan.so loader");
        dlclose(dl_android);
        dlclose(linkerhook);
        dlclose(driver_handle);
        return NULL;
    }

    return libvulkan;
}

#endif