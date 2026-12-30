package org.telegram.schemetests.emit

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.LIST
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.TypeSpec
import org.telegram.schemetests.plan.TestCase
import org.telegram.schemetests.plan.TestGroup
import java.io.File

/**
 * Writes `SchemeCases`: data only, one `SchemeCase` per tested constructor, grouped like the
 * hand-written entry point runs them. No test logic and no JUnit here.
 */
internal object CaseTableEmitter {
    /** Cases per generated function, far below the JVM 64 KB method limit. */
    private const val CHUNK = 100

    /** Makes a TLObject of an enum. */
    private val ENUM_OBJECT = ClassName("org.telegram.tgnet", "TLEnumObject")

    fun emit(cases: List<TestCase>, latestLayer: Int, outputDir: File) {
        val listType = LIST.parameterizedBy(Names.SCHEME_CASE)
        val table = TypeSpec.objectBuilder(Names.CASES_OBJECT)
            .addKdoc("Round-trip cases for TL scheme layer %L, generated from the tlscheme JSON files and tgnet sources.", latestLayer)

        for (group in TestGroup.values()) {
            val chunks = cases.filter { it.group == group }.chunked(CHUNK)
            val prefix = propertyName(group)
            val functions = chunks.mapIndexed { index, chunk ->
                FunSpec.builder("$prefix$index")
                    .addModifiers(KModifier.PRIVATE)
                    .returns(listType)
                    .addCode(listOf(chunk))
                    .build()
            }
            functions.forEach(table::addFunction)

            val all = if (functions.isEmpty()) "emptyList()" else functions.joinToString(" + ") { "${it.name}()" }
            table.addProperty(
                PropertySpec.builder(prefix, listType)
                    .delegate("lazy { %L }", all)
                    .build()
            )
        }

        FileSpec.builder(Names.CASES_PACKAGE, Names.CASES_OBJECT)
            .addType(table.build())
            .build()
            .writeTo(outputDir)
    }

    private fun propertyName(group: TestGroup) = when (group) {
        TestGroup.LATEST -> "latest"
        TestGroup.LEGACY -> "legacy"
        TestGroup.END_TO_END -> "endToEnd"
    }

    private fun listOf(cases: List<TestCase>): CodeBlock {
        val code = CodeBlock.builder().add("return listOf(\n").indent()
        for (case in cases) {
            case.reachableFrom.forEach { code.add("//·%L\n", it.joinToString("-")) }
            code.add("%T(\n", Names.SCHEME_CASE).indent()
            code.add("%S,\n", case.name)
            code.add("%T::class,\n", Names.modelClass(case.type, case.modelClassName))
            code.add("%L,\n", case.legacyLayer)
            for (cls in case.deserializers) {
                val name = ClassName(cls.packageName, cls.qualifiedName.split('.'))
                if (cls.enumIds == null) {
                    code.add("%T::TLdeserialize,\n", name)
                } else {
                    code.add("{ stream, constructor, exception -> %T.TLdeserialize(stream, constructor, exception, %T::TLdeserialize) },\n", ENUM_OBJECT, name)
                }
            }
            code.unindent().add("),\n")
        }
        return code.unindent().add(")\n").build()
    }
}
