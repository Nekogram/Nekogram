#ifndef VOIP_DEVICE_TEST_SUPPORT_H
#define VOIP_DEVICE_TEST_SUPPORT_H

#include <atomic>
#include <cstdint>
#include <cstdio>
#include <string>
#include <vector>

namespace voip_device_test {

// The directory make_fixtures.py filled, pushed next to the binary.
std::string &fixturesDir();

inline std::vector<uint8_t> readFixture(std::string const &name) {
    std::vector<uint8_t> result;
    FILE *file = std::fopen((fixturesDir() + "/" + name).c_str(), "rb");
    if (!file) {
        return result;
    }
    uint8_t buffer[65536];
    size_t read = 0;
    while ((read = std::fread(buffer, 1, sizeof(buffer), file)) > 0) {
        result.insert(result.end(), buffer, buffer + read);
    }
    std::fclose(file);
    return result;
}

inline std::vector<int16_t> readFixtureSamples(std::string const &name) {
    const auto bytes = readFixture(name);
    std::vector<int16_t> samples(bytes.size() / 2);
    for (size_t i = 0; i < samples.size(); i++) {
        samples[i] = (int16_t)(bytes[i * 2] | (bytes[i * 2 + 1] << 8));
    }
    return samples;
}

// Allocations while counting is on (the test binary replaces operator new).
struct AllocationCounter {
    static std::atomic<int64_t> &count();
    static std::atomic<bool> &enabled();

    AllocationCounter() {
        count() = 0;
        enabled() = true;
    }

    ~AllocationCounter() {
        enabled() = false;
    }

    int64_t allocations() const {
        return count().load();
    }
};

} // namespace voip_device_test

#endif
