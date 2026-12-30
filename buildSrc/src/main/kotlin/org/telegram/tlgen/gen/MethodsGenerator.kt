package org.telegram.tlgen.gen

import org.telegram.tlgen.lang.Directive
import org.telegram.tlgen.lang.TlgenEntry
import org.telegram.tlgen.lang.TlgenException
import org.telegram.tlgen.lang.TlgenNames
import org.telegram.tlgen.lang.TlgenParser
import org.telegram.tlgen.lang.TlgenResolver
import org.telegram.tlgen.lang.TlgenType
import org.telegram.tlgen.lang.TypeMap
import org.telegram.tlgen.model.ClassKind
import org.telegram.tlgen.model.ClassSpec
import org.telegram.tlgen.model.DeserializerSpec
import org.telegram.tlgen.model.EnumConstant
import org.telegram.tlgen.model.EnumSpec
import org.telegram.tlgen.model.FieldSpec
import org.telegram.tlgen.model.ParamKind
import org.telegram.tlgen.schema.TlDef
import org.telegram.tlgen.schema.TlgenSchema
import java.io.File

/**
 * Generates a class for every method listed in methods.tlgen: `method messages.getHistory#4423e6c5` ->
 * `TLMethod_messages_getHistory`, one file per class. `method deprecated ...` -> `TLMethod_..._layerN`, N is the last
 * layer with this id.
 *
 * The same for the constructors of the types in classes.tlgen: `type Update { constructor updateSavedGifs#... }` ->
 * `TLGen_Update_updateSavedGifs`, a subclass of `TLGen_Update`, which is generated too and reads them. A type lists all its constructors
 * of the actual layer, the ones without a class with `ignore`. A type with one constructor is written without `type` and has no
 * parent, the class is named after the type: `constructor users.userFull#...` -> `TLGen_users_UserFull`.
 * With classes for its old ids (`upgrade`, `external`) it is written with `type` and has a parent.
 *
 * `enum ProfileTab { ... }` is a type whose constructors have no params: one Java enum `TLGen_ProfileTab`.
 *
 * The list is explicit, so a new scheme can't change a class unnoticed: an id that is not in the actual layer has to be
 * marked as deprecated or replaced, otherwise the build fails.
 *
 * Reads only the scheme and the lists, never the Java sources: the generated classes and the
 * hand-written ones are compiled together and may use each other.
 */
class MethodsGenerator(private val schema: TlgenSchema, private val handWritten: TypeMap) {
    /** @param notListed methods of the actual layer that are not in methods.tlgen */
    class Result(val methods: Int, val constructors: Int, val notListed: Int)

    /** Outer classes of the org.telegram.tgnet.tl package that the types refer to. */
    private val tlOuters = handWritten.map.values.map { it.substringBefore('.') }.filter { it != "TLRPC" }.toSet()

    /**
     * @param methodsFile methods.tlgen
     * @param classesFile classes.tlgen, a module may have none
     * @param outputDir root of the generated sources, belongs to the generator: everything else in it is deleted
     * @param commonFile methods.tlgen of the module this one depends on: the same method can't be in both
     * @param commonClassesFile classes.tlgen of that module: its classes are available, the same type can't be in both
     */
    fun generate(methodsFile: File, classesFile: File?, outputDir: File, commonFile: File? = null, commonClassesFile: File? = null): Result {
        val common = commonFile?.let { f -> TlgenParser.parseMethods(f).associateBy { it.magic } }.orEmpty()
        val generated = generatedTypes(classesFile)
        val commonTypes = generatedTypes(commonClassesFile).associateBy { it.name }
        generated.firstOrNull { it.name in commonTypes }?.let {
            throw TlgenException("${classesFile!!.name}:${it.lines.line}: type ${it.name} is already in classes.tlgen of TMessagesProj, line ${commonTypes.getValue(it.name).lines.line}")
        }
        generated.firstOrNull { handWritten[it.name] != null }?.let {
            throw TlgenException("${classesFile!!.name}:${it.lines.line}: the class of the type ${it.name} is generated, remove ${it.name} from types.tlgen")
        }
        val types = TypeMap(
            handWritten.map + (commonTypes.values + generated).associate { it.name to typeClassName(it.name) },
            enums = (commonTypes.values + generated).filter { it.lines.isEnum }.map { it.name }.toSet(),
        )
        val specs = resolveAll(TlgenParser.parseMethods(methodsFile), methodsFile.name, types, common)
        val constructors = classesFile?.let { resolveTypes(generated, it.name, types) }.orEmpty()

        val dir = File(outputDir, PACKAGE.replace('.', '/'))
        val enums = generated.filter { it.lines.isEnum }.map { enumSpec(it, classesFile!!.name) }
        val classes = specs + withParents(constructors, generated, classesFile?.name)
        val sources = (classes + classes.flatMap { upgradeClasses(it) }).associate { it.name to source(JavaEmitter().emit(it), imports(it)) } +
            enums.associate { it.name to source(JavaEmitter().emit(it)) }
        val files = sources.mapKeys { File(dir, "${it.key}.java") }
        outputDir.walkBottomUp().filter { if (it.isFile) it !in files else it.list().isNullOrEmpty() }.forEach { it.delete() }
        dir.mkdirs()
        for ((file, text) in files) {
            if (!file.isFile || file.readText() != text) file.writeText(text)
        }
        val listed = specs.map { it.magic }.toSet()
        return Result(specs.size, constructors.size + enums.sumOf { it.constants.size }, schema.actualMethods().count { it.magic !in listed })
    }

    /** Reports the problems of all lines at once: a new layer usually changes several methods. */
    private fun resolveAll(entries: List<TlgenEntry>, origin: String, types: TypeMap, common: Map<UInt, TlgenEntry>, singles: Set<String> = emptySet()): List<ClassSpec> {
        val problems = mutableListOf<String>()
        val lines = HashMap<UInt, Int>()
        val specs = entries.mapNotNull { m ->
            try {
                lines.put(m.magic, m.line)?.let { throw TlgenException("$origin:${m.line}: #${m.magic.toString(16)} is already in line $it") }
                common[m.magic]?.let { throw TlgenException("$origin:${m.line}: ${m.tlName}#${m.magic.toString(16)} is already in methods.tlgen of TMessagesProj, line ${it.line}") }
                resolve(m, origin, types, singles)
            } catch (e: TlgenException) {
                problems.add(e.message!!)
                null
            }
        }
        if (problems.isNotEmpty()) throw TlgenException(problems.joinToString("\n"))
        specs.groupBy { it.name }.values.firstOrNull { it.size > 1 }?.let { throw TlgenException("$origin: several classes are named ${it.first().name}") }
        return specs
    }

    /** The constructors that get a class. Reports the problems of all types at once. */
    private fun resolveTypes(listed: List<GeneratedType>, origin: String, types: TypeMap): List<ClassSpec> {
        val problems = mutableListOf<String>()
        fun check(body: () -> Unit) = try { body() } catch (e: TlgenException) { problems.add(e.message!!) }

        val seen = HashMap<String, Int>()
        for (t in listed) {
            fun fail(line: Int, msg: String): Nothing = throw TlgenException("$origin:$line: $msg")
            val type = t.lines
            check { seen.put(t.name, type.line)?.let { fail(type.line, "type ${t.name} is already in line $it") } }
            val actual = schema.actualConstructors(t.name)
            if (actual.isEmpty()) {
                problems.add("$origin:${type.line}: type ${t.name} is not in layer ${schema.actualLayer}")
                continue
            }
            val entries = type.constructors + type.ignored
            for (e in entries) check {
                val def = schema.latest(e.magic, method = false)
                if (def != null && def.type != t.name) fail(e.line, "${id(e.tlName, e.magic)} is a constructor of ${def.type}, not ${t.name}")
            }
            for (e in type.ignored) check { find(e, origin, "ignore") }
            // the classes are checked by resolveAll
            entries.groupBy { it.magic }.values.filter { it.size > 1 && (type.isEnum || it.any { e -> e in type.ignored }) }
                .forEach { check { fail(it[1].line, "${id(it[1].tlName, it[1].magic)} is already in line ${it[0].line}") } }
            val upgrades = type.constructors.flatMap { it.directives.filterIsInstance<Directive.Upgrade>() }
            for ((magic, lines) in (entries.map { it.magic to it.line } + upgrades.map { it.magic to it.line }).groupBy({ it.first }, { it.second })) {
                val u = upgrades.firstOrNull { it.magic == magic } ?: continue
                if (lines.size > 1) check { fail(lines.max(), "${id(u.tlName, magic)} is already in line ${lines.min()}") }
            }
            val ids = entries.map { it.magic }.toSet()
            val missing = actual.filter { it.magic !in ids }
            if (t.isSingle && hasOldIds(entries[0])) {
                problems.add("$origin:${type.line}: `upgrade` and `external` need a common parent, write `type ${t.name} { ... }` around the constructor")
            } else if (t.isSingle) {
                // a new id of the same constructor is reported by its line
                if (missing.any { it.name != type.constructors[0].tlName }) {
                    problems.add("$origin:${type.line}: type ${t.name} has ${actual.size} constructors in layer ${schema.actualLayer}. Write all of them, " +
                        "with `ignore` instead of `constructor` if a class should not be generated:\n" +
                        actual.joinToString("\n", "type ${t.name} {\n", "\n}") { "    constructor ${id(it.name, it.magic)}" })
                }
            } else if (missing.isNotEmpty()) {
                problems.add("$origin:${type.line}: type ${t.name} has no line for ${missing.size} constructors of layer ${schema.actualLayer}. " +
                    "Add them, with `ignore` instead of `constructor` if a class should not be generated:\n" +
                    missing.joinToString("\n") { "    constructor ${id(it.name, it.magic)}" })
            } else if (type.constructors.isEmpty()) {
                problems.add("$origin:${type.line}: type ${t.name} has no `constructor`, move it to types.tlgen")
            } else if (type.isEnum) {
                for (c in type.constructors) check { checkConstant(c, find(c, origin, "constructor"), t, origin) }
            } else if (entries.size == 1 && !hasOldIds(entries[0])) {
                problems.add("$origin:${type.line}: type ${t.name} has one constructor, write it without `type ${t.name} { }`")
            }
        }
        val singles = listed.filter { it.isSingle }.map { it.name }.toSet()
        var specs = emptyList<ClassSpec>()
        check { specs = resolveAll(listed.filter { !it.lines.isEnum }.flatMap { it.lines.constructors }, origin, types, emptyMap(), singles) }
        if (problems.isNotEmpty()) throw TlgenException(problems.distinct().joinToString("\n"))
        return specs
    }

    private fun hasOldIds(e: TlgenEntry) = e.directives.any { it is Directive.Upgrade || it is Directive.External }

    private fun checkConstant(c: TlgenEntry, def: TlDef, t: GeneratedType, origin: String) {
        val id = id(c.tlName, c.magic)
        val problem = when {
            def.params.isNotEmpty() -> "$id has params, an enum can't have them: write `type ${t.name}`"
            c.directives.isNotEmpty() -> "$id: a constant of an enum has no directives"
            c.open -> "$id: a constant of an enum can't be `open`"
            else -> return
        }
        throw TlgenException("$origin:${c.line}: $problem")
    }

    /** The lines are checked by [resolveTypes]. */
    private fun enumSpec(t: GeneratedType, origin: String) = EnumSpec(typeClassName(t.name), t.name, t.lines.constructors.map { c ->
        val suffix = if (c.deprecated) "_layer${find(c, origin, "constructor").lastLayer}" else ""
        EnumConstant(TlgenNames.defaultJavaName(c.tlName.substringAfterLast('.')) + suffix, c.magic)
    })

    private class GeneratedType(val lines: TlgenType, val name: String) {
        /** The class of its only constructor is the class of the type. */
        val isSingle get() = lines.name == null
    }

    private fun generatedTypes(file: File?): List<GeneratedType> =
        file?.let { f -> TlgenParser.parseTypes(f).map { GeneratedType(it, typeName(it, f.name)) } }.orEmpty()

    private fun typeName(type: TlgenType, origin: String): String = type.name ?: type.constructors.single().let { c ->
        schema.latest(c.magic, method = false)?.type
            ?: throw TlgenException("$origin:${c.line}: ${id(c.tlName, c.magic)} is in no layer of the scheme up to ${schema.actualLayer}")
    }

    private fun id(name: String, magic: UInt) = "$name#${magic.toString(16)}"

    /** The definition of a line; fails if the scheme and the line disagree. [keyword] starts the line. */
    private fun find(m: TlgenEntry, origin: String, keyword: String): TlDef {
        fun fail(msg: String): Nothing = throw TlgenException("$origin:${m.line}: $msg")
        val id = id(m.tlName, m.magic)
        val def = schema.latest(m.magic, m.isMethod) ?: fail("$id is in no layer of the scheme up to ${schema.actualLayer}")
        if (def.name != m.tlName) fail("#${m.magic.toString(16)} is ${def.name}, not ${m.tlName}")
        val isActual = schema.actualLayer in def.layers
        if (isActual && m.deprecated) fail("$id is in layer ${schema.actualLayer}, remove `deprecated`")
        if (!isActual && !m.deprecated) {
            val now = schema.byName(m.tlName, schema.actualLayer, m.isMethod)
            fail("$id is not in layer ${schema.actualLayer}, the last one is ${def.lastLayer}. " +
                (if (now != null) "Now it is #${now.magic.toString(16)}: replace the id" else "It is removed: delete the line") +
                (if (keyword == "ignore") "" else " or write `$keyword deprecated $id`"))
        }
        return def
    }

    /** @param singles the types whose only constructor is the class of the type */
    private fun resolve(m: TlgenEntry, origin: String, types: TypeMap, singles: Set<String>): ClassSpec {
        val def = find(m, origin, if (m.isMethod) "method" else "constructor")
        val isSingle = !m.isMethod && def.type in singles
        val name = when {
            m.isMethod -> className(m.tlName)
            isSingle -> typeClassName(def.type)
            else -> constructorClassName(def.type, m.tlName)
        } + if (m.deprecated) "_layer${def.lastLayer}" else ""
        checkExternals(m, origin)
        return TlgenResolver(types).resolve(m, def, origin, name, parent = if (m.isMethod || isSingle) null else types[def.type], upgrades = upgrades(m, origin))
    }

    /** Whether the class exists and has another id is checked by javac: they are the cases of one `switch`. */
    private fun checkExternals(m: TlgenEntry, origin: String) {
        val names = HashMap<String, Int>()
        for (e in m.directives.filterIsInstance<Directive.External>()) {
            fun fail(msg: String): Nothing = throw TlgenException("$origin:${e.line}: external ${e.name}: $msg")
            if (m.isMethod) fail("a method is never read, it has no old ids")
            if (m.deprecated) fail("only a constructor of layer ${schema.actualLayer} can have it")
            names.put(e.name, e.line)?.let { fail("it is already in line $it") }
        }
    }

    /** The definitions of the old ids that are read into the class of [m]. */
    private fun upgrades(m: TlgenEntry, origin: String): List<Pair<Directive.Upgrade, TlDef>> = m.directives.filterIsInstance<Directive.Upgrade>().map { u ->
        fun fail(msg: String): Nothing = throw TlgenException("$origin:${u.line}: upgrade ${id(u.tlName, u.magic)}: $msg")
        if (m.isMethod) fail("a method is never read, it has no old ids")
        if (m.deprecated) fail("only a constructor of layer ${schema.actualLayer} can have it")
        val def = schema.latest(u.magic, method = false) ?: fail("it is in no layer of the scheme up to ${schema.actualLayer}")
        if (def.name != u.tlName) fail("the id is ${def.name}")
        if (def.name != m.tlName) fail("it is not an old id of ${m.tlName}")
        if (schema.actualLayer in def.layers) fail("it is in layer ${schema.actualLayer}, not an old one")
        u to def
    }

    /**
     * The constructors with the abstract class of every type that has several of them: it creates them by the id. The parent declares
     * the fields listed with `shared`, as the constructors would do it. If the type has one constructor and classes for its old ids, the
     * parent declares all its fields. A `custom` line of a shared field may have an initial value of its own, the constructor assigns it.
     */
    private fun withParents(constructors: List<ClassSpec>, listed: List<GeneratedType>, origin: String?): List<ClassSpec> {
        val lines = listed.associate { it.name to it.lines }
        val byType = constructors.filter { it.superType != "TLObject" }.groupBy { schema.latest(it.magic!!, method = false)!!.type }
        val problems = mutableListOf<String>()
        val fields = byType.mapValues { (type, specs) ->
            val shared = lines.getValue(type).fields
            if (specs.size == 1 && lines.getValue(type).ignored.isEmpty()) {
                if (shared.isNotEmpty()) problems.add("$origin:${shared.values.min()}: type $type has one constructor, the parent declares all its fields: remove `shared`")
                return@mapValues specs[0].fields.filter { !it.isPrivate }
            }
            shared.mapNotNull { (name, line) ->
                val all = specs.flatMap { spec -> spec.fields.filter { it.name == name }.map { spec to it } }
                val common = all.filterNot { (spec, field) -> isCustomInit(spec, field) }.ifEmpty { all }.map { it.second }
                val declared = (common + all.map { it.second.copy(init = common.firstOrNull()?.init) }).distinct()
                when {
                    declared.isEmpty() -> "$name is a param of no constructor"
                    declared.any { it.isPrivate } -> "$name is a flags word, every constructor that has it needs `public $name`"
                    declared.size > 1 -> "$name has different types or initial values: " + declared.joinToString { it.javaType + if (it.init != null) " = ${it.init}" else "" }
                    else -> return@mapNotNull declared.single()
                }.let { problems.add("$origin:$line: type $type: shared: $it") }
                null
            }
        }
        if (problems.isNotEmpty()) throw TlgenException(problems.joinToString("\n"))
        val children = constructors.map { c ->
            val inherited = fields[schema.latest(c.magic!!, method = false)!!.type].orEmpty().associateBy { it.name }
            if (c.superType == "TLObject" || inherited.isEmpty()) c else c.copy(
                fields = c.fields.filter { it.name !in inherited },
                inheritedInits = c.fields.filter { f -> inherited[f.name]?.let { it.init != f.init } == true },
            )
        }
        return children + byType.map { (type, specs) ->
            val name = typeClassName(type)
            ClassSpec(
                name = name, kind = ClassKind.ABSTRACT, superType = "TLObject", tlName = type, magic = null,
                fields = fields.getValue(type), params = emptyList(), read = false, write = false, autoFlags = emptyList(),
                deserializer = DeserializerSpec.Parent(specs.flatMap { it.readers }), response = null,
                externals = specs.flatMap { it.externals },
            )
        }
    }

    /** `custom String title = "DELETED"` of a constructor without `title`, other constructors have it as a param. */
    private fun isCustomInit(spec: ClassSpec, field: FieldSpec) = field.init != null && spec.params.none { it.javaName == field.name }

    /** An old id has a class that only reads: the writer of the actual class writes the actual id. */
    private fun upgradeClasses(actual: ClassSpec): List<ClassSpec> = actual.upgrades.map { u ->
        ClassSpec(
            name = u.name, kind = ClassKind.CONSTRUCTOR, superType = actual.name, tlName = null, magic = u.magic,
            fields = emptyList(), params = u.params, read = true, write = false, autoFlags = emptyList(),
            deserializer = null, response = null, clearedBits = u.clearedBits, setBits = u.setBits, droppedBits = u.droppedBits, isFinal = true, isPublic = false,
        )
    }

    /** The methods of `convert`. Of the classes with `external` only the one with the `switch` uses the hand-written ones. */
    private fun imports(spec: ClassSpec): List<String> = spec.params.mapNotNull { it.convert?.import } +
        spec.externals.filter { e -> (spec.deserializer as? DeserializerSpec.Parent)?.cases.orEmpty().contains(e.name) }.map { it.import }

    private fun source(body: String, extraImports: List<String> = emptyList()): String {
        val header = "// Generated from the TL scheme by generateTlMethods, do not edit.\n\npackage $PACKAGE;\n"
        val imports = (requiredImports(body) + extraImports).distinct().sorted()
        val (java, other) = imports.partition { it.startsWith("java.") }
        return listOf(other, java).filter { it.isNotEmpty() }
            .joinToString("", prefix = header + "\n") { group -> group.joinToString("") { "import $it;\n" } + "\n" } + body
    }

    /** Classes used by the generated [code], none of them is in its package. */
    private fun requiredImports(code: String): List<String> {
        val needed = mutableListOf<String>()
        fun uses(name: String) = Regex("(?<![\\w.])${Regex.escape(name)}\\b").containsMatchIn(code)
        TGNET_CLASSES.filter { uses(it) }.forEach { needed.add("org.telegram.tgnet.$it") }
        if (uses("ArrayList")) needed.add("java.util.ArrayList")
        if (code.contains("@Keep")) needed.add("androidx.annotation.Keep")
        Regex("(?<![\\w.])(TL_[a-z]+)\\.").findAll(code).map { it.groupValues[1] }.toSet().filter { it in tlOuters }.forEach { needed.add("org.telegram.tgnet.tl.$it") }
        return needed
    }

    companion object {
        private const val PACKAGE = "org.telegram.tlgen"
        private const val PREFIX = "TLMethod_"
        private val TGNET_CLASSES = listOf("TLObject", "TLMethod", "TLEnum", "TLEnumObject", "TLParseException", "Vector", "VectorLegacy", "InputSerializedData", "OutputSerializedData", "NativeByteBuffer", "TLRPC")

        /** `messages.getHistory` -> `TLMethod_messages_getHistory`, `invokeWithLayer` -> `TLMethod_invokeWithLayer`. */
        fun className(method: String): String =
            PREFIX + method.replace('.', '_')

        /** `Update` -> `TLGen_Update`, `messages.Chats` -> `TLGen_messages_Chats`. */
        fun typeClassName(type: String): String = "TLGen_" + type.replace('.', '_')

        /**
         * `updateSavedGifs` of `Update` -> `TLGen_Update_updateSavedGifs`, `messages.stickers` of `messages.Stickers` ->
         * `TLGen_messages_Stickers_stickers`: the namespace of the type is not repeated.
         */
        fun constructorClassName(type: String, constructor: String): String =
            typeClassName(type) + "_" + constructor.removePrefix(type.substringBeforeLast('.', "") + ".").replace('.', '_')
    }
}
