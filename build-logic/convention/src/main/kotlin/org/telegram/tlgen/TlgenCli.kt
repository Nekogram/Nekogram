package org.telegram.tlgen

import org.telegram.tlgen.analyze.Analyzer
import org.telegram.tlgen.schema.TlgenSchema
import java.io.File

/**
 * Dev entry point, runs without configuring the Android build:
 * ./gradlew -p buildSrc tlgenDev -PtlgenArgs="analyze [reason]|family <root>|legacy|report|fp"
 */
fun main(args: Array<String>) {
    val paths = TlgenPaths(File(".").canonicalFile)
    when (args.firstOrNull() ?: "analyze") {
        "report" -> writeReport(paths)
        "analyze" -> analyze(paths, args.drop(1))
        "family" -> family(paths, args[1])
        "legacy" -> legacy(paths)
        "fp" -> TlgenStats.run(paths.sources())
        else -> error("unknown command ${args.toList()}")
    }
}

/** Prints the counts of verdicts and reasons; with a reason code also the classes that have it. */
private fun analyze(paths: TlgenPaths, rest: List<String>) {
    val sources = paths.sources()
    val analysis = Analyzer(sources, TlgenSchema(paths.schemeDir, paths.actualLayer())).run()
    val classes = analysis.families.flatMap { it.members }
    println("families: " + analysis.families.groupingBy { it.verdict }.eachCount() + " classes in families: " + analysis.families.groupBy { it.verdict }.mapValues { it.value.sumOf { f -> f.members.size } })
    println("classes: " + classes.groupingBy { it.verdict }.eachCount() + ", non-scheme: ${analysis.nonScheme.size}")
    val reasonCounts = classes.flatMap { r -> r.reasons.map { it.verdict.name + " " + it.code } }.groupingBy { it }.eachCount()
    reasonCounts.entries.sortedByDescending { it.value }.forEach { println("  ${it.value}  ${it.key}") }
    val filter = rest.firstOrNull() ?: return
    classes.filter { r -> r.reasons.any { it.code == filter } }.forEach { r ->
        println("${r.jclass}: " + r.reasons.filter { it.code == filter }.joinToString(" | "))
    }
}

/** Prints the members of a family (by root, e.g. TLRPC.Update) that are not ideal, with all their reasons. */
private fun family(paths: TlgenPaths, root: String) {
    val sources = paths.sources()
    val analysis = Analyzer(sources, TlgenSchema(paths.schemeDir, paths.actualLayer())).run()
    val f = analysis.families.firstOrNull { it.root.qualifiedName == root } ?: error("no family $root")
    println("${f.root} ${f.verdict}: ${f.members.size} classes, ideal ${f.members.count { it.verdict == org.telegram.tlgen.analyze.Verdict.IDEAL }}")
    for (m in f.members.filter { it.verdict != org.telegram.tlgen.analyze.Verdict.IDEAL }) {
        println("${m.verdict} ${m.jclass.qualifiedName} (${m.def?.name ?: "-"}):")
        m.reasons.filter { it.verdict != org.telegram.tlgen.analyze.Verdict.IDEAL }.forEach { println("    $it".replace("\n", " ").take(400)) }
    }
}

/** Verdicts and reasons of the legacy classes: those whose scheme definition is older than the actual layer. */
private fun legacy(paths: TlgenPaths) {
    val layer = paths.actualLayer()
    val analysis = Analyzer(paths.sources(), TlgenSchema(paths.schemeDir, layer)).run()
    val familyOf = analysis.families.flatMap { f -> f.members.map { it to f } }.toMap()
    val legacy = analysis.families.flatMap { it.members }.filter { r ->
        val d = r.def
        (d != null && d.layers.none { it == layer || it == 0 }) || r.jclass.name.contains("_layer")
    }
    println("legacy classes: ${legacy.size}")
    println("  own verdict: " + legacy.groupingBy { it.verdict }.eachCount())
    println("  family verdict: " + legacy.groupingBy { familyOf[it]!!.verdict }.eachCount())
    val own = legacy.filter { it.verdict == org.telegram.tlgen.analyze.Verdict.IDEAL }
    println("  ideal themselves but blocked by the family: ${own.count { familyOf[it]!!.verdict != org.telegram.tlgen.analyze.Verdict.IDEAL }}")
    val reasons = legacy.flatMap { r -> r.reasons.filter { it.verdict != org.telegram.tlgen.analyze.Verdict.IDEAL }.map { it.verdict.name + " " + it.code }.distinct() }
    reasons.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(15).forEach { println("    ${it.value}  ${it.key}") }
    val mismatch = legacy.flatMap { r -> r.reasons.filter { it.code == "type-mismatch" }.map { it.detail.substringAfter(": ") } }
    println("  type-mismatch kinds:")
    mismatch.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(8).forEach { println("    ${it.value}  ${it.key}") }
}
