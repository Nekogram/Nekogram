/*
 * This is the source code of tgnet library v. 1.1
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2015-2018.
 */

#ifndef MTPROTOSCHEME_H
#define MTPROTOSCHEME_H

#include <vector>
#include <memory>
#include <map>
#include "TLObject.h"

class ByteArray;
class NativeByteBuffer;

class TLClassStore {

public:
    static TLObject *TLdeserialize(NativeByteBuffer *stream, uint32_t bytes, uint32_t constructor, int32_t instanceNum, bool &error);
};

class TL_api_request : public TLObject {

public:
    NativeByteBuffer *request = nullptr;
    uint32_t downloadSize = 0; // Local scheduling metadata; never serialized.

    ~TL_api_request();
    TLObject *deserializeResponse(NativeByteBuffer *stream, uint32_t bytes, int32_t instanceNum, bool &error);
    void serializeToStream(NativeByteBuffer *stream);
};

class TL_api_response : public TLObject {

public:
    std::unique_ptr<NativeByteBuffer> response;

    void readParamsEx(NativeByteBuffer *stream, uint32_t bytes, bool &error);
};

class RpcError : public TLObject {

public:
    int32_t error_code;
    std::string error_message;
    int64_t query_id;
};

class TL_rpc_error : public RpcError {

public:
    static const uint32_t constructor = 0x2144ca19;

    void readParams(NativeByteBuffer *stream, int32_t instanceNum, bool &error);
};

class TL_rpc_req_error : public RpcError {

public:
    static const uint32_t constructor = 0x7ae432f5;

    void readParams(NativeByteBuffer *stream, int32_t instanceNum, bool &error);
};

class TL_error : public TLObject {

public:
    static const uint32_t constructor = 0xc4b9f9bb;

    int32_t code;
    std::string text;

    void readParams(NativeByteBuffer *stream, int32_t instanceNum, bool &error);
};

class invokeWithGooglePlayIntegrity : public TLObject {

public:
    static const uint32_t constructor = 0x1df92984;

    std::string nonce;
    std::string token;
    std::unique_ptr<TLObject> query;

    void serializeToStream(NativeByteBuffer *stream);
};

class JSONValue : public TLObject {
};

class TL_jsonObjectValue : public TLObject {

public:
    static const uint32_t constructor = 0xc0de1bd9;

    std::string key;
    std::unique_ptr<JSONValue> value;

    void serializeToStream(NativeByteBuffer *stream);
};

class TL_jsonString : public JSONValue {

public:
    static const uint32_t constructor = 0xb71e767a;

    std::string value;

    void serializeToStream(NativeByteBuffer *stream);
};

class TL_jsonObject : public JSONValue {

public:
    static const uint32_t constructor = 0x99c1d49d;

    std::vector<std::unique_ptr<TL_jsonObjectValue>> value;

    void serializeToStream(NativeByteBuffer *stream);
};

class TL_jsonNumber : public JSONValue {

public:
    static const uint32_t constructor = 0x2be0dfa4;

    double value;

    void serializeToStream(NativeByteBuffer *stream);
};

class IpPort : public TLObject {

public:
    static IpPort *TLdeserialize(NativeByteBuffer *stream, uint32_t constructor, int32_t instanceNum, bool &error);
};

class TL_ipPort : public IpPort {

public:
    static const int32_t constructor = 0xd433ad73;

    std::string ipv4;
    uint32_t port;

    void readParams(NativeByteBuffer *stream, int32_t instanceNum, bool &error);
};

class TL_ipPortSecret : public IpPort {

public:
    static const int32_t constructor = 0x37982646;

    std::string ipv4;
    uint32_t port;
    std::unique_ptr<ByteArray> secret;

    void readParams(NativeByteBuffer *stream, int32_t instanceNum, bool &error);
};

class TL_accessPointRule : public TLObject {

public:
    static const int32_t constructor = 0x4679b65f;

    std::string phone_prefix_rules;
    uint32_t dc_id;
    std::vector<std::unique_ptr<IpPort>> ips;

    void readParams(NativeByteBuffer *stream, int32_t instanceNum, bool &error);
};

class TL_help_configSimple : public TLObject {

public:
    static const uint32_t constructor = 0x5a592a6c;

    int32_t date;
    int32_t expires;
    std::vector<std::unique_ptr<TL_accessPointRule>> rules;

    static TL_help_configSimple *TLdeserialize(NativeByteBuffer *stream, uint32_t constructor, int32_t instanceNum, bool &error);
    void readParams(NativeByteBuffer *stream, int32_t instanceNum, bool &error);
};

#endif
