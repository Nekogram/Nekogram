package org.telegram.utils.json;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Parses JSON that comes from outside: pages, bots, other users, files, third-party servers. org.json recurses per
 * nesting level, so a deep enough text ends in a StackOverflowError, which a catch of Exception does not stop. The
 * nesting is checked before the parse and a text past the limit is a JSONException, as any other malformed one.
 */
public final class SafeJson {

    public static final int MAX_DEPTH = 512;

    private SafeJson() {}

    public static JSONObject parseObject(String json) throws JSONException {
        checkDepth(json);
        return new JSONObject(json);
    }

    public static JSONArray parseArray(String json) throws JSONException {
        checkDepth(json);
        return new JSONArray(json);
    }

    private static void checkDepth(String json) throws JSONException {
        if (json != null && nestsDeeper(json, MAX_DEPTH)) {
            throw new JSONException("JSON nests too deep");
        }
    }

    /**
     * Whether org.json would go deeper than {@code maxDepth} in this text. It reads more than JSON: '…' strings,
     * comments and unquoted literals, which may hold a quote. Tokens are split here exactly as JSONTokener splits
     * them, otherwise such a quote hides the brackets after it from the count.
     */
    public static boolean nestsDeeper(String json, int maxDepth) {
        final int length = json.length();
        int depth = 0;
        int i = 0;
        while (i < length) {
            final char c = json.charAt(i++);
            switch (c) {
                case '[':
                case '{':
                    if (++depth > maxDepth) return true;
                    break;
                case ']':
                case '}':
                    // the root value ends here, the parser reads no further
                    if (--depth <= 0) return false;
                    break;
                case '"':
                case '\'':
                    i = skipString(json, i, c);
                    break;
                case ':':
                case '=':
                    // "=>" is a separator too
                    if (i < length && json.charAt(i) == '>') i++;
                    break;
                case '#':
                    i = skipLine(json, i);
                    break;
                case '/':
                    if (i < length && json.charAt(i) == '/') {
                        i = skipLine(json, i + 1);
                    } else if (i < length && json.charAt(i) == '*') {
                        final int end = json.indexOf("*/", i + 1);
                        if (end < 0) return false;
                        i = end + 2;
                    }
                    break;
                default:
                    if (!endsLiteral(c)) {
                        while (i < length && !endsLiteral(json.charAt(i))) i++;
                    }
                    break;
            }
        }
        return false;
    }

    private static int skipString(String json, int i, char quote) {
        while (i < json.length()) {
            final char c = json.charAt(i++);
            if (c == quote) break;
            if (c == '\\') i++;
        }
        return i;
    }

    private static int skipLine(String json, int i) {
        while (i < json.length()) {
            final char c = json.charAt(i++);
            if (c == '\n' || c == '\r') break;
        }
        return i;
    }

    private static boolean endsLiteral(char c) {
        return c == '\r' || c == '\n' || "{}[]/\\:,=;# \t\f".indexOf(c) >= 0;
    }
}
