//
// Created by Vera-Firefly on 03.10.2026.
//

#include <stdbool.h>
#include "common.h"

#ifndef ZALITHLAUNCHER_VKGL_BRIDGE_H
#define ZALITHLAUNCHER_VKGL_BRIDGE_H

bool vkgl_init(void);
basic_render_window_t *vkgl_init_context(basic_render_window_t *share);
void vkgl_make_current(basic_render_window_t *bundle);
basic_render_window_t *vkgl_get_current(void);
void vkgl_setup_window(void);
void vkgl_release_window(void);
void vkgl_swap_buffers(void);
void vkgl_swap_interval(int interval);
void vkgl_terminate(void);

#endif //ZALITHLAUNCHER_VKGL_BRIDGE_H
