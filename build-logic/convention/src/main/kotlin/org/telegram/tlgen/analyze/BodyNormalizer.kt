package org.telegram.tlgen.analyze

import com.github.javaparser.ast.expr.AssignExpr
import com.github.javaparser.ast.expr.BinaryExpr
import com.github.javaparser.ast.expr.ConditionalExpr
import com.github.javaparser.ast.expr.EnclosedExpr
import com.github.javaparser.ast.expr.Expression
import com.github.javaparser.ast.expr.FieldAccessExpr
import com.github.javaparser.ast.expr.IntegerLiteralExpr
import com.github.javaparser.ast.expr.MethodCallExpr
import com.github.javaparser.ast.expr.MethodReferenceExpr
import com.github.javaparser.ast.expr.NameExpr
import com.github.javaparser.ast.expr.UnaryExpr
import com.github.javaparser.ast.stmt.BlockStmt
import com.github.javaparser.ast.stmt.ExpressionStmt
import com.github.javaparser.ast.stmt.IfStmt
import com.github.javaparser.ast.stmt.Statement

/**
 * Reduces readParams / serializeToStream bodies to a list of semantic operations, so that hand-written code and
 * generated code can be compared regardless of cosmetics (FLAG_N vs numeric masks, setFlag vs ternary, type
 * qualification, braces, order of flag bookkeeping).
 *
 * Anything that is not a recognised scheme operation is kept as "custom: ..." and makes the comparison fail.
 */
/**
 * @param superReads whether a superclass of the class has its own readParams; if not, `super.readParams(...)` is
 *   the empty TLObject.readParams and is dropped
 * @param deserializerOwner maps a class (outer-qualified) to the class that declares the static TLdeserialize really
 *   called through it, so `TL_x.TLdeserialize` and `X.TLdeserialize` compare equal when they are the same method
 */
class BodyNormalizer(
    private val outer: String,
    private val superReads: Boolean = true,
    private val deserializerOwner: (String) -> String = { it },
) {

    private sealed class Op {
        data class Line(val text: String) : Op()
        data class If(val cond: String, val ops: MutableList<Op>) : Op()
    }

    fun read(body: BlockStmt?): List<String> {
        if (body == null) return emptyList()
        methodParams = setOf("stream", "exception")
        val ops = mutableListOf<Op>()
        val trueFlags = LinkedHashMap<String, MutableSet<String>>()
        val readFlags = mutableSetOf<String>()
        readBlock(body.statements, ops, trueFlags, readFlags, topLevel = true)
        val flat = flatten(mergeIfs(ops))
        // true flags are pure bookkeeping, attach them to the read of their flags word
        val result = mutableListOf<String>()
        for (line in flat) {
            result.add(line)
            val m = Regex("^(\\w+) = int32$").find(line)
            if (m != null) {
                trueFlags.remove(m.groupValues[1])?.let { set -> result.add("  trueflags ${m.groupValues[1]}: " + set.sorted().joinToString(", ")) }
            }
        }
        trueFlags.forEach { (f, set) -> result.add("custom: trueflags of unread $f: $set") }
        return result
    }

    private fun readBlock(stmts: List<Statement>, out: MutableList<Op>, trueFlags: MutableMap<String, MutableSet<String>>, readFlags: MutableSet<String>, topLevel: Boolean) {
        for (st in stmts) {
            when {
                !superReads && isSuperRead(st) -> {}
                st is BlockStmt -> readBlock(st.statements, out, trueFlags, readFlags, topLevel)
                st is IfStmt && !st.elseStmt.isPresent && flagTest(st.condition) != null -> {
                    val inner = mutableListOf<Op>()
                    readBlock(blockOf(st.thenStmt), inner, trueFlags, readFlags, topLevel = false)
                    out.add(Op.If(flagTest(st.condition)!!, inner))
                }
                st is ExpressionStmt && st.expression is AssignExpr && (st.expression as AssignExpr).operator == AssignExpr.Operator.ASSIGN -> {
                    val a = st.expression as AssignExpr
                    val target = targetName(a.target)
                    val tf = flagTest(a.value)
                    if (target != null && tf != null && topLevel) {
                        trueFlags.getOrPut(tf.substringBefore('.')) { sortedSetOf() }.add("$target<-$tf")
                    } else if (target != null) {
                        val v = readExpr(a.value)
                        if (v == "int32") readFlags.add(target)
                        out.add(Op.Line("$target = $v"))
                    } else {
                        out.add(Op.Line("custom: $st"))
                    }
                }
                else -> out.add(Op.Line("custom: " + st.toString().replace(Regex("\\s+"), " ")))
            }
        }
    }

    fun write(body: BlockStmt?): List<String> {
        if (body == null) return emptyList()
        methodParams = setOf("stream")
        val ops = mutableListOf<Op>()
        val pending = LinkedHashMap<String, MutableSet<String>>()
        writeBlock(body.statements, ops, pending, topLevel = true)
        val result = flatten(mergeIfs(ops)).toMutableList()
        pending.forEach { (f, set) -> if (set.isNotEmpty()) result.add("custom: flags $f set after write: $set") }
        return result
    }

    private fun writeBlock(stmts: List<Statement>, out: MutableList<Op>, pending: MutableMap<String, MutableSet<String>>, topLevel: Boolean) {
        for (st in stmts) {
            when {
                st is BlockStmt -> writeBlock(st.statements, out, pending, topLevel)
                st is IfStmt && !st.elseStmt.isPresent && flagTest(st.condition) != null -> {
                    val inner = mutableListOf<Op>()
                    writeBlock(blockOf(st.thenStmt), inner, pending, topLevel = false)
                    out.add(Op.If(flagTest(st.condition)!!, inner))
                }
                st is ExpressionStmt -> {
                    val e = st.expression
                    val setFlag = if (topLevel) setFlagOf(e) else null
                    if (setFlag != null) {
                        pending.getOrPut(setFlag.first) { sortedSetOf() }.add(setFlag.second)
                        continue
                    }
                    val w = writeExpr(e)
                    if (w != null) {
                        val m = Regex("^write int32 (\\w+)$").find(w)
                        val flagsSet = m?.let { pending.remove(it.groupValues[1]) }
                        if (flagsSet != null) {
                            out.add(Op.Line("$w {" + flagsSet.joinToString("; ") + "}"))
                        } else {
                            out.add(Op.Line(w))
                        }
                    } else {
                        out.add(Op.Line("custom: " + st.toString().replace(Regex("\\s+"), " ")))
                    }
                }
                else -> out.add(Op.Line("custom: " + st.toString().replace(Regex("\\s+"), " ")))
            }
        }
    }

    private fun isSuperRead(st: Statement): Boolean {
        val e = (st as? ExpressionStmt)?.expression as? MethodCallExpr ?: return false
        return e.nameAsString == "readParams" && e.scope.map { it.toString() == "super" }.orElse(false) &&
            e.arguments.map { it.toString() } == listOf("stream", "exception")
    }

    /** Returns (flagsField, "bit=condition") for setFlag-like assignments. */
    fun setFlagOf(e: Expression): Pair<String, String>? {
        if (methodParams.isEmpty()) methodParams = setOf("stream")
        if (e !is AssignExpr || e.operator != AssignExpr.Operator.ASSIGN) return null
        val target = targetName(e.target) ?: return null
        val v = unwrap(e.value)
        if (v is MethodCallExpr && v.nameAsString == "setFlag" && !v.scope.isPresent && v.arguments.size == 3) {
            if (targetName(v.arguments[0]) != target) return null
            val bit = maskBit(v.arguments[1]) ?: return null
            return target to "$bit=" + cond(v.arguments[2])
        }
        if (v is ConditionalExpr) {
            // f = c ? (f | M) : (f & ~M)
            val t = unwrap(v.thenExpr)
            val f = unwrap(v.elseExpr)
            if (t is BinaryExpr && t.operator == BinaryExpr.Operator.BINARY_OR && targetName(t.left) == target &&
                f is BinaryExpr && f.operator == BinaryExpr.Operator.BINARY_AND && targetName(f.left) == target) {
                val bit = maskBit(t.right) ?: return null
                val neg = unwrap(f.right)
                if (neg is UnaryExpr && neg.operator == UnaryExpr.Operator.BITWISE_COMPLEMENT && maskBit(neg.expression) == bit) {
                    return target to "$bit=" + cond(v.condition)
                }
            }
        }
        return null
    }

    private fun cond(e: Expression): String = unwrap(e).toString().replace(Regex("\\s+"), " ")

    private fun writeExpr(e: Expression): String? {
        if (e !is MethodCallExpr) return null
        val scope = e.scope.orElse(null)
        val name = e.nameAsString
        if (scope is NameExpr && scope.nameAsString == "stream" && e.arguments.size == 1) {
            val arg = e.arguments[0]
            if (name == "writeInt32" && arg is NameExpr && arg.nameAsString == "constructor") return "write constructor"
            val n = targetName(arg) ?: return null
            return when (name) {
                "writeInt32" -> "write int32 $n"
                "writeInt64" -> "write int64 $n"
                "writeDouble" -> "write double $n"
                "writeString" -> "write string $n"
                "writeByteArray" -> "write bytes $n"
                "writeByteBuffer" -> "write buffer $n"
                "writeBool" -> "write bool $n"
                else -> null
            }
        }
        if (name == "serializeToStream" && e.arguments.size == 1 && isStream(e.arguments[0]) && scope != null) {
            val n = targetName(scope) ?: return null
            return "write obj $n"
        }
        if (scope is NameExpr && scope.nameAsString == "Vector" && name == "serialize" && e.arguments.size == 3 && isStream(e.arguments[0])) {
            // Vector.serialize(stream, stream::writeInt32, list) is what serializeInt does
            val ref = e.arguments[1] as? MethodReferenceExpr ?: return null
            val n = targetName(e.arguments[2]) ?: return null
            if (ref.scope.toString() != "stream") return null
            return when (ref.identifier) {
                "writeInt32" -> "write vec Int $n"
                "writeInt64" -> "write vec Long $n"
                "writeString" -> "write vec String $n"
                "writeByteArray" -> "write vec ByteArray $n"
                else -> null
            }
        }
        if (scope is NameExpr && scope.nameAsString == "Vector" && e.arguments.size == 2 && isStream(e.arguments[0])) {
            val n = targetName(e.arguments[1]) ?: return null
            return when (name) {
                "serialize", "serializeEnum" -> "write vec $n"
                "serializeInt" -> "write vec Int $n"
                "serializeLong" -> "write vec Long $n"
                "serializeString" -> "write vec String $n"
                "serializeByteArray" -> "write vec ByteArray $n"
                else -> null
            }
        }
        return null
    }

    private fun readExpr(e0: Expression): String {
        val e = unwrap(e0)
        if (e is MethodCallExpr) {
            val scope = e.scope.orElse(null)
            val name = e.nameAsString
            if (scope is NameExpr && scope.nameAsString == "stream" && e.arguments.size == 1 && isException(e.arguments[0])) {
                when (name) {
                    "readInt32" -> return "int32"
                    "readInt64" -> return "int64"
                    "readDouble" -> return "double"
                    "readString" -> return "string"
                    "readByteArray" -> return "bytes"
                    "readByteBuffer" -> return "buffer"
                    "readBool" -> return "bool"
                }
            }
            if (name == "TLdeserialize" && scope != null) {
                val type = deserializerOwner(qualify(scope.toString()))
                if (e.arguments.size == 3 && isStream(e.arguments[0]) && isReadInt32(e.arguments[1]) && isException(e.arguments[2])) return "obj $type"
                if (e.arguments.size == 2 && isStream(e.arguments[0]) && isException(e.arguments[1])) return "obj $type"
            }
            if (scope is NameExpr && scope.nameAsString == "Vector") {
                if ((name == "deserialize" || name == "deserializeEnum") && e.arguments.size == 3 && isStream(e.arguments[0]) && isException(e.arguments[2])) {
                    val ref = e.arguments[1]
                    if (ref is MethodReferenceExpr && ref.identifier == "TLdeserialize") return "vec obj " + deserializerOwner(qualify(ref.scope.toString()))
                }
                if (e.arguments.size == 2 && isStream(e.arguments[0]) && isException(e.arguments[1])) {
                    when (name) {
                        "deserializeInt" -> return "vec Int"
                        "deserializeLong" -> return "vec Long"
                        "deserializeString" -> return "vec String"
                        "deserializeByteArray" -> return "vec ByteArray"
                    }
                }
            }
        }
        return "custom " + e.toString().replace(Regex("\\s+"), " ")
    }

    /** "flags.3" for hasFlag(flags, FLAG_3) / hasFlag(flags, 8) / (flags & 8) != 0. */
    fun flagTest(e0: Expression): String? {
        val e = unwrap(e0)
        if (e is MethodCallExpr && e.nameAsString == "hasFlag" && !e.scope.isPresent && e.arguments.size == 2) {
            val f = targetName(e.arguments[0]) ?: return null
            val bit = maskBit(e.arguments[1]) ?: return null
            return "$f.$bit"
        }
        if (e is BinaryExpr && (e.operator == BinaryExpr.Operator.NOT_EQUALS || e.operator == BinaryExpr.Operator.GREATER)) {
            val l = unwrap(e.left)
            val r = unwrap(e.right)
            if (r is IntegerLiteralExpr && r.asNumber().toLong() == 0L && l is BinaryExpr && l.operator == BinaryExpr.Operator.BINARY_AND) {
                val f = targetName(l.left) ?: return null
                val bit = maskBit(l.right) ?: return null
                if (e.operator == BinaryExpr.Operator.GREATER && bit == 31) return null
                return "$f.$bit"
            }
        }
        return null
    }

    /** Bit index of FLAG_N or of a power-of-two literal. */
    fun maskBit(e0: Expression): Int? {
        val e = unwrap(e0)
        if (e is NameExpr && e.nameAsString.startsWith("FLAG_")) return e.nameAsString.removePrefix("FLAG_").toIntOrNull()
        if (e is FieldAccessExpr && e.nameAsString.startsWith("FLAG_")) return e.nameAsString.removePrefix("FLAG_").toIntOrNull()
        if (e is IntegerLiteralExpr) {
            val v = e.asNumber().toLong() and 0xffffffffL
            if (v != 0L && (v and (v - 1)) == 0L) return java.lang.Long.numberOfTrailingZeros(v)
        }
        if (e is BinaryExpr && e.operator == BinaryExpr.Operator.LEFT_SHIFT) {
            val l = unwrap(e.left)
            val r = unwrap(e.right)
            if (l is IntegerLiteralExpr && l.asNumber().toLong() == 1L && r is IntegerLiteralExpr) return r.asNumber().toInt()
        }
        return null
    }

    /** Parameters of the method being normalized: a bare name among them is the parameter, not a field. */
    private var methodParams: Set<String> = emptySet()

    private fun targetName(e0: Expression): String? {
        val e = unwrap(e0)
        if (e is NameExpr) return e.nameAsString.takeIf { it !in methodParams }
        if (e is FieldAccessExpr && e.scope.toString() == "this") return e.nameAsString
        return null
    }

    private fun isStream(e: Expression) = e is NameExpr && e.nameAsString == "stream"
    private fun isException(e: Expression) = e is NameExpr && e.nameAsString == "exception"
    private fun isReadInt32(e: Expression) = e is MethodCallExpr && e.nameAsString == "readInt32" &&
        e.scope.map { isStream(it) }.orElse(false) && e.arguments.size == 1 && isException(e.arguments[0])

    private fun unwrap(e: Expression): Expression = if (e is EnclosedExpr) unwrap(e.inner) else e

    private fun blockOf(s: Statement): List<Statement> = if (s is BlockStmt) s.statements else listOf(s)

    /** "Peer" -> "TLRPC.Peer"; "TLRPC.Peer" stays; "org.telegram.tgnet.tl.TL_stories.StoryItem" -> "TL_stories.StoryItem". */
    fun qualify(type: String): String {
        val parts = type.split('.')
        return if (parts.size == 1) "$outer.$type" else parts.takeLast(2).joinToString(".")
    }

    private fun mergeIfs(ops: List<Op>): List<Op> {
        val out = mutableListOf<Op>()
        for (op in ops) {
            val last = out.lastOrNull()
            if (op is Op.If && last is Op.If && last.cond == op.cond) {
                last.ops.addAll(op.ops)
            } else if (op is Op.If) {
                out.add(Op.If(op.cond, mergeIfs(op.ops).toMutableList()))
            } else {
                out.add(op)
            }
        }
        return out
    }

    private fun flatten(ops: List<Op>, indent: String = ""): List<String> = ops.flatMap { op ->
        when (op) {
            is Op.Line -> listOf(indent + op.text)
            is Op.If -> listOf("${indent}if ${op.cond} {") + flatten(op.ops, "$indent  ") + listOf("$indent}")
        }
    }
}
