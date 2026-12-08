package org.telegram.schemetests

import org.telegram.schemetests.emit.CaseTableEmitter
import org.telegram.schemetests.emit.ModelEmitter
import org.telegram.schemetests.plan.SchemeTestPlanner
import org.telegram.schemetests.plan.SchemeTestRules
import org.telegram.schemetests.tgnet.TgnetSourceScanner
import org.telegram.schemetests.tl.TlChangelog
import org.telegram.schemetests.tl.TlSchemeLoader
import java.io.File

/**
 * scheme JSON + tgnet Java sources  ->  plan  ->  Kotlin models and the case table.
 *
 * Inputs are source files only. Nothing here reads compiled classes or the androidTest sources
 * the output is compiled with, so generation never waits for a compilation that waits for it.
 */
class SchemeTestsGenerator(
    private val rules: SchemeTestRules = SchemeTestRules.Default,
    private val log: (String) -> Unit,
    private val warn: (String) -> Unit,
) {
    fun generate(layer: Int, schemeDir: File, tgnetSources: Collection<File>, outputDir: File, notLinkedReport: File) {
        val history = TlSchemeLoader.load(schemeDir, layer)
        val latest = history.layer(history.latest)
        if (!latest.isConsistent) {
            warn("layer ${latest.number}: some params refer to types without constructors")
        }
        if (history.latest > 1) {
            val changes = TlChangelog.diff(history.layer(history.latest - 1), latest)
            log("layer ${latest.number}: ${changes.size} changes since ${latest.number - 1}")
            changes.forEach { log("  $it") }
        }

        // sorted: the order decides which deserializer comes first in a case
        val classes = TgnetSourceScanner.scan(tgnetSources.sortedBy { it.path }) { warn("can't parse $it") }
        val plan = SchemeTestPlanner(rules).plan(history, classes)
        plan.warnings.forEach(warn)

        // build-only directory: start clean so classes of removed types don't linger
        outputDir.deleteRecursively()
        outputDir.mkdirs()
        plan.models.forEach { ModelEmitter.emit(it, outputDir) }
        CaseTableEmitter.emit(plan.cases, plan.latestLayer, outputDir)

        notLinkedReport.writeText(plan.notLinkedClasses.joinToString("\n"))
        log("layer ${plan.latestLayer}: ${plan.models.size} model files, ${plan.cases.size} cases")
    }
}
