package org.telegram.schemetests

import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.telegram.schemetests.tgnet.TlrpcLayer

/**
 * Generates the TL scheme tests of an app module into build/ and adds them to its androidTest sources.
 *
 * The layer under test is TLRPC.LAYER, so switching the app's layer switches the tests with it.
 *
 * Build order, one way only:
 *   tgnet sources (+ generateTlMethods of TMessagesProj) + tlscheme  ->  generateSchemeTests  ->  compile androidTest (hand-written + generated)
 * The hand-written androidTest code is layered too: runtime (TlGen_Object, BaseSchemeTest, SchemeCase)
 * <- generated models and SchemeCases <- entry points (SchemeTest).
 */
class SchemeTestsPlugin : Plugin<Project> {

    override fun apply(project: Project) {
        val tgnetDir = project.rootProject.file("TMessagesProj/src/main/java/org/telegram/tgnet")
        val tlrpc = project.rootProject.layout.projectDirectory.file("TMessagesProj/src/main/java/org/telegram/tgnet/TLRPC.java")
        val generate = project.tasks.register("generateSchemeTests", GenerateSchemeTestsTask::class.java) {
            group = "verification"
            description = "Generates TL models and scheme test cases for androidTest"
            layer.set(project.providers.fileContents(tlrpc).asText.map(TlrpcLayer::parse))
            schemeDir.set(project.layout.projectDirectory.dir("tlscheme"))
            tgnetSources.from(
                project.fileTree(tgnetDir.resolve("tl")) { include("**/*.java") },
                tgnetDir.resolve("TLRPC.java"),
                // resolved lazily: the other project can be configured after this one
                project.files(project.provider { project.rootProject.project(":TMessagesProj").tasks.named("generateTlMethods") })
                    .asFileTree.matching { include("**/TLGen_*.java") },
            )
            notLinkedReport.set(project.layout.projectDirectory.file("not_linked_classes.txt"))
        }

        // AGP chooses the output directory and makes the androidTest compilation depend on the task.
        project.plugins.withId("com.android.application") {
            project.extensions.getByType(ApplicationAndroidComponentsExtension::class.java).onVariants { variant ->
                variant.deviceTests.values.forEach { test ->
                    test.sources.kotlin?.addGeneratedSourceDirectory(generate, GenerateSchemeTestsTask::outputDir)
                }
            }
        }
    }
}
