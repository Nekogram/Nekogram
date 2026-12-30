/*
 * This is the source code of tgnet library v. 1.1
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2015-2018.
 */

#ifndef REQUEST_H
#define REQUEST_H

#include <stdint.h>
#include <vector>
#include "Defines.h"

#ifdef ANDROID
#include <jni.h>
#endif

class TLObject;
class TL_error;

class Request {

public:
    Request(int32_t instance, int32_t token, ConnectionType type, uint32_t flags, uint32_t datacenter, onCompleteFunc completeFunc, onQuickAckFunc quickAckFunc, onWriteToSocketFunc writeToSocketFunc, onRequestClearFunc onClearFunc);
    ~Request();

    int64_t messageId = 0;
    uint32_t datacenterId = 0;
    int32_t requestToken = 0;
    uint32_t retryCount = 0;
    int32_t failedByFloodWait = 0;
    bool awaitingIntegrityCheck = false;
    bool awaitingCaptchaCheck = false;
    int32_t captchaCheckGeneration = 0;
    bool premiumFloodWait = false;
    ConnectionType connectionType;
    uint32_t requestFlags;
    bool completedSent = false;
    bool completed = false;
    bool cancelled = false;
    int32_t startTime = 0;
    int64_t startTimeMillis = 0;
    int32_t minStartTime = 0;
    int32_t instanceNum = 0;
    uint32_t serverFailureCount = 0;
    // The engine's id of the request while the engine carries it, and the session it went on.
    uint64_t engineRequestId = 0;
    uint64_t engineSession = 0;
    TLObject *rawRequest;
    std::unique_ptr<TLObject> rpcRequest;
    onCompleteFunc onCompleteRequestCallback;
    onQuickAckFunc onQuickAckCallback;
    onWriteToSocketFunc onWriteToSocketCallback;
    onRequestClearFunc onRequestClearCallback;

    void clear();
    void onComplete(TLObject *result, TL_error *error, int32_t networkType, int64_t responseTime, int64_t msg_id, int32_t dcId);
    void onQuickAck();
    void onWriteToSocket();
};

#endif
