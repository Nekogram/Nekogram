package org.telegram.tlgen.java

import com.github.javaparser.JavaParser
import com.github.javaparser.ParserConfiguration
import com.github.javaparser.ast.CompilationUnit
import com.github.javaparser.ast.body.BodyDeclaration
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration
import com.github.javaparser.ast.body.FieldDeclaration
import com.github.javaparser.ast.body.MethodDeclaration
import com.github.javaparser.ast.expr.IntegerLiteralExpr
import java.io.File

/** A parsed Java source file of the scheme (TLRPC.java, tl/TL_*.java). */
class JavaFile(val file: File, val relPath: String) {
    val text: String = file.readText()
    val cu: CompilationUnit

    init {
        val parser = JavaParser(ParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.BLEEDING_EDGE))
        val result = parser.parse(text)
        if (!result.isSuccessful || !result.result.isPresent) {
            throw IllegalStateException("Can't parse $relPath: " + result.problems.take(5).joinToString("\n"))
        }
        cu = result.result.get()
    }

    /** The single top level class (TLRPC, TL_bots, ...). */
    val outer: ClassOrInterfaceDeclaration = cu.types.filterIsInstance<ClassOrInterfaceDeclaration>().single()
}

data class JField(
    val name: String,
    val type: String,
    val init: String?,
    val modifiers: List<String>,
    val annotations: List<String>,
    val comment: String?,
    val decl: FieldDeclaration,
)

class JClass(
    val jfile: JavaFile,
    val decl: ClassOrInterfaceDeclaration,
) {
    val name: String = decl.nameAsString
    val outerName: String = jfile.outer.nameAsString
    val qualifiedName: String = "$outerName.$name"
    val isAbstract: Boolean = decl.isAbstract
    val superType: String? = decl.extendedTypes.firstOrNull()?.toString()
    /** Raw name of the superclass without generics and qualification. */
    val superName: String? = decl.extendedTypes.firstOrNull()?.nameAsString
    val superQualifier: String? = decl.extendedTypes.firstOrNull()?.scope?.map { it.toString() }?.orElse(null)
    /** `class TL_x extends TLMethod_x {}`: a method generated from the scheme under its old name, see MethodsGenerator. */
    val isGeneratedMethod: Boolean = superName?.startsWith("TLMethod_") == true && decl.members.isEmpty()
    val implemented: List<String> = decl.implementedTypes.map { it.toString() }
    val modifiers: List<String> = decl.modifiers.map { it.keyword.asString() }
    val annotations: List<String> = decl.annotations.map { it.toString() }
    val comment: String? = decl.comment.map { it.toString() }.orElse(null)

    /** Every member declaration in source order. */
    val members: List<BodyDeclaration<*>> = decl.members.toList()

    val fields: List<JField> = decl.fields.flatMap { fd ->
        fd.variables.map { v ->
            JField(
                name = v.nameAsString,
                type = v.typeAsString,
                init = v.initializer.map { it.toString() }.orElse(null),
                modifiers = fd.modifiers.map { it.keyword.asString() },
                annotations = fd.annotations.map { it.toString() },
                comment = fd.comment.map { it.toString() }.orElse(null),
                decl = fd,
            )
        }
    }

    val constructorField: JField? = fields.firstOrNull { it.name == "constructor" && "static" in it.modifiers }

    val constructorId: UInt? = constructorField?.decl?.variables?.first { it.nameAsString == "constructor" }
        ?.initializer?.orElse(null)?.let { (it as? IntegerLiteralExpr)?.asInt()?.toUInt() }

    /** Raw text of the constructor literal, e.g. "0x4345be73". */
    val constructorLiteral: String? = constructorField?.init

    /** Non-static instance fields. */
    val instanceFields: List<JField> = fields.filter { "static" !in it.modifiers }

    val methods: List<MethodDeclaration> = decl.methods

    fun method(name: String): List<MethodDeclaration> = methods.filter { it.nameAsString == name }

    val nestedClasses: List<ClassOrInterfaceDeclaration> =
        decl.members.filterIsInstance<ClassOrInterfaceDeclaration>()

    val beginLine: Int = decl.range.get().begin.line

    override fun toString(): String = qualifiedName
}

/** All scheme sources. */
class JavaSources(val tgnetDir: File, relPaths: List<String>) {
    val files: List<JavaFile> = relPaths.map { JavaFile(File(tgnetDir, it), it) }

    /** Direct member classes of each outer class, in source order. */
    val classes: List<JClass> = files.flatMap { f -> f.outer.members.filterIsInstance<ClassOrInterfaceDeclaration>().map { JClass(f, it) } }

    val byQualifiedName: Map<String, JClass> = classes.associateBy { it.qualifiedName }
    val bySimpleName: Map<String, List<JClass>> = classes.groupBy { it.name }

    /**
     * Resolves a type reference as written inside [from] (e.g. "Peer", "TLRPC.Peer", "TL_stories.StoryItem").
     */
    fun resolve(from: JClass, ref: String): JClass? {
        val raw = ref.substringBefore('<')
        if (raw.contains('.')) {
            return byQualifiedName[raw]
        }
        return byQualifiedName["${from.outerName}.$raw"]
    }

    companion object {
        fun defaultFiles(tgnetDir: File): List<String> {
            val tl = File(tgnetDir, "tl")
            val names = mutableListOf("TLRPC.java")
            tl.listFiles()!!.filter { it.isFile && it.extension == "java" }.map { "tl/" + it.name }.sorted().forEach { names.add(it) }
            File(tl, "legacy").listFiles()?.filter { it.isFile && it.extension == "java" }?.map { "tl/legacy/" + it.name }?.sorted()?.forEach { names.add(it) }
            return names
        }
    }
}
