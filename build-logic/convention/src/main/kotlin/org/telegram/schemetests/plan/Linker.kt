package org.telegram.schemetests.plan

import org.telegram.schemetests.tgnet.TgnetClass
import org.telegram.schemetests.tl.TlVersioned

/**
 * Finds, for each scheme type, the tgnet classes whose static `TLdeserialize` reads it.
 *
 * Only ids unique on both sides are trusted: a constructor id met once among the tested
 * constructors and all methods, and once among tgnet classes. A type is then linked
 *  1. to the class of its only constructor, if that class can deserialize statically;
 *  2. to the enum that has the ids of its constructors;
 *  3. to every class whose static `TLdeserialize` instantiates classes linked to this type.
 */
internal class Linker(
    private val constructors: List<TlVersioned>,
    private val methods: List<TlVersioned>,
    private val classes: List<TgnetClass>,
    private val warn: (String) -> Unit,
) {
    private val classById: Map<UInt, TgnetClass> = classes
        .filter { it.id != null }
        .groupBy { it.id!! }
        .filterValues { it.size == 1 }
        .mapValues { it.value.single() }

    fun deserializersByType(): Map<String, List<TgnetClass>> {
        val links = LinkedHashSet<Pair<String, TgnetClass>>()
        linkSingleConstructorTypes(links)
        linkEnums(links)
        linkByInstantiatedClasses(links)
        return links.groupBy({ it.first }, { it.second })
    }

    private fun linkSingleConstructorTypes(links: MutableSet<Pair<String, TgnetClass>>) {
        for (only in constructors.groupBy { it.type }.values.filter { it.size == 1 }.flatten()) {
            val cls = classById[only.key.id] ?: continue
            if (cls.hasStaticDeserializer) {
                links += only.type to cls
            }
        }
    }

    private fun linkEnums(links: MutableSet<Pair<String, TgnetClass>>) {
        val typeById = constructors.associate { it.key.id to it.type }
        for (cls in classes) {
            cls.enumIds?.mapNotNull { typeById[it] }?.distinct()?.forEach { links += it to cls }
        }
    }

    private fun linkByInstantiatedClasses(links: MutableSet<Pair<String, TgnetClass>>) {
        val typesOfClass: Map<TgnetClass, List<String>> = constructorClassPairs()
            .groupBy({ it.second }, { it.first.type })

        for (cls in classes) {
            if (!cls.hasStaticDeserializer || cls.instantiatedClasses.isEmpty()) continue

            val instantiated = cls.instantiatedClasses
                .flatMap { name -> classes.filter { it.simpleName == name || it.qualifiedName == name } }
                .distinct()
            val types = instantiated.flatMap { typesOfClass[it].orEmpty() }
            val distinctTypes = types.toSet()
            when {
                cls.simpleName in distinctTypes -> links += cls.simpleName to cls
                distinctTypes.size == 1 -> links += distinctTypes.single() to cls
                distinctTypes.isNotEmpty() -> {
                    val top = mostFrequent(types)
                    warn("$cls instantiates classes of ${distinctTypes.size} types, " + (top?.let { "linked to $it" } ?: "not linked"))
                    top?.let { links += it to cls }
                }
            }
        }
    }

    private fun constructorClassPairs(): List<Pair<TlVersioned, TgnetClass>> {
        val idCounts = (constructors + methods).groupingBy { it.key.id }.eachCount()
        return constructors
            .filter { idCounts[it.key.id] == 1 }
            .mapNotNull { constructor -> classById[constructor.key.id]?.let { constructor to it } }
    }

    private fun mostFrequent(values: List<String>): String? {
        val counts = values.groupingBy { it }.eachCount()
        val max = counts.values.maxOrNull() ?: return null
        return counts.filterValues { it == max }.keys.singleOrNull()
    }
}
