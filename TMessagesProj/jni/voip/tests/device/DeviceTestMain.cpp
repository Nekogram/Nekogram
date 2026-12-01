#include "DeviceTestSupport.h"
#include "TestRunner.h"

#include <cstdio>
#include <cstdlib>
#include <new>

#include <dlfcn.h>
#include <signal.h>
#include <unistd.h>
#include <unwind.h>

namespace voip_device_test {

std::string &fixturesDir() {
    static std::string dir = ".";
    return dir;
}

std::atomic<int64_t> &AllocationCounter::count() {
    static std::atomic<int64_t> value{0};
    return value;
}

std::atomic<bool> &AllocationCounter::enabled() {
    // Not thread_local: operator new runs before emulated TLS is ready. The tests
    // count on one thread with no others allocating.
    static std::atomic<bool> value{false};
    return value;
}

namespace {

_Unwind_Reason_Code printFrame(struct _Unwind_Context *context, void *) {
    const uintptr_t pc = _Unwind_GetIP(context);
    Dl_info info;
    if (pc && dladdr((void *)pc, &info) && info.dli_fbase) {
        std::fprintf(stderr, "  pc %zx %s\n", (size_t)(pc - (uintptr_t)info.dli_fbase), info.dli_fname ? info.dli_fname : "?");
    }
    return _URC_NO_REASON;
}

void onCrash(int signal) {
    std::fprintf(stderr, "crash: signal %d\n", signal);
    _Unwind_Backtrace(printFrame, nullptr);
    _exit(128 + signal);
}

// Before every other static initializer: the device keeps no tombstone for a shell process.
__attribute__((constructor(101))) void installCrashHandler() {
    signal(SIGSEGV, onCrash);
    signal(SIGBUS, onCrash);
    signal(SIGABRT, onCrash);
}

} // namespace

} // namespace voip_device_test

void *operator new(size_t size) {
    if (voip_device_test::AllocationCounter::enabled()) {
        voip_device_test::AllocationCounter::count()++;
    }
    if (void *pointer = std::malloc(size ? size : 1)) {
        return pointer;
    }
    throw std::bad_alloc();
}

void *operator new[](size_t size) {
    return operator new(size);
}

void operator delete(void *pointer) noexcept {
    std::free(pointer);
}

void operator delete[](void *pointer) noexcept {
    std::free(pointer);
}

void operator delete(void *pointer, size_t) noexcept {
    std::free(pointer);
}

void operator delete[](void *pointer, size_t) noexcept {
    std::free(pointer);
}

int main(int argc, char **argv) {
    // unbuffered, so a crash still shows the cases that ran
    std::setvbuf(stdout, nullptr, _IONBF, 0);
    if (argc > 1) {
        voip_device_test::fixturesDir() = argv[1];
    }
    return voip_test::runAll();
}
