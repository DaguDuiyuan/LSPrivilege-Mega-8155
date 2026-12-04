#include "common/gl_log_sink.h"

#include <assert.h>
#include <string.h>

typedef struct captured_log {
    int calls;
    void *expected_context;
    gl_log_level level;
    const char *file;
    int line;
    const char *message;
} captured_log;

static void capture_log(
    void *context,
    const gl_log_level level,
    const char *file,
    const int line,
    const char *message
) {
    captured_log *captured = (captured_log *) context;
    assert(context == captured->expected_context);
    captured->calls += 1;
    captured->level = level;
    captured->file = file;
    captured->line = line;
    captured->message = message;
}

int main(void) {
    captured_log captured = {0};
    captured.expected_context = &captured;
    assert(gl_log_emit_to_sink(&captured, capture_log, GL_LOG_WARN, "native.c", 42, "ready") == 1);
    assert(captured.calls == 1);
    assert(captured.level == GL_LOG_WARN);
    assert(strcmp(captured.file, "native.c") == 0);
    assert(captured.line == 42);
    assert(strcmp(captured.message, "ready") == 0);
    assert(gl_log_emit_to_sink(&captured, NULL, GL_LOG_INFO, "native.c", 1, "ignored") == 0);
    assert(gl_log_emit_to_sink(&captured, capture_log, GL_LOG_INFO, "native.c", -1, "ignored") == 0);
    assert(gl_log_emit_to_sink(&captured, capture_log, GL_LOG_INFO, "native.c", 1, NULL) == 0);
    assert(captured.calls == 1);
    return 0;
}
