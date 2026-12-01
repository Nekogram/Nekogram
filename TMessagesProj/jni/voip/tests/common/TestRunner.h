#ifndef VOIP_TEST_RUNNER_H
#define VOIP_TEST_RUNNER_H

// A minimal test runner for the voip host and device tests: TEST registers a case,
// EXPECT_* records a failure with its line and lets the case go on.

#include <cstdio>
#include <functional>
#include <sstream>
#include <string>
#include <vector>

namespace voip_test {

struct TestCase {
    const char *name;
    std::function<void()> body;
};

inline std::vector<TestCase> &registry() {
    static std::vector<TestCase> cases;
    return cases;
}

inline int &failureCount() {
    static int count = 0;
    return count;
}

struct Registrar {
    Registrar(const char *name, std::function<void()> body) {
        registry().push_back({name, std::move(body)});
    }
};

inline void fail(const char *file, int line, std::string const &message) {
    failureCount()++;
    std::fprintf(stderr, "    %s:%d: %s\n", file, line, message.c_str());
}

inline int runAll() {
    int failedCases = 0;
    for (auto const &testCase : registry()) {
        const int before = failureCount();
        testCase.body();
        const bool ok = failureCount() == before;
        std::printf("%s %s\n", ok ? "[ OK ]" : "[FAIL]", testCase.name);
        if (!ok) {
            failedCases++;
        }
    }
    std::printf("%zu tests, %d failed\n", registry().size(), failedCases);
    return failedCases == 0 ? 0 : 1;
}

} // namespace voip_test

#define VOIP_TEST_CONCAT_INNER(a, b) a##b
#define VOIP_TEST_CONCAT(a, b) VOIP_TEST_CONCAT_INNER(a, b)

#define TEST(name) \
    static void name(); \
    static voip_test::Registrar VOIP_TEST_CONCAT(name, _registrar)(#name, name); \
    static void name()

#define EXPECT_TRUE(condition) \
    do { \
        if (!(condition)) { \
            voip_test::fail(__FILE__, __LINE__, "expected true: " #condition); \
        } \
    } while (false)

#define EXPECT_FALSE(condition) EXPECT_TRUE(!(condition))

#define EXPECT_EQ(expected, actual) \
    do { \
        const auto expectedValue = (expected); \
        const auto actualValue = (actual); \
        if (!(expectedValue == actualValue)) { \
            std::ostringstream message; \
            message << #actual << " is " << actualValue << ", expected " << expectedValue; \
            voip_test::fail(__FILE__, __LINE__, message.str()); \
        } \
    } while (false)

#endif
