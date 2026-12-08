package org.telegram.schemetests.tl

enum class TlPrimitive { INT, LONG, DOUBLE, STRING, BYTES, INT256 }

/** Type of a constructor or method parameter. */
sealed interface TlType {

    /** A type that may stand alone, inside a vector or behind a flag. */
    sealed interface Value : TlType

    data class Primitive(val primitive: TlPrimitive) : Value

    data class Vector(val element: Value) : Value

    /**
     * A boxed type, or a bare one when the scheme names a constructor (`agent.settings`):
     * then [name] is that constructor's boxed type and [bareConstructor] its predicate.
     */
    data class Object(val name: String, val bareConstructor: String? = null) : Value

    /** `X` / `!X` of generic methods. */
    data object Generic : Value

    /** `#` — a flags field. */
    data object Flags : TlType

    /** `flags.N?true` */
    data class FlagTrue(val flags: String, val bit: Int) : TlType

    /** `flags.N?Type` */
    data class FlagOptional(val flags: String, val bit: Int, val type: Value) : TlType

    /** The boxed type this parameter refers to, through vectors and flags. */
    val referencedType: String?
        get() = when (this) {
            is Object -> name
            is Vector -> element.referencedType
            is FlagOptional -> type.referencedType
            is Primitive, Generic, Flags, is FlagTrue -> null
        }

    /** The constructor this parameter uses as a bare type, through vectors and flags. */
    val bareConstructorUsed: String?
        get() = when (this) {
            is Object -> bareConstructor
            is Vector -> element.bareConstructorUsed
            is FlagOptional -> type.bareConstructorUsed
            is Primitive, Generic, Flags, is FlagTrue -> null
        }

    companion object {
        /** Parses a type as written in the JSON scheme; [flagFields] are the names of `#` params. */
        fun parse(text: String, flagFields: Set<String>): TlType {
            // a type may come in parentheses: `flags.0?(Vector<payments.StarGiftOnchainOfferTxMessage>)`
            if (text.length > 2 && text.first() == '(' && text.last() == ')') {
                return parse(text.substring(1, text.length - 1), flagFields)
            }
            when (text) {
                "#" -> return Flags
                "X", "!X" -> return Generic
                "int", "int32" -> return Primitive(TlPrimitive.INT)
                "long" -> return Primitive(TlPrimitive.LONG)
                "int256" -> return Primitive(TlPrimitive.INT256)
                "bytes" -> return Primitive(TlPrimitive.BYTES)
                "string" -> return Primitive(TlPrimitive.STRING)
                "double" -> return Primitive(TlPrimitive.DOUBLE)
            }
            for (flags in flagFields) {
                if (text.length > flags.length && text.startsWith(flags) && text[flags.length] == '.') {
                    val question = text.indexOf('?', startIndex = flags.length)
                    val bit = text.substring(flags.length + 1, question).toInt()
                    val inner = text.substring(question + 1)
                    return if (inner == "true") {
                        FlagTrue(flags, bit)
                    } else {
                        FlagOptional(flags, bit, parse(inner, flagFields) as Value)
                    }
                }
            }
            if (text.startsWith("Vector") || text.startsWith("vector")) {
                return Vector(parse(text.substring(7, text.length - 1), flagFields) as Value)
            }
            return Object(text)
        }
    }
}
