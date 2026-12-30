#include "PrismaEngine.h"

#include <limits>
#include <set>
#include <stdexcept>

namespace prisma_android {
namespace {

class GrammarReader {
public:
    explicit GrammarReader(std::string_view bytes) : bytes_(bytes) {}

    uint8_t readByte() {
        require(1);
        return static_cast<uint8_t>(bytes_[position_++]);
    }

    uint16_t readShort() {
        const uint16_t low = readByte();
        return static_cast<uint16_t>(low | (readByte() << 8));
    }

    std::string_view readString() {
        size_t length = readByte();
        if (length >= 254) {
            const size_t a = readByte();
            const size_t b = readByte();
            const size_t c = readByte();
            length = a | (b << 8) | (c << 16);
        }
        require(length);
        const auto value = bytes_.substr(position_, length);
        position_ += length;
        return value;
    }

    bool finished() const { return position_ == bytes_.size(); }

private:
    void require(size_t length) const {
        if (length > bytes_.size() - position_) {
            throw std::invalid_argument("Truncated grammars.dat");
        }
    }

    std::string_view bytes_;
    size_t position_ = 0;
};

// Java styles tokens by an ID into a name table that it reads once, so the table holds every name
// a token can have: the grammars' token names and the patterns' aliases. Called after the
// highlighter has loaded the same bytes, which checks their structure.
void collectNames(std::string_view bytes, std::set<std::string>& names) {
    GrammarReader reader(bytes);
    const size_t patternCount = reader.readShort();
    for (size_t i = 0; i < patternCount; ++i) {
        // "/source/flags,alias,inside"
        const auto pattern = reader.readString();
        const auto options = pattern.substr(pattern.rfind('/') + 1);
        const size_t firstComma = options.find(',');
        const size_t lastComma = options.rfind(',');
        if (firstComma != std::string_view::npos && lastComma > firstComma) {
            names.emplace(options.substr(firstComma + 1, lastComma - firstComma - 1));
        }
    }
    const size_t grammarCount = reader.readShort();
    for (size_t i = 0; i < grammarCount; ++i) {
        const size_t tokenCount = reader.readByte();
        for (size_t j = 0; j < tokenCount; ++j) {
            names.emplace(reader.readString());
            const size_t references = reader.readByte();
            for (size_t k = 0; k < references; ++k) reader.readShort();
        }
    }
}

struct Utf8Text {
    std::string bytes;
    std::vector<int32_t> offsets;

    int32_t endOffset(size_t byteOffset) const {
        // A byte-oriented regex can split a UTF-8 sequence. Keep spans on full
        // UTF-16 code points, including both halves of a surrogate pair.
        while (byteOffset < bytes.size() &&
               (static_cast<uint8_t>(bytes[byteOffset]) & 0xC0) == 0x80) {
            ++byteOffset;
        }
        return offsets.at(byteOffset);
    }
};

Utf8Text encodeUtf8(std::u16string_view text) {
    if (text.size() > static_cast<size_t>(std::numeric_limits<int32_t>::max())) {
        throw std::length_error("Text exceeds JNI range capacity");
    }
    Utf8Text result;
    result.bytes.reserve(text.size());
    result.offsets.reserve(text.size() + 1);
    for (size_t i = 0; i < text.size(); ++i) {
        const int32_t start = static_cast<int32_t>(i);
        uint32_t cp = text[i];
        if (cp >= 0xD800 && cp <= 0xDBFF && i + 1 < text.size() && text[i + 1] >= 0xDC00 &&
            text[i + 1] <= 0xDFFF) {
            cp = 0x10000 + ((cp - 0xD800) << 10) + (text[++i] - 0xDC00);
        } else if (cp >= 0xD800 && cp <= 0xDFFF) {
            cp = 0xFFFD;
        }
        const auto append = [&](uint8_t byte) {
            result.bytes.push_back(static_cast<char>(byte));
            result.offsets.push_back(start);
        };
        if (cp < 0x80) {
            append(static_cast<uint8_t>(cp));
        } else if (cp < 0x800) {
            append(static_cast<uint8_t>(0xC0 | (cp >> 6)));
            append(static_cast<uint8_t>(0x80 | (cp & 0x3F)));
        } else if (cp < 0x10000) {
            append(static_cast<uint8_t>(0xE0 | (cp >> 12)));
            append(static_cast<uint8_t>(0x80 | ((cp >> 6) & 0x3F)));
            append(static_cast<uint8_t>(0x80 | (cp & 0x3F)));
        } else {
            append(static_cast<uint8_t>(0xF0 | (cp >> 18)));
            append(static_cast<uint8_t>(0x80 | ((cp >> 12) & 0x3F)));
            append(static_cast<uint8_t>(0x80 | ((cp >> 6) & 0x3F)));
            append(static_cast<uint8_t>(0x80 | (cp & 0x3F)));
        }
    }
    result.offsets.push_back(static_cast<int32_t>(text.size()));
    return result;
}

class Tokens {
public:
    explicit Tokens(prisma_tokens* tokens) : tokens_(tokens) {}
    ~Tokens() { prisma_tokens_free(tokens_); }

    Tokens(const Tokens&) = delete;
    Tokens& operator=(const Tokens&) = delete;

    size_t size() const { return prisma_tokens_count(tokens_); }
    const prisma_token* data() const { return prisma_tokens_data(tokens_); }

private:
    prisma_tokens* tokens_;
};

std::string_view view(prisma_str value) {
    return value.length == 0 ? std::string_view() : std::string_view(value.data, value.length);
}

}  // namespace

Engine::Engine(std::string_view grammars) {
    highlighter_ = prisma_highlighter_new(reinterpret_cast<const uint8_t*>(grammars.data()),
                                          grammars.size());
    if (highlighter_ == nullptr) {
        throw std::invalid_argument("Invalid grammars.dat");
    }
    try {
        std::set<std::string> names;
        names.emplace("");
        collectNames(grammars, names);
        tokenNames_.assign(names.begin(), names.end());
        for (size_t i = 0; i < tokenNames_.size(); ++i) {
            tokenNameIds_.emplace(tokenNames_[i], static_cast<int32_t>(i));
        }
    } catch (...) {
        prisma_highlighter_free(highlighter_);
        throw;
    }
}

Engine::~Engine() { prisma_highlighter_free(highlighter_); }

int32_t Engine::nameId(prisma_str name) {
    if (name.length == 0) return 0;
    const auto known = tokenNameIdsByAddress_.find(name.data);
    if (known != tokenNameIdsByAddress_.end()) return known->second;
    // A name the table lacks (none should) gets no style rather than failing the text.
    const auto found = tokenNameIds_.find(std::string(view(name)));
    const int32_t id = found == tokenNameIds_.end() ? 0 : found->second;
    tokenNameIdsByAddress_.emplace(name.data, id);
    return id;
}

std::vector<int32_t> Engine::highlight(std::u16string_view text, std::u16string_view language) {
    std::vector<int32_t> result;
    if (text.empty() || language.empty()) return result;
    const auto source = encodeUtf8(text);
    auto languageUtf8 = encodeUtf8(language).bytes;
    for (char& c : languageUtf8) {
        if (c >= 'A' && c <= 'Z') c = static_cast<char>(c + ('a' - 'A'));
    }
    // The tokens' names point into the highlighter and their offsets into source.bytes.
    const Tokens tokens(prisma_tokenize(highlighter_, source.bytes.data(), source.bytes.size(),
                                        languageUtf8.data(), languageUtf8.size()));
    const prisma_token* list = tokens.data();
    const size_t count = tokens.size();

    // Open syntax tokens: the index of the first token after each one's descendants, and the
    // record its descendants take as their parent.
    struct Open {
        size_t end;
        int32_t record;
    };
    std::vector<Open> open;
    for (size_t i = 0; i < count; ++i) {
        while (!open.empty() && open.back().end <= i) open.pop_back();
        const prisma_token& token = list[i];
        if (token.start > source.bytes.size() ||
            token.length > source.bytes.size() - token.start || token.end <= i ||
            token.end > count || (!open.empty() && token.end > open.back().end)) {
            throw std::runtime_error("Invalid tokenizer range");
        }
        if (token.type.data == nullptr) continue;

        const int32_t parent = open.empty() ? -1 : open.back().record;
        // Rounding both boundaries up gives every full code point to the first byte fragment,
        // without overlapping sibling token ranges.
        const int32_t begin = source.endOffset(token.start);
        const int32_t end = source.endOffset(token.start + token.length);
        int32_t record = parent;
        if (begin < end) {
            if (result.size() > static_cast<size_t>(std::numeric_limits<int32_t>::max()) - 5) {
                throw std::length_error("Too many syntax tokens");
            }
            record = static_cast<int32_t>(result.size() / 5);
            result.insert(result.end(),
                          {begin, end, nameId(token.type), nameId(token.alias), parent});
        }
        open.push_back({token.end, record});
    }
    return result;
}

std::vector<std::string> Engine::languages() const {
    // File extensions (rs, h, ...) have no display name: the highlighter leaves them out, as they
    // only resolve a diff's file names.
    const size_t count = prisma_language_count(highlighter_);
    std::vector<std::string> result;
    result.reserve(count);
    for (size_t i = 0; i < count; ++i) {
        prisma_language language{};
        prisma_language_at(highlighter_, i, &language);
        result.emplace_back(view(language.name));
    }
    return result;
}

}  // namespace prisma_android
