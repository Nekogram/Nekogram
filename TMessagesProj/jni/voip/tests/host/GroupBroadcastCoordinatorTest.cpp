// The listener-to-speaker handoff against the rules of tgcalls' engine
// (GroupInstanceCustomImpl at 66a4591, the same in the 545f5ae the app used):
// setConnectionMode, onConnectionModeUpdated, setIsRtcConnected,
// updateIsConnected and the 500 ms network status timer.

#include "GroupBroadcastCoordinator.h"
#include "TestRunner.h"

#include <cstdint>
#include <map>
#include <memory>
#include <string>
#include <utility>
#include <vector>

using namespace tgcalls;

namespace {

// Runs posted tasks only when the test moves the clock.
class ManualScheduler final : public GroupBroadcastScheduler {
public:
    void postDelayed(std::function<void()> task, int delayMs) override {
        _tasks.emplace(std::make_pair(_nowMs + delayMs, _nextOrder++), std::move(task));
    }

    int64_t nowMs() override {
        return _nowMs;
    }

    // Moves the clock to now + ms, running every task due on the way.
    void advance(int64_t ms) {
        const int64_t target = _nowMs + ms;
        while (!_tasks.empty() && _tasks.begin()->first.first <= target) {
            auto it = _tasks.begin();
            _nowMs = it->first.first;
            auto task = std::move(it->second);
            _tasks.erase(it);
            task();
        }
        _nowMs = target;
    }

    size_t pendingCount() const {
        return _tasks.size();
    }

private:
    int64_t _nowMs = 0;
    uint64_t _nextOrder = 0;
    std::map<std::pair<int64_t, uint64_t>, std::function<void()>> _tasks;
};

struct Fixture {
    std::shared_ptr<ManualScheduler> scheduler = std::make_shared<ManualScheduler>();
    std::vector<std::string> events;
    std::shared_ptr<GroupBroadcastCoordinator> coordinator;

    Fixture() {
        GroupBroadcastCoordinator::Callbacks callbacks;
        callbacks.networkStateUpdated = [this](GroupBroadcastCoordinator::NetworkState state) {
            events.push_back(std::string("state ") + (state.isConnected ? "connected" : "disconnected") + (state.isTransitioningFromBroadcastToRtc ? " transitioning" : ""));
        };
        callbacks.broadcastStarted = [this](bool isUnified) {
            events.push_back(isUnified ? "broadcast starts unified" : "broadcast starts");
        };
        callbacks.broadcastStopped = [this]() {
            events.push_back("broadcast stops");
        };
        coordinator = std::make_shared<GroupBroadcastCoordinator>(scheduler, std::move(callbacks));
        coordinator->start();
    }

    // The events since the last take.
    std::vector<std::string> take() {
        auto result = std::move(events);
        events.clear();
        return result;
    }

    // A listener that joined: broadcast plays and the first tick said connected.
    void joinAsListener(bool isUnified = false) {
        coordinator->setMode(GroupCallMode::Broadcast, false, isUnified);
        scheduler->advance(500);
        take();
    }
};

std::string join(std::vector<std::string> const &events) {
    std::string result = "[";
    for (size_t i = 0; i < events.size(); i++) {
        result += (i ? ", " : "") + events[i];
    }
    return result + "]";
}

#define EXPECT_EVENTS(fixture, ...) EXPECT_EQ(join(std::vector<std::string>{__VA_ARGS__}), join((fixture).take()))

} // namespace

TEST(nothingIsReportedBeforeAModeIsSet) {
    Fixture f;
    f.scheduler->advance(5000);
    EXPECT_EVENTS(f);
}

TEST(rtcModeFromNoneIsNotReportedUntilRtcConnects) {
    Fixture f;
    // The engine's last reported state already carried the rtc mode.
    f.coordinator->setMode(GroupCallMode::Rtc, false, false);
    EXPECT_EVENTS(f);
    f.coordinator->onEngineNetworkState(true);
    EXPECT_EVENTS(f, "state connected");
    f.coordinator->onEngineNetworkState(false);
    EXPECT_EVENTS(f, "state disconnected");
}

TEST(repeatedEngineStateIsIgnored) {
    Fixture f;
    f.coordinator->setMode(GroupCallMode::Rtc, false, false);
    f.coordinator->onEngineNetworkState(true);
    f.take();
    f.coordinator->onEngineNetworkState(true);
    EXPECT_EVENTS(f);
}

TEST(listenerStartsBroadcastAndConnectsOnTheNextTick) {
    Fixture f;
    f.scheduler->advance(100);
    f.coordinator->setMode(GroupCallMode::Broadcast, false, false);
    // the mode change repeats the last state, which is still disconnected
    EXPECT_EVENTS(f, "broadcast starts", "state disconnected");
    // the tick runs every 500 ms from start(): the next one is at 500
    f.scheduler->advance(399);
    EXPECT_EVENTS(f);
    f.scheduler->advance(1);
    EXPECT_EVENTS(f, "state connected");
    f.scheduler->advance(10000);
    EXPECT_EVENTS(f);
}

TEST(unifiedFlagReachesTheStart) {
    Fixture f;
    f.coordinator->setMode(GroupCallMode::Broadcast, false, true);
    EXPECT_EVENTS(f, "broadcast starts unified", "state disconnected");
}

TEST(sameModeAgainIsIgnored) {
    Fixture f;
    f.joinAsListener();
    f.coordinator->setMode(GroupCallMode::Broadcast, false, true);
    EXPECT_EVENTS(f);
}

TEST(broadcastToRtcWithoutKeepStopsAtOnce) {
    Fixture f;
    f.joinAsListener();
    f.coordinator->setMode(GroupCallMode::Rtc, false, false);
    // the state is not recomputed by a mode change: connected is repeated
    EXPECT_EVENTS(f, "broadcast stops", "state connected");
    f.coordinator->onEngineNetworkState(true);
    EXPECT_EVENTS(f);
}

TEST(keptBroadcastPlaysUntilRtcConnects) {
    Fixture f;
    f.joinAsListener();
    f.coordinator->setMode(GroupCallMode::Rtc, true, false);
    EXPECT_EVENTS(f, "state connected");
    // no timeout: a kept broadcast waits for RTC as long as it takes
    f.scheduler->advance(60000);
    EXPECT_EVENTS(f);
    f.coordinator->onEngineNetworkState(true);
    // stopped in the same step the RTC state arrives, and still connected
    EXPECT_EVENTS(f, "broadcast stops");
}

TEST(keptBroadcastEndsOnAnyRtcChangeEvenAFailure) {
    Fixture f;
    f.coordinator->setMode(GroupCallMode::Rtc, false, false);
    f.coordinator->onEngineNetworkState(true);
    f.coordinator->setMode(GroupCallMode::Broadcast, false, false);
    f.scheduler->advance(500);
    f.coordinator->setMode(GroupCallMode::Rtc, true, false);
    f.take();
    // the engine still says connected from before: no change, broadcast stays
    f.coordinator->onEngineNetworkState(true);
    EXPECT_EVENTS(f);
    f.coordinator->onEngineNetworkState(false);
    EXPECT_EVENTS(f, "broadcast stops", "state disconnected");
}

TEST(keptBroadcastBeforeItsFirstTickReportsTheTransition) {
    Fixture f;
    f.coordinator->setMode(GroupCallMode::Broadcast, false, false);
    f.take();
    // RTC is chosen before the broadcast ever said connected
    f.coordinator->setMode(GroupCallMode::Rtc, true, false);
    EXPECT_EVENTS(f, "state disconnected");
    f.scheduler->advance(500);
    // the tick still runs for the kept broadcast, now in rtc mode
    EXPECT_EVENTS(f, "state connected transitioning");
    f.coordinator->onEngineNetworkState(true);
    EXPECT_EVENTS(f, "broadcast stops", "state connected");
}

TEST(keptBroadcastThroughRejoinStaysKeptWhenBroadcastComesBack) {
    Fixture f;
    f.joinAsListener();
    // rejoin: the call goes through none, keeping the broadcast
    f.coordinator->setMode(GroupCallMode::None, true, false);
    EXPECT_EVENTS(f, "state connected");
    // the server answers with broadcast again: the kept one goes on, no restart
    f.coordinator->setMode(GroupCallMode::Broadcast, false, false);
    EXPECT_EVENTS(f, "state connected");
    f.scheduler->advance(1000);
    EXPECT_EVENTS(f);
    // still kept from the rejoin: an RTC change ends it
    f.coordinator->onEngineNetworkState(true);
    EXPECT_EVENTS(f, "broadcast stops");
}

TEST(noneToNoneIsAModeChangeWithoutReport) {
    Fixture f;
    f.joinAsListener();
    f.coordinator->setMode(GroupCallMode::None, true, false);
    f.take();
    // none is never skipped as the same mode, but the reported mode is unchanged
    f.coordinator->setMode(GroupCallMode::None, false, false);
    EXPECT_EVENTS(f);
    f.coordinator->onEngineNetworkState(true);
    EXPECT_EVENTS(f, "broadcast stops", "state disconnected");
}

TEST(broadcastToNoneWithoutKeepStopsAndKeepsTheLastState) {
    Fixture f;
    f.joinAsListener();
    f.coordinator->setMode(GroupCallMode::None, false, false);
    EXPECT_EVENTS(f, "broadcast stops", "state connected");
    f.scheduler->advance(1000);
    EXPECT_EVENTS(f);
}

TEST(rtcSpeakerMovedToBroadcastAndBack) {
    Fixture f;
    f.coordinator->setMode(GroupCallMode::Rtc, false, false);
    f.coordinator->onEngineNetworkState(true);
    f.take();
    f.coordinator->setMode(GroupCallMode::Broadcast, false, false);
    // the switch itself keeps the state: connected is repeated
    EXPECT_EVENTS(f, "broadcast starts", "state connected");
    // RTC going down (the engine leaves rtc) recomputes it, and the broadcast
    // has not had its first tick yet, as in the engine
    f.coordinator->onEngineNetworkState(false);
    EXPECT_EVENTS(f, "state disconnected");
    f.scheduler->advance(500);
    EXPECT_EVENTS(f, "state connected");
}

TEST(stopSilencesEverythingAndEndsTheTick) {
    Fixture f;
    f.coordinator->setMode(GroupCallMode::Broadcast, false, false);
    f.take();
    f.coordinator->stop();
    f.scheduler->advance(500);
    EXPECT_EVENTS(f);
    EXPECT_EQ(size_t(0), f.scheduler->pendingCount());
    f.coordinator->setMode(GroupCallMode::Rtc, false, false);
    f.coordinator->onEngineNetworkState(true);
    EXPECT_EVENTS(f);
}

TEST(releasedCoordinatorEndsTheTick) {
    auto scheduler = std::make_shared<ManualScheduler>();
    {
        auto coordinator = std::make_shared<GroupBroadcastCoordinator>(scheduler, GroupBroadcastCoordinator::Callbacks());
        coordinator->start();
    }
    scheduler->advance(500);
    EXPECT_EQ(size_t(0), scheduler->pendingCount());
}

int main() {
    return voip_test::runAll();
}
