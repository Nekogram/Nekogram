package org.telegram.schemetests.emit

import com.squareup.kotlinpoet.BOOLEAN
import com.squareup.kotlinpoet.BYTE
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.DOUBLE
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.INT
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.LIST
import com.squareup.kotlinpoet.LONG
import com.squareup.kotlinpoet.ParameterSpec
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.STRING
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.U_INT
import org.telegram.schemetests.plan.ModelClass
import org.telegram.schemetests.plan.ModelFile
import org.telegram.schemetests.tl.TlParam
import org.telegram.schemetests.tl.TlPrimitive
import org.telegram.schemetests.tl.TlType
import java.io.File

/**
 * Writes `TlGen_<Type>` sealed classes: one Kotlin data class per constructor that serializes
 * itself exactly as the scheme says. Fixtures fill them with random values for the tests.
 */
internal object ModelEmitter {

    fun emit(file: ModelFile, outputDir: File) {
        val sealedName = Names.modelType(file.type)
        val sealed = TypeSpec.classBuilder(sealedName)
            .addModifiers(KModifier.SEALED)
            .addSuperinterface(Names.TL_OBJECT)
        for (model in file.classes) {
            sealed.addType(dataClass(model, if (model.extendsSealedType) ClassName(Names.MODEL_PACKAGE, sealedName) else null))
        }
        FileSpec.builder(Names.MODEL_PACKAGE, sealedName)
            .addImport(Names.RUNTIME_PACKAGE, "TlGen_Object", "TlGen_Vector")
            .addType(sealed.build())
            .build()
            .writeTo(outputDir)
    }

    private fun dataClass(model: ModelClass, superclass: ClassName?): TypeSpec {
        val params = model.version.combinator.params
        val flags = FlagLayout(params)

        val builder = if (params.isEmpty()) {
            TypeSpec.objectBuilder(model.className)
        } else {
            TypeSpec.classBuilder(model.className)
        }
        builder.addModifiers(KModifier.DATA)
        flags.grouped.forEach { (bit, members) -> builder.addType(holderClass(bit, members)) }

        val magic = magicProperty(model.version.key.id)
        if (params.isEmpty()) {
            builder.addProperty(magic)
        } else {
            builder.addType(TypeSpec.companionObjectBuilder().addProperty(magic).build())
            builder.primaryConstructor(FunSpec.constructorBuilder().addParameters(constructorParameters(params, flags)).build())
        }

        properties(params, flags).forEach(builder::addProperty)
        params.filter { it.type is TlType.Flags }.forEach { builder.addProperty(flagsGetter(params, flags, it.name)) }

        if (model.usedAsBare) {
            builder.addFunction(
                FunSpec.builder("serializeToStream")
                    .addModifiers(KModifier.PUBLIC, KModifier.OVERRIDE)
                    .addParameter("stream", Names.OUTPUT)
                    .addStatement("stream.writeInt32(MAGIC.toInt())")
                    .addStatement("serializeParams(stream)")
                    .build()
            )
            builder.addFunction(
                FunSpec.builder("serializeParams")
                    .addModifiers(KModifier.PUBLIC)
                    .addParameter("stream", Names.OUTPUT)
                    .apply { paramWrites(params, flags).forEach { addStatement(it) } }
                    .build()
            )
        } else {
            builder.addFunction(
                FunSpec.builder("serializeToStream")
                    .addModifiers(KModifier.PUBLIC, KModifier.OVERRIDE)
                    .addParameter("stream", Names.OUTPUT)
                    .addStatement("stream.writeInt32(MAGIC.toInt())")
                    .apply { paramWrites(params, flags).forEach { addStatement(it) } }
                    .build()
            )
        }

        if (superclass != null) {
            builder.superclass(superclass)
        } else {
            builder.addSuperinterface(Names.TL_OBJECT)
        }
        return builder.build()
    }

    // ---- fields ----

    /** Params stored as they are: not inside a holder, and not a `true` derived from its paired value. */
    private fun plainParams(params: List<TlParam>, flags: FlagLayout) = params.filter {
        val bit = FlagBit.of(it)
        bit !in flags.grouped && !(bit in flags.trueWithValue && it.type is TlType.FlagTrue)
    }

    private fun constructorParameters(params: List<TlParam>, flags: FlagLayout): List<ParameterSpec> {
        return plainParams(params, flags).mapNotNull { param -> kotlinType(param.type)?.let { ParameterSpec(param.fieldName, it) } } +
            flags.grouped.keys.map { ParameterSpec(it.holderField, it.holderType) }
    }

    private fun properties(params: List<TlParam>, flags: FlagLayout): List<PropertySpec> {
        val plain = plainParams(params, flags).mapNotNull { param ->
            kotlinType(param.type)?.let { PropertySpec.builder(param.fieldName, it).initializer(param.fieldName).build() }
        }
        val holders = flags.grouped.keys.map {
            PropertySpec.builder(it.holderField, it.holderType).initializer(it.holderField).build()
        }
        val derivedFromValue = flags.trueWithValue.values.map { members ->
            val flag = members.first { it.type is TlType.FlagTrue }
            val value = members.first { it.type !is TlType.FlagTrue }
            PropertySpec.builder(flag.fieldName, BOOLEAN).initializer("${value.fieldName} != null").build()
        }
        val derivedFromHolder = params.filter { it.type is TlType.FlagTrue && FlagBit.of(it) in flags.grouped }.map {
            PropertySpec.builder(it.fieldName, BOOLEAN).initializer("${FlagBit.of(it)!!.holderField} != null").build()
        }
        return plain + holders + derivedFromValue + derivedFromHolder
    }

    /** `flags` computed from which optional fields are set. */
    private fun flagsGetter(params: List<TlParam>, flags: FlagLayout, flagsField: String): PropertySpec {
        val statements = LinkedHashMap<FlagBit, String>()
        for (param in params) {
            val bit = FlagBit.of(param) ?: continue
            if (bit.flags != flagsField || bit in statements) continue

            val mask = "${1U shl bit.bit}U"
            val shared = flags.shared[bit]
            statements[bit] = if (shared != null) {
                val trueFlags = shared.filter { it.type is TlType.FlagTrue }
                if (trueFlags.size == 1) {
                    "if (${local(trueFlags.single().fieldName)}) result = result or $mask"
                } else {
                    "if (${local(bit.holderField)} != null) result = result or $mask"
                }
            } else when (param.type) {
                is TlType.FlagOptional -> "if (${local(param.fieldName)} != null) result = result or $mask"
                is TlType.FlagTrue -> "if (${local(param.fieldName)}) result = result or $mask"
                else -> continue
            }
        }
        val code = buildString {
            appendLine("var result = 0U")
            statements.entries.sortedBy { it.key.bit }.forEach { appendLine(it.value) }
            appendLine("return result")
        }
        return PropertySpec.builder(flagsField, U_INT)
            .addModifiers(KModifier.INTERNAL)
            .getter(FunSpec.getterBuilder().addCode(code).build())
            .build()
    }

    // the getter's local `result` shadows a param with the same name (messages.botWidgetQueryAnswer)
    private fun local(name: String) = if (name == "result") "this.$name" else name

    /** Several params behind one flag bit: one nullable holder carries them all. */
    private fun holderClass(bit: FlagBit, members: List<TlParam>): TypeSpec {
        val stored = members.filter { it.type !is TlType.FlagTrue }
        return TypeSpec.classBuilder(bit.holderClass)
            .addModifiers(KModifier.DATA)
            .primaryConstructor(
                FunSpec.constructorBuilder()
                    .addParameters(stored.map { ParameterSpec(it.fieldName, kotlinType(it.type)!!.copy(nullable = false)) })
                    .build()
            )
            .addProperties(stored.map {
                PropertySpec.builder(it.fieldName, kotlinType(it.type)!!.copy(nullable = false)).initializer(it.fieldName).build()
            })
            .build()
    }

    private fun magicProperty(id: UInt): PropertySpec {
        return PropertySpec.builder("MAGIC", U_INT)
            .addModifiers(KModifier.CONST)
            .initializer("0x%08XU".format(id.toLong() and 0xFFFFFFFF))
            .build()
    }

    // ---- serialization ----

    private fun paramWrites(params: List<TlParam>, flags: FlagLayout): List<String> = params.mapNotNull { param ->
        val bit = FlagBit.of(param)
        when {
            param.type is TlType.FlagTrue -> null
            bit in flags.grouped -> {
                val inner = (param.type as TlType.FlagOptional).type
                "${bit!!.holderField}?.let { ${write("it.${param.fieldName}", inner)} }"
            }
            else -> write(param.fieldName, param.type)
        }
    }

    private fun write(value: String, type: TlType): String? = when (type) {
        is TlType.Primitive -> when (type.primitive) {
            TlPrimitive.INT -> "stream.writeInt32($value)"
            TlPrimitive.LONG -> "stream.writeInt64($value)"
            TlPrimitive.DOUBLE -> "stream.writeDouble($value)"
            TlPrimitive.STRING -> "stream.writeString($value)"
            TlPrimitive.BYTES -> "stream.writeByteArray($value.toByteArray())"
            TlPrimitive.INT256 -> "stream.writeBytes($value.toByteArray())"
        }
        is TlType.Object -> when {
            type.name == "Bool" -> "stream.writeBool($value)"
            type.bareConstructor != null -> "$value.serializeParams(stream)"
            else -> "$value.serializeToStream(stream)"
        }
        is TlType.Vector -> writeVector(value, type.element)
        is TlType.FlagOptional -> {
            val inner = type.type
            if (inner is TlType.Object && inner.name != "Bool") write("$value?", inner) else "$value?.let { ${write("it", inner)} }"
        }
        is TlType.FlagTrue -> null
        TlType.Flags -> "stream.writeInt32($value.toInt())"
        TlType.Generic -> "// unknown type for $value"
    }

    private fun writeVector(value: String, element: TlType.Value): String = when (element) {
        is TlType.Object -> {
            if (element.bareConstructor != null) throw NotImplementedError("vector of bare ${element.bareConstructor}")
            "TlGen_Vector.serialize(stream, $value)"
        }
        is TlType.Primitive -> when (element.primitive) {
            TlPrimitive.INT -> "TlGen_Vector.serializeInt(stream, $value)"
            TlPrimitive.LONG -> "TlGen_Vector.serializeLong(stream, $value)"
            TlPrimitive.DOUBLE -> "TlGen_Vector.serializeDouble(stream, $value)"
            TlPrimitive.STRING -> "TlGen_Vector.serializeString(stream, $value)"
            TlPrimitive.BYTES -> "TlGen_Vector.serializeBytes(stream, $value)"
            TlPrimitive.INT256 -> throw NotImplementedError("vector of int256")
        }
        else -> throw NotImplementedError("vector of $element")
    }

    // ---- types ----

    private fun kotlinType(type: TlType): TypeName? = when (type) {
        is TlType.Primitive -> when (type.primitive) {
            TlPrimitive.INT -> INT
            TlPrimitive.LONG -> LONG
            TlPrimitive.DOUBLE -> DOUBLE
            TlPrimitive.STRING -> STRING
            TlPrimitive.BYTES, TlPrimitive.INT256 -> LIST.parameterizedBy(BYTE)
        }
        is TlType.Vector -> kotlinType(type.element)?.let { LIST.parameterizedBy(it) }
        is TlType.Object -> when {
            type.name == "Bool" -> BOOLEAN
            type.bareConstructor != null -> Names.modelClass(type.name, Names.constructorClassName(type.bareConstructor))
            else -> ClassName(Names.MODEL_PACKAGE, Names.modelType(type.name))
        }
        is TlType.FlagOptional -> kotlinType(type.type)!!.copy(nullable = true)
        is TlType.FlagTrue -> BOOLEAN
        TlType.Generic -> Names.TL_OBJECT
        TlType.Flags -> null
    }

    private val TlParam.fieldName get() = name.replace('.', '_')

    /** One bit of one flags field. */
    private data class FlagBit(val flags: String, val bit: Int) {
        val holderClass get() = "Multi${flags}_$bit"
        val holderField get() = "multi${flags}_$bit"
        val holderType get() = ClassName("", holderClass).copy(nullable = true)

        companion object {
            fun of(param: TlParam): FlagBit? = when (val type = param.type) {
                is TlType.FlagTrue -> FlagBit(type.flags, type.bit)
                is TlType.FlagOptional -> FlagBit(type.flags, type.bit)
                else -> null
            }
        }
    }

    private class FlagLayout(params: List<TlParam>) {
        /** Bits used by more than one param. */
        val shared: Map<FlagBit, List<TlParam>> = params
            .filter { FlagBit.of(it) != null }
            .groupBy { FlagBit.of(it)!! }
            .filterValues { it.size > 1 }

        /** A `true` paired with exactly one value: the bool is derived from that value being set. */
        val trueWithValue: Map<FlagBit, List<TlParam>> = shared.filterValues { members ->
            members.size == 2 && members.count { it.type is TlType.FlagTrue } == 1
        }

        /** Other shared bits: their params live in one nullable holder. */
        val grouped: Map<FlagBit, List<TlParam>> = shared.filterKeys { it !in trueWithValue }
    }
}
