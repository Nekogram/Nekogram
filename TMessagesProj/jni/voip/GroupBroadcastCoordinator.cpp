#include "GroupBroadcastCoordinator.h"

#include "rtc_base/logging.h"

namespace tgcalls {

GroupBroadcastCoordinator::GroupBroadcastCoordinator(std::shared_ptr<GroupBroadcastScheduler> scheduler, Callbacks callbacks) :
_scheduler(std::move(scheduler)),
_callbacks(std::move(callbacks)) {
}

void GroupBroadcastCoordinator::start() {
    beginStatusTimer(0);
}

void GroupBroadcastCoordinator::stop() {
    _isStopped = true;
}

void GroupBroadcastCoordinator::beginStatusTimer(int delayMs) {
    const auto weak = std::weak_ptr<GroupBroadcastCoordinator>(shared_from_this());
    _scheduler->postDelayed([weak]() {
        const auto strong = weak.lock();
        if (!strong || strong->_isStopped) {
            return;
        }
        // "Connected" while in broadcast comes from this tick, not from audio
        // actually playing, as it did in the engine.
        if (strong->_mode == GroupCallMode::Broadcast || strong->_broadcastEnabledUntilRtcIsConnectedAtTimestamp) {
            if (!strong->_isBroadcastConnected) {
                strong->_isBroadcastConnected = true;
                strong->updateIsConnected();
            }
        }
        strong->beginStatusTimer(500);
    }, delayMs);
}

void GroupBroadcastCoordinator::setMode(GroupCallMode mode, bool keepBroadcastIfWasEnabled, bool isUnifiedBroadcast) {
    if (_mode == mode && mode != GroupCallMode::None) {
        return;
    }
    const GroupCallMode previousMode = _mode;
    _mode = mode;
    _isUnifiedBroadcast = isUnifiedBroadcast;

    if (previousMode == GroupCallMode::Broadcast) {
        if (keepBroadcastIfWasEnabled) {
            _broadcastEnabledUntilRtcIsConnectedAtTimestamp = _scheduler->nowMs();
        } else {
            stopBroadcast();
        }
    }
    // A kept broadcast that re-enters broadcast stays kept, as in the engine.
    if (_mode == GroupCallMode::Broadcast) {
        _isBroadcastConnected = false;
        startBroadcast();
    }

    // A mode change does not recompute the state: it reports the last state again
    // when the mode differs from the one last reported, as the engine's state
    // carried the mode. The Java side takes that repeat as a fresh state.
    if (_reportedMode != _mode) {
        _reportedMode = _mode;
        report(_reportedState);
    }
}

void GroupBroadcastCoordinator::onEngineNetworkState(bool isConnected) {
    if (_isRtcConnected == isConnected) {
        return;
    }
    _isRtcConnected = isConnected;

    RTC_LOG(LS_INFO) << "GroupBroadcastCoordinator: rtc connected " << _isRtcConnected;

    // The first RTC connectivity change ends a kept broadcast at once.
    if (_broadcastEnabledUntilRtcIsConnectedAtTimestamp) {
        _broadcastEnabledUntilRtcIsConnectedAtTimestamp = std::nullopt;
        stopBroadcast();
    }

    updateIsConnected();
}

void GroupBroadcastCoordinator::startBroadcast() {
    if (_isBroadcastPlaying) {
        return;
    }
    _isBroadcastPlaying = true;
    RTC_LOG(LS_INFO) << "GroupBroadcastCoordinator: broadcast starts, unified " << _isUnifiedBroadcast;
    if (_callbacks.broadcastStarted && !_isStopped) {
        _callbacks.broadcastStarted(_isUnifiedBroadcast);
    }
}

void GroupBroadcastCoordinator::stopBroadcast() {
    if (!_isBroadcastPlaying) {
        return;
    }
    _isBroadcastPlaying = false;
    RTC_LOG(LS_INFO) << "GroupBroadcastCoordinator: broadcast stops";
    if (_callbacks.broadcastStopped && !_isStopped) {
        _callbacks.broadcastStopped();
    }
}

void GroupBroadcastCoordinator::updateIsConnected() {
    NetworkState state;
    switch (_mode) {
        case GroupCallMode::None: {
            state.isConnected = false;
            if (_broadcastEnabledUntilRtcIsConnectedAtTimestamp && _isBroadcastConnected) {
                state.isConnected = true;
                state.isTransitioningFromBroadcastToRtc = true;
            }
            break;
        }
        case GroupCallMode::Rtc: {
            state.isConnected = _isRtcConnected;
            if (_broadcastEnabledUntilRtcIsConnectedAtTimestamp && _isBroadcastConnected) {
                state.isConnected = true;
                state.isTransitioningFromBroadcastToRtc = true;
            }
            break;
        }
        case GroupCallMode::Broadcast: {
            state.isConnected = _isBroadcastConnected;
            break;
        }
    }

    if (_reportedState.isConnected == state.isConnected && _reportedState.isTransitioningFromBroadcastToRtc == state.isTransitioningFromBroadcastToRtc) {
        return;
    }
    _reportedState = state;
    _reportedMode = _mode;
    report(state);
}

void GroupBroadcastCoordinator::report(NetworkState state) {
    if (_callbacks.networkStateUpdated && !_isStopped) {
        _callbacks.networkStateUpdated(state);
    }
}

} // namespace tgcalls
