#pragma once

#include <android/trace.h>

// Systrace/Perfetto section for the current scope (ATrace, API 23+). Costs one flag check while tracing is off.
// Sections nest and must begin and end on the same thread, which a scope guarantees.
class ScopedTrace {
public:
    explicit ScopedTrace(const char *name) { ATrace_beginSection(name); }
    ~ScopedTrace() { ATrace_endSection(); }

    ScopedTrace(const ScopedTrace &) = delete;
    ScopedTrace &operator=(const ScopedTrace &) = delete;
};
