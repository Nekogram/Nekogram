/*
 * This is the source code of tgnet library v. 1.1
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2015-2018.
 */

#include <cassert>
#include <cstdlib>
#include <sys/eventfd.h>
#include <unistd.h>
#include <chrono>
#include <algorithm>
#include <fcntl.h>
#include <memory.h>
#include <openssl/rand.h>
#include <openssl/sha.h>
#include <memory>
#include <string>
#include <cinttypes>
#include "ConnectionsManager.h"
#include "EngineHost.h"
#include "FileLog.h"
#include "EventObject.h"
#include "MTProtoScheme.h"
#include "ApiScheme.h"
#include "NativeByteBuffer.h"
#include "Datacenter.h"
#include "Request.h"
#include "BuffersStorage.h"
#include "ByteArray.h"
#include "Config.h"
#include "ProxyCheckInfo.h"

#ifdef ANDROID
#include <jni.h>
JavaVM *javaVm = nullptr;
JNIEnv *jniEnv[MAX_ACCOUNT_COUNT];
jclass jclass_ByteBuffer = nullptr;
jmethodID jclass_ByteBuffer_allocateDirect = nullptr;
#endif

static bool done = false;

ConnectionsManager::ConnectionsManager(int32_t instance) {
    instanceNum = instance;
    if ((epolFd = epoll_create(128)) == -1) {
        if (LOGS_ENABLED) DEBUG_E("unable to create epoll instance");
        exit(1);
    }
    int flags;
    if ((flags = fcntl(epolFd, F_GETFD, NULL)) < 0) {
        if (LOGS_ENABLED) DEBUG_W("fcntl(%d, F_GETFD)", epolFd);
    }
    if (!(flags & FD_CLOEXEC)) {
        if (fcntl(epolFd, F_SETFD, flags | FD_CLOEXEC) == -1) {
            if (LOGS_ENABLED) DEBUG_W("fcntl(%d, F_SETFD)", epolFd);
        }
    }

    if ((epollEvents = new epoll_event[128]) == nullptr) {
        if (LOGS_ENABLED) DEBUG_E("unable to allocate epoll events");
        exit(1);
    }

    eventFd = eventfd(0, EFD_NONBLOCK);
    if (eventFd != -1) {
        struct epoll_event event = {0};
        event.data.ptr = new EventObject(&eventFd, EventObjectTypeEvent);
        event.events = EPOLLIN | EPOLLET;
        if (epoll_ctl(epolFd, EPOLL_CTL_ADD, eventFd, &event) == -1) {
            eventFd = -1;
            FileLog::e("unable to add eventfd");
        }
    }

    if (eventFd == -1) {
        pipeFd = new int[2];
        if (pipe(pipeFd) != 0) {
            if (LOGS_ENABLED) DEBUG_E("unable to create pipe");
            exit(1);
        }
        flags = fcntl(pipeFd[0], F_GETFL);
        if (flags == -1) {
            if (LOGS_ENABLED) DEBUG_E("fcntl get pipefds[0] failed");
            exit(1);
        }
        if (fcntl(pipeFd[0], F_SETFL, flags | O_NONBLOCK) == -1) {
            if (LOGS_ENABLED) DEBUG_E("fcntl set pipefds[0] failed");
            exit(1);
        }

        flags = fcntl(pipeFd[1], F_GETFL);
        if (flags == -1) {
            if (LOGS_ENABLED) DEBUG_E("fcntl get pipefds[1] failed");
            exit(1);
        }
        if (fcntl(pipeFd[1], F_SETFL, flags | O_NONBLOCK) == -1) {
            if (LOGS_ENABLED) DEBUG_E("fcntl set pipefds[1] failed");
            exit(1);
        }

        auto eventObject = new EventObject(pipeFd, EventObjectTypePipe);

        epoll_event eventMask = {};
        eventMask.events = EPOLLIN;
        eventMask.data.ptr = eventObject;
        if (epoll_ctl(epolFd, EPOLL_CTL_ADD, pipeFd[0], &eventMask) != 0) {
            if (LOGS_ENABLED) DEBUG_E("can't add pipe to epoll");
            exit(1);
        }
    }

    sizeCalculator = new NativeByteBuffer(true);

    pthread_mutex_init(&mutex, nullptr);
}

ConnectionsManager::~ConnectionsManager() {
    if (epolFd != 0) {
        close(epolFd);
        epolFd = 0;
    }
    if (pipeFd != nullptr) {
        delete[] pipeFd;
        pipeFd = nullptr;
    }
    pthread_mutex_destroy(&mutex);
}

ConnectionsManager& ConnectionsManager::getInstance(int32_t instanceNum) {
    switch (instanceNum) {
        case 0:
            static ConnectionsManager instance0(0);
            return instance0;
        case 1:
            static ConnectionsManager instance1(1);
            return instance1;
        case 2:
            static ConnectionsManager instance2(2);
            return instance2;
        case 3:
            static ConnectionsManager instance3(3);
            return instance3;
        case 4:
            static ConnectionsManager instance4(4);
            return instance4;
        case 5:
            static ConnectionsManager instance5(5);
            return instance5;
        case 6:
            static ConnectionsManager instance6(6);
            return instance6;
        case 7:
        default:
            static ConnectionsManager instance7(7);
            return instance7;
    }
}

void ConnectionsManager::checkPendingTasks() {
    int32_t count = INT_MAX;
    while (true) {
        std::function<void()> task;
        pthread_mutex_lock(&mutex);
        if (pendingTasks.empty() || count <= 0) {
            pthread_mutex_unlock(&mutex);
            return;
        }
        if (count == INT_MAX) {
            count = (int32_t) pendingTasks.size();
        } else {
            count--;
        }
        task = pendingTasks.front();
        pendingTasks.pop();
        pthread_mutex_unlock(&mutex);
        task();
    }
}

void ConnectionsManager::select() {
    checkPendingTasks();
    if (!engine->proxyChecks.empty()) {
        engineCheckProxyTimeouts();
    }
    int eventsCount = epoll_wait(epolFd, epollEvents, 128, 1000);
    checkPendingTasks();
    int64_t now = getCurrentTimeMonotonicMillis();
    for (int32_t a = 0; a < eventsCount; a++) {
        auto eventObject = (EventObject *) epollEvents[a].data.ptr;
        eventObject->onEvent(epollEvents[a].events);
    }
    Datacenter *datacenter = getDatacenterWithId(currentDatacenterId);
    if (lastPauseTime != 0 && llabs(now - lastPauseTime) >= nextSleepTimeout) {
        bool dontSleep = false;
        // A request sent in the last 30 s keeps the engine's sessions awake: pausing one closes its connection. An
        // older one does not, so a network that carries nothing (Doze, a captive portal) lets tgnet sleep; the engine
        // keeps the request and sends it again when its session is resumed.
        for (auto &runningRequest : runningRequests) {
            if (runningRequest->engineRequestId != 0 && now - runningRequest->startTimeMillis < 30000) {
                dontSleep = true;
                break;
            }
        }
        if (!dontSleep) {
            for (auto & runningRequest : runningRequests) {
                Request *request = runningRequest.get();
                if (request->connectionType & ConnectionTypeDownload || request->connectionType & ConnectionTypeUpload) {
                    dontSleep = true;
                    break;
                }
            }
        }
        if (!dontSleep) {
            for (auto & iter : requestsQueue) {
                Request *request = iter.get();
                if (request->connectionType & ConnectionTypeDownload || request->connectionType & ConnectionTypeUpload) {
                    dontSleep = true;
                    break;
                }
            }
        }
        if (!dontSleep) {
            if (!networkPaused) {
                if (LOGS_ENABLED) DEBUG_D("pausing network and timers by sleep time = %d", nextSleepTimeout);
                engineSetPaused(true);
            }
            networkPaused = true;
            return;
        } else {
            lastPauseTime = now;
            if (LOGS_ENABLED) DEBUG_D("don't sleep because of a recent, upload or download request");
        }
    }
    if (networkPaused) {
        networkPaused = false;
        engineSetPaused(false);
        if (LOGS_ENABLED) DEBUG_D("resume network and timers");
    }

    if (delegate != nullptr) {
        delegate->onUpdate(instanceNum);
    }
    engineCheckReachability();
    if (datacenter != nullptr) {
        // The engine pings and makes temporary keys itself.
        if (datacenter->hasPermanentAuthKey()) {
            if (abs((int32_t) (now / 1000) - lastDcUpdateTime) >= DC_UPDATE_TIME) {
                updateDcSettings(0, false, false);
            }
            processRequestQueue();
        } else {
            engineMakeAuthKey(datacenter);
        }
    }
}

void ConnectionsManager::scheduleTask(std::function<void()> task) {
    pthread_mutex_lock(&mutex);
    pendingTasks.push(task);
    pthread_mutex_unlock(&mutex);
    wakeup();
}

void ConnectionsManager::wakeup() {
    if (pipeFd == nullptr) {
        eventfd_write(eventFd, 1);
    } else {
        char ch = 'x';
        write(pipeFd[1], &ch, 1);
    }
}

void *ConnectionsManager::ThreadProc(void *data) {
    if (LOGS_ENABLED) DEBUG_D("network thread started");
    auto networkManager = (ConnectionsManager *) (data);
#ifdef ANDROID
    javaVm->AttachCurrentThread(&jniEnv[networkManager->instanceNum], nullptr);
#endif
    if (networkManager->delegate != nullptr) {
        // The engine writes initConnection itself. Device facts, the same for every account: the last account to start
        // sets them for the process.
        int32_t initFlags = networkManager->delegate->getInitFlags(networkManager->instanceNum);
        mt_set_init_connection_flags(initFlags);
        if (LOGS_ENABLED) DEBUG_D("account%d: engine initConnection flags 0x%x", networkManager->instanceNum, initFlags);
    }
    do {
        networkManager->select();
    } while (!done);
    return nullptr;
}

void ConnectionsManager::loadConfig() {
    if (config == nullptr) {
        config = new Config(instanceNum, "tgnet.dat");
    }
    NativeByteBuffer *buffer = config->readConfig();
    if (buffer != nullptr) {
        uint32_t version = buffer->readUint32(nullptr);
        if (LOGS_ENABLED) DEBUG_D("config version = %u", version);
        if (version <= configVersion) {
            testBackend = buffer->readBool(nullptr);
            if (version >= 3) {
                clientBlocked = buffer->readBool(nullptr);
            }
            if (version >= 4) {
                lastInitSystemLangcode = buffer->readString(nullptr);
            }
            if (buffer->readBool(nullptr)) {
                currentDatacenterId = buffer->readUint32(nullptr);
                timeDifference = buffer->readInt32(nullptr);
                lastDcUpdateTime = buffer->readInt32(nullptr);
                pushSessionId = buffer->readInt64(nullptr);
                if (version >= 2) {
                    registeredForInternalPush = buffer->readBool(nullptr);
                }
                if (version >= 5) {
                    int32_t lastServerTime = buffer->readInt32(nullptr);
                    int32_t currentTime = getCurrentTime();
                    if (currentTime > timeDifference && currentTime < lastServerTime) {
                        timeDifference += (lastServerTime - currentTime);
                    }
                }

                if (LOGS_ENABLED) DEBUG_D("current dc id = %u, time difference = %d, registered for push = %d", currentDatacenterId, timeDifference, (int32_t) registeredForInternalPush);

                // Session ids of the versions with their own sockets.
                uint32_t count = buffer->readUint32(nullptr);
                for (uint32_t a = 0; a < count; a++) {
                    buffer->readInt64(nullptr);
                }

                count = buffer->readUint32(nullptr);
                for (uint32_t a = 0; a < count; a++) {
                    auto datacenter = new Datacenter(instanceNum, buffer);
                    datacenters[datacenter->getDatacenterId()] = datacenter;
                    if (LOGS_ENABLED) DEBUG_D("datacenter(%p) %u loaded (hasAuthKey = %d, 0x%" PRIx64 ")", datacenter, datacenter->getDatacenterId(), (int) datacenter->hasPermanentAuthKey(), datacenter->getPermanentAuthKeyId());
                }
            }
        }
        buffer->reuse();
    }

    if (currentDatacenterId != 0 && currentUserId) {
        Datacenter *datacenter = getDatacenterWithId(currentDatacenterId);
        if (datacenter == nullptr || !datacenter->hasPermanentAuthKey()) {
            if (datacenter != nullptr) {
                if (LOGS_ENABLED) DEBUG_D("reset authorization because of dc %d", currentDatacenterId);
            }
            currentDatacenterId = 0;
            datacenters.clear();
            scheduleTask([&] {
                if (delegate != nullptr) {
                    delegate->onLogout(instanceNum);
                }
            });
        }
    }

    initDatacenters();

    if ((!datacenters.empty() && currentDatacenterId == 0) || pushSessionId == 0) {
        if (pushSessionId == 0) {
            RAND_bytes((uint8_t *) &pushSessionId, 8);
        }
        if (currentDatacenterId == 0) {
            currentDatacenterId = 2;
        }
        saveConfig();
    }
    movingToDatacenterId = DEFAULT_DATACENTER_ID;
}

void ConnectionsManager::saveConfigInternal(NativeByteBuffer *buffer) {
    buffer->writeInt32(configVersion);
    buffer->writeBool(testBackend);
    buffer->writeBool(clientBlocked);
    buffer->writeString(lastInitSystemLangcode);
    Datacenter *currentDatacenter = getDatacenterWithId(currentDatacenterId);
    buffer->writeBool(currentDatacenter != nullptr);
    if (currentDatacenter != nullptr) {
        buffer->writeInt32(currentDatacenterId);
        buffer->writeInt32(timeDifference);
        buffer->writeInt32(lastDcUpdateTime);
        buffer->writeInt64(pushSessionId);
        buffer->writeBool(registeredForInternalPush);
        buffer->writeInt32(getCurrentTime());

        buffer->writeInt32(0); // session ids, see loadConfig
        buffer->writeInt32((int32_t) datacenters.size());
        for (auto & datacenter : datacenters) {
            datacenter.second->serializeToStream(buffer);
        }
    }
}

void ConnectionsManager::saveConfig() {
    if (config == nullptr) {
        config = new Config(instanceNum, "tgnet.dat");
    }
    sizeCalculator->clearCapacity();
    saveConfigInternal(sizeCalculator);
    NativeByteBuffer *buffer = BuffersStorage::getInstance().getFreeBuffer(sizeCalculator->capacity());
    saveConfigInternal(buffer);
    config->writeConfig(buffer);
    buffer->reuse();
}

int64_t ConnectionsManager::getCurrentTimeMillis() {
    clock_gettime(CLOCK_REALTIME, &timeSpec);
    return (int64_t) timeSpec.tv_sec * 1000 + (int64_t) timeSpec.tv_nsec / 1000000;
}

int64_t ConnectionsManager::getCurrentTimeMonotonicMillis() {
    clock_gettime(CLOCK_BOOTTIME, &timeSpecMonotonic);
    return (int64_t) timeSpecMonotonic.tv_sec * 1000 + (int64_t) timeSpecMonotonic.tv_nsec / 1000000;
}

int32_t ConnectionsManager::getCurrentTime() {
    return (int32_t) (getCurrentTimeMillis() / 1000) + timeDifference;
}

int32_t ConnectionsManager::getCurrentPingTime() {
    return (int32_t) currentPingTimeLive;
}

uint32_t ConnectionsManager::getCurrentDatacenterId() {
    Datacenter *datacenter = getDatacenterWithId(DEFAULT_DATACENTER_ID);
    return datacenter != nullptr ? datacenter->getDatacenterId() : INT_MAX;
}

int64_t ConnectionsManager::getCurrentAuthKeyId() {
    Datacenter *datacenter = getDatacenterWithId(DEFAULT_DATACENTER_ID);
    return datacenter != nullptr ? datacenter->getPermanentAuthKeyId() : 0;
}

bool ConnectionsManager::isTestBackend() {
    return testBackend;
}

int32_t ConnectionsManager::getTimeDifference() {
    return timeDifference;
}

bool ConnectionsManager::isNetworkAvailable() {
    return networkAvailable;
}

void ConnectionsManager::cleanUp(bool resetKeys, int32_t datacenterId) {
    scheduleTask([&, resetKeys, datacenterId] {
        // An import carries the authorization of the user who logs out, so it goes although it is sent without a login.
        auto keepRequest = [datacenterId](Request *request) {
            return (request->requestFlags & RequestFlagWithoutLogin) && (datacenterId != -1 || dynamic_cast<TL_auth_importAuthorization *>(request->rawRequest) == nullptr);
        };
        for (auto iter = requestsQueue.begin(); iter != requestsQueue.end();) {
            Request *request = iter->get();
            if (datacenterId != -1) {
                Datacenter *requestDatacenter = getDatacenterWithId(request->datacenterId);
                if (requestDatacenter != nullptr && requestDatacenter->getDatacenterId() != datacenterId) {
                    iter++;
                    continue;
                }
            }
            if (keepRequest(request)) {
                iter++;
                continue;
            }
            if (request->onCompleteRequestCallback != nullptr) {
                auto error = new TL_error();
                error->code = -1000;
                error->text = "";
                int32_t dcId = request->datacenterId != DEFAULT_DATACENTER_ID ? request->datacenterId : currentDatacenterId;
                request->onComplete(nullptr, error, 0, 0, request->messageId, dcId);
                delete error;
            }
            iter = requestsQueue.erase(iter);
        }
        for (auto iter = runningRequests.begin(); iter != runningRequests.end();) {
            Request *request = iter->get();
            if (datacenterId != -1) {
                Datacenter *requestDatacenter = getDatacenterWithId(request->datacenterId);
                if (requestDatacenter != nullptr && requestDatacenter->getDatacenterId() != datacenterId) {
                    iter++;
                    continue;
                }
            }
            if (keepRequest(request)) {
                iter++;
                continue;
            }
            if (request->onCompleteRequestCallback != nullptr) {
                auto error = new TL_error();
                error->code = -1000;
                error->text = "";
                int32_t dcId = request->datacenterId != DEFAULT_DATACENTER_ID ? request->datacenterId : currentDatacenterId;
                request->onComplete(nullptr, error, 0, 0, request->messageId, dcId);
                delete error;
            }
            engineCancelRequest(request);
            DEBUG_D("1) erase request %d 0x%" PRIx64, request->requestToken, request->messageId);
            iter = runningRequests.erase(iter);
        }

        for (auto & datacenter : datacenters) {
            if (datacenterId != -1 && datacenter.second->getDatacenterId() != datacenterId) {
                continue;
            }
            if (resetKeys) {
                datacenter.second->clearAuthKey();
            }
            datacenter.second->authorized = false;
            datacenter.second->resetExportAuthorizationPause();
            if (datacenterId == -1) {
                datacenter.second->onLoggedOut();
            }
        }
        engineDestroySessions(datacenterId);
        if (resetKeys) {
            // Shared temporary keys are bound to the permanent keys just dropped.
            for (auto iter = engine->temporaryKeys.begin(); iter != engine->temporaryKeys.end();) {
                if (datacenterId == -1 || (uint32_t) (iter->first >> 1) == (uint32_t) datacenterId) {
                    iter = engine->temporaryKeys.erase(iter);
                } else {
                    iter++;
                }
            }
            engineSaveTemporaryKeys();
        }
        if (datacenterId == -1) {
            currentUserId = 0;
            currentUserPremium = false;
            registeredForInternalPush = false;
        }
        saveConfig();
    });
}

TLObject *ConnectionsManager::TLdeserialize(TLObject *request, uint32_t bytes, NativeByteBuffer *data) {
    if (deserializeDepth >= MAX_DESERIALIZE_DEPTH) {
        if (LOGS_ENABLED) DEBUG_E("too deep nesting in deserialize");
        return nullptr;
    }
    deserializeDepth++;
    TLObject *object = TLdeserializeInternal(request, bytes, data);
    deserializeDepth--;
    return object;
}

TLObject *ConnectionsManager::TLdeserializeInternal(TLObject *request, uint32_t bytes, NativeByteBuffer *data) {
    bool error = false;
    uint32_t position = data->position();
    uint32_t constructor = data->readUint32(&error);
    if (error) {
        data->position(position);
        return nullptr;
    }

    TLObject *object = TLClassStore::TLdeserialize(data, bytes, constructor, instanceNum, error);

    if (error) {
        delete object;
        data->position(position);
        return nullptr;
    }

    if (object == nullptr) {
        if (request != nullptr) {
            auto apiRequest = dynamic_cast<TL_api_request *>(request);
            if (apiRequest != nullptr) {
                object = apiRequest->deserializeResponse(data, bytes, instanceNum, error);
                if (object != nullptr && error) {
                    delete object;
                    object = nullptr;
                }
                if (LOGS_ENABLED) DEBUG_D("api request constructor 0x%x, don't parse", constructor);
            } else {
                object = request->deserializeResponse(data, constructor, instanceNum, error);
                if (object != nullptr && error) {
                    delete object;
                    object = nullptr;
                }
            }
        } else {
            if (constructor == 0x96a18d5) {
                if (LOGS_ENABLED) DEBUG_D("not found file 0x%x", constructor);
            }
            if (LOGS_ENABLED) DEBUG_D("not found request to parse constructor 0x%x", constructor);
        }
    }
    if (object == nullptr) {
        data->position(position);
    }
    return object;
}

// Splits "<prefix><first>_<second>"; false for a text of another form.
static bool parseServerCheck(const std::string &text, const std::string &prefix, std::string &first, std::string &second) {
    size_t start = text.find(prefix);
    if (start == std::string::npos) {
        return false;
    }
    start += prefix.size();
    size_t separator = text.find('_', start);
    if (separator == std::string::npos) {
        return false;
    }
    first = text.substr(start, separator - start);
    second = text.substr(separator + 1);
    return true;
}

// The answer may come from a CDN datacenter, whose operator is not trusted: no answer may break the process, and an
// answer of a CDN starts no check on behalf of the account.
bool ConnectionsManager::processRequestResult(Request *request, std::unique_ptr<TLObject> &responseResult, Datacenter *datacenter, bool mediaConnection, int32_t networkType, int64_t timeMessage, uint32_t &retryRequestsFromDatacenter, uint32_t &retryRequestsConnections) {
    bool hasResult = responseResult != nullptr;
    RpcError *error = nullptr;
    bool discardResponse = false;

    if (request->onCompleteRequestCallback != nullptr) {
        TL_error *implicitError = nullptr;
        error = hasResult ? dynamic_cast<RpcError *>(responseResult.get()) : nullptr;
        TL_error *error2 = hasResult ? dynamic_cast<TL_error *>(responseResult.get()) : nullptr;
        if (error != nullptr) {
            static std::string authRestart = "AUTH_RESTART";
            static std::string authKeyPermEmpty = "AUTH_KEY_PERM_EMPTY";
            static std::string workerBusy = "WORKER_BUSY_TOO_LONG_RETRY";
            static std::string integrityCheckClassic = "INTEGRITY_CHECK_CLASSIC_";
            std::string project;
            std::string nonce;
            bool processEvenFailed = error->error_code == 500 && error->error_message.find(authRestart) != std::string::npos;
            bool isWorkerBusy = error->error_code == 500 && error->error_message.find(workerBusy) != std::string::npos;
            if (LOGS_ENABLED) DEBUG_E("request %p rpc error %d: %s", request, error->error_code, error->error_message.c_str());

            if (error->error_code == 401 && error->error_message.find(authKeyPermEmpty) != std::string::npos) {
                discardResponse = true;
                request->minStartTime = (int32_t) (getCurrentTimeMonotonicMillis() / 1000 + 1);
                request->startTime = 0;
                // The engine rebinds or makes a temporary key itself (it surfaces this only for a CDN session).
            } else if (error->error_code == 403 && !datacenter->isCdnDatacenter && parseServerCheck(error->error_message, integrityCheckClassic, project, nonce)) {
                discardResponse = true;
                request->awaitingIntegrityCheck = true;
                request->awaitingCaptchaCheck = false;
                request->startTime = 0;
                request->startTimeMillis = 0;
                if (delegate != nullptr) {
                    delegate->onIntegrityCheckClassic(instanceNum, request->requestToken, project, nonce);
                }
            } else {
                bool failServerErrors = (request->requestFlags & RequestFlagFailOnServerErrors) == 0 || processEvenFailed;
                bool exceptFloodWait = (request->requestFlags & RequestFlagFailOnServerErrorsExceptFloodWait) != 0;
                if (failServerErrors && (error->error_code == 500 || error->error_code < 0)) {
                    // A retried 500 never reaches Java's completion, so it is reported for the protocol dump here.
                    if (LOGS_ENABLED && error->error_code == 500 && delegate != nullptr) {
                        delegate->onRequestServerError(instanceNum, request->requestToken, error->error_code, error->error_message, request->messageId);
                    }
                    static std::string waitFailed = "MSG_WAIT_FAILED";
                    static std::string waitTimeout = "MSG_WAIT_TIMEOUT";
                    if (error->error_message.find(waitFailed) != std::string::npos) {
                        request->startTime = 0;
                        request->startTimeMillis = 0;
                        request->requestFlags |= RequestFlagResendAfter;
                    } else {
                        if (isWorkerBusy) {
                            request->minStartTime = 0;
                        } else {
                            request->minStartTime = request->startTime + (request->serverFailureCount > 10 ? 10 : request->serverFailureCount);
                        }
                        request->serverFailureCount++;
                    }
                    discardResponse = true;
                } else if (failServerErrors && error->error_code == -504) {
                    discardResponse = (request->requestFlags & RequestFlagIgnoreFloodWait) == 0;
                    request->failedByFloodWait = 2;
                    request->startTime = 0;
                    request->startTimeMillis = 0;
                    request->minStartTime = (int32_t) (getCurrentTimeMonotonicMillis() / 1000 + 2);
                } else if (
                    (failServerErrors || exceptFloodWait) &&
                    error->error_code == 420 && (request->requestFlags & RequestFlagIgnoreFloodWait) == 0 &&
                    error->error_message.find("STORY_SEND_FLOOD") == std::string::npos
                ) {
                    int32_t waitTime = 2;
                    static std::string floodWait = "FLOOD_WAIT_";
                    static std::string premiumFloodWait = "FLOOD_PREMIUM_WAIT_";
                    static std::string slowmodeWait = "SLOWMODE_WAIT_";
                    bool isPremiumFloodWait = false;
                    discardResponse = true;
                    if (error->error_message.find(premiumFloodWait) != std::string::npos) {
                        isPremiumFloodWait = true;
                        std::string num = error->error_message.substr(premiumFloodWait.size(), error->error_message.size() - premiumFloodWait.size());
                        waitTime = atoi(num.c_str());
                        if (waitTime <= 0) {
                            waitTime = 2;
                        }
                    } else if (error->error_message.find(floodWait) != std::string::npos) {
                        std::string num = error->error_message.substr(floodWait.size(), error->error_message.size() - floodWait.size());
                        waitTime = atoi(num.c_str());
                        if (waitTime <= 0) {
                            waitTime = 2;
                        }
                    } else if (error->error_message.find(slowmodeWait) != std::string::npos) {
                        std::string num = error->error_message.substr(slowmodeWait.size(), error->error_message.size() - slowmodeWait.size());
                        waitTime = atoi(num.c_str());
                        if (waitTime <= 0) {
                            waitTime = 2;
                        }
                        discardResponse = false;
                    }
                    waitTime = std::min(waitTime, MAX_FLOOD_WAIT_TIME);
                    request->premiumFloodWait = isPremiumFloodWait;
                    request->failedByFloodWait = waitTime;
                    request->startTime = 0;
                    request->startTimeMillis = 0;
                    request->minStartTime = (int32_t) (getCurrentTimeMonotonicMillis() / 1000 + waitTime);
                    if (isPremiumFloodWait && delegate != nullptr) {
                        delegate->onPremiumFloodWait(instanceNum, request->requestToken, (request->connectionType & ConnectionTypeUpload) != 0);
                    }
                } else if (failServerErrors && error->error_code == 400) {
                    static std::string waitFailed = "MSG_WAIT_FAILED";
                    static std::string waitTimeout = "MSG_WAIT_TIMEOUT";
                    if (error->error_message.find(waitTimeout) != std::string::npos || error->error_message.find(waitFailed) != std::string::npos) {
                        discardResponse = true;
                        request->startTime = 0;
                        request->startTimeMillis = 0;
                        request->requestFlags |= RequestFlagResendAfter;
                    }
                }
            }
            if (!discardResponse) {
                implicitError = new TL_error();
                implicitError->code = error->error_code;
                implicitError->text = error->error_message;
            }
        } else if (error2 == nullptr) {
            if (request->rawRequest == nullptr || responseResult == nullptr) {
                if (LOGS_ENABLED) DEBUG_E("rawRequest is null");
                implicitError = new TL_error();
                implicitError->code = -1000;
                implicitError->text = "";
            }
        }

        if (!discardResponse) {
            int32_t dcId = request->datacenterId != DEFAULT_DATACENTER_ID ? request->datacenterId : currentDatacenterId;
            if (implicitError != nullptr || error2 != nullptr) {
                request->onComplete(nullptr, implicitError != nullptr ? implicitError : error2, networkType, timeMessage, request->messageId, dcId);
            } else {
                request->onComplete(responseResult.get(), nullptr, networkType, timeMessage, request->messageId, dcId);
            }
        }

        if (implicitError != nullptr) {
            if (implicitError->code == 401) {
                static std::string sessionPasswordNeeded = "SESSION_PASSWORD_NEEDED";
                // A session frozen until its SIM is confirmed stays authorized: no logout, no re-export.
                static std::string simBindRequired = "SIM_BIND_REQUIRED";

                if (implicitError->text.find(sessionPasswordNeeded) != std::string::npos || implicitError->text.find(simBindRequired) != std::string::npos) {
                    //ignore this error
                } else if (datacenter->getDatacenterId() == currentDatacenterId || datacenter->getDatacenterId() == movingToDatacenterId) {
                    if (request->connectionType & ConnectionTypeGeneric && currentUserId) {
                        currentUserId = 0;
                        currentUserPremium = false;
                        if (delegate != nullptr) {
                            delegate->onLogout(instanceNum);
                        }
                        cleanUp(false, -1);
                    }
                } else {
                    datacenter->authorized = false;
                    saveConfig();
                    // The import itself is not sent again: the datacenter starts a new export after a pause.
                    discardResponse = dynamic_cast<TL_auth_importAuthorization *>(request->rawRequest) == nullptr;
                    if (request->connectionType & ConnectionTypeDownload || request->connectionType & ConnectionTypeUpload) {
                        retryRequestsFromDatacenter = datacenter->getDatacenterId();
                        retryRequestsConnections = request->connectionType;
                    }
                }
            } else if (currentUserId == 0 && implicitError->code == 406) {
                static std::string authKeyDuplicated = "AUTH_KEY_DUPLICATED";
                if (implicitError->text.find(authKeyDuplicated) != std::string::npos) {
                    cleanUp(true, datacenter->getDatacenterId());
                }
            }
        }

        delete implicitError;
    }

    if (!discardResponse) {
        request->completed = true;
        removeRequestFromGuid(request->requestToken);
        if (LOGS_ENABLED) DEBUG_D("5) erase request %d 0x%" PRIx64, request->requestToken, request->messageId);
    } else {
        request->messageId = 0;
    }
    return !discardResponse;
}

uint8_t ConnectionsManager::getIpStratagy() {
    return ipStrategy;
}

void ConnectionsManager::initDatacenters() {
    Datacenter *datacenter;
    if (!testBackend) {
        if (datacenters.find(1) == datacenters.end()) {
            datacenter = new Datacenter(instanceNum, 1);
            datacenter->addAddressAndPort("149.154.175.50", 443, 0, "");
            datacenter->addAddressAndPort("2001:b28:f23d:f001:0000:0000:0000:000a", 443, 1, "");
            datacenters[1] = datacenter;
        }

        if (datacenters.find(2) == datacenters.end()) {
            datacenter = new Datacenter(instanceNum, 2);
            datacenter->addAddressAndPort("149.154.167.51", 443, 0, "");
            datacenter->addAddressAndPort("95.161.76.100", 443, 0, "");
            datacenter->addAddressAndPort("2001:67c:4e8:f002:0000:0000:0000:000a", 443, 1, "");
            datacenters[2] = datacenter;
        }

        if (datacenters.find(3) == datacenters.end()) {
            datacenter = new Datacenter(instanceNum, 3);
            datacenter->addAddressAndPort("149.154.175.100", 443, 0, "");
            datacenter->addAddressAndPort("2001:b28:f23d:f003:0000:0000:0000:000a", 443, 1, "");
            datacenters[3] = datacenter;
        }

        if (datacenters.find(4) == datacenters.end()) {
            datacenter = new Datacenter(instanceNum, 4);
            datacenter->addAddressAndPort("149.154.167.91", 443, 0, "");
            datacenter->addAddressAndPort("2001:67c:4e8:f004:0000:0000:0000:000a", 443, 1, "");
            datacenters[4] = datacenter;
        }

        if (datacenters.find(5) == datacenters.end()) {
            datacenter = new Datacenter(instanceNum, 5);
            datacenter->addAddressAndPort("149.154.171.5", 443, 0, "");
            datacenter->addAddressAndPort("2001:b28:f23f:f005:0000:0000:0000:000a", 443, 1, "");
            datacenters[5] = datacenter;
        }
    } else {
        if (datacenters.find(1) == datacenters.end()) {
            datacenter = new Datacenter(instanceNum, 1);
            datacenter->addAddressAndPort("149.154.175.40", 443, 0, "");
            datacenter->addAddressAndPort("2001:b28:f23d:f001:0000:0000:0000:000e", 443, 1, "");
            datacenters[1] = datacenter;
        }

        if (datacenters.find(2) == datacenters.end()) {
            datacenter = new Datacenter(instanceNum, 2);
            datacenter->addAddressAndPort("149.154.167.40", 443, 0, "");
            datacenter->addAddressAndPort("2001:67c:4e8:f002:0000:0000:0000:000e", 443, 1, "");
            datacenters[2] = datacenter;
        }

        if (datacenters.find(3) == datacenters.end()) {
            datacenter = new Datacenter(instanceNum, 3);
            datacenter->addAddressAndPort("149.154.175.117", 443, 0, "");
            datacenter->addAddressAndPort("2001:b28:f23d:f003:0000:0000:0000:000e", 443, 1, "");
            datacenters[3] = datacenter;
        }
    }
}

int32_t ConnectionsManager::sendRequestInternal(TLObject *object, onCompleteFunc onComplete, onQuickAckFunc onQuickAck, onRequestClearFunc onClear, uint32_t flags, uint32_t datacenterId, ConnectionType connectionType, bool immediate) {
    auto request = new Request(instanceNum, lastRequestToken++, connectionType, flags, datacenterId, onComplete, onQuickAck, nullptr, onClear);
    request->rawRequest = object;
    request->rpcRequest = std::unique_ptr<TLObject>(object);
    auto cancelledIterator = tokensToBeCancelled.find(request->requestToken);
    if (cancelledIterator != tokensToBeCancelled.end()) {
        if (LOGS_ENABLED) DEBUG_D("(3) request is cancelled before sending, token %d", request->requestToken);
        tokensToBeCancelled.erase(cancelledIterator);
        delete request;
        return request->requestToken;
    }
    if (!currentUserId && !(flags & RequestFlagWithoutLogin)) {
        if (LOGS_ENABLED) DEBUG_D("can't do request without login %s, reschedule token %d", typeid(*object).name(), request->requestToken);
        waitingLoginRequests.push_back(std::unique_ptr<Request>(request));
    } else {
        requestsQueue.push_back(std::unique_ptr<Request>(request));
        if (immediate) {
            processRequestQueue();
        }
    }
    return request->requestToken;
}

int32_t ConnectionsManager::sendRequest(TLObject *object, onCompleteFunc onComplete, onQuickAckFunc onQuickAck, onRequestClearFunc onClear, uint32_t flags, uint32_t datacenterId, ConnectionType connectionType, bool immediate) {
    int32_t requestToken = lastRequestToken++;
    return sendRequest(object, onComplete, onQuickAck, onClear, flags, datacenterId, connectionType, immediate, requestToken);
}

int32_t ConnectionsManager::sendRequest(TLObject *object, onCompleteFunc onComplete, onQuickAckFunc onQuickAck, onRequestClearFunc onClear, uint32_t flags, uint32_t datacenterId, ConnectionType connectionType, bool immediate, int32_t requestToken) {
    if (requestToken == 0) {
        requestToken = lastRequestToken++;
    }
    scheduleTask([&, requestToken, object, onComplete, onQuickAck, onClear, flags, datacenterId, connectionType, immediate] {
        auto request = new Request(instanceNum, requestToken, connectionType, flags, datacenterId, onComplete, onQuickAck, nullptr, onClear);
        request->rawRequest = object;
        request->rpcRequest = std::unique_ptr<TLObject>(object);
        auto cancelledIterator = tokensToBeCancelled.find(request->requestToken);
        if (cancelledIterator != tokensToBeCancelled.end()) {
            if (LOGS_ENABLED) DEBUG_D("(1) request is cancelled before sending, token %d", requestToken);
            tokensToBeCancelled.erase(cancelledIterator);
            delete request;
        }
        if (!currentUserId && !(flags & RequestFlagWithoutLogin)) {
            if (LOGS_ENABLED) DEBUG_D("can't do request without login %s, reschedule token %d", typeid(*object).name(), requestToken);
            waitingLoginRequests.push_back(std::unique_ptr<Request>(request));
        } else {
            requestsQueue.push_back(std::unique_ptr<Request>(request));
            if (immediate) {
                processRequestQueue();
            }
        }
    });
    return requestToken;
}

#ifdef ANDROID
void ConnectionsManager::sendRequest(TLObject *object, onCompleteFunc onComplete, onQuickAckFunc onQuickAck, onWriteToSocketFunc onWriteToSocket, onRequestClearFunc onClear, uint32_t flags, uint32_t datacenterId, ConnectionType connectionType, bool immediate, int32_t requestToken) {
    scheduleTask([&, requestToken, object, onComplete, onQuickAck, onWriteToSocket, onClear, flags, datacenterId, connectionType, immediate] {
        if (LOGS_ENABLED) DEBUG_D("send request %p - %s", object, typeid(*object).name());
        auto request = new Request(instanceNum, requestToken, connectionType, flags, datacenterId, onComplete, onQuickAck, onWriteToSocket, onClear);
        request->rawRequest = object;
        request->rpcRequest = std::unique_ptr<TLObject>(object);
        if (LOGS_ENABLED) DEBUG_D("send request wrapped %p - %s", request->rpcRequest.get(), typeid(*(request->rpcRequest.get())).name());
        auto cancelledIterator = tokensToBeCancelled.find(request->requestToken);
        if (cancelledIterator != tokensToBeCancelled.end()) {
            if (LOGS_ENABLED) DEBUG_D("(2) request is cancelled before sending, token %d", requestToken);
            tokensToBeCancelled.erase(cancelledIterator);
            delete request;
            return;
        }
        if (!currentUserId && !(flags & RequestFlagWithoutLogin)) {
            if (LOGS_ENABLED) DEBUG_D("can't do request without login %s, reschedule token %d", typeid(*object).name(), request->requestToken);
            waitingLoginRequests.push_back(std::unique_ptr<Request>(request));
        } else {
            requestsQueue.push_back(std::unique_ptr<Request>(request));
            if (immediate) {
                processRequestQueue();
            }
        }
    });
}
#endif

void ConnectionsManager::cancelRequestsForGuid(int32_t guid) {
    scheduleTask([&, guid] {
        auto iter = requestsByGuids.find(guid);
        if (iter != requestsByGuids.end()) {
            std::vector<int32_t> &requests = iter->second;
            size_t count = requests.size();
            for (uint32_t a = 0; a < count; a++) {
                cancelRequestInternal(requests[a], false, nullptr);
                auto iter2 = guidsByRequests.find(requests[a]);
                if (iter2 != guidsByRequests.end()) {
                    guidsByRequests.erase(iter2);
                }
            }
            requestsByGuids.erase(iter);
        }
    });
}

void ConnectionsManager::bindRequestToGuid(int32_t requestToken, int32_t guid) {
    scheduleTask([&, requestToken, guid] {
        auto iter = requestsByGuids.find(guid);
        if (iter != requestsByGuids.end()) {
            iter->second.push_back(requestToken);
        } else {
            std::vector<int32_t> array;
            array.push_back(requestToken);
            requestsByGuids[guid] = array;
        }
        guidsByRequests[requestToken] = guid;
    });
}

void ConnectionsManager::setUserPremium(bool premium) {
    scheduleTask([&, premium] {
        currentUserPremium = premium;
    });
}

void ConnectionsManager::setSimBindFrozen(bool frozen) {
    scheduleTask([&, frozen] {
        if (simBindFrozen == frozen) {
            return;
        }
        simBindFrozen = frozen;
        if (LOGS_ENABLED) DEBUG_D("sim bind frozen %d", frozen ? 1 : 0);
        if (!frozen) {
            processRequestQueue();
        }
    });
}

void ConnectionsManager::setUserId(int64_t userId) {
    scheduleTask([&, userId] {
        currentUserId = userId;
        if (currentUserId != userId && userId != 0) {
            updateDcSettings(0, false, false);
        }
        // The push stand-in follows the user (engineSessionSleeps).
        engineApplyPause();
        if (LOGS_ENABLED) DEBUG_D("set user %lld", userId);
        if (currentUserId != 0 && !waitingLoginRequests.empty()) {
            for (auto iter = waitingLoginRequests.begin(); iter != waitingLoginRequests.end(); iter++) {
                Request *request = iter->get();
                if (LOGS_ENABLED) DEBUG_D("run rescheduled request %d", request->requestToken);
                requestsQueue.push_back(std::move(*iter));
            }
            processRequestQueue();
            waitingLoginRequests.clear();
        }
    });
}

void ConnectionsManager::switchBackend(bool restart) {
    scheduleTask([&, restart] {
        currentDatacenterId = 1;
        testBackend = !testBackend;
        // Sessions of the other backend's datacenters go; the requests on them start again on the new ones.
        engineDestroySessions(-1);
        datacenters.clear();
        initDatacenters();
        saveConfig();
        if (restart) {
            exit(1);
        }
    });
}

void ConnectionsManager::removeRequestFromGuid(int32_t requestToken) {
    auto iter2 = guidsByRequests.find(requestToken);
    if (iter2 != guidsByRequests.end()) {
        auto iter = requestsByGuids.find(iter2->first);
        if (iter != requestsByGuids.end()) {
            auto iter3 = std::find(iter->second.begin(), iter->second.end(), iter->first);
            if (iter3 != iter->second.end()) {
                iter->second.erase(iter3);
                if (iter->second.empty()) {
                    requestsByGuids.erase(iter);
                }
            }
        }
        guidsByRequests.erase(iter2);
    }
}

bool ConnectionsManager::cancelRequestInternal(int32_t token, bool removeFromClass, onRequestCancelDoneFunc onCancelled) {
    if (!tokensToBeCancelled.empty() && (connectionState != ConnectionStateWaitingForNetwork || tokensToBeCancelled.size() > 5000)) {
        tokensToBeCancelled.clear();
    }

    for (auto iter = requestsQueue.begin(); iter != requestsQueue.end(); iter++) {
        Request *request = iter->get();
        if (token != 0 && request->requestToken == token) {
            request->cancelled = true;
            const char* type = request->rawRequest == nullptr ? "" : typeid(*request->rawRequest).name();
            if (LOGS_ENABLED) DEBUG_D("cancelled queued rpc request %p - %s of messageId 0x%" PRIx64, request->rawRequest, type, request->messageId);
            requestsQueue.erase(iter);
            if (removeFromClass) {
                removeRequestFromGuid(token);
            }
            return true;
        }
    }

    for (auto iter = waitingLoginRequests.begin(); iter != waitingLoginRequests.end(); iter++) {
        Request *request = iter->get();
        if (token != 0 && request->requestToken == token) {
            request->cancelled = true;
            const char* type = request->rawRequest == nullptr ? "" : typeid(*request->rawRequest).name();
            if (LOGS_ENABLED) DEBUG_D("cancelled waiting login rpc request %p - %s", request->rawRequest, type);
            waitingLoginRequests.erase(iter);
            if (removeFromClass) {
                removeRequestFromGuid(token);
            }
            return true;
        }
    }

    for (auto iter = runningRequests.begin(); iter != runningRequests.end(); iter++) {
        Request *request = iter->get();
        if (request == nullptr) continue;
        if (token != 0 && request->requestToken == token) {
            request->cancelled = true;
            // The engine sends rpc_drop_answer itself when the answer may still come.
            engineCancelRequest(request);
            if (onCancelled != nullptr) {
                onCancelled();
            }
            if (LOGS_ENABLED) DEBUG_D("cancelled engine rpc request %d", request->requestToken);
            runningRequests.erase(iter);
            if (removeFromClass) {
                removeRequestFromGuid(token);
            }
            return true;
        }
    }

    if (token != 0 && connectionState == ConnectionStateWaitingForNetwork) {
        if (LOGS_ENABLED) DEBUG_D("request is tried to be cancelled, but it does not even exist, token %d", token);
        tokensToBeCancelled.insert(token);
    }

    return false;
}

void ConnectionsManager::cancelRequest(int32_t token, bool notifyServer, onRequestCancelDoneFunc onCancelled) {
    if (token == 0) {
        return;
    }
    scheduleTask([&, token, onCancelled] {
        cancelRequestInternal(token, true, onCancelled);
    });
}

void ConnectionsManager::failNotRunningRequest(int32_t token) {
    if (token == 0) {
        return;
    }

    scheduleTask([&, token] {
        for (auto iter = requestsQueue.begin(); iter != requestsQueue.end(); iter++) {
            Request *request = iter->get();
            if ((token != 0 && request->requestToken == token)) {
                auto error = new TL_error();
                error->code = -2000;
                error->text = "CANCELLED_REQUEST";
                int32_t dcId = request->datacenterId != DEFAULT_DATACENTER_ID ? request->datacenterId : currentDatacenterId;
                request->onComplete(nullptr, error, 0, 0, request->messageId, dcId);

                request->cancelled = true;
                if (LOGS_ENABLED) DEBUG_D("cancelled queued rpc request %p - %s", request->rawRequest, typeid(*request->rawRequest).name());
                requestsQueue.erase(iter);
                removeRequestFromGuid(token);
                return;
            }
        }
    });
}

void ConnectionsManager::receivedIntegrityCheckClassic(int32_t requestToken, std::string nonce, std::string token) {
    scheduleTask([&, requestToken, nonce, token] {
        for (auto iter = runningRequests.begin(); iter != runningRequests.end(); iter++) {
            Request *request = iter->get();
            if (requestToken != 0 && request->requestToken == requestToken) {
                auto invokeIntegrity = new invokeWithGooglePlayIntegrity();
                invokeIntegrity->nonce = nonce;
                invokeIntegrity->token = token;
                invokeIntegrity->query = std::move(request->rpcRequest);
                request->rpcRequest = std::unique_ptr<invokeWithGooglePlayIntegrity>(invokeIntegrity);

                request->awaitingIntegrityCheck = false;
                request->requestFlags &=~ RequestFlagFailOnServerErrors;

                if (LOGS_ENABLED) DEBUG_D("account%d: received integrity token, wrapping %s", instanceNum, token.c_str());

                processRequestQueue();

                return;
            }
        }

        if (LOGS_ENABLED) DEBUG_E("account%d: received integrity token but no request %d found", instanceNum, requestToken);
    });
}

void ConnectionsManager::receivedCaptchaResult(int32_t requestToken, int32_t generation, std::string token) {
    scheduleTask([this, requestToken, generation, token] {
        std::string value = token;
        engineResolveCaptcha(requestToken, generation, value);
    });
}

void ConnectionsManager::onDatacenterExportAuthorizationComplete(Datacenter *datacenter) {
    saveConfig();
    scheduleTask([&, datacenter] {
        processRequestQueue();
    });
}

void ConnectionsManager::clearRequestsForDatacenter(Datacenter *datacenter) {
    if (datacenter == nullptr) return;
    for (auto & runningRequest : runningRequests) {
        Request *request = runningRequest.get();
        Datacenter *requestDatacenter = getDatacenterWithId(request->datacenterId);
        if (requestDatacenter->getDatacenterId() != datacenter->getDatacenterId()) {
            continue;
        }
        request->clear();
    }
}

Datacenter *ConnectionsManager::getDatacenterWithId(uint32_t datacenterId) {
    if (datacenterId == DEFAULT_DATACENTER_ID) {
        return datacenters[currentDatacenterId];
    }
    auto iter = datacenters.find(datacenterId);
    return iter != datacenters.end() ? iter->second : nullptr;
}

// initConnection.params, for the engine's environment (engineFillEnvironment).
JSONValue *ConnectionsManager::createInitParams() {
    auto jsonObject = new TL_jsonObject();

    if (!currentRegId.empty()) {
        auto objectValue = new TL_jsonObjectValue();
        jsonObject->value.push_back(std::unique_ptr<TL_jsonObjectValue>(objectValue));

        auto jsonString = new TL_jsonString();
        jsonString->value = currentRegId;
        objectValue->key = "device_token";
        objectValue->value = std::unique_ptr<JSONValue>(jsonString);
    }
    if (!certFingerprint.empty()) {
        auto objectValue = new TL_jsonObjectValue();
        jsonObject->value.push_back(std::unique_ptr<TL_jsonObjectValue>(objectValue));

        auto jsonString = new TL_jsonString();
        jsonString->value = certFingerprint;
        objectValue->key = "data";
        objectValue->value = std::unique_ptr<JSONValue>(jsonString);
    }

    auto objectValue = new TL_jsonObjectValue();
    jsonObject->value.push_back(std::unique_ptr<TL_jsonObjectValue>(objectValue));
    auto jsonString = new TL_jsonString();
    jsonString->value = installer;
    objectValue->key = "installer";
    objectValue->value = std::unique_ptr<JSONValue>(jsonString);

    objectValue = new TL_jsonObjectValue();
    jsonObject->value.push_back(std::unique_ptr<TL_jsonObjectValue>(objectValue));
    jsonString = new TL_jsonString();
    jsonString->value = package;
    objectValue->key = "package_id";
    objectValue->value = std::unique_ptr<JSONValue>(jsonString);

    objectValue = new TL_jsonObjectValue();
    jsonObject->value.push_back(std::unique_ptr<TL_jsonObjectValue>(objectValue));

    auto jsonNumber = new TL_jsonNumber();
    jsonNumber->value = currentDeviceTimezone;
    objectValue->key = "tz_offset";
    objectValue->value = std::unique_ptr<JSONValue>(jsonNumber);

    if (currentPerformanceClass != -1) {
        objectValue = new TL_jsonObjectValue();
        jsonObject->value.push_back(std::unique_ptr<TL_jsonObjectValue>(objectValue));

        auto jsonNumber = new TL_jsonNumber();
        jsonNumber->value = currentPerformanceClass + 1;
        objectValue->key = "perf_cat";
        objectValue->value = std::unique_ptr<JSONValue>(jsonNumber);
    }
    return jsonObject;
}

static const char *const url_symbols64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
static unsigned char url_char_to_value[256];
static void init_base64url_table() {
    static bool is_inited = []() {
        std::fill(std::begin(url_char_to_value), std::end(url_char_to_value), static_cast<unsigned char>(64));
        for (unsigned char i = 0; i < 64; i++) {
            url_char_to_value[static_cast<size_t>(url_symbols64[i])] = i;
        }
        return true;
    }();
    assert(is_inited);
}

std::string base64UrlDecode(std::string base64) {
    init_base64url_table();

    size_t padding_length = 0;
    while (!base64.empty() && base64.back() == '=') {
        base64.pop_back();
        padding_length++;
    }
    if (padding_length >= 3 || (padding_length > 0 && ((base64.size() + padding_length) & 3) != 0)) {
        return "";
    }

    if ((base64.size() & 3) == 1) {
        return "";
    }

    std::string output;
    output.reserve(((base64.size() + 3) >> 2) * 3);
    for (size_t i = 0; i < base64.size();) {
        size_t left = std::min(base64.size() - i, static_cast<size_t>(4));
        int c = 0;
        for (size_t t = 0; t < left; t++) {
            auto value = url_char_to_value[base64.c_str()[i++]];
            if (value == 64) {
                return "";
            }
            c |= value << ((3 - t) * 6);
        }
        output += static_cast<char>(static_cast<unsigned char>(c >> 16));
        if (left == 2) {
            if ((c & ((1 << 16) - 1)) != 0) {
                return "";
            }
        } else {
            output += static_cast<char>(static_cast<unsigned char>(c >> 8));
            if (left == 3) {
                if ((c & ((1 << 8) - 1)) != 0) {
                    return "";
                }
            } else {
                output += static_cast<char>(static_cast<unsigned char>(c));
            }
        }
    }
    return output;
}

inline std::string decodeSecret(std::string secret) {
    bool allHex = true;
    for (char i : secret) {
        if (!((i >= '0' && i <= '9') || (i >= 'a' && i <= 'f') || (i >= 'A' && i <= 'F'))) {
            allHex = false;
            break;
        }
    }
    if (allHex) {
        size_t size = secret.size() / 2;
        char *result = new char[size];
        for (int32_t i = 0; i < size; i++) {
            result[i] = (char) (char2int(secret[i * 2]) * 16 + char2int(secret[i * 2 + 1]));
        }
        secret = std::string(result, size);
        delete[] result;
        return secret;
    }
    return base64UrlDecode(secret);
}

void ConnectionsManager::updateDcSettings(uint32_t dcNum, bool workaround, bool ifLoadingTryAgain) {
    if (workaround) {
        if (updatingDcSettingsWorkaround) {
            return;
        }
        updatingDcSettingsWorkaround = true;
    } else {
        if (updatingDcSettings) {
            if (ifLoadingTryAgain) {
                updatingDcSettingsAgain = true;
                updatingDcSettingsAgainDcNum = dcNum;
            }
            return;
        }
        updatingDcSettings = true;
        updatingDcStartTime = (int32_t) (getCurrentTimeMonotonicMillis() / 1000);
    }

    auto request = new TL_help_getConfig();
    sendRequest(request, [&, workaround](TLObject *response, TL_error *error, int32_t networkType, int64_t responseTime, int64_t msgId, int32_t dcId) {
        if ((!workaround && !updatingDcSettings) || (workaround && !updatingDcSettingsWorkaround)) {
            return;
        }
        if (!workaround && updatingDcSettingsAgain) {
            updatingDcSettings = false;
            updatingDcSettingsAgain = false;
            updateDcSettings(0, false, false);
            return;
        }

        if (response != nullptr) {
            auto config = (TL_config *) response;
            clientBlocked = (config->flags & 256) != 0;
            if (!workaround) {
                int32_t updateIn = config->expires - getCurrentTime();
                if (updateIn <= 0) {
                    updateIn = 120;
                }
                lastDcUpdateTime = (int32_t) (getCurrentTimeMonotonicMillis() / 1000) - DC_UPDATE_TIME + updateIn;
            }

            struct DatacenterInfo {
                std::vector<TcpAddress> addressesIpv4;
                std::vector<TcpAddress> addressesIpv6;
                std::vector<TcpAddress> addressesIpv4Download;
                std::vector<TcpAddress> addressesIpv6Download;
                bool isCdn = false;
                bool forceTryIpV6;

                void addAddressAndPort(TL_dcOption *dcOption) {
                    std::vector<TcpAddress> *addresses;
                    if (!isCdn) {
                        isCdn = dcOption->cdn;
                    }
                    forceTryIpV6 = dcOption->force_try_ipv6;
                    if (dcOption->media_only) {
                        if (dcOption->ipv6) {
                            addresses = &addressesIpv6Download;
                        } else {
                            addresses = &addressesIpv4Download;
                        }
                    } else {
                        if (dcOption->ipv6) {
                            addresses = &addressesIpv6;
                        } else {
                            addresses = &addressesIpv4;
                        }
                    }
                    for (auto & addresse : *addresses) {
                        if (addresse.address == dcOption->ip_address && addresse.port == dcOption->port) {
                            return;
                        }
                    }
                    std::string secret;
                    if (dcOption->secret != nullptr) {
                        secret = std::string((const char *) dcOption->secret->bytes, dcOption->secret->length);
                    }
                    if (LOGS_ENABLED) DEBUG_D("getConfig add %s:%d to dc%d, flags %d, has_secret = %d[%d], try_this_port_only = %d, force_try_ipv6 = %d", dcOption->ip_address.c_str(), dcOption->port, dcOption->id, dcOption->flags, dcOption->secret != nullptr ? 1 : 0, dcOption->secret != nullptr ? dcOption->secret->length : 0, dcOption->thisPortOnly ? 1 : 0, dcOption->force_try_ipv6 ? 1 : 0);
                    if (dcOption->thisPortOnly) {
                        addresses->insert(addresses->begin(), TcpAddress(dcOption->ip_address, dcOption->port, dcOption->flags, secret));
                    } else {
                        addresses->push_back(TcpAddress(dcOption->ip_address, dcOption->port, dcOption->flags, secret));
                    }

                }
            };

            std::map<uint32_t, std::unique_ptr<DatacenterInfo>> map;
            size_t count = config->dc_options.size();
            for (uint32_t a = 0; a < count; a++) {
                TL_dcOption *dcOption = config->dc_options[a].get();
                auto iter = map.find((uint32_t) dcOption->id);
                DatacenterInfo *info;
                if (iter == map.end()) {
                    map[dcOption->id] = std::unique_ptr<DatacenterInfo>(info = new DatacenterInfo);
                } else {
                    info = iter->second.get();
                }
                info->addAddressAndPort(dcOption);
            }

            if (!map.empty()) {
                for (auto & iter : map) {
                    Datacenter *datacenter = getDatacenterWithId(iter.first);
                    DatacenterInfo *info = iter.second.get();
                    if (datacenter == nullptr) {
                        datacenter = new Datacenter(instanceNum, iter.first);
                        datacenters[iter.first] = datacenter;
                    }
                    datacenter->replaceAddresses(info->addressesIpv4, info->isCdn ? 8 : 0);
                    datacenter->replaceAddresses(info->addressesIpv6, info->isCdn ? 9 : 1);
                    datacenter->replaceAddresses(info->addressesIpv4Download, info->isCdn ? 10 : 2);
                    datacenter->replaceAddresses(info->addressesIpv6Download, info->isCdn ? 11 : 3);
                    if (iter.first == movingToDatacenterId) {
                        movingToDatacenterId = DEFAULT_DATACENTER_ID;
                        moveToDatacenter(iter.first);
                    }
                }
                saveConfig();
                scheduleTask([&] {
                    processRequestQueue();
                });
            }
            if (delegate != nullptr) {
                delegate->onUpdateConfig(config, instanceNum);
            }
        }
        if (workaround) {
            updatingDcSettingsWorkaround = false;
        } else {
            updatingDcSettings = false;
        }
    }, nullptr, nullptr, RequestFlagEnableUnauthorized | RequestFlagWithoutLogin | RequestFlagUseUnboundKey | (workaround ? 0 : RequestFlagTryDifferentDc), dcNum == 0 ? currentDatacenterId : dcNum, workaround ? ConnectionTypeTemp : ConnectionTypeGeneric, true);
}

void ConnectionsManager::moveToDatacenter(uint32_t datacenterId) {
    if (movingToDatacenterId == datacenterId) {
        return;
    }
    movingToDatacenterId = datacenterId;

    Datacenter *currentDatacenter = getDatacenterWithId(currentDatacenterId);
    clearRequestsForDatacenter(currentDatacenter);
    authorizeOnMovingDatacenter();
}

uint32_t ConnectionsManager::parseMigrateError(const std::string &text) {
    static std::vector<std::string> migrateErrors = {"NETWORK_MIGRATE_", "PHONE_MIGRATE_", "USER_MIGRATE_"};
    for (auto &possibleError : migrateErrors) {
        if (text.rfind(possibleError, 0) == 0) {
            return (uint32_t) atoi(text.substr(possibleError.size()).c_str());
        }
    }
    return DEFAULT_DATACENTER_ID;
}

// A move of the home datacenter is taken only from the home datacenter itself, and never to a CDN datacenter.
bool ConnectionsManager::acceptsMigrateError(uint32_t fromDatacenterId, uint32_t toDatacenterId) {
    if (fromDatacenterId != currentDatacenterId) {
        return false;
    }
    Datacenter *from = getDatacenterWithId(fromDatacenterId);
    if (from == nullptr || from->isCdnDatacenter) {
        return false;
    }
    Datacenter *to = getDatacenterWithId(toDatacenterId);
    return to == nullptr || !to->isCdnDatacenter;
}

void ConnectionsManager::authorizeOnMovingDatacenter() {
    Datacenter *datacenter = getDatacenterWithId(movingToDatacenterId);
    if (datacenter == nullptr) {
        updateDcSettings(0, false, false);
        return;
    }
    clearRequestsForDatacenter(datacenter);

    if (!datacenter->hasPermanentAuthKey()) {
        engineMakeAuthKey(datacenter);
    }

    currentDatacenterId = movingToDatacenterId;
    movingToDatacenterId = DEFAULT_DATACENTER_ID;
    engineDestroyMainSessions();
    saveConfig();
    scheduleTask([&] {
        processRequestQueue();
    });
}

void ConnectionsManager::applyDatacenterAddress(uint32_t datacenterId, std::string ipAddress, uint32_t port) {
    scheduleTask([&, datacenterId, ipAddress, port] {
        Datacenter *datacenter = getDatacenterWithId(datacenterId);
        if (datacenter != nullptr) {
            std::vector<TcpAddress> addresses;
            addresses.emplace_back(ipAddress, port, 0, "");
            datacenter->replaceAddresses(addresses, 0);
            saveConfig();
            updateDcSettings(datacenterId, false, false);
        }
    });
}

ConnectionState ConnectionsManager::getConnectionState() {
    return connectionState;
}

void ConnectionsManager::setDelegate(ConnectiosManagerDelegate *connectiosManagerDelegate) {
    delegate = connectiosManagerDelegate;
}

void ConnectionsManager::setPushConnectionEnabled(bool value) {
    pushConnectionEnabled = value;
    // The main session stands for the push connection in tgnet's sleep (engineSessionSleeps).
    scheduleTask([&] {
        engineApplyPause();
    });
}

inline bool checkPhoneByPrefixesRules(std::string phone, std::string rules) {
    if (rules.empty() || phone.empty()) {
        return true;
    }
    bool found = false;

    std::stringstream ss(rules);
    std::string prefix;
    while (std::getline(ss, prefix, ',')) {
        if (prefix.empty()) {
            found = true;
        } else if (prefix[0] == '+' && phone.find(prefix.substr(1)) == 0) {
            found = true;
        } else if (prefix[0] == '-' && phone.find(prefix.substr(1)) == 0) {
            return false;
        }
    }
    return found;
}

void ConnectionsManager::applyDnsConfig(NativeByteBuffer *buffer, std::string phone, int32_t date) {
    scheduleTask([&, buffer, phone, date] {
        int32_t realDate = date;
        if (LOGS_ENABLED) DEBUG_D("trying to decrypt config %d", requestingSecondAddress);
        TL_help_configSimple *config = Datacenter::decodeSimpleConfig(buffer);
        if (config != nullptr && realDate == 0) {
            realDate = config->date;
        }
        int currentDate = getCurrentTime();
        if (config != nullptr && config->date <= currentDate && currentDate <= config->expires) {
            if (realDate > 0 && requestingSecondAddressByTlsHashMismatch) {
                timeDifference += (realDate - currentDate);
                requestingSecondAddressByTlsHashMismatch = false;
            }
            for (auto & iter : config->rules) {
                TL_accessPointRule *rule = iter.get();
                if (!checkPhoneByPrefixesRules(phone, rule->phone_prefix_rules)) {
                    continue;
                }
                Datacenter *datacenter = getDatacenterWithId(rule->dc_id);
                if (datacenter != nullptr) {
                    std::vector<TcpAddress> addresses;
                    for (auto iter2 = rule->ips.begin(); iter2 != rule->ips.end(); iter2++) {
                        IpPort *port = iter2->get();
                        const std::type_info &typeInfo = typeid(*port);
                        if (typeInfo == typeid(TL_ipPort)) {
                            auto ipPort = (TL_ipPort *) port;
                            addresses.emplace_back(ipPort->ipv4, ipPort->port, 0, "");
                            if (LOGS_ENABLED) DEBUG_D("got address %s and port %d for dc%d", ipPort->ipv4.c_str(), ipPort->port, rule->dc_id);
                        } else if (typeInfo == typeid(TL_ipPortSecret)) {
                            auto ipPort = (TL_ipPortSecret *) port;
                            addresses.emplace_back(ipPort->ipv4, ipPort->port, 0, std::string((const char *) ipPort->secret->bytes, ipPort->secret->length));
                            if (LOGS_ENABLED) DEBUG_D("got address %s and port %d for dc%d with secret", ipPort->ipv4.c_str(), ipPort->port, rule->dc_id);
                        }
                    }
                    if (!addresses.empty()) {
                        datacenter->replaceAddresses(addresses, TcpAddressFlagTemp);
                        updateDcSettings(rule->dc_id, true, false);
                    }
                } else {
                    if (LOGS_ENABLED) DEBUG_D("config datacenter %d not found", rule->dc_id);
                }
            }
            delete config;
        } else {
            if (config == nullptr) {
                if (LOGS_ENABLED) DEBUG_D("can't decrypt dns config");
            } else {
                if (LOGS_ENABLED) DEBUG_D("dns config not valid due to date or expire, current date = %d, config date = %d, config expired = %d", currentDate, config->date, config->expires);
                delete config;
            }
            if (requestingSecondAddress == 1) {
                requestingSecondAddress = 2;
                delegate->onRequestNewServerIpAndPort(requestingSecondAddress, instanceNum);
            } else if (requestingSecondAddress == 0) {
                requestingSecondAddress = 1;
                delegate->onRequestNewServerIpAndPort(requestingSecondAddress, instanceNum);
            } else {
                requestingSecondAddress = 0;
            }
        }
        buffer->reuse();
    });
}

void ConnectionsManager::init(uint32_t version, int32_t layer, int32_t apiId, std::string deviceModel, std::string systemVersion, std::string appVersion, std::string langCode, std::string systemLangCode, std::string configPath, std::string logPath, std::string regId, std::string cFingerpting, std::string installerId, std::string packageId, int32_t timezoneOffset, int64_t userId, bool userPremium, bool isPaused, bool enablePushConnection, bool hasNetwork, int32_t networkType, int32_t performanceClass) {
    currentVersion = version;
    currentLayer = layer;
    currentApiId = apiId;
    currentConfigPath = configPath;
    currentDeviceModel = deviceModel;
    currentSystemVersion = systemVersion;
    currentAppVersion = appVersion;
    currentLangCode = langCode;
    currentRegId = regId;
    certFingerprint = cFingerpting;
    installer = installerId;
    package = packageId;
    currentDeviceTimezone = timezoneOffset;
    currentSystemLangCode = systemLangCode;
    currentUserId = userId;
    currentUserPremium = userPremium;
    currentLogPath = logPath;
    pushConnectionEnabled = enablePushConnection;
    currentNetworkType = networkType;
    networkAvailable = hasNetwork;
    currentPerformanceClass = performanceClass;
    if (isPaused) {
        lastPauseTime = getCurrentTimeMonotonicMillis();
    }

    if (!currentConfigPath.empty() && currentConfigPath.find_last_of('/') != currentConfigPath.size() - 1) {
        currentConfigPath += "/";
    }

    if (!logPath.empty()) {
        LOGS_ENABLED = true;
        FileLog::getInstance().init(logPath);
    }

    initEngine();
    loadConfig();

    // A logged in account asks for the config on every launch.
    bool needLoadConfig = currentUserId != 0;
    if (systemLangCode.compare(lastInitSystemLangcode) != 0) {
        lastInitSystemLangcode = systemLangCode;
        needLoadConfig = true;
        saveConfig();
    }
    pthread_create(&networkThread, nullptr, (ConnectionsManager::ThreadProc), this);

    if (needLoadConfig) {
        updateDcSettings(0, false, false);
    }
}

void ConnectionsManager::setProxySettings(std::string address, uint16_t port, std::string username, std::string password, std::string secret) {
    scheduleTask([&, address, port, username, password, secret] {
        std::string newSecret = decodeSecret(secret);
        bool secretChanged = proxySecret != newSecret;
        bool reconnect = proxyAddress != address || proxyPort != port || username != proxyUser || proxyPassword != password || secretChanged;
        proxyAddress = address;
        proxyPort = port;
        proxyUser = username;
        proxyPassword = password;
        proxySecret = std::move(newSecret);
        if (!proxyAddress.empty() && connectionState == ConnectionStateConnecting) {
            connectionState = ConnectionStateConnectingViaProxy;
            if (delegate != nullptr) {
                delegate->onConnectionStateChanged(connectionState, instanceNum);
            }
        } else if (proxyAddress.empty() && connectionState == ConnectionStateConnectingViaProxy) {
            connectionState = ConnectionStateConnecting;
            if (delegate != nullptr) {
                delegate->onConnectionStateChanged(connectionState, instanceNum);
            }
        }
        if (reconnect) {
            engineApplyProxy();
            processRequestQueue();
        }
    });
}

void ConnectionsManager::setLangCode(std::string langCode) {
    scheduleTask([&, langCode] {
        if (currentLangCode == langCode) {
            return;
        }
        currentLangCode = langCode;
        engineApplyEnvironment();
        saveConfig();
    });
}

void ConnectionsManager::setRegId(std::string regId) {
    scheduleTask([&, regId] {
        if (currentRegId == regId) {
            return;
        }
        currentRegId = regId;
        engineApplyEnvironment();
        updateDcSettings(0, false, true);
        saveConfig();
    });
}

void ConnectionsManager::setSystemLangCode(std::string langCode) {
    scheduleTask([&, langCode] {
        if (currentSystemLangCode == langCode) {
            return;
        }
        lastInitSystemLangcode = currentSystemLangCode = langCode;
        engineApplyEnvironment();
        saveConfig();
        updateDcSettings(0, false, false);
    });
}

void ConnectionsManager::resumeNetwork(bool partial) {
    scheduleTask([&, partial] {
        if (lastMonotonicPauseTime != 0) {
            int64_t diff = (getCurrentTimeMonotonicMillis() - lastMonotonicPauseTime) / 1000;
            int64_t systemDiff = getCurrentTime() - lastSystemPauseTime;
            if (systemDiff < 0 || abs(systemDiff - diff) > 2) {
                timeDifference -= (systemDiff - diff);
            }
        }
        if (partial) {
            if (networkPaused) {
                lastMonotonicPauseTime = lastPauseTime = getCurrentTimeMonotonicMillis();
                lastSystemPauseTime = getCurrentTime();
                networkPaused = false;
                if (LOGS_ENABLED) DEBUG_D("wakeup network in background account%u", instanceNum);
            } else if (lastPauseTime != 0) {
                lastMonotonicPauseTime = lastPauseTime = getCurrentTimeMonotonicMillis();
                lastSystemPauseTime = getCurrentTime();
                networkPaused = false;
                if (LOGS_ENABLED) DEBUG_D("reset sleep timeout account%u", instanceNum);
            }
        } else {
            lastPauseTime = 0;
            lastMonotonicPauseTime = 0;
            lastSystemPauseTime = 0;
            networkPaused = false;
            if (LOGS_ENABLED) DEBUG_D("wakeup network account%u", instanceNum);
        }
        engineSetOnline(lastPauseTime == 0);
        if (!networkPaused) {
            engineSetPaused(false);
        }
    });
}

void ConnectionsManager::pauseNetwork() {
    if (lastPauseTime != 0) {
        return;
    }
    lastMonotonicPauseTime = lastPauseTime = getCurrentTimeMonotonicMillis();
    lastSystemPauseTime = getCurrentTime();
    scheduleTask([&] {
        engineSetOnline(false);
    });
    saveConfig();
}

void ConnectionsManager::setNetworkAvailable(bool value, int32_t type, bool slow) {
    scheduleTask([&, value, type, slow] {
        engineNetworkChanged(value, type);
        networkAvailable = value;
        currentNetworkType = type;
        if (!networkAvailable) {
            connectionState = ConnectionStateWaitingForNetwork;
        }
        if (delegate != nullptr) {
            delegate->onConnectionStateChanged(connectionState, instanceNum);
        }
    });
}

void ConnectionsManager::setIpStrategy(uint8_t value) {
    scheduleTask([&, value] {
        bool changed = ipStrategy != value;
        ipStrategy = value;
        if (changed) {
            engineApplyAddresses(DEFAULT_DATACENTER_ID);
        }
    });
}

int64_t ConnectionsManager::checkProxy(std::string address, uint16_t port, std::string username, std::string password, std::string secret, onRequestTimeFunc requestTimeFunc, jobject ptr1) {
    auto proxyCheckInfo = new ProxyCheckInfo();
    proxyCheckInfo->address = address;
    proxyCheckInfo->port = port;
    proxyCheckInfo->username = username;
    proxyCheckInfo->password = password;
    proxyCheckInfo->secret = decodeSecret(secret);
    proxyCheckInfo->onRequestTime = requestTimeFunc;
    proxyCheckInfo->pingId = ++lastPingProxyId;
    proxyCheckInfo->instanceNum = instanceNum;
    proxyCheckInfo->ptr1 = ptr1;

    // The check may finish, and delete the info, before this returns.
    int64_t pingId = proxyCheckInfo->pingId;
    scheduleTask([&, proxyCheckInfo] {
        engineCheckProxy(proxyCheckInfo);
    });

    return pingId;
}

void ConnectionsManager::importAuthKey(uint32_t dcId, const uint8_t *keyBytes) {
    scheduleTask([this, dcId, keyBytes]() {
        Datacenter *datacenter = getDatacenterWithId(dcId);
        if (datacenter == nullptr) {
            DEBUG_E("datacenter %u not found", dcId);
            return;
        }

        uint8_t sha1Buffer[SHA_DIGEST_LENGTH];
        SHA1(keyBytes, 256, sha1Buffer);
        int64_t newAuthKeyId = *(int64_t *)(sha1Buffer + 12);

        if (datacenter->authKeyPerm != nullptr) {
            delete datacenter->authKeyPerm;
            datacenter->authKeyPerm = nullptr;
        }

        datacenter->authKeyPerm = new ByteArray((uint8_t *) keyBytes, 256);
        datacenter->authKeyPermId = newAuthKeyId;

        currentDatacenterId = dcId;
        movingToDatacenterId = DEFAULT_DATACENTER_ID;

        datacenter->resetExportAuthorizationPause();

        engineDestroyMainSessions();

        saveConfig();

        DEBUG_D("successfully imported authKey for DC %u (authKeyId=%lld)", dcId, (long long)newAuthKeyId);
    });
}

ByteArray *ConnectionsManager::exportAuthKey(uint32_t dcId) {
    if (dcId == 0) {
        dcId = currentDatacenterId;
    }

    Datacenter *datacenter = getDatacenterWithId(dcId);
    if (datacenter == nullptr || datacenter->authKeyPerm == nullptr) {
        return nullptr;
    }

    return new ByteArray(datacenter->authKeyPerm);
}

#ifdef ANDROID
void ConnectionsManager::useJavaVM(JavaVM *vm, bool useJavaByteBuffers) {
    javaVm = vm;
    if (useJavaByteBuffers) {
        JNIEnv *env = nullptr;
        if (javaVm->GetEnv((void **) &env, JNI_VERSION_1_6) != JNI_OK) {
            if (LOGS_ENABLED) DEBUG_E("can't get jnienv");
            exit(1);
        }
        DEBUG_REF("connectionsmanager byte buffer");
        jclass_ByteBuffer = (jclass) env->NewGlobalRef(env->FindClass("java/nio/ByteBuffer"));
        if (jclass_ByteBuffer == nullptr) {
            if (LOGS_ENABLED) DEBUG_E("can't find java ByteBuffer class");
            exit(1);
        }
        jclass_ByteBuffer_allocateDirect = env->GetStaticMethodID(jclass_ByteBuffer, "allocateDirect", "(I)Ljava/nio/ByteBuffer;");
        if (jclass_ByteBuffer_allocateDirect == nullptr) {
            if (LOGS_ENABLED) DEBUG_E("can't find java ByteBuffer allocateDirect");
            exit(1);
        }
        if (LOGS_ENABLED) DEBUG_D("using java ByteBuffer");
    }
}

#endif
