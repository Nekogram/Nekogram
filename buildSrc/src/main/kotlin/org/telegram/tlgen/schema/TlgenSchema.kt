package org.telegram.tlgen.schema

import org.telegram.schemetests.tl.TlCombinator
import org.telegram.schemetests.tl.TlLayer
import org.telegram.schemetests.tl.TlParam
import org.telegram.schemetests.tl.TlSchemeLoader
import org.telegram.schemetests.tl.TlType
import java.io.File

/**
 * One TL definition (constructor or method) as it appears in one or more layers.
 * [layers] is sorted; the definition is identical (same magic, name, params) in all of them.
 */
data class TlDef(
    val combinator: TlCombinator,
    val isMethod: Boolean,
    val layers: List<Int>,
    val encrypted: Boolean,
) {
    val magic: UInt get() = combinator.id
    val name: String get() = combinator.predicate
    val type: String get() = combinator.type
    val params: List<TlParam> get() = combinator.params
    val firstLayer: Int get() = layers.first()
    val lastLayer: Int get() = layers.last()
}

/** The flags field and the bit of a conditional param. */
val TlType.flagBit: Pair<String, Int>?
    get() = when (this) {
        is TlType.FlagTrue -> flags to bit
        is TlType.FlagOptional -> flags to bit
        else -> null
    }

/**
 * All layers of the API scheme (tlscheme/1.json .. N.json) plus the end-to-end (secret chats) scheme.
 * Encrypted definitions get layer 0 in [TlDef.layers].
 */
class TlgenSchema(dir: File, val actualLayer: Int) {
    private val layers: Map<Int, TlLayer>
    private val byMagic: Map<UInt, List<TlDef>>

    init {
        val history = TlSchemeLoader.load(dir, actualLayer)
        layers = history.layers.associateBy { it.number }

        val found = LinkedHashMap<Pair<TlCombinator, Boolean>, MutableList<Int>>()
        for (layer in history.layers) {
            layer.constructors.forEach { found.getOrPut(it to false) { mutableListOf() }.add(layer.number) }
            layer.methods.forEach { found.getOrPut(it to true) { mutableListOf() }.add(layer.number) }
        }
        history.endToEnd.constructors.forEach { found.getOrPut(it to false) { mutableListOf() }.add(0) }

        byMagic = found.entries
            .map { (k, l) -> TlDef(k.first, k.second, l.sorted().distinct(), encrypted = 0 in l) }
            .groupBy { it.magic }
    }

    /** All methods of the actual layer in the order of the scheme. */
    fun actualMethods(): List<TlDef> = layers.getValue(actualLayer).methods.map { latest(it.id, method = true)!! }

    /** Constructors of the boxed type in the actual layer. */
    fun actualConstructors(type: String): List<TlDef> =
        layers.getValue(actualLayer).constructors.filter { it.type == type }.map { latest(it.id, method = false)!! }

    fun find(magic: UInt): List<TlDef> = byMagic[magic] ?: emptyList()

    /**
     * `predicate#magic`: the variant of this magic from the newest layer it appears in (a magic keeps its params
     * except for flags added later, so the newest variant is the one to generate). End-to-end only definitions
     * count as the oldest.
     */
    fun latest(magic: UInt, method: Boolean): TlDef? = find(magic).filter { it.isMethod == method }
        .maxByOrNull { d -> d.layers.filter { it > 0 }.maxOrNull() ?: 0 }

    /** `predicate@layer`: the definition with this name in tlscheme/<layer>.json. */
    fun byName(name: String, layer: Int, method: Boolean): TlDef? {
        val s = layers[layer] ?: return null
        val o = (if (method) s.methods else s.constructors).firstOrNull { it.predicate == name } ?: return null
        return find(o.id).firstOrNull { layer in it.layers && it.isMethod == method }
    }

    /** Definition with this magic that is present in the actual layer, if any. */
    fun actual(magic: UInt): TlDef? = find(magic).firstOrNull { actualLayer in it.layers }
}
