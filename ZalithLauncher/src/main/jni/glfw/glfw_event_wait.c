#include "event_wait.h"
#include "glfw_event_wait.h"
#include "environ/environ.h"

static struct gw_event_wait input_events;

void gw_glfw_event_input(void) {
    (void)gw_events_post(&input_events);
}

void gw_glfw_event_pump_begin(void) {
    gw_events_begin_pump(&input_events);
}

void gw_glfw_event_pump_end(void) {
    gw_events_end_pump(&input_events);
}

void pojavResetEventWait(void) {
    gw_events_reset(&input_events);
    if (atomic_load_explicit(&pojav_environ->eventCounter, memory_order_acquire) ||
        pojav_environ->shouldUpdateMonitorSize)
        gw_glfw_event_input();
}

void pojavStopEventWait(void) {
    gw_events_stop(&input_events);
}

int pojavPostEmptyEvent(void) {
    return gw_events_post(&input_events);
}

int pojavWaitEvents(double seconds, int timed) {
    int result = gw_events_wait(&input_events, seconds, timed);
    return result == GW_EVENT_TIMEOUT ? GW_EVENT_READY : result;
}
