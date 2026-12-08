package org.telegram.schemetests.tl

/** Human-readable difference between two layers, one line per change. */
object TlChangelog {
    fun diff(old: TlLayer, new: TlLayer): List<String> {
        return diff("constructor", old.constructors, new.constructors) { it.key.name } +
            diff("method", old.methods, new.methods) { it.predicate }
    }

    private fun <K> diff(
        kind: String,
        old: List<TlCombinator>,
        new: List<TlCombinator>,
        keyOf: (TlCombinator) -> K,
    ): List<String> {
        val oldByKey = old.associateBy(keyOf)
        val newByKey = new.associateBy(keyOf)
        val lines = mutableListOf<String>()
        for ((key, combinator) in newByKey) {
            val previous = oldByKey[key]
            when {
                previous == null -> lines += "+ $kind ${combinator.key}"
                previous != combinator -> lines += "~ $kind ${combinator.key}: ${paramsDiff(previous.params, combinator.params)}"
            }
        }
        for ((key, combinator) in oldByKey) {
            if (key !in newByKey) {
                lines += "- $kind ${combinator.key}"
            }
        }
        return lines
    }

    private fun paramsDiff(old: List<TlParam>, new: List<TlParam>): String {
        val oldByName = old.associateBy { it.name }
        val newByName = new.associateBy { it.name }
        val parts = mutableListOf<String>()
        newByName.keys.filter { it !in oldByName }.forEach { parts += "+$it" }
        oldByName.keys.filter { it !in newByName }.forEach { parts += "-$it" }
        newByName.filter { (name, param) -> oldByName[name]?.let { it != param } ?: false }.keys.forEach { parts += "~$it" }
        return if (parts.isEmpty()) "id changed" else parts.joinToString(" ")
    }
}
