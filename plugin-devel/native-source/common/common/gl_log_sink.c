#include "common/gl_log_sink.h"

int gl_log_emit_to_sink(
    void *context,
    const gl_log_sink_callback sink,
    const gl_log_level level,
    const char *file,
    const int line,
    const char *message
) {
    if (sink == NULL || message == NULL || line < 0 ||
        level < GL_LOG_VERBOSE || level > GL_LOG_ERROR) {
        return 0;
    }
    sink(context, level, file, line, message);
    return 1;
}
