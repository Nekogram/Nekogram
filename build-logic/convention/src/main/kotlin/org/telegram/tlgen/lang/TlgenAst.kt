package org.telegram.tlgen.lang

import org.telegram.schemetests.tl.TlType
import org.telegram.tlgen.model.MethodRef

// Syntax of methods.tlgen and classes.tlgen, see TMessagesProj/src/main/tlgen/README.md for the language description.

/**
 * A line of methods.tlgen: `[open] method [deprecated] messages.getHistory#4423e6c5 [{ directives }]`
 * or of classes.tlgen: `[open] constructor [deprecated] updateSavedGifs#9375341e [{ directives }]`, `ignore updateBotInlineQuery#496f379c`.
 */
data class TlgenEntry(
    val isMethod: Boolean,
    val tlName: String,
    val magic: UInt,
    /** The id is not in the actual layer, the class gets the suffix `_layerN`. */
    val deprecated: Boolean,
    val directives: List<Directive>,
    val line: Int,
    /** The class is not `final`. */
    val open: Boolean = false,
)

/**
 * `type Update { ... }` of classes.tlgen: every constructor of the actual layer is in one of the two lists.
 * Or `constructor users.userFull#3b6d152e` outside of `type`: a type with one constructor.
 * Or `enum ProfileTab { ... }`: the same as `type` for constructors without params, they are the constants of a Java enum.
 */
data class TlgenType(
    /** Boxed type of the scheme, null for a constructor outside of `type`: the scheme tells it. */
    val name: String?,
    /** The constructors that get a class. */
    val constructors: List<TlgenEntry>,
    /** The constructors of the actual layer without a class: the app does not need them. */
    val ignored: List<TlgenEntry>,
    val line: Int,
    /** `shared chats, users`: the fields declared by the parent and not by the constructors, with their lines. */
    val fields: Map<String, Int> = emptyMap(),
    val isEnum: Boolean = false,
)

sealed class Directive {
    abstract val line: Int

    /** `deserializer`: a static TLdeserialize for a class that does not get one by default (methods, subclasses). */
    data class Deserializer(override val line: Int) : Directive()

    /** `custom <Type> <name> [= <init>]`: a field declared by the class that is not one of its own params. */
    data class Custom(val type: String, val name: String, val init: String?, override val line: Int) : Directive()

    /** `init <field> = <expr>`: initializer of a param field. */
    data class Init(val name: String, val expr: String, override val line: Int) : Directive()

    /** `type <param> <JavaType>`: Java type of a param that differs from types.tlgen. */
    data class Type(val param: String, val type: String, override val line: Int) : Directive()

    /** `boxed a, b`: optional `int` / `long` / `double` / `Bool` params with the wrapper class, `null` if the param is absent. */
    data class Boxed(val params: List<String>, override val line: Int) : Directive()

    /** `rename <tlParam> <javaName>`. */
    data class Rename(val tlName: String, val javaName: String, override val line: Int) : Directive()

    /** `manual a, b`: the bits of these params are not set before writing, the flags word is written as it is. */
    data class Manual(val params: List<String>, override val line: Int) : Directive()

    /** `flag <flagsField>.<bit> = <condition>`: the bit is set from a custom condition before writing. */
    data class Flag(val field: String, val bit: Int, val condition: String, override val line: Int) : Directive()

    /** `public flags`: the flags word is a public field, the app sets or reads bits of it. */
    data class Public(val fields: List<String>, override val line: Int) : Directive()

    /** `upgrade peerUser#9db1bc6d`: an id of an old layer that is read into this class, it is written with the actual id. */
    data class Upgrade(val tlName: String, val magic: UInt, override val line: Int) : Directive()

    /**
     * `convert theme = org.telegram.messenger.utils.tlutils.TLChatThemeHelper.ofEmoticon(theme_emoticon:string)`: how the `upgrade` lines of
     * the constructor read the param [oldName] with the type [oldType] of the old layers into [field].
     */
    data class Convert(val field: String, val method: MethodRef, val oldName: String, val oldType: TlType.Value, override val line: Int) : Directive()

    /** `drop premium_gifts`: the `upgrade` lines of the constructor read these params of the old layers and forget them. */
    data class Drop(val params: List<String>, override val line: Int) : Directive()

    /**
     * `external org.telegram.tgnet.TLRPC.TL_userFull_layer134`: a hand-written class of the type that reads an id of an old layer.
     * [name] starts with the outer class, [import] is what the file imports for it.
     */
    data class External(val name: String, val import: String, override val line: Int) : Directive()

    /** `noread` / `read` / `nowrite` / `keep` (`@Keep` on the class). */
    data class Toggle(val name: String, override val line: Int) : Directive()
}

class TlgenException(message: String) : RuntimeException(message)
