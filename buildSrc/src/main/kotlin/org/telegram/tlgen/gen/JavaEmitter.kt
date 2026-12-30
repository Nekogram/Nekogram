package org.telegram.tlgen.gen

import org.telegram.tlgen.model.ClassKind
import org.telegram.tlgen.model.ClassSpec
import org.telegram.tlgen.model.DeserializerSpec
import org.telegram.tlgen.model.EnumSpec
import org.telegram.tlgen.model.FlagRef
import org.telegram.tlgen.model.ParamKind
import org.telegram.tlgen.model.ParamSpec
import org.telegram.tlgen.model.Prim
import org.telegram.tlgen.model.ResponseSpec
import org.telegram.tlgen.model.VecItem

/** Emits Java source of a class. */
class JavaEmitter {

    fun emit(spec: ClassSpec): String {
        val sb = StringBuilder()
        val i = INDENT

        val abstractMod = if (spec.kind == ClassKind.ABSTRACT) "abstract " else ""
        val finalMod = if (spec.isFinal) "final " else ""
        val typeParam = if (spec.response is ResponseSpec.OfQuery) "<T extends TLObject>" else ""
        if (spec.keep) sb.append("@Keep\n")
        sb.append("${if (spec.isPublic) "public " else ""}${abstractMod}${finalMod}class ${spec.name}$typeParam extends ${spec.superType} {\n")

        val sections = mutableListOf<List<String>>()

        if (spec.magic != null) {
            sections.add(listOf("${i}public static final int constructor = ${magicLiteral(spec.magic)};"))
        }
        if (spec.fields.isNotEmpty()) {
            sections.add(spec.fields.map { f ->
                "$i${if (!f.isPrivate) "public " else if (spec.upgrades.isEmpty()) "private " else ""}${f.javaType} ${f.name}" + (f.init?.let { " = $it" } ?: "") + ";"
            })
        }
        if (spec.inheritedInits.isNotEmpty()) {
            sections.add(listOf("$i{") + spec.inheritedInits.map { "$i$INDENT${it.name} = ${it.init};" } + "$i}")
        }
        spec.deserializer?.let { d -> sections.addAll(deserializer(spec, d, i)) }
        val ov = listOf("$i@Override")
        if (spec.tlName != null && spec.magic != null) {
            sections.add(ov + listOf("${i}public String getName() {", "$i${INDENT}return \"${spec.tlName}\";", "$i}"))
        }
        spec.response?.let { r -> sections.add(ov + response(r, i)) }
        if (spec.read) {
            sections.add(ov + listOf("${i}public void readParams(InputSerializedData stream, boolean exception) {") +
                readBody(spec, i + INDENT) + listOf("$i}"))
        }
        if (spec.write) {
            sections.add(ov + listOf("${i}public void serializeToStream(OutputSerializedData stream) {") +
                writeBody(spec, i + INDENT) + listOf("$i}"))
        }
        val buffers = spec.fields.filter { it.javaType == Prim.BUFFER.javaType }
        if (buffers.isNotEmpty()) {
            sections.add(ov + listOf("${i}public void freeResources() {") +
                freeBody(buffers.map { it.name }, i + INDENT) + listOf("$i}"))
        }

        sections.forEachIndexed { index, lines ->
            if (index > 0) sb.append("\n")
            lines.forEach { sb.append(it).append("\n") }
        }
        sb.append("}\n")
        return sb.toString()
    }

    fun emit(spec: EnumSpec): String {
        val n = spec.name
        val i = INDENT
        val out = mutableListOf("public enum $n implements TLEnum {")
        spec.constants.forEachIndexed { index, c -> out.add("$i${c.name}(${magicLiteral(c.magic)})" + if (index < spec.constants.lastIndex) "," else ";") }
        out += listOf(
            "",
            "${i}private final int constructor;",
            "",
            "$i$n(int constructor) {",
            "$i${INDENT}this.constructor = constructor;",
            "$i}",
            "",
            "${i}public static $n TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {",
            "$i${INDENT}final $n result = fromConstructor(constructor);",
            "$i${INDENT}if (result == null) {",
            "$i$INDENT${INDENT}TLParseException.doThrowOrLog(stream, \"${spec.tlName}\", constructor, exception);",
            "$i$INDENT}",
            "$i${INDENT}return result;",
            "$i}",
            "",
            "${i}private static $n fromConstructor(int constructor) {",
            "$i${INDENT}switch (constructor) {",
        )
        for (c in spec.constants) {
            out.add("$i$INDENT${INDENT}case ${magicLiteral(c.magic)}:")
            out.add("$i$INDENT$INDENT${INDENT}return ${c.name};")
        }
        out += listOf(
            "$i$INDENT}",
            "$i${INDENT}return null;",
            "$i}",
            "",
            "$i@Override",
            "${i}public void serializeToStream(OutputSerializedData stream) {",
            "$i${INDENT}stream.writeInt32(constructor);",
            "$i}",
            "}",
        )
        return out.joinToString("\n", postfix = "\n")
    }

    private fun response(r: ResponseSpec, i: String): List<String> {
        val args = "InputSerializedData stream, int constructor, boolean exception"
        val type = r.javaType
        val call = when (r) {
            is ResponseSpec.Obj -> "$type.TLdeserialize(stream, constructor, exception)"
            is ResponseSpec.Enum -> "TLEnumObject.TLdeserialize(stream, constructor, exception, ${r.item}::TLdeserialize)"
            is ResponseSpec.Vec -> "Vector.TLDeserialize(stream, constructor, exception, ${r.item}::TLdeserialize)"
            is ResponseSpec.VecPrimitive -> "Vector.TLDeserialize${r.suffix}(stream, constructor, exception)"
            is ResponseSpec.OfQuery -> "${r.field}.deserializeResponseT(stream, constructor, exception)"
        }
        return listOf("${i}public $type deserializeResponseT($args) {", "$i${INDENT}return $call;", "$i}")
    }

    private fun deserializer(spec: ClassSpec, d: DeserializerSpec, i: String): List<List<String>> {
        val n = spec.name
        // for the log of an unknown id; R8 renames the classes, so they pass the name of the scheme
        val logName = "\"${spec.tlName}\""
        val head = "${i}public static $n TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {"
        return when (d) {
            DeserializerSpec.Single -> listOf(listOf(
                head,
                "$i${INDENT}final $n result = $n.constructor != constructor ? null : new $n();",
                "$i${INDENT}return TLdeserialize($logName, result, stream, constructor, exception);",
                "$i}",
            ))
            is DeserializerSpec.Parent -> {
                val from = mutableListOf("${i}private static $n fromConstructor(int constructor) {", "$i${INDENT}switch (constructor) {")
                for (c in d.cases) {
                    from.add("$i$INDENT${INDENT}case $c.constructor:")
                    from.add("$i$INDENT$INDENT${INDENT}return new $c();")
                }
                from.add("$i${INDENT}}")
                from.add("$i${INDENT}return null;")
                from.add("$i}")
                listOf(listOf(
                    head,
                    "$i${INDENT}return TLdeserialize($logName, fromConstructor(constructor), stream, constructor, exception);",
                    "$i}",
                ), from)
            }
        }
    }

    private fun readBody(spec: ClassSpec, i: String): List<String> {
        val out = mutableListOf<String>()
        val trueFlags = spec.params.filter { it.kind == ParamKind.True }
        forEachGroup(spec.params.filter { it.kind != ParamKind.True }) { flag, group ->
            val ind = if (flag != null) "$i$INDENT" else i
            if (flag != null) out.add("${i}if (${hasFlag(flag)}) {")
            for (p in group) {
                out.add(if (p.isDropped) "$ind${readExpr(p)};" else "$ind${field(p.javaName, READ_PARAMS)} = ${readExpr(p)};")
                if (p.kind == ParamKind.Flags) {
                    val cleared = bits(spec.clearedBits, p.javaName)
                    if (cleared.isNotEmpty()) {
                        out.add("$ind${field(p.javaName, READ_PARAMS)} &= ~${cleared.singleOrNull() ?: cleared.joinToString(" | ", "(", ")")};")
                    }
                    val set = bits(spec.setBits, p.javaName)
                    if (set.isNotEmpty()) {
                        out.add("$ind${field(p.javaName, READ_PARAMS)} |= ${set.joinToString(" | ")};")
                    }
                    trueFlags.filter { it.flag!!.field == p.javaName }.forEach { tf ->
                        out.add("$ind${field(tf.javaName, READ_PARAMS)} = ${hasFlag(tf.flag!!)};")
                    }
                }
            }
            if (flag in spec.droppedBits && group.last() === spec.params.last { it.flag == flag }) {
                out.add("$ind${flag!!.field} &= ~${flagConst(flag.bit)};")
            }
            if (flag != null) out.add("$i}")
        }
        return out
    }

    private fun bits(all: List<FlagRef>, field: String) = all.filter { it.field == field }.map { it.bit }.sorted().map { flagConst(it) }

    private fun writeBody(spec: ClassSpec, i: String): List<String> {
        val out = mutableListOf<String>()
        out.add("${i}stream.writeInt32(constructor);")
        forEachGroup(spec.params.filter { it.kind != ParamKind.True }) { flag, group ->
            val ind = if (flag != null) "$i$INDENT" else i
            if (flag != null) out.add("${i}if (${hasFlag(flag)}) {")
            for (p in group) {
                if (p.kind == ParamKind.Flags) {
                    spec.autoFlags.filter { it.flag.field == p.javaName }.forEach { af ->
                        out.add("$ind${af.flag.field} = setFlag(${af.flag.field}, ${flagConst(af.flag.bit)}, ${af.condition});")
                    }
                }
                out.add(ind + writeStmt(p))
            }
            if (flag != null) out.add("$i}")
        }
        return out
    }

    /** Native buffers are pooled: the object returns its own ones when the request is written or the response is handled. */
    private fun freeBody(buffers: List<String>, i: String): List<String> =
        listOf("${i}if (disableFree) {", "$i${INDENT}return;", "$i}") + buffers.flatMap { b ->
            listOf("${i}if ($b != null) {", "$i$INDENT$b.reuse();", "$i$INDENT$b = null;", "$i}")
        }

    /** Groups consecutive params guarded by the same flag bit. */
    private fun forEachGroup(params: List<ParamSpec>, block: (FlagRef?, List<ParamSpec>) -> Unit) {
        var idx = 0
        while (idx < params.size) {
            val flag = params[idx].flag
            var end = idx + 1
            if (flag != null) {
                while (end < params.size && params[end].flag == flag) end++
            }
            block(flag, params.subList(idx, end))
            idx = end
        }
    }

    private fun readExpr(p: ParamSpec): String = readValue(p).let { value -> p.convert?.let { "${it.name}($value)" } ?: value }

    private fun readValue(p: ParamSpec): String = when (val k = p.kind) {
        ParamKind.Flags -> "stream.readInt32(exception)"
        ParamKind.True -> error("true flag")
        is ParamKind.Primitive -> if (k.prim == Prim.INT256) "stream.${k.prim.read}(32, exception)" else "stream.${k.prim.read}(exception)"
        is ParamKind.Obj -> "${k.javaType}.TLdeserialize(stream, stream.readInt32(exception), exception)"
        is ParamKind.Vec -> when (val item = k.item) {
            is VecItem.Primitive -> "Vector.deserialize${item.kind.suffix}(stream, exception)"
            VecItem.IntAsLong -> "VectorLegacy.deserialize_IntAsLong(stream, exception)"
            is VecItem.Obj -> "Vector.deserialize${if (item.isEnum) "Enum" else ""}(stream, ${item.javaType}::TLdeserialize, exception)"
        }
    }

    private fun writeStmt(p: ParamSpec): String = when (val k = p.kind) {
        ParamKind.Flags -> "stream.writeInt32(${field(p.javaName, WRITE_PARAMS)});"
        ParamKind.True -> error("true flag")
        is ParamKind.Primitive -> "stream.${k.prim.write}(${field(p.javaName, WRITE_PARAMS)});"
        is ParamKind.Obj -> "${field(p.javaName, WRITE_PARAMS)}.serializeToStream(stream);"
        is ParamKind.Vec -> when (val item = k.item) {
            is VecItem.Primitive -> "Vector.serialize${item.kind.suffix}(stream, ${field(p.javaName, WRITE_PARAMS)});"
            VecItem.IntAsLong -> error("an old id is never written")
            is VecItem.Obj -> "Vector.serialize${if (item.isEnum) "Enum" else ""}(stream, ${field(p.javaName, WRITE_PARAMS)});"
        }
    }

    companion object {
        const val INDENT = "    "
        private val READ_PARAMS = setOf("stream", "exception")
        private val WRITE_PARAMS = setOf("stream")

        /** A field whose name is also a parameter of the method is written as `this.name`. */
        private fun field(name: String, methodParams: Set<String>) = if (name in methodParams) "this.$name" else name

        fun hasFlag(f: FlagRef) = "hasFlag(${f.field}, ${flagConst(f.bit)})"
        fun flagConst(bit: Int) = "FLAG_$bit"
        fun magicLiteral(magic: UInt) = "0x" + magic.toString(16)
    }
}
