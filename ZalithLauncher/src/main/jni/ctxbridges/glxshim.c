#include "egl_loader.h"

__attribute__((visibility("default")))
void *glXGetProcAddress(const char *name) {
    return getProcAddress(name);
}

__attribute__((visibility("default")))
void *glXGetProcAddressARB(const char *name) {
    return getProcAddress(name);
}
