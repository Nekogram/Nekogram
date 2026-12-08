package org.telegram.schemetests.plan

import org.telegram.schemetests.tgnet.TgnetClass
import org.telegram.schemetests.tl.TlHistory
import org.telegram.schemetests.tl.TlKey
import org.telegram.schemetests.tl.TlLayer
import org.telegram.schemetests.tl.TlVersioned

/**
 * Decides which constructors get models and tests and which tgnet classes read them.
 *
 * Tested constructors: every constructor of the latest layer, every older constructor reachable
 * from a database type (it can still be read from the local database), and end-to-end constructors.
 */
class SchemeTestPlanner(private val rules: SchemeTestRules) {

    fun plan(history: TlHistory, classes: List<TgnetClass>): SchemeTestPlan {
        val warnings = mutableListOf<String>()
        val latest = history.latest

        val storedKeys = storedLegacyKeys(history)
        val (inLatest, legacy) = history.constructors.partition { it.lastLayer == latest }
        val main = inLatest + legacy.filter { it.key in storedKeys }
        val mainKeys = main.mapTo(HashSet()) { it.key }
        val endToEnd = history.endToEndConstructors.filter { it.key !in mainKeys }
        val constructors = main + endToEnd
        val endToEndSet = endToEnd.toSet()
        val byType = constructors.groupBy { it.type }

        val deserializers = Linker(constructors, history.methods, classes, warnings::add).deserializersByType()

        fun className(version: TlVersioned): String {
            val base = "TL_" + version.predicate.replace('.', '_')
            return if (version.lastLayer == latest) base else base + "_layer" + version.lastLayer
        }

        val bareConstructors = (constructors + history.methods)
            .flatMap { it.combinator.params }
            .mapNotNullTo(HashSet()) { it.type.bareConstructorUsed }

        val modelTypes = constructors.mapTo(LinkedHashSet()) { it.type } + history.endToEndConstructors.map { it.type }
        val models = modelTypes.filter { it != VECTOR_TYPE }.map { type ->
            val group = byType.getValue(type)
            val typeIsActual = group.any { it.lastLayer == latest }
            ModelFile(type, group.filter { rules.isTested(it.key.name) }.map { version ->
                ModelClass(
                    version = version,
                    className = className(version),
                    extendsSealedType = !(typeIsActual && version.lastLayer != latest && version !in endToEndSet),
                    usedAsBare = version.predicate in bareConstructors,
                )
            })
        }

        val paths = history.layers.map { layer -> pathsFromDatabaseTypes(layer) }
        val cases = constructors
            .sortedWith(compareByDescending<TlVersioned> { it.lastLayer }.thenBy { it.type }.thenBy { it.predicate })
            .filter { rules.isTested(it.key.name) }
            .map { version ->
                val group = when {
                    version in endToEndSet -> TestGroup.END_TO_END
                    version.lastLayer < latest -> TestGroup.LEGACY
                    else -> TestGroup.LATEST
                }
                val isLegacy = group == TestGroup.LEGACY
                TestCase(
                    name = version.type.replace('.', '_') + "_" + className(version),
                    group = group,
                    type = version.type,
                    modelClassName = className(version),
                    deserializers = deserializers[version.type].orEmpty(),
                    legacyLayer = if (isLegacy) version.lastLayer else null,
                    reachableFrom = if (isLegacy) paths[version.lastLayer - 1][version.type].orEmpty() else emptyList(),
                )
            }
        cases.groupBy { it.name }.filterValues { it.size > 1 }.keys.firstOrNull()?.let {
            error("two scheme tests named $it")
        }

        return SchemeTestPlan(
            latestLayer = latest,
            models = models,
            cases = cases,
            notLinkedClasses = notLinkedClasses(history, classes),
            warnings = warnings,
        )
    }

    /** Keys of constructors, in any layer, whose type is reachable from a database type of that layer. */
    private fun storedLegacyKeys(history: TlHistory): Set<TlKey> {
        val result = HashSet<TlKey>()
        for (layer in history.layers) {
            val types = rules.databaseTypes.flatMapTo(HashSet()) { layer.reachableFrom(it) } + rules.databaseTypes
            layer.constructors.filter { it.type in types }.mapTo(result) { it.key }
        }
        return result
    }

    /** type -> distinct shortest chains from each database type, in one layer */
    private fun pathsFromDatabaseTypes(layer: TlLayer): Map<String, List<List<String>>> {
        val result = LinkedHashMap<String, LinkedHashSet<List<String>>>()
        for (root in rules.databaseTypes) {
            for ((type, path) in layer.shortestPathsFrom(root)) {
                result.getOrPut(type) { LinkedHashSet() }.add(path)
            }
        }
        return result.mapValues { it.value.toList() }
    }

    private fun notLinkedClasses(history: TlHistory, classes: List<TgnetClass>): List<String> {
        val ids = HashSet<UInt>()
        for (layer in history.layers + history.endToEnd) {
            layer.constructors.filter { it.type != VECTOR_TYPE }.mapTo(ids) { it.id }
            layer.methods.mapTo(ids) { it.id }
        }
        return classes.filter { it.id != null && it.id !in ids }.map { it.toString() }.sorted()
    }

    private companion object {
        const val VECTOR_TYPE = "Vector t"
    }
}
