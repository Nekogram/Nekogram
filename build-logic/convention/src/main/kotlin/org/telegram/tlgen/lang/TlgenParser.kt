package org.telegram.tlgen.lang

import java.io.File
import org.telegram.schemetests.tl.TlType
import org.telegram.tlgen.model.MethodRef

/** Line based parser of methods.tlgen and classes.tlgen. */
object TlgenParser {
    // [open] method|constructor [deprecated] name#magic [{]
    private val entryRegex = Regex("^(open\\s+)?(method|constructor)\\s+(deprecated\\s+)?([A-Za-z0-9_.]+)#([0-9a-f]{1,8})\\s*(\\{)?$")
    private val ignoreRegex = Regex("^ignore\\s+([A-Za-z0-9_.]+)#([0-9a-f]{1,8})$")
    private val idRegex = Regex("^([A-Za-z0-9_.]+)#([0-9a-f]{1,8})$")
    private val classRegex = Regex("^((?:[a-z][A-Za-z0-9_]*\\.)+)([A-Z]\\w*)((?:\\.\\w+)*)$")
    // field = package.Outer[.Nested].method(oldParam:oldType)
    private val convertRegex = Regex("^(\\w+)\\s*=\\s*((?:[a-z][A-Za-z0-9_]*\\.)+)([A-Z]\\w*)((?:\\.\\w+)+)\\((\\w+)\\s*:\\s*([A-Za-z0-9_.<>]+)\\)$")
    private val sharedRegex = Regex("^shared\\s+(\\w+(?:\\s*,\\s*\\w+)*)$")
    private val typeRegex = Regex("^(type|enum)\\s+([A-Za-z0-9_.]+)\\s*\\{$")

    /** methods.tlgen: the methods that get a class, one per line. */
    fun parseMethods(file: File): List<TlgenEntry> {
        val lines = Lines(file)
        val methods = mutableListOf<TlgenEntry>()
        while (lines.next()) methods.add(parseEntry(lines, "method") ?: lines.fail("expected: [open] method [deprecated] <namespace.name>#<id>, got: ${lines.text}"))
        return methods
    }

    /** classes.tlgen: types with all their constructors, `type Update { ... }` and `enum ProfileTab { ... }`, and single constructors, `constructor users.userFull#3b6d152e`. */
    fun parseTypes(file: File): List<TlgenType> {
        val lines = Lines(file)
        val types = mutableListOf<TlgenType>()
        while (lines.next()) {
            val single = parseEntry(lines, "constructor")
            if (single != null) {
                types.add(TlgenType(null, listOf(single), emptyList(), single.line))
                continue
            }
            val m = typeRegex.find(lines.text) ?: lines.fail("expected: type <Type> {, enum <Type> { or [open] constructor <name>#<id>, got: ${lines.text}")
            val line = lines.number
            val constructors = mutableListOf<TlgenEntry>()
            val ignored = mutableListOf<TlgenEntry>()
            val fields = LinkedHashMap<String, Int>()
            val isEnum = m.groupValues[1] == "enum"
            lines.block("${m.groupValues[1]} ${m.groupValues[2]}") {
                val ignore = ignoreRegex.find(lines.text)
                val shared = sharedRegex.find(lines.text)
                if (shared != null) {
                    if (isEnum) lines.fail("shared: an enum has no fields")
                    for (name in shared.groupValues[1].split(',').map { it.trim() }) fields.put(name, lines.number)?.let { lines.fail("shared: $name is already in line $it") }
                } else if (ignore != null) {
                    ignored.add(TlgenEntry(false, ignore.groupValues[1], ignore.groupValues[2].toUInt(16), false, emptyList(), lines.number))
                } else {
                    constructors.add(parseEntry(lines, "constructor") ?: lines.fail("expected: [open] constructor [deprecated] <name>#<id>, ignore <name>#<id> or shared <name>, <name>, got: ${lines.text}"))
                }
            }
            types.add(TlgenType(m.groupValues[2], constructors, ignored, line, fields, isEnum))
        }
        return types
    }

    /** The entry in the current line with its block of directives, null if the line is something else. */
    private fun parseEntry(lines: Lines, keyword: String): TlgenEntry? {
        val m = entryRegex.find(lines.text)?.takeIf { it.groupValues[2] == keyword } ?: return null
        val line = lines.number
        val directives = mutableListOf<Directive>()
        if (m.groupValues[6] == "{") {
            lines.block("$keyword ${m.groupValues[4]}") { directives.add(parseDirective(lines.text, lines.number) { lines.fail(it) }) }
        }
        return TlgenEntry(
            isMethod = keyword == "method", tlName = m.groupValues[4], magic = m.groupValues[5].toUInt(16),
            deprecated = m.groupValues[3].isNotEmpty(), directives = directives, line = line, open = m.groupValues[1].isNotEmpty(),
        )
    }

    /** Not empty lines of a file without comments. */
    private class Lines(private val file: File) {
        private val all = file.readLines()
        var number = 0
            private set
        var text = ""
            private set

        fun next(): Boolean {
            while (number < all.size) {
                text = stripComment(all[number++]).trim()
                if (text.isNotEmpty()) return true
            }
            return false
        }

        /** Calls [body] for every line up to the closing `}`. */
        fun block(name: String, body: () -> Unit) {
            val start = number
            while (true) {
                if (!next()) throw TlgenException("${file.name}:$start: unterminated $name")
                if (text == "}") return
                body()
            }
        }

        fun fail(msg: String): Nothing = throw TlgenException("${file.name}:$number: $msg")
    }

    private fun stripComment(line: String): String {
        // comments start with # (at the line start or after a space) or // outside of string/char literals
        var inStr = false
        var inChar = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '\\' && (inStr || inChar) -> i++
                c == '"' && !inChar -> inStr = !inStr
                c == '\'' && !inStr -> inChar = !inChar
                !inStr && !inChar && c == '#' && (i == 0 || line[i - 1].isWhitespace()) -> return line.substring(0, i)
                !inStr && !inChar && c == '/' && i + 1 < line.length && line[i + 1] == '/' -> return line.substring(0, i)
            }
            i++
        }
        return line
    }

    private fun parseDirective(line: String, ln: Int, fail: (String) -> Nothing): Directive {
        val keyword = line.substringBefore(' ')
        val rest = line.substringAfter(' ', "").trim()
        return when (keyword) {
            "deserializer" -> {
                if (rest.isNotEmpty()) fail("unexpected: $rest")
                Directive.Deserializer(ln)
            }
            "custom" -> {
                val (type, after) = splitType(rest) ?: fail("expected: custom <Type> <name> [= init]")
                val name = after.substringBefore('=').trim()
                val init = if (after.contains('=')) after.substringAfter('=').trim() else null
                if (!name.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))) fail("bad field name: $name")
                Directive.Custom(type, name, init, ln)
            }
            "init" -> {
                if (!rest.contains('=')) fail("expected: init <field> = <expr>")
                Directive.Init(rest.substringBefore('=').trim(), rest.substringAfter('=').trim(), ln)
            }
            "type" -> Directive.Type(rest.substringBefore(' '), rest.substringAfter(' ').trim(), ln)
            "rename" -> {
                val parts = rest.split(Regex("\\s+"))
                if (parts.size != 2) fail("expected: rename <tlParam> <javaName>")
                Directive.Rename(parts[0], parts[1], ln)
            }
            "boxed" -> Directive.Boxed(names(rest).ifEmpty { fail("expected: boxed <field>, <field>") }, ln)
            "manual" -> Directive.Manual(names(rest), ln)
            "public" -> Directive.Public(names(rest), ln)
            "flag" -> {
                val m = Regex("^([A-Za-z_][A-Za-z0-9_]*)\\.([0-9]+)\\s*=\\s*(.+)$").find(rest) ?: fail("expected: flag <field>.<bit> = <condition>")
                Directive.Flag(m.groupValues[1], m.groupValues[2].toInt(), m.groupValues[3].trim(), ln)
            }
            "upgrade" -> {
                val m = idRegex.find(rest) ?: fail("expected: upgrade <name>#<id>")
                Directive.Upgrade(m.groupValues[1], m.groupValues[2].toUInt(16), ln)
            }
            "convert" -> {
                val m = convertRegex.find(rest) ?: fail("expected: convert <field> = <full method name>(<old param>:<old type>), the type is without its flag, " +
                    "like convert theme = org.telegram.messenger.utils.tlutils.TLChatThemeHelper.ofEmoticon(theme_emoticon:string)")
                val (field, pkg, outer, method, oldName, oldType) = m.destructured
                Directive.Convert(field, MethodRef(outer + method, pkg + outer), oldName, TlType.parse(oldType, emptySet()) as TlType.Value, ln)
            }
            "drop" -> Directive.Drop(names(rest).ifEmpty { fail("expected: drop <old param>, <old param>") }, ln)
            "external" -> {
                val m = classRegex.find(rest) ?: fail("expected: external <full class name>, like org.telegram.tgnet.TLRPC.TL_userFull_layer134")
                val (pkg, outer, nested) = m.destructured
                Directive.External(outer + nested, pkg + outer, ln)
            }
            "noread", "read", "nowrite", "keep" -> {
                if (rest.isNotEmpty()) fail("unexpected: $rest")
                Directive.Toggle(keyword, ln)
            }
            else -> fail("unknown directive: $keyword")
        }
    }

    private fun names(list: String): List<String> = list.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /** Splits "ArrayList<Peer> name = ..." into the type (with balanced generics) and the rest. */
    private fun splitType(s: String): Pair<String, String>? {
        var depth = 0
        for ((i, c) in s.withIndex()) {
            when (c) {
                '<' -> depth++
                '>' -> depth--
                ' ' -> if (depth == 0) return s.substring(0, i) to s.substring(i + 1).trim()
            }
        }
        return null
    }
}
