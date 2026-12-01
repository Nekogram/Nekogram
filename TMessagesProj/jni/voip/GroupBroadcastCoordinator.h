#ifndef TGCALLS_GROUP_BROADCAST_COORDINATOR_H
#define TGCALLS_GROUP_BROADCAST_COORDINATOR_H

#include <atomic>
#include <cstdint>
#include <functional>
#include <memory>
#include <optional>

namespace tgcalls {

// Where the coordinator's status tick runs and what time it is. The call puts
// it on the media thread (RtcThreadBroadcastScheduler); tests drive it by hand.
class GroupBroadcastScheduler {
public:
    virtual ~GroupBroadcastScheduler() = default;
    // Runs the task on the coordinator's thread after delayMs.
    virtual void postDelayed(std::function<void()> task, int delayMs) = 0;
    virtual int64_t nowMs() = 0;
};

// The call's connection mode as the app sees it. tgcalls itself only knows
// none and rtc: broadcast is the engine's none plus the app's own player.
enum class GroupCallMode {
    None,
    Rtc,
    Broadcast
};

// The listener-to-speaker handoff that tgcalls used to run inside
// GroupInstanceCustomImpl (tgcalls 66a4591), ported rule for rule: whether
// broadcast plays, and the network state the call shows. Every method except
// stop() runs on the media thread.
class GroupBroadcastCoordinator : public std::enable_shared_from_this<GroupBroadcastCoordinator> {
public:
    struct NetworkState {
        bool isConnected = false;
        bool isTransitioningFromBroadcastToRtc = false;
    };

    struct Callbacks {
        std::function<void(NetworkState)> networkStateUpdated;
        std::function<void(bool isUnified)> broadcastStarted;
        std::function<void()> broadcastStopped;
    };

    GroupBroadcastCoordinator(std::shared_ptr<GroupBroadcastScheduler> scheduler, Callbacks callbacks);

    // Starts the 500 ms status tick, as the engine's timer did at creation.
    void start();
    // After this nothing is reported; safe from any thread.
    void stop();

    // The mode the call sets, with the old setConnectionMode arguments.
    void setMode(GroupCallMode mode, bool keepBroadcastIfWasEnabled, bool isUnifiedBroadcast);
    // The engine's network state; deliver it synchronously from the engine's
    // networkStateUpdated, so a kept broadcast stops in the same step.
    void onEngineNetworkState(bool isConnected);

private:
    void beginStatusTimer(int delayMs);
    void startBroadcast();
    void stopBroadcast();
    void updateIsConnected();
    void report(NetworkState state);

    std::shared_ptr<GroupBroadcastScheduler> _scheduler;
    Callbacks _callbacks;
    std::atomic<bool> _isStopped{false};

    GroupCallMode _mode = GroupCallMode::None;
    bool _isUnifiedBroadcast = false;
    bool _isBroadcastPlaying = false;
    bool _isBroadcastConnected = false;
    bool _isRtcConnected = false;
    std::optional<int64_t> _broadcastEnabledUntilRtcIsConnectedAtTimestamp;
    NetworkState _reportedState;
    // The engine's reported state started with the rtc mode while its own mode
    // started as none.
    GroupCallMode _reportedMode = GroupCallMode::Rtc;
};

} // namespace tgcalls

#endif
