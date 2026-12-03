/*
 * This is the source code of tgnet library v. 1.1
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 */

#include <dlfcn.h>
#include <errno.h>
#include <ifaddrs.h>
#include "EngineHost.h"
#include "ConnectionsManager.h"
#include "FileLog.h"

// The engine lists the device's interfaces (route hints, cellular detection) with getifaddrs, which bionic has from
// Android 7 (API 24) on; minSdk is 23. These look the functions up in libc at run time: on Android 6 the list is
// unavailable (ENOSYS) and the engine goes on without it.
extern "C" {
typedef int (*GetIfAddrsFunc)(struct ifaddrs **);
typedef void (*FreeIfAddrsFunc)(struct ifaddrs *);

static void *libcHandle() {
    static void *handle = dlopen("libc.so", RTLD_NOW | RTLD_NOLOAD);
    return handle;
}

int getifaddrs(struct ifaddrs **list) {
    static auto function = (GetIfAddrsFunc) (libcHandle() != nullptr ? dlsym(libcHandle(), "getifaddrs") : nullptr);
    if (function == nullptr) {
        errno = ENOSYS;
        return -1;
    }
    return function(list);
}

void freeifaddrs(struct ifaddrs *list) {
    static auto function = (FreeIfAddrsFunc) (libcHandle() != nullptr ? dlsym(libcHandle(), "freeifaddrs") : nullptr);
    if (function != nullptr && list != nullptr) {
        function(list);
    }
}
}

// The ABI the header in prebuild/include/mtproto_engine describes; an archive of another one is not used.
static const uint32_t ENGINE_ABI_VERSION = 5;

EngineEvent::~EngineEvent() {
    if (payload != nullptr) {
        mt_buffer_free(payload);
        payload = nullptr;
    }
}

const uint8_t *EngineEvent::payloadData() const {
    return payload != nullptr ? mt_buffer_data(payload) : nullptr;
}

size_t EngineEvent::payloadLength() const {
    return payload != nullptr ? mt_buffer_length(payload) : 0;
}

EngineHost *EngineHost::getInstance() {
    static EngineHost *instance = []() -> EngineHost * {
        if (mt_engine_abi_version() != ENGINE_ABI_VERSION) {
            if (LOGS_ENABLED) DEBUG_E("mtproto-engine: ABI %u, expected %u", mt_engine_abi_version(), ENGINE_ABI_VERSION);
            return nullptr;
        }
        auto host = new EngineHost();
        if (host->mtEngine == nullptr) {
            if (LOGS_ENABLED) DEBUG_E("mtproto-engine: engine did not start");
            delete host;
            return nullptr;
        }
        return host;
    }();
    return instance;
}

EngineHost::EngineHost() {
    // 0: the engine's own count of reactor threads (main sessions on the first, workers spread over the others).
    mtEngine = mt_engine_create(0, this, onEvent, onLog);
}

uint64_t EngineHost::createSession(int32_t instanceNum, const MTSessionSetup &setup) {
    std::lock_guard<std::recursive_mutex> lock(mutex);
    uint64_t session = mt_session_create(mtEngine, &setup);
    if (session != 0) {
        owners[session] = instanceNum;
    }
    return session;
}

void EngineHost::destroySession(uint64_t session) {
    {
        std::lock_guard<std::recursive_mutex> lock(mutex);
        owners.erase(session);
    }
    mt_session_destroy(mtEngine, session);
}

void EngineHost::setNetwork(bool available, int32_t type) {
    std::lock_guard<std::recursive_mutex> lock(mutex);
    if (networkKnown && networkAvailable == available && networkType == type) {
        return;
    }
    bool reset = available && networkKnown && (!networkAvailable || networkType != type);
    networkKnown = true;
    networkAvailable = available;
    networkType = type;
    mt_engine_set_network_available(mtEngine, (uint8_t) available);
    if (reset) {
        // tgnet and MtProtoKit drop their connections on a network change; the engine's sessions reconnect.
        mt_engine_reset_connections(mtEngine);
    }
}

uint64_t EngineHost::nextRequestId() {
    return mt_engine_next_request_id(mtEngine);
}

void EngineHost::onEvent(void *context, MTSessionHandle session, const MTEvent *event) {
    auto host = (EngineHost *) context;
    int32_t instanceNum;
    {
        std::lock_guard<std::recursive_mutex> lock(host->mutex);
        auto iter = host->owners.find(session);
        if (iter == host->owners.end()) {
            if (event->payload != nullptr) {
                mt_buffer_free(event->payload);
            }
            return;
        }
        instanceNum = iter->second;
    }
    auto copy = std::make_shared<EngineEvent>();
    copy->kind = event->kind;
    copy->requestId = event->request_id;
    copy->code = event->code;
    copy->flags = event->flags;
    if (event->text.data != nullptr) {
        copy->text.assign(event->text.data, event->text.length);
    }
    if (event->text2.data != nullptr) {
        copy->text2.assign(event->text2.data, event->text2.length);
    }
    copy->payload = event->payload;
    copy->value1 = event->value1;
    copy->value2 = event->value2;
    copy->integer1 = event->integer1;
    copy->integer2 = event->integer2;
    if (event->salts != nullptr && event->salt_count > 0) {
        copy->salts.assign(event->salts, event->salts + event->salt_count);
    }
    ConnectionsManager &manager = ConnectionsManager::getInstance(instanceNum);
    manager.scheduleTask([&manager, session, copy] {
        manager.onEngineEvent(session, *copy);
    });
}

void EngineHost::onLog(void *context, int32_t level, MTString message) {
    if (!LOGS_ENABLED) {
        return;
    }
    int length = (int) message.length;
    switch (level) {
        case 0:
            DEBUG_E("mtproto-engine: %.*s", length, message.data);
            break;
        case 1:
            DEBUG_W("mtproto-engine: %.*s", length, message.data);
            break;
        default:
            DEBUG_D("mtproto-engine: %.*s", length, message.data);
            break;
    }
}
