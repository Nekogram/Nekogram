package org.telegram.schemetests.tl

data class TlName(val type: String, val predicate: String)

/** A constructor or a method is identified by its name together with its id. */
data class TlKey(val name: TlName, val id: UInt) {
    override fun toString() = "${name.predicate}#${id.toString(16).padStart(8, '0')} = ${name.type}"
}

data class TlParam(val name: String, val type: TlType)

/** A constructor (`predicate#id params = Type`) or a method (`method#id params = Result`). */
data class TlCombinator(val key: TlKey, val params: List<TlParam>) {
    val type get() = key.name.type
    val predicate get() = key.name.predicate
    val id get() = key.id
}

/** One scheme file: a numbered layer, or the end-to-end scheme. */
class TlLayer(
    val number: Int,
    val constructors: List<TlCombinator>,
    val methods: List<TlCombinator>,
) {
    val types: Set<String> = constructors.mapTo(LinkedHashSet()) { it.type }

    /** type -> boxed types its constructors' params refer to, in scheme order */
    val dependencies: Map<String, Set<String>> = constructors
        .groupBy { it.type }
        .mapValues { (_, list) -> list.flatMap { it.params }.mapNotNullTo(LinkedHashSet()) { it.type.referencedType } }

    /** Every param refers to a type that has constructors in this layer. */
    val isConsistent: Boolean
        get() = constructors.all { c -> c.params.all { p -> p.type.referencedType?.let { it in types } ?: true } }

    /** Types reachable from [type] through params, not including [type] itself unless it is on a cycle. */
    fun reachableFrom(type: String): Set<String> {
        val result = LinkedHashSet<String>()
        val queue = ArrayDeque(dependencies[type].orEmpty())
        while (queue.isNotEmpty()) {
            val next = queue.removeFirst()
            if (result.add(next)) {
                queue.addAll(dependencies[next].orEmpty())
            }
        }
        return result
    }

    /** For every type reachable from [root], one shortest chain of types `root, ..., type`. */
    fun shortestPathsFrom(root: String): Map<String, List<String>> {
        val result = linkedMapOf(root to listOf(root))
        val queue = ArrayDeque(listOf(listOf(root)))
        while (queue.isNotEmpty()) {
            val path = queue.removeFirst()
            for (next in dependencies[path.last()].orEmpty()) {
                if (next !in result) {
                    val longer = path + next
                    result[next] = longer
                    queue.add(longer)
                }
            }
        }
        return result
    }
}

/** A combinator together with the layers it was present in. */
data class TlVersioned(val combinator: TlCombinator, val firstLayer: Int, val lastLayer: Int) {
    val key get() = combinator.key
    val type get() = combinator.type
    val predicate get() = combinator.predicate
}

/**
 * All layers of the scheme from 1 to [latest] plus the end-to-end scheme.
 * Combinators are listed in the order they first appear, each in its last version.
 */
class TlHistory(
    val layers: List<TlLayer>,
    val endToEnd: TlLayer,
    /** End-to-end constructors with the secret chat layers they belong to. */
    val endToEndConstructors: List<TlVersioned>,
) {
    val latest: Int = layers.last().number

    val constructors: List<TlVersioned> = versions(layers) { it.constructors }
    val methods: List<TlVersioned> = versions(layers) { it.methods }

    fun layer(number: Int): TlLayer = layers[number - 1]

    init {
        require(layers.withIndex().all { (index, layer) -> layer.number == index + 1 }) {
            "scheme layers must go 1..N without gaps"
        }
    }

    companion object {
        fun versions(layers: List<TlLayer>, select: (TlLayer) -> List<TlCombinator>): List<TlVersioned> {
            val byKey = LinkedHashMap<TlKey, TlVersioned>()
            for (layer in layers) {
                for (combinator in select(layer)) {
                    val first = byKey[combinator.key]?.firstLayer ?: layer.number
                    byKey[combinator.key] = TlVersioned(combinator, first, layer.number)
                }
            }
            return byKey.values.toList()
        }
    }
}
