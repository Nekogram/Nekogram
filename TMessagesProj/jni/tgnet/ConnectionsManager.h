/*
 * This is the source code of tgnet library v. 1.1
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2015-2018.
 */

#ifndef CONNECTIONSMANAGER_H
#define CONNECTIONSMANAGER_H

#include <pthread.h>
#include <queue>
#include <functional>
#include <sys/epoll.h>
#include <map>
#include <atomic>
#include <unordered_set>
#include "Defines.h"
#include "mtproto_engine/mtproto_engine.h"

#ifdef ANDROID
#include <jni.h>
#endif

class NativeByteBuffer;
class Datacenter;
class Request;
class TLObject;
class TL_auth_exportedAuthorization;
class ByteArray;
class TL_config;
class EventObject;
class Config;
class ProxyCheckInfo;
class JSONValue;
class EngineHost;
struct EngineState;
struct EngineEvent;
struct EngineSession;
struct EngineSetupStorage;

class ConnectionsManager {

public:
    ConnectionsManager(int32_t instance);
    ~ConnectionsManager();

    static ConnectionsManager &getInstance(int32_t instanceNum);
    int64_t getCurrentTimeMillis();
    int64_t getCurrentTimeMonotonicMillis();
    int32_t getCurrentTime();
    int32_t getCurrentPingTime();
    uint32_t getCurrentDatacenterId();
    int64_t getCurrentAuthKeyId();
    bool isTestBackend();
    int32_t getTimeDifference();
    int32_t sendRequest(TLObject *object, onCompleteFunc onComplete, onQuickAckFunc onQuickAck, onRequestClearFunc onClear, uint32_t flags, uint32_t datacenterId, ConnectionType connectionType, bool immediate);
    int32_t sendRequest(TLObject *object, onCompleteFunc onComplete, onQuickAckFunc onQuickAck, onRequestClearFunc onClear, uint32_t flags, uint32_t datacenterId, ConnectionType connectionType, bool immediate, int32_t requestToken);
    void cancelRequest(int32_t token, bool notifyServer, onRequestCancelDoneFunc onCancelled);
    void cleanUp(bool resetKeys, int32_t datacenterId);
    void cancelRequestsForGuid(int32_t guid);
    void bindRequestToGuid(int32_t requestToken, int32_t guid);
    void applyDatacenterAddress(uint32_t datacenterId, std::string ipAddress, uint32_t port);
    void setDelegate(ConnectiosManagerDelegate *connectiosManagerDelegate);
    ConnectionState getConnectionState();
    void setUserId(int64_t userId);
    void setUserPremium(bool premium);
    void setSimBindFrozen(bool frozen);
    void switchBackend(bool restart);
    void resumeNetwork(bool partial);
    void pauseNetwork();
    void setNetworkAvailable(bool value, int32_t type, bool slow);
    void setIpStrategy(uint8_t value);
    void init(uint32_t version, int32_t layer, int32_t apiId, std::string deviceModel, std::string systemVersion, std::string appVersion, std::string langCode, std::string systemLangCode, std::string configPath, std::string logPath, std::string regId, std::string cFingerprint, std::string installerId, std::string packageId, int32_t timezoneOffset, int64_t userId, bool userPremium, bool isPaused, bool enablePushConnection, bool hasNetwork, int32_t networkType, int32_t performanceClass);
    void setProxySettings(std::string address, uint16_t port, std::string username, std::string password, std::string secret);
    void setLangCode(std::string langCode);
    void setRegId(std::string regId);
    void setSystemLangCode(std::string langCode);
    void updateDcSettings(uint32_t datacenterId, bool workaround, bool ifLoadingTryAgain);
    void setPushConnectionEnabled(bool value);
    void applyDnsConfig(NativeByteBuffer *buffer, std::string phone, int32_t date);
    int64_t checkProxy(std::string address, uint16_t port, std::string username, std::string password, std::string secret, onRequestTimeFunc requestTimeFunc, jobject ptr1);

#ifdef ANDROID
    void sendRequest(TLObject *object, onCompleteFunc onComplete, onQuickAckFunc onQuickAck, onWriteToSocketFunc onWriteToSocket, onRequestClearFunc onClear, uint32_t flags, uint32_t datacenterId, ConnectionType connectionType, bool immediate, int32_t requestToken);
    static void useJavaVM(JavaVM *vm, bool useJavaByteBuffers);
#endif
    void failNotRunningRequest(int32_t token);
    void receivedIntegrityCheckClassic(int32_t requestToken, std::string nonce, std::string token);
    void receivedCaptchaResult(int32_t requestToken, int32_t generation, std::string token);
    void moveToDatacenter(uint32_t datacenterId);

    void importAuthKey(uint32_t dcId, const uint8_t *keyBytes);
    ByteArray *exportAuthKey(uint32_t dcId);

private:
    static void *ThreadProc(void *data);

    void initDatacenters();
    void loadConfig();
    void saveConfig();
    void saveConfigInternal(NativeByteBuffer *buffer);
    void select();
    void wakeup();
    void clearRequestsForDatacenter(Datacenter *datacenter);
    void processRequestQueue();
    void authorizeOnMovingDatacenter();
    bool acceptsMigrateError(uint32_t fromDatacenterId, uint32_t toDatacenterId);
    static uint32_t parseMigrateError(const std::string &text);
    Datacenter *getDatacenterWithId(uint32_t datacenterId);
    void removeRequestFromGuid(int32_t requestToken);
    bool cancelRequestInternal(int32_t token, bool removeFromClass, onRequestCancelDoneFunc onCancelled);
    int32_t sendRequestInternal(TLObject *object, onCompleteFunc onComplete, onQuickAckFunc onQuickAck, onRequestClearFunc onClear, uint32_t flags, uint32_t datacenterId, ConnectionType connetionType, bool immediate);

    void checkPendingTasks();
    void scheduleTask(std::function<void()> task);
    TLObject *TLdeserialize(TLObject *request, uint32_t bytes, NativeByteBuffer *data);
    TLObject *TLdeserializeInternal(TLObject *request, uint32_t bytes, NativeByteBuffer *data);
    void onDatacenterExportAuthorizationComplete(Datacenter *datacenter);
    uint8_t getIpStratagy();
    bool isNetworkAvailable();

    bool processRequestResult(Request *request, std::unique_ptr<TLObject> &responseResult, Datacenter *datacenter, bool mediaConnection, int32_t networkType, int64_t timeMessage, uint32_t &retryRequestsFromDatacenter, uint32_t &retryRequestsConnections);

    // The engine's sessions (ConnectionsManagerEngine.cpp).
    void initEngine();
    void onEngineEvent(uint64_t session, EngineEvent &event);
    void onEngineRequestEvent(EngineSession &session, EngineEvent &event);
    EngineSession *getEngineSession(Datacenter *datacenter, uint32_t connectionType);
    void engineMakeAuthKey(Datacenter *datacenter);
    void engineCollectAddresses(Datacenter *datacenter, bool media, uint32_t connectionType, EngineSetupStorage &storage);
    void engineRememberAddresses(EngineSession &session, EngineSetupStorage &storage);
    JSONValue *createInitParams();
    void engineSendRequest(Request *request, EngineSession *session);
    void engineCancelRequest(Request *request);
    void engineDestroySessions(int32_t datacenterId);
    void engineDestroyMainSessions();
    void engineApplyAddresses(uint32_t datacenterId);
    void engineApplyProxy();
    void engineApplyEnvironment();
    void engineSetOnline(bool online);
    void engineSetPaused(bool paused);
    void engineApplyPause();
    bool engineSessionSleeps(bool main);
    void engineNetworkChanged(bool available, int32_t type);
    void engineFillEnvironment(MTEnvironment &environment, std::vector<std::string> &strings, NativeByteBuffer **params, bool cdn);
    void engineCheckProxy(ProxyCheckInfo *proxyCheckInfo);
    void engineLoadTemporaryKeys();
    void engineSaveTemporaryKeys();
    void engineShareTemporaryKey(EngineSession &session, int64_t keyId, int32_t expiresAt, int64_t boundTo);
    void engineCheckProxyTimeouts();
    void engineCheckReachability();
    void engineApplyConnectionState(uint32_t flags);
    void engineHeardFromServer(EngineSession &session);
    bool engineResolveCaptcha(int32_t requestToken, int32_t generation, std::string &token);

    int32_t instanceNum = 0;
    uint32_t configVersion = 5;
    Config *config = nullptr;

    std::map<uint32_t, Datacenter *> datacenters;
    bool testBackend = false;
    bool clientBlocked = true;
    std::string lastInitSystemLangcode = "";
    std::atomic<uint32_t> lastRequestToken{50000000};
    uint32_t currentDatacenterId = 0;
    uint32_t movingToDatacenterId = DEFAULT_DATACENTER_ID;
    int64_t pushSessionId = 0;
    int32_t currentPingTimeLive = 0;
    bool updatingDcSettings = false;
    bool updatingDcSettingsAgain = false;
    uint32_t updatingDcSettingsAgainDcNum = 0;
    bool updatingDcSettingsWorkaround = false;
    bool requestingSecondAddressByTlsHashMismatch = false;
    int32_t requestingSecondAddress = 0;
    int32_t updatingDcStartTime = 0;
    int32_t lastDcUpdateTime = 0;
    bool networkPaused = false;
    int32_t nextSleepTimeout = CONNECTION_BACKGROUND_KEEP_TIME;
    int64_t lastPauseTime = 0;
    int64_t lastMonotonicPauseTime = 0;
    int32_t lastSystemPauseTime = 0;
    ConnectionState connectionState = ConnectionStateConnecting;
    std::map<int32_t, std::vector<int32_t>> requestsByGuids;
    std::map<int32_t, int32_t> guidsByRequests;
    uint32_t deserializeDepth = 0;

    std::string proxyUser = "";
    std::string proxyPassword = "";
    std::string proxyAddress = "";
    std::string proxySecret = "";
    uint16_t proxyPort = 1080;
    int32_t lastPingProxyId = 2000000;

    pthread_t networkThread;
    pthread_mutex_t mutex;
    std::queue<std::function<void()>> pendingTasks;
    struct epoll_event *epollEvents;
    timespec timeSpec;
    timespec timeSpecMonotonic;
    int32_t timeDifference = 0;
    bool networkAvailable = true;
    uint8_t ipStrategy = USE_IPV4_ONLY;
    int epolFd;
    int eventFd;
    int *pipeFd = nullptr;

    requestsList waitingLoginRequests;
    requestsList requestsQueue;
    requestsList runningRequests;
    std::unordered_set<int32_t> tokensToBeCancelled;

    int32_t currentNetworkType = NETWORK_TYPE_WIFI;
    uint32_t currentVersion = 1;
    int32_t currentLayer = 34;
    int32_t currentApiId = 6;
    std::string currentDeviceModel;
    std::string currentSystemVersion;
    std::string currentAppVersion;
    std::string currentLangCode;
    std::string currentRegId;
    std::string certFingerprint;
    std::string installer;
    std::string package;
    int32_t currentDeviceTimezone = 0;
    std::string currentSystemLangCode;
    std::string currentConfigPath;
    std::string currentLogPath;
    int64_t currentUserId = 0;
    bool currentUserPremium = false;
    // The session waits for its SIM confirmation: foreign datacenters are not authorized meanwhile.
    bool simBindFrozen = false;
    bool registeredForInternalPush = false;
    bool pushConnectionEnabled = true;
    int32_t currentPerformanceClass = -1;

    NativeByteBuffer *sizeCalculator;

    ConnectiosManagerDelegate *delegate;

    EngineState *engine = nullptr;

    friend class EngineHost;
    friend class Datacenter;
    friend class Config;
    friend class FileLog;
};

#ifdef ANDROID
extern JavaVM *javaVm;
extern JNIEnv *jniEnv[MAX_ACCOUNT_COUNT];
extern jclass jclass_ByteBuffer;
extern jmethodID jclass_ByteBuffer_allocateDirect;
#endif

#endif
