#ifndef LSPRIVILEGE_GL_LOG_SINK_H
#define LSPRIVILEGE_GL_LOG_SINK_H

#include "common/gl_log.h"

#ifdef __cplusplus
extern "C" {
#endif

/** Caller-owned native log sink. The callback and context are supplied per emission. */
typedef void (*gl_log_sink_callback)(
    void *context,
    gl_log_level level,
    const char *file,
    int line,
    const char *message
);

/**
 * Sends one already formatted message to an explicitly supplied caller sink.
 * This API has no global sink, fd, logcat, stderr, threshold, or retained context.
 */
int gl_log_emit_to_sink(
    void *context,
    gl_log_sink_callback sink,
    gl_log_level level,
    const char *file,
    int line,
    const char *message
);

#ifdef __cplusplus
}
#endif

#endif /* LSPRIVILEGE_GL_LOG_SINK_H */
