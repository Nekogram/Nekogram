package org.telegram.tlgen

import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration
import com.github.javaparser.ast.body.FieldDeclaration
import com.github.javaparser.ast.body.MethodDeclaration
import com.github.javaparser.ast.comments.Comment
import org.telegram.tlgen.java.JClass
import org.telegram.tlgen.java.JavaSources

/** Exploratory statistics over the hand-written sources, used while designing the generator. */
object TlgenStats {
    fun fingerprint(c: JClass, m: MethodDeclaration): String {
        var s = m.toString().replace(Regex("//[^\n]*"), "")
        s = s.replace(c.name, "#C")
        s = s.replace(Regex("\\s+"), " ")
        return s
    }

    fun run(sources: JavaSources) {
        val counts = LinkedHashMap<String, MutableMap<String, Int>>()
        fun inc(group: String, key: String) {
            val m = counts.getOrPut(group) { LinkedHashMap() }
            m[key] = (m[key] ?: 0) + 1
        }

        for (c in sources.classes) {
            val kind = when {
                c.isAbstract -> "abstract"
                c.superName == "TLMethod" -> "tlmethod"
                c.method("deserializeResponse").isNotEmpty() -> "method-untyped"
                else -> "constructor"
            }
            inc("kind", kind)
            for (m in c.method("TLdeserialize")) {
                val fp = fingerprint(c, m)
                    .replace(Regex("case [A-Za-z0-9_.]+\\.constructor: (result = )?(return )?new [A-Za-z0-9_.]+\\(\\);( break;)?"), "case..")
                    .replace(Regex("(case\\.\\. )+"), "case.. ")
                inc("TLdeserialize/$kind", fp)
            }
            for (m in c.method("deserializeResponse") + c.method("deserializeResponseT")) {
                val fp = fingerprint(c, m).replace(Regex("return [A-Za-z0-9_.]+\\.TLdeserialize"), "return #T.TLdeserialize")
                inc("deserializeResponse", fp.take(300))
            }
            val known = setOf("readParams", "serializeToStream", "TLdeserialize", "fromConstructor", "deserializeResponse", "deserializeResponseT")
            c.methods.filter { it.nameAsString !in known }.forEach { inc("extraMethod", it.nameAsString) }
            c.members.forEach { m ->
                when (m) {
                    is MethodDeclaration, is FieldDeclaration -> {}
                    is ClassOrInterfaceDeclaration -> inc("extraMember", "nested class")
                    else -> inc("extraMember", m.javaClass.simpleName)
                }
            }
            c.fields.filter { "static" in it.modifiers && it.name != "constructor" }.forEach { inc("staticField", it.name) }
            c.instanceFields.forEach { f ->
                inc("fieldModifiers", f.modifiers.joinToString(" "))
                if (f.annotations.isNotEmpty()) inc("fieldAnnotation", f.annotations.joinToString())
                if (f.comment != null) inc("fieldComment", "yes")
            }
            inc("classModifiers", c.modifiers.joinToString(" "))
            if (c.annotations.isNotEmpty()) inc("classAnnotation", c.annotations.joinToString())
            if (c.comment != null) inc("classComment", "yes")
            if (c.implemented.isNotEmpty()) inc("implements", c.implemented.joinToString())
            val comments: List<Comment> = c.decl.allContainedComments
            if (comments.isNotEmpty()) inc("containedComments", "classes with comments")
        }

        for ((group, m) in counts) {
            println("== $group (${m.values.sum()})")
            m.entries.sortedByDescending { it.value }.take(if (group.startsWith("TLdeserialize") || group == "deserializeResponse") 12 else 25)
                .forEach { println("  ${it.value}  ${it.key.take(400)}") }
        }
    }
}
