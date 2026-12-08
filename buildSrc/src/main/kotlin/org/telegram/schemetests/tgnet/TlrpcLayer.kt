package org.telegram.schemetests.tgnet

/** Reads `TLRPC.LAYER`, the layer the app speaks. */
object TlrpcLayer {
    private val declaration = Regex("""\bstatic\s+final\s+int\s+LAYER\s*=\s*(\d+)\s*;""")

    fun parse(tlrpcSource: String): Int {
        val matches = declaration.findAll(tlrpcSource).toList()
        check(matches.size == 1) { "expected one `static final int LAYER = <number>;` in TLRPC.java, found ${matches.size}" }
        return matches.single().groupValues[1].toInt()
    }
}
