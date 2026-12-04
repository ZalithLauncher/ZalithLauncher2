#ifndef GLFW_EVENT_WAIT_WIRING_H
#define GLFW_EVENT_WAIT_WIRING_H

#include <stdint.h>

void gw_glfw_event_input(void);
void gw_glfw_event_pump_begin(void);
void gw_glfw_event_pump_end(void);

void pojavResetEventWait(void);
void pojavStopEventWait(void);
int pojavPostEmptyEvent(void);
int pojavWaitEvents(double seconds, int timed);

#endif
