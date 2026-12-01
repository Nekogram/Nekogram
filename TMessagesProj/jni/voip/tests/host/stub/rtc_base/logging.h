#ifndef VOIP_HOST_TEST_STUB_RTC_BASE_LOGGING_H
#define VOIP_HOST_TEST_STUB_RTC_BASE_LOGGING_H

// Host tests build the coordinator without WebRTC: its log lines go nowhere.

#include <ostream>

namespace voip_host_test {

class NullStream : public std::ostream {
public:
    NullStream() : std::ostream(nullptr) {
    }
};

} // namespace voip_host_test

#define RTC_LOG(severity) (voip_host_test::NullStream())

#endif
