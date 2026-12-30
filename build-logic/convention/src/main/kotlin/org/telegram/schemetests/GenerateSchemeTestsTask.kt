package org.telegram.schemetests

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

abstract class GenerateSchemeTestsTask : DefaultTask() {

    /** Layer under test: its constructors are the current ones, older layers give the legacy ones. */
    @get:Input
    abstract val layer: Property<Int>

    /** `1.json ... <layer>.json` and `end-to-end-json.json`. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val schemeDir: DirectoryProperty

    /** Java sources of the TL classes: the hand-written ones and the ones that tlgen generates. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val tgnetSources: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    /** tgnet classes whose constructor id is in no scheme layer; kept in git to review changes. */
    @get:OutputFile
    abstract val notLinkedReport: RegularFileProperty

    @TaskAction
    fun generate() {
        SchemeTestsGenerator(log = logger::lifecycle, warn = logger::warn).generate(
            layer = layer.get(),
            schemeDir = schemeDir.get().asFile,
            tgnetSources = tgnetSources.files,
            outputDir = outputDir.get().asFile,
            notLinkedReport = notLinkedReport.get().asFile,
        )
    }
}
