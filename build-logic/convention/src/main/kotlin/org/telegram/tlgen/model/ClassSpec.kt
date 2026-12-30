package org.telegram.tlgen.model

/**
 * How a TL parameter is encoded on the wire and stored in Java.
 * [javaType] is the (outer-qualified) Java type of the field, e.g. "int", "TLRPC.Message", "ArrayList<TLRPC.Message>".
 */
sealed class ParamKind {
    abstract val javaType: String

    /** `#` flags word. */
    object Flags : ParamKind() { override val javaType = "int" }
    /** `flags.N?true`. */
    object True : ParamKind() { override val javaType = "boolean" }

    /** @param boxed the field has the wrapper class (`Long`), `null` if the param is absent */
    data class Primitive(val prim: Prim, val boxed: Boolean = false) : ParamKind() {
        override val javaType: String get() = if (boxed) prim.boxed!! else prim.javaType
        val isNullable: Boolean get() = boxed || prim.boxed == null
    }

    /** A boxed TL object; [javaType] is the class whose static TLdeserialize is used. */
    data class Obj(override val javaType: String) : ParamKind()

    data class Vec(val item: VecItem) : ParamKind() {
        override val javaType: String get() = "ArrayList<${item.javaType}>"
    }
}

/** @param boxed the wrapper class of a Java primitive, null if [javaType] is nullable itself */
enum class Prim(val javaType: String, val read: String, val write: String, val boxed: String? = null) {
    INT("int", "readInt32", "writeInt32", "Integer"),
    LONG("long", "readInt64", "writeInt64", "Long"),
    DOUBLE("double", "readDouble", "writeDouble", "Double"),
    STRING("String", "readString", "writeString"),
    BYTES("byte[]", "readByteArray", "writeByteArray"),
    BUFFER("NativeByteBuffer", "readByteBuffer", "writeByteBuffer"),
    BOOL("boolean", "readBool", "writeBool", "Boolean"),
    /** 32 raw bytes without a length. */
    INT256("byte[]", "readData", "writeBytes"),
}

sealed class VecItem {
    abstract val javaType: String

    data class Primitive(val kind: VecPrim) : VecItem() {
        override val javaType: String get() = kind.javaType
    }

    /** `Vector<int>` of an old id, the field is a vector of longs. It is only read. */
    object IntAsLong : VecItem() { override val javaType = "Long" }

    /** @param isEnum a TLEnum, not a TLObject */
    data class Obj(override val javaType: String, val isEnum: Boolean = false) : VecItem()
}

enum class VecPrim(val javaType: String, val suffix: String) {
    INT("Integer", "Int"),
    LONG("Long", "Long"),
    STRING("String", "String"),
    BYTES("byte[]", "ByteArray"),
}

data class FlagRef(val field: String, val bit: Int)

/** One TL parameter of a constructor or method. */
data class ParamSpec(
    val tlName: String,
    val javaName: String,
    val kind: ParamKind,
    val flag: FlagRef?,
    /** Only of an [UpgradeSpec]: the value that was read, [kind], is passed to this method, the field gets the result. */
    val convert: MethodRef? = null,
    /** Only of an [UpgradeSpec]: the param is read, there is no field for it. */
    val isDropped: Boolean = false,
)

/** A static method. [name] starts with its outer class, [import] is the full name of the latter. */
data class MethodRef(val name: String, val import: String)

/** A field declared by the class itself. */
data class FieldSpec(
    val name: String,
    val javaType: String,
    val init: String?,
    /** The flags word, unless it is `public flags`. */
    val isPrivate: Boolean = false,
)

enum class ClassKind {
    CONSTRUCTOR, METHOD, ABSTRACT,
    /** Non-abstract parent class without a constructor id. */
    BASE;

    val isParent: Boolean get() = this == ABSTRACT || this == BASE
}

sealed class DeserializerSpec {
    /** `final X result = X.constructor != constructor ? null : new X(); ...`. */
    object Single : DeserializerSpec()

    /** `TLdeserialize(X.class, fromConstructor(constructor), ...)` with a switch over [cases] (outer-qualified class names). */
    data class Parent(val cases: List<String>) : DeserializerSpec()
}

/**
 * An id of an old layer that is read by [name], a subclass of the actual constructor without a writer of its own.
 * [params] are encoded as in that layer, their fields are the ones of the actual class.
 * [clearedBits] guard the params that were added later. The app may have set them before the object was written with the old id, which has no
 * place for the params.
 * [setBits] guard the params that were required in that layer.
 * [droppedBits] guard only params without a field, they are cleared when the params are read.
 */
data class UpgradeSpec(
    val name: String,
    val magic: UInt,
    val params: List<ParamSpec>,
    val clearedBits: List<FlagRef>,
    val setBits: List<FlagRef>,
    val droppedBits: List<FlagRef>,
)

/** A hand-written subclass that reads an id of an old layer. [name] starts with its outer class, [import] is the full name of the latter. */
data class ExternalSpec(val name: String, val import: String)

/** Response of a method. */
sealed class ResponseSpec {
    /** `T` of `TLMethod<T>`. */
    abstract val javaType: String

    /** `extends TLMethod<T>`, `return T.TLdeserialize(stream, constructor, exception)`. */
    data class Obj(override val javaType: String) : ResponseSpec()

    /** An enum is not a TLObject: `extends TLMethod<TLEnumObject<T>>`, `return TLEnumObject.TLdeserialize(stream, constructor, exception, T::TLdeserialize)`. */
    data class Enum(val item: String) : ResponseSpec() {
        override val javaType get() = "TLEnumObject<$item>"
    }

    /** `extends TLMethod<Vector<T>>`, `return Vector.TLDeserialize(stream, constructor, exception, T::TLdeserialize)`. */
    data class Vec(val item: String) : ResponseSpec() {
        override val javaType get() = "Vector<$item>"
    }

    /** `Vector<int|long|string>`: `return Vector.TLDeserializeInt|Long|String(...)`. */
    data class VecPrimitive(val suffix: String) : ResponseSpec() {
        override val javaType get() = if (suffix == "String") "Vector.Strings" else "Vector<Vector.$suffix>"
    }

    /** `X` of a generic method (`invokeWithLayer`): the response of the wrapped request in [field], `T` is a parameter of the class. */
    data class OfQuery(val field: String) : ResponseSpec() {
        override val javaType get() = "T"
    }
}

/**
 * Everything the generator needs to emit one Java class.
 * Types are qualified by their outer class ("TLRPC.Message").
 */
data class ClassSpec(
    val name: String,
    val kind: ClassKind,
    /** Super type, outer-qualified: "TLObject", "TLRPC.Message", "TLMethod<TLRPC.Bool>". */
    val superType: String,
    val tlName: String?,
    val magic: UInt?,
    val fields: List<FieldSpec>,
    val params: List<ParamSpec>,
    val read: Boolean,
    val write: Boolean,
    /** Flag conditions set in serializeToStream before writing the flags word, in emission order. */
    val autoFlags: List<AutoFlag>,
    val deserializer: DeserializerSpec?,
    val response: ResponseSpec?,
    /** Bits that are cleared after the flags word is read. */
    val clearedBits: List<FlagRef> = emptyList(),
    /** Bits that are set after the flags word is read. */
    val setBits: List<FlagRef> = emptyList(),
    /** Bits that are cleared after the params they guard are read. */
    val droppedBits: List<FlagRef> = emptyList(),
    /** `@Keep` on the class. */
    val keep: Boolean = false,
    val isFinal: Boolean = false,
    val isPublic: Boolean = true,
    /** Its subclasses for the ids of old layers. */
    val upgrades: List<UpgradeSpec> = emptyList(),
    val externals: List<ExternalSpec> = emptyList(),
    /** Fields of the parent that have another initial value in this class. */
    val inheritedInits: List<FieldSpec> = emptyList(),
) {
    /** The classes that `TLdeserialize` creates by the id for this constructor. */
    val readers: List<String> get() = listOf(name) + upgrades.map { it.name } + externals.map { it.name }
}

/** A type whose constructors have no params. */
data class EnumSpec(val name: String, val tlName: String, val constants: List<EnumConstant>)

data class EnumConstant(val name: String, val magic: UInt)

data class AutoFlag(val flag: FlagRef, val condition: String)
