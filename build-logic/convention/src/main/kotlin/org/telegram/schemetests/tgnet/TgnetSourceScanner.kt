package org.telegram.schemetests.tgnet

import com.github.javaparser.JavaParser
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration
import com.github.javaparser.ast.body.MethodDeclaration
import com.github.javaparser.ast.expr.ObjectCreationExpr
import java.io.File

/** A hand-written TL class of tgnet, as far as the tests need to know it. */
data class TgnetClass(
    val packageName: String,
    /** Name inside the file, with outer classes: `TLRPC.TL_message` */
    val qualifiedName: String,
    val simpleName: String,
    /** The `constructor` constant, when the class has one. */
    val id: UInt?,
    /** Has `static TLdeserialize(InputSerializedData, int, boolean, ...)` */
    val hasStaticDeserializer: Boolean,
    /** Classes instantiated by its static `TLdeserialize` / `fromConstructor`, as written. */
    val instantiatedClasses: List<String>,
) {
    override fun toString() = "$packageName.$qualifiedName #${id?.toString(16)?.padStart(8, '0').orEmpty()}"
}

/**
 * Finds TL classes in Java sources by their shape: a `constructor` constant, static `TLdeserialize`,
 * `serializeToStream`, `readParams` or `deserializeResponse`. Reads sources only, never compiled code,
 * so the generation does not depend on building the app.
 */
object TgnetSourceScanner {
    fun scan(files: Collection<File>, onParseError: (File) -> Unit): List<TgnetClass> {
        return files.flatMap { file -> scan(file) ?: emptyList<TgnetClass>().also { onParseError(file) } }.distinct()
    }

    private fun scan(file: File): List<TgnetClass>? {
        val unit = JavaParser().parse(file).takeIf { it.isSuccessful }?.result?.orElse(null) ?: return null
        val packageName = unit.packageDeclaration.map { it.nameAsString }.orElse("")
        return unit.findAll(ClassOrInterfaceDeclaration::class.java).mapNotNull { toTgnetClass(packageName, it) }
    }

    private fun toTgnetClass(packageName: String, cls: ClassOrInterfaceDeclaration): TgnetClass? {
        val constructorField = cls.fields
            .filter { it.isStatic && it.commonType.asString() == "int" }
            .flatMap { it.variables }
            .firstOrNull { it.nameAsString == "constructor" }
        val id = constructorField?.initializer?.orElse(null)
            ?.takeIf { it.isIntegerLiteralExpr }
            ?.asIntegerLiteralExpr()?.asNumber()?.toInt()?.toUInt()

        val staticDeserializers = cls.methods.filter {
            it.isStatic && (it.nameAsString == "TLdeserialize" || it.nameAsString == "fromConstructor")
        }
        val hasStaticDeserializer = staticDeserializers.any {
            it.hasParams("InputSerializedData", "int", "boolean", exact = false)
        }
        val hasSerializeToStream = cls.methods.any {
            it.nameAsString == "serializeToStream" && it.isPublic && it.type.asString() == "void" &&
                it.hasParams("OutputSerializedData")
        }
        val hasReadParams = cls.methods.any {
            it.nameAsString == "readParams" && it.isPublic && it.type.asString() == "void" &&
                it.hasParams("InputSerializedData", "boolean")
        }
        val hasDeserializeResponse = cls.methods.any {
            it.nameAsString == "deserializeResponse" && it.isPublic && it.type.asString() == "TLObject" &&
                it.hasParams("InputSerializedData", "int", "boolean")
        }
        if (constructorField == null && !hasStaticDeserializer && !hasSerializeToStream && !hasReadParams && !hasDeserializeResponse) {
            return null
        }
        return TgnetClass(
            packageName = packageName,
            qualifiedName = qualifiedName(cls),
            simpleName = cls.nameAsString,
            id = id,
            hasStaticDeserializer = hasStaticDeserializer,
            instantiatedClasses = staticDeserializers
                .flatMap { method -> method.findAll(ObjectCreationExpr::class.java).map { it.typeAsString } }
                .distinct(),
        )
    }

    private fun MethodDeclaration.hasParams(vararg types: String, exact: Boolean = true): Boolean {
        if (if (exact) parameters.size != types.size else parameters.size < types.size) return false
        return types.withIndex().all { (i, type) -> parameters[i].type.asString() == type }
    }

    private fun qualifiedName(cls: ClassOrInterfaceDeclaration): String {
        val parent = cls.parentNode.orElse(null)
        return if (parent is ClassOrInterfaceDeclaration) qualifiedName(parent) + "." + cls.nameAsString else cls.nameAsString
    }
}
