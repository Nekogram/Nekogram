package org.telegram.tlgen

import org.telegram.schemetests.tgnet.TlrpcLayer
import org.telegram.tlgen.analyze.Analyzer
import org.telegram.tlgen.analyze.TlgenReport
import org.telegram.tlgen.java.JavaSources
import org.telegram.tlgen.schema.TlgenSchema
import java.io.File

/** Paths of the project, relative to the repository root. */
class TlgenPaths(val root: File) {
    val tgnetDir = File(root, "TMessagesProj/src/main/java/org/telegram/tgnet")
    val schemeDir = File(root, "TMessagesProj_AppTests/tlscheme")
    val tlgenDir = File(root, "TMessagesProj/src/main/tlgen")

    /** The layer the app speaks, `TLRPC.LAYER`. */
    fun actualLayer(): Int = TlrpcLayer.parse(File(tgnetDir, "TLRPC.java").readText())

    fun sources() = JavaSources(tgnetDir, JavaSources.defaultFiles(tgnetDir))
}

/** Classifies the hand-written classes and writes REPORT.md. */
fun writeReport(paths: TlgenPaths, layer: Int = paths.actualLayer(), log: (String) -> Unit = ::println) {
    val sources = paths.sources()
    val analysis = Analyzer(sources, TlgenSchema(paths.schemeDir, layer)).run()
    val report = File(paths.tlgenDir, "REPORT.md")
    report.writeText(TlgenReport(sources, analysis).render())
    log("tlgen: report written to $report")
}
