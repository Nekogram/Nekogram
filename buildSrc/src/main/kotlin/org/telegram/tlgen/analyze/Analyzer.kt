package org.telegram.tlgen.analyze

import com.github.javaparser.JavaParser
import com.github.javaparser.ParserConfiguration
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration
import com.github.javaparser.ast.body.FieldDeclaration
import com.github.javaparser.ast.body.MethodDeclaration
import com.github.javaparser.ast.expr.AssignExpr
import com.github.javaparser.ast.expr.ConditionalExpr
import com.github.javaparser.ast.expr.Expression
import com.github.javaparser.ast.expr.IntegerLiteralExpr
import com.github.javaparser.ast.expr.MethodCallExpr
import com.github.javaparser.ast.expr.MethodReferenceExpr
import com.github.javaparser.ast.expr.NameExpr
import com.github.javaparser.ast.expr.ObjectCreationExpr
import com.github.javaparser.ast.expr.VariableDeclarationExpr
import com.github.javaparser.ast.stmt.BlockStmt
import com.github.javaparser.ast.stmt.ExpressionStmt
import com.github.javaparser.ast.stmt.ReturnStmt
import com.github.javaparser.ast.stmt.SwitchStmt
import org.telegram.tlgen.gen.JavaEmitter
import org.telegram.tlgen.java.JClass
import org.telegram.tlgen.java.JavaSources
import org.telegram.tlgen.model.AutoFlag
import org.telegram.tlgen.model.ClassKind
import org.telegram.tlgen.model.ClassSpec
import org.telegram.tlgen.model.DeserializerSpec
import org.telegram.tlgen.model.FieldSpec
import org.telegram.tlgen.model.FlagRef
import org.telegram.tlgen.model.ParamKind
import org.telegram.tlgen.model.ParamSpec
import org.telegram.tlgen.model.Prim
import org.telegram.tlgen.model.ResponseSpec
import org.telegram.tlgen.model.VecItem
import org.telegram.tlgen.model.VecPrim
import org.telegram.tlgen.schema.TlDef
import org.telegram.tlgen.schema.TlgenSchema
import org.telegram.tlgen.schema.flagBit
import org.telegram.schemetests.tl.TlType
import org.telegram.schemetests.tl.TlPrimitive

enum class Verdict { IDEAL, BORDERLINE, UNSUITABLE }

data class Reason(val verdict: Verdict, val code: String, val detail: String = "") {
    override fun toString() = if (detail.isEmpty()) code else "$code: $detail"
}

class ClassResult(
    val jclass: JClass,
    val def: TlDef?,
    val spec: ClassSpec?,
    val reasons: List<Reason>,
) {
    val verdict: Verdict = reasons.maxOfOrNull { it.verdict } ?: Verdict.IDEAL
}

class FamilyResult(
    val root: JClass,
    val members: List<ClassResult>,
) {
    val verdict: Verdict = members.maxOf { it.verdict }
    val tlType: String? = members.firstNotNullOfOrNull { it.def?.type }
}

/** Not a scheme class at all (no constructor id, not an abstract deserializer). */
class Analysis(
    val families: List<FamilyResult>,
    val nonScheme: List<JClass>,
) {
    val familyOf: Map<JClass, FamilyResult> = families.flatMap { f -> f.members.map { it.jclass to f } }.toMap()
}

class Analyzer(private val sources: JavaSources, private val schema: TlgenSchema) {

    private val javaKeywords = setOf(
        "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const", "continue",
        "default", "do", "double", "else", "enum", "extends", "final", "finally", "float", "for", "goto", "if",
        "implements", "import", "instanceof", "int", "interface", "long", "native", "new", "package", "private",
        "protected", "public", "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
        "throw", "throws", "transient", "try", "void", "volatile", "while", "true", "false", "null",
    )

    private val parser = JavaParser(ParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.BLEEDING_EDGE))

    fun superOf(c: JClass): JClass? {
        val s = c.superType ?: return null
        if (c.superName == "TLObject" || c.superName == "TLMethod") return null
        return sources.resolve(c, s)
    }

    fun ancestors(c: JClass): List<JClass> {
        val out = mutableListOf<JClass>()
        var cur = superOf(c)
        while (cur != null && cur !in out) {
            out.add(cur)
            cur = superOf(cur)
        }
        return out
    }

    fun rootOf(c: JClass): JClass = ancestors(c).lastOrNull() ?: c

    /** Abstract parents and non-abstract base classes without a constructor id. */
    fun isParent(c: JClass): Boolean = c.isAbstract || c.constructorId == null

    private fun isSchemeClass(c: JClass): Boolean =
        c.constructorId != null || (isParent(c) && c.method("TLdeserialize").isNotEmpty())

    fun run(): Analysis {
        val scheme = sources.classes.filter { isSchemeClass(it) }
        val nonScheme = sources.classes.filter { !isSchemeClass(it) }
        // families keep the order of the root in the sources
        val groups = LinkedHashMap<JClass, MutableList<JClass>>()
        for (c in scheme) groups.getOrPut(rootOf(c)) { mutableListOf() }.add(c)
        val descendants = HashMap<JClass, MutableList<JClass>>()
        for (c in scheme) for (a in ancestors(c)) descendants.getOrPut(a) { mutableListOf() }.add(c)

        val families = groups.map { (root, members) ->
            val all = if (root in members) members else listOf(root) + members
            FamilyResult(root, all.map { analyzeClass(it, descendants[it] ?: emptyList()) })
        }
        return Analysis(families, nonScheme)
    }

    // ---------------------------------------------------------------------------------------------------------------

    private fun pickDef(c: JClass): TlDef? {
        val magic = c.constructorId ?: return null
        val all = schema.find(magic)
        if (all.isEmpty()) return null
        val wantMethod = c.superName == "TLMethod" || c.method("deserializeResponseT").isNotEmpty() || c.method("deserializeResponse").isNotEmpty()
        val sameKind = all.filter { it.isMethod == wantMethod }.ifEmpty { all }
        val api = sameKind.filter { it.layers.any { l -> l > 0 } }
        val pool = api.ifEmpty { sameKind }
        return pool.maxWith(compareBy<TlDef> { it.layers.filter { l -> l > 0 }.maxOrNull() ?: 0 }.thenBy { it.layers.size })
    }

    private fun javaNameCandidates(tlName: String): List<String> {
        val cap = tlName.replaceFirstChar { it.uppercase() }
        val camel = tlName.split('_').mapIndexed { i, part -> if (i == 0) part else part.replaceFirstChar { it.uppercase() } }.joinToString("")
        return listOf(defaultJavaName(tlName), tlName, "_$tlName", "is$cap", camel).distinct()
    }

    private fun defaultJavaName(tlName: String): String =
        if (tlName in javaKeywords) "is" + tlName.replaceFirstChar { it.uppercase() } else tlName

    private fun candidateDefs(c: JClass): List<TlDef> {
        val magic = c.constructorId ?: return emptyList()
        val best = pickDef(c) ?: return emptyList()
        val all = schema.find(magic).filter { it.isMethod == best.isMethod }
        // the preferred variant first, then the other variants of the same magic from the newest
        return listOf(best) + all.filter { it != best }.sortedByDescending { it.layers.max() }
    }

    private fun analyzeClass(c: JClass, descendants: List<JClass>): ClassResult {
        val defs = candidateDefs(c)
        if (defs.size <= 1) return analyzeClass(c, descendants, defs.firstOrNull())
        var first: ClassResult? = null
        for (d in defs) {
            val r = analyzeClass(c, descendants, d)
            if (first == null) {
                first = r
                if (r.verdict != Verdict.UNSUITABLE) return r
                continue
            }
            if (r.verdict == Verdict.UNSUITABLE) continue
            // the class matches an older variant of the same constructor: fine if it simply was not updated,
            // suspicious if it already has some of the newer params
            val newest = defs.first()
            val newer = newest.params.map { it.name }.filter { n -> d.params.none { it.name == n } }
            val newerJava = newer.flatMap { javaNameCandidates(it) }.toSet()
            val partial = c.instanceFields.map { it.name }.filter { it in newerJava } +
                (r.spec?.autoFlags ?: emptyList()).filter { af -> newerJava.any { af.condition.contains(it) } }.map { it.condition }
            val extra = if (partial.isNotEmpty()) {
                Reason(Verdict.BORDERLINE, "partially-updated", "matches layer ${d.lastLayer}, has $partial of layer ${newest.lastLayer}, lacks ${newer.filter { n -> javaNameCandidates(n).none { it in partial } }}")
            } else {
                Reason(Verdict.IDEAL, "older-variant", "matches layer ${d.lastLayer}; layer ${newest.lastLayer} adds $newer")
            }
            return ClassResult(r.jclass, r.def, r.spec, r.reasons + extra)
        }
        return first!!
    }

    private fun analyzeClass(c: JClass, descendants: List<JClass>, picked: TlDef?): ClassResult {
        val reasons = mutableListOf<Reason>()
        fun border(code: String, detail: String = "") = reasons.add(Reason(Verdict.BORDERLINE, code, detail))
        fun bad(code: String, detail: String = "") = reasons.add(Reason(Verdict.UNSUITABLE, code, detail))

        structuralChecks(c, reasons)

        val def = if (isParent(c)) null else picked
        if (!isParent(c) && def == null) {
            bad("not-linked", "constructor ${c.constructorLiteral} is not in the scheme")
            return ClassResult(c, null, null, reasons)
        }
        if (isParent(c) && (c.method("readParams").isNotEmpty() || c.method("serializeToStream").isNotEmpty())) {
            bad("abstract-read-write", "abstract class has readParams/serializeToStream")
        }

        // fields owned by this class must be TL params of this class or of a descendant
        val familyParamNames = (listOf(c) + descendants).mapNotNull { pickDef(it) }
            .flatMap { d -> d.params.flatMap { javaNameCandidates(it.name) } }.toSet()
        val ancestorFields = ancestors(c).flatMap { a -> a.instanceFields.map { it.name to a } }.toMap()
        for (f in c.instanceFields) {
            if (f.name in ancestorFields) border("field-shadowed", "${f.name} also declared in ${ancestorFields[f.name]}")
        }

        val params = mutableListOf<ParamSpec>()
        val declaredHere = c.instanceFields.associateBy { it.name }
        val usedFields = mutableSetOf<String>()
        if (def != null) {
            val flagNames = def.params.filter { it.type == TlType.Flags }.associate { p -> p.name to (javaNameCandidates(p.name).firstOrNull { findField(c, it) != null } ?: p.name) }
            // a single param without a field and a single own field without a param of a matching type: a rename
            // (`private` stored in `privacy`)
            val byName = def.params.associate { p -> p.name to javaNameCandidates(p.name).firstOrNull { findField(c, it) != null } }
            val missing = def.params.filter { byName[it.name] == null }
            val unusedOwn = c.instanceFields.filter { f -> byName.values.none { it == f.name } && f.name !in familyParamNames }
            val renamed = if (missing.size == 1 && unusedOwn.size == 1 &&
                paramKind(missing[0].type, qualifyType(c, unusedOwn[0].type)) != null) mapOf(missing[0].name to unusedOwn[0].name) else emptyMap()
            for (p in def.params) {
                val javaName = byName[p.name] ?: renamed[p.name] ?: defaultJavaName(p.name)
                val field = findField(c, javaName)
                if (field == null) {
                    bad("param-without-field", "${p.name}:${typeName(p.type)}")
                    continue
                }
                usedFields.add(javaName)
                val kind = paramKind(p.type, field.second)
                if (kind == null) {
                    bad("type-mismatch", "${p.name}: TL ${typeName(p.type)} vs Java ${field.second}")
                    continue
                }
                val flag = p.type.flagBit?.let { (flags, bit) -> FlagRef(flagNames[flags] ?: flags, bit) }
                params.add(ParamSpec(p.name, javaName, kind, flag))
            }
        }
        for (f in c.instanceFields) {
            if (f.name !in usedFields && f.name !in familyParamNames && !isPlainCustomField(f)) border("custom-field", "${f.type} ${f.name}")
        }

        val spec = buildSpec(c, def, params, descendants, reasons)
        if (spec != null && def != null && reasons.none { it.verdict == Verdict.UNSUITABLE } && spec.fields.none { it.javaType.contains('?') }) {
            compareBodies(c, spec, reasons)
        }
        return ClassResult(c, def, spec, reasons)
    }

    private fun structuralChecks(c: JClass, reasons: MutableList<Reason>) {
        fun border(code: String, detail: String = "") = reasons.add(Reason(Verdict.BORDERLINE, code, detail))
        // private and final are dropped by the generator: widening a nested class is compatible
        val allowed = setOf("public", "private", "static", "abstract", "final")
        val mods = c.modifiers
        if (!mods.all { it in allowed } || "static" !in mods) border("class-modifiers", mods.joinToString(" "))
        if (c.annotations.any { it != "@Keep" }) border("class-annotation", c.annotations.joinToString())
        if (c.comment != null) border("class-comment")
        if (c.implemented.isNotEmpty()) border("implements", c.implemented.joinToString())
        if (c.decl.typeParameters.isNotEmpty()) border("generic-class")
        val known = setOf("readParams", "serializeToStream", "TLdeserialize", "fromConstructor", "deserializeResponse", "deserializeResponseT")
        c.methods.filter { it.nameAsString !in known }.forEach { border("extra-method", it.nameAsString) }
        c.members.forEach { m ->
            when (m) {
                is MethodDeclaration, is FieldDeclaration -> {}
                is ClassOrInterfaceDeclaration -> border("nested-class", m.nameAsString)
                else -> border("extra-member", m.javaClass.simpleName)
            }
        }
        c.fields.filter { "static" in it.modifiers && it.name != "constructor" }.forEach { border("static-field", it.name) }
        c.constructorField?.let { f ->
            if (f.modifiers.sorted() != listOf("final", "public", "static")) border("constructor-modifiers", f.modifiers.joinToString(" "))
        }
        for (f in c.instanceFields) {
            if (f.modifiers != listOf("public") && !isPrivateFlags(c, f)) border("field-modifiers", "${f.name}: ${f.modifiers.joinToString(" ")}")
            if (f.annotations.isNotEmpty()) border("field-annotation", "${f.name}: ${f.annotations.joinToString()}")
            if (f.comment != null && !isCustomMarker(f.comment)) border("field-comment", f.name)
            if (f.decl.variables.size > 1) border("multi-variable-field", f.name)
        }
        val comments = c.decl.allContainedComments.filter { cm -> c.instanceFields.none { f -> f.decl.comment.orElse(null) === cm } }
        if (comments.isNotEmpty()) border("comments", comments.first().content.trim().take(60))
        for (m in c.methods) {
            val anns = m.annotations.map { it.nameAsString }.filter { it != "Override" }
            if (anns.isNotEmpty()) border("method-annotation", "${m.nameAsString}: $anns")
            if (m.thrownExceptions.isNotEmpty()) border("method-throws", m.nameAsString)
        }
    }

    /** Normalizer that knows the hierarchy of [c]. */
    fun normalizer(c: JClass) = BodyNormalizer(
        c.outerName,
        superReads = ancestors(c).any { it.method("readParams").isNotEmpty() },
        deserializerOwner = ::deserializerOwner,
    )

    /** Class that declares the static TLdeserialize called as `X.TLdeserialize` (X outer-qualified). */
    fun deserializerOwner(qualified: String): String {
        val start = sources.byQualifiedName[qualified] ?: return qualified
        for (k in listOf(start) + ancestors(start)) {
            if (k.method("TLdeserialize").any { m -> m.isStatic && m.parameters.size == 3 && m.parameters[1].typeAsString == "int" }) return k.qualifiedName
        }
        return qualified
    }

    /** `// custom` and similar markers say nothing that the `custom` directive does not say. */
    private fun isCustomMarker(comment: String) = Regex("^//\\s*custom\\s*$", RegexOption.IGNORE_CASE).matches(comment.trim())

    /** A client-side field: no comment (or only a "custom" marker), plain public, of a type the generator can write. */
    private fun isPlainCustomField(f: org.telegram.tlgen.java.JField) =
        (f.comment == null || isCustomMarker(f.comment)) && f.modifiers == listOf("public") && f.annotations.isEmpty()

    /** The flags word of a generated method. */
    private fun isPrivateFlags(c: JClass, f: org.telegram.tlgen.java.JField) =
        c.superName == "TLMethod" && f.type == "int" && f.name.startsWith("flags") && f.modifiers == listOf("private")

    /** Field with this name in the class or its ancestors: (declaring class, qualified java type). */
    private fun findField(c: JClass, name: String): Pair<JClass, String>? {
        for (k in listOf(c) + ancestors(c)) {
            val f = k.instanceFields.firstOrNull { it.name == name } ?: continue
            return k to qualifyType(k, f.type)
        }
        return null
    }

    private val javaBuiltins = setOf("int", "long", "double", "boolean", "byte", "String", "Integer", "Long", "Double", "Boolean",
        "ArrayList", "NativeByteBuffer", "Object", "TLObject", "TLMethod", "Vector", "byte[]")

    /** Qualifies class names inside a type as written in [owner] ("ArrayList<Peer>" -> "ArrayList<TLRPC.Peer>"). */
    fun qualifyType(owner: JClass, type: String): String {
        return Regex("[A-Za-z_][A-Za-z0-9_.]*").replace(type) { m ->
            val t = m.value
            when {
                t in javaBuiltins || t.startsWith("TLGen_") -> t
                t == "java.util.ArrayList" -> "ArrayList"
                t.contains('.') -> t.split('.').takeLast(2).joinToString(".")
                sources.byQualifiedName.containsKey("${owner.outerName}.$t") -> "${owner.outerName}.$t"
                else -> "?$t"
            }
        }
    }

    private fun typeName(t: TlType): String = when (t) {
        TlType.Flags -> "#"
        is TlType.FlagTrue -> "true"
        is TlType.FlagOptional -> typeName(t.type)
        is TlType.Primitive -> t.primitive.name.lowercase()
        is TlType.Object -> t.bareConstructor?.let { "bare $it" } ?: t.name
        is TlType.Vector -> "Vector<${typeName(t.element)}>"
        TlType.Generic -> "X"
    }

    private fun paramKind(t: TlType, javaType: String): ParamKind? = when (t) {
        TlType.Flags -> if (javaType == "int") ParamKind.Flags else null
        is TlType.FlagTrue -> if (javaType == "boolean") ParamKind.True else null
        is TlType.FlagOptional -> primaryKind(t.type, javaType)
        is TlType.Value -> primaryKind(t, javaType)
    }

    private fun primaryKind(t: TlType.Value, javaType: String): ParamKind? = when (t) {
        is TlType.Primitive -> when (t.primitive) {
            TlPrimitive.INT -> if (javaType == "int") ParamKind.Primitive(Prim.INT) else null
            TlPrimitive.LONG -> if (javaType == "long") ParamKind.Primitive(Prim.LONG) else null
            TlPrimitive.DOUBLE -> if (javaType == "double") ParamKind.Primitive(Prim.DOUBLE) else null
            TlPrimitive.STRING -> if (javaType == "String") ParamKind.Primitive(Prim.STRING) else null
            TlPrimitive.BYTES -> when (javaType) {
                "byte[]" -> ParamKind.Primitive(Prim.BYTES)
                "NativeByteBuffer" -> ParamKind.Primitive(Prim.BUFFER)
                else -> null
            }
            TlPrimitive.INT256 -> null
        }
        is TlType.Object -> when {
            t.bareConstructor != null -> null
            t.name == "Bool" && javaType == "boolean" -> ParamKind.Primitive(Prim.BOOL)
            javaType.startsWith("?") || javaType in javaBuiltins || javaType.contains('<') || javaType.contains('[') -> null
            else -> ParamKind.Obj(javaType)
        }
        is TlType.Vector -> {
            val m = Regex("^ArrayList<(.+)>$").find(javaType)
            val item = m?.groupValues?.get(1)
            if (item == null) null else when (val it = t.element) {
                is TlType.Primitive -> when (it.primitive) {
                    TlPrimitive.INT -> if (item == "Integer") ParamKind.Vec(VecItem.Primitive(VecPrim.INT)) else null
                    TlPrimitive.LONG -> if (item == "Long") ParamKind.Vec(VecItem.Primitive(VecPrim.LONG)) else null
                    TlPrimitive.STRING -> if (item == "String") ParamKind.Vec(VecItem.Primitive(VecPrim.STRING)) else null
                    TlPrimitive.BYTES -> if (item == "byte[]") ParamKind.Vec(VecItem.Primitive(VecPrim.BYTES)) else null
                    else -> null
                }
                is TlType.Object ->
                    if (it.bareConstructor != null || it.name == "Bool" || item.startsWith("?") || item in javaBuiltins || item.contains('<')) null else ParamKind.Vec(VecItem.Obj(item))
                else -> null
            }
        }
        TlType.Generic -> null
    }

    // ---------------------------------------------------------------------------------------------------------------

    private fun buildSpec(c: JClass, def: TlDef?, params: List<ParamSpec>, descendants: List<JClass>, reasons: MutableList<Reason>): ClassSpec? {
        fun border(code: String, detail: String = "") = reasons.add(Reason(Verdict.BORDERLINE, code, detail))
        fun bad(code: String, detail: String = "") = reasons.add(Reason(Verdict.UNSUITABLE, code, detail))

        val kind = when {
            c.isAbstract -> ClassKind.ABSTRACT
            isParent(c) -> ClassKind.BASE
            def?.isMethod == true -> ClassKind.METHOD
            else -> ClassKind.CONSTRUCTOR
        }
        val writtenSuper = c.superType?.let { qualifyType(c, it) } ?: run { bad("no-super"); return null }
        if (writtenSuper.contains('?')) border("unresolved-super", writtenSuper)

        val hasRead = c.method("readParams").isNotEmpty()
        val hasWrite = c.method("serializeToStream").isNotEmpty()
        val nonFlagParams = params.isNotEmpty()
        if (!isParent(c)) {
            val inheritedRead = !hasRead && ancestors(c).any { it.method("readParams").isNotEmpty() }
            val inheritedWrite = !hasWrite && ancestors(c).any { it.method("serializeToStream").isNotEmpty() }
            if (inheritedRead) border("inherits-readParams")
            if (inheritedWrite) border("inherits-serializeToStream")
            if (!hasWrite && !inheritedWrite && !kind.isParent) border("no-serializeToStream")
        }
        if (c.method("readParams").size > 1 || c.method("serializeToStream").size > 1) bad("overloaded-read-write")

        // readParams without params is dropped unless it hides the readParams of a superclass;
        // with params and no readParams the class is write-only
        val ancestorReads = ancestors(c).any { it.method("readParams").isNotEmpty() }
        val read = hasRead && (params.isNotEmpty() || ancestorReads)
        if (hasRead && params.isEmpty()) {
            val body = c.method("readParams").first().body.orElse(null)
            if (body != null && normalizer(c).read(body).isNotEmpty()) bad("read-without-params", body.toString().take(80).trimEnd())
        }

        // fields declared here, in TL order for params, then those used only by descendants in source order
        val ownFieldNames = c.instanceFields.map { it.name }.toSet()
        val fields = mutableListOf<FieldSpec>()
        if (isParent(c)) {
            c.instanceFields.forEach { fields.add(FieldSpec(it.name, qualifyType(c, it.type), it.init)) }
        } else {
            for (p in params) {
                if (p.javaName in ownFieldNames && fields.none { it.name == p.javaName }) {
                    val f = c.instanceFields.first { it.name == p.javaName }
                    fields.add(FieldSpec(f.name, qualifyType(c, f.type), f.init, isPrivateFlags(c, f)))
                }
            }
            c.instanceFields.filter { f -> fields.none { it.name == f.name } }.forEach {
                fields.add(FieldSpec(it.name, qualifyType(c, it.type), it.init))
            }
        }
        fields.filter { it.javaType.contains('?') }.forEach { border("unresolved-field-type", "${it.name}: ${it.javaType}") }

        val autoFlags = mutableListOf<AutoFlag>()
        c.method("serializeToStream").firstOrNull()?.body?.orElse(null)?.let { body ->
            val n = normalizer(c)
            val found = LinkedHashMap<FlagRef, String>()
            body.statements.forEach { st ->
                if (st is ExpressionStmt) n.setFlagOf(st.expression)?.let { (field, s) ->
                    val bit = s.substringBefore('=').toInt()
                    found[FlagRef(field, bit)] = s.substringAfter('=')
                }
            }
            // emission order: by the first param guarded by the bit
            val order = params.mapNotNull { it.flag }.distinct()
            for (f in order) found.remove(f)?.let { autoFlags.add(AutoFlag(f, it)) }
            found.forEach { (f, cond) -> autoFlags.add(AutoFlag(f, cond)) }
        }

        val deserializer = familyDeserializer(c, kind, writtenSuper, descendants, reasons)
        val response = if (kind == ClassKind.METHOD) inferResponse(c, def!!, reasons) else {
            if (c.method("deserializeResponse").isNotEmpty() || c.method("deserializeResponseT").isNotEmpty()) border("response-on-constructor")
            null
        }
        // methods are generated as TLMethod<T> unless they extend another method
        val superType = if (kind == ClassKind.METHOD && (c.superName == "TLObject" || c.superName == "TLMethod")) {
            response?.let { "TLMethod<${it.javaType}>" } ?: "TLObject"
        } else writtenSuper

        return ClassSpec(
            name = c.name,
            kind = kind,
            superType = superType,
            tlName = def?.name,
            magic = def?.magic,
            fields = fields,
            params = params,
            read = read,
            write = hasWrite,
            autoFlags = autoFlags,
            deserializer = deserializer,
            response = response,
            keep = "@Keep" in c.annotations,
        )
    }

    /** Constructors of the family below [c] (not parents, not methods). */
    private fun constructorsBelow(descendants: List<JClass>): List<JClass> =
        descendants.filter { !isParent(it) && pickDef(it)?.isMethod != true }

    /**
     * Deserializer by the family rule: parents and family roots get one covering exactly the family, other classes keep
     * their single-constructor deserializer (as `deserializer` directive). Case order is set later by the migration.
     */
    private fun familyDeserializer(c: JClass, kind: ClassKind, superType: String, descendants: List<JClass>, reasons: MutableList<Reason>): DeserializerSpec? {
        fun border(code: String, detail: String = "") = reasons.add(Reason(Verdict.BORDERLINE, code, detail))
        val (raw, withStream) = inferDeserializer(c, reasons)
        if (withStream) border("deserializer-overload", "TLdeserialize(stream, exception)")
        val below = constructorsBelow(descendants).map { it.qualifiedName }
        val isRoot = superType == "TLObject"
        fun casesMatch(expected: List<String>): Boolean = when (raw) {
            null -> true // a deserializer is added: an addition, compatible
            RawDeser.Single -> expected == listOf(c.qualifiedName)
            is RawDeser.Cases -> raw.cases.all { it.second == null } && raw.cases.map { it.first }.toSet() == expected.toSet()
        }
        return when {
            kind.isParent -> {
                if (!casesMatch(below)) border("deserializer-cases", "family: $below")
                DeserializerSpec.Parent(below)
            }
            kind == ClassKind.CONSTRUCTOR && isRoot -> {
                val expected = listOf(c.qualifiedName) + below
                if (!casesMatch(expected)) border("deserializer-cases", "family: $expected")
                if (below.isEmpty()) DeserializerSpec.Single else DeserializerSpec.Parent(expected)
            }
            raw == null -> null
            raw == RawDeser.Single -> DeserializerSpec.Single
            else -> {
                border("deserializer-on-subclass")
                null
            }
        }
    }

    private sealed class RawDeser {
        object Single : RawDeser()
        /** Created class and, for a magic alias label, the magic. */
        data class Cases(val cases: List<Pair<String, UInt?>>) : RawDeser()
    }

    /** Recognised static deserializer of a class as text ("single", the set of cases), "custom" or null if none. */
    fun deserializerOf(c: JClass): String? {
        val reasons = mutableListOf<Reason>()
        val (raw, withStream) = inferDeserializer(c, reasons)
        if (reasons.any { it.code.startsWith("deserializer") || it.code.startsWith("fromConstructor") }) return "custom"
        val s = when (raw) {
            null -> return if (withStream) "+stream" else null
            RawDeser.Single -> "single"
            is RawDeser.Cases -> if (raw.cases.size == 1 && raw.cases[0] == c.qualifiedName to null) "single" else raw.cases.map { it.first + (it.second?.let { m -> "#" + m.toString(16) } ?: "") }.sorted().toString()
        }
        return if (withStream) "$s +stream" else s
    }

    private fun inferDeserializer(c: JClass, reasons: MutableList<Reason>): Pair<RawDeser?, Boolean> {
        fun border(code: String, detail: String = "") = reasons.add(Reason(Verdict.BORDERLINE, code, detail))
        var spec: RawDeser? = null
        var noCtor = false
        val fromCtor = c.method("fromConstructor")
        if (fromCtor.size > 1) border("fromConstructor-overloads")
        if (fromCtor.isNotEmpty() && !fromCtor.first().isPrivate) border("fromConstructor-not-private")
        for (m in c.method("TLdeserialize")) {
            if (!m.isStatic || !m.isPublic) { border("deserializer-signature", m.declarationAsString); continue }
            val ps = m.parameters.map { it.typeAsString + " " + it.nameAsString }
            val body = m.body.orElse(null) ?: continue
            if (m.typeAsString != c.name) { border("deserializer-return-type", m.typeAsString); continue }
            if (ps == listOf("InputSerializedData stream", "boolean exception")) {
                val st = body.statements.singleOrNull()
                if (st is ReturnStmt && st.expression.map { it.toString().replace(" ", "") }.orElse("") ==
                    "TLdeserialize(stream,stream.readInt32(exception),exception)") {
                    noCtor = true
                } else border("deserializer-custom", "2-arg")
                continue
            }
            if (ps != listOf("InputSerializedData stream", "int constructor", "boolean exception")) {
                border("deserializer-signature", ps.joinToString()); continue
            }
            val s = parseDeserializer(c, body, fromCtor.firstOrNull())
            if (s == null) border("deserializer-custom", body.toString().replace(Regex("\\s+"), " ").take(120)) else spec = s
        }
        if (fromCtor.isNotEmpty() && spec == null) border("fromConstructor-unused")
        return spec to noCtor
    }

    /** Recognises the equivalent TLdeserialize styles; null if the body does something else. */
    private fun parseDeserializer(c: JClass, body: BlockStmt, fromCtor: MethodDeclaration?): RawDeser? {
        val n = c.name
        val stmts = body.statements
        fun isFinalCall(e: Expression?, resultExpr: (Expression) -> Boolean): Boolean {
            if (e !is MethodCallExpr || e.nameAsString != "TLdeserialize" || e.scope.isPresent || e.arguments.size != 5) return false
            val a = e.arguments.map { it.toString() }
            return a[0] == "$n.class" && resultExpr(e.arguments[1]) && a[2] == "stream" && a[3] == "constructor" && a[4] == "exception"
        }
        fun isSingleTernary(e: Expression): Boolean {
            if (e !is ConditionalExpr) return false
            val cond = e.condition.toString().replace(" ", "")
            val newX = "new$n()"
            return (cond == "$n.constructor!=constructor" || cond == "constructor!=$n.constructor") &&
                e.thenExpr.toString() == "null" && e.elseExpr.toString().replace(" ", "") == newX ||
                (cond == "constructor==$n.constructor" || cond == "$n.constructor==constructor") &&
                e.elseExpr.toString() == "null" && e.thenExpr.toString().replace(" ", "") == newX
        }
        // return TLdeserialize(X.class, fromConstructor(constructor), stream, constructor, exception);
        if (stmts.size == 1 && stmts[0] is ReturnStmt) {
            val e = (stmts[0] as ReturnStmt).expression.orElse(null)
            if (isFinalCall(e) { it.toString() == "fromConstructor(constructor)" } && fromCtor != null) {
                return parseFromConstructor(c, fromCtor)
            }
            if (isFinalCall(e) { isSingleTernary(it) }) return RawDeser.Single
            return null
        }
        if (stmts.size == 2 && stmts[1] is ReturnStmt) {
            val ret = (stmts[1] as ReturnStmt).expression.orElse(null)
            if (!isFinalCall(ret) { it.toString() == "result" }) return null
            val decl = (stmts[0] as? ExpressionStmt)?.expression as? VariableDeclarationExpr ?: return null
            val v = decl.variables.singleOrNull() ?: return null
            if (v.nameAsString != "result" || v.typeAsString != n) return null
            if (isSingleTernary(v.initializer.orElse(null) ?: return null)) return RawDeser.Single
            return null
        }
        // X result = null; switch / if; return TLdeserialize(X.class, result, ...)
        if (stmts.size == 3 && stmts[2] is ReturnStmt) {
            val ret = (stmts[2] as ReturnStmt).expression.orElse(null)
            if (!isFinalCall(ret) { it.toString() == "result" }) return null
            val decl = (stmts[0] as? ExpressionStmt)?.expression as? VariableDeclarationExpr ?: return null
            val v = decl.variables.singleOrNull() ?: return null
            if (v.nameAsString != "result" || v.typeAsString != n || v.initializer.map { it.toString() }.orElse("") != "null") return null
            val sw = stmts[1] as? SwitchStmt
            if (sw != null) return parseSwitch(c, sw, assign = true)
            val ifs = stmts[1] as? com.github.javaparser.ast.stmt.IfStmt ?: return null
            if (ifs.elseStmt.isPresent) return null
            val cond = ifs.condition.toString().replace(" ", "")
            if (cond != "constructor==$n.constructor" && cond != "$n.constructor==constructor") return null
            val then = ifs.thenStmt
            val inner = if (then is BlockStmt) then.statements.singleOrNull() else then
            val a = (inner as? ExpressionStmt)?.expression as? AssignExpr ?: return null
            if (a.target.toString() == "result" && a.value.toString().replace(" ", "") == "new$n()") return RawDeser.Single
            return null
        }
        return null
    }

    private fun parseFromConstructor(c: JClass, m: MethodDeclaration): RawDeser? {
        val stmts = m.body.orElse(null)?.statements ?: return null
        if (m.parameters.size != 1 || m.parameters[0].typeAsString != "int") return null
        val sw = stmts.firstOrNull() as? SwitchStmt ?: return null
        if (stmts.size == 2) {
            val r = stmts[1] as? ReturnStmt ?: return null
            if (r.expression.map { it.toString() }.orElse("") != "null") return null
        } else if (stmts.size != 1) return null
        return parseSwitch(c, sw, assign = false)
    }

    private fun parseSwitch(c: JClass, sw: SwitchStmt, assign: Boolean): RawDeser? {
        if (sw.selector.toString() != "constructor") return null
        val cases = mutableListOf<Pair<String, UInt?>>()
        val pendingLabels = mutableListOf<Expression>()
        for (entry in sw.entries) {
            if (entry.labels.isEmpty()) {
                // default: return null; is the same as no default
                val st = entry.statements.map { it.toString() }
                if (pendingLabels.isEmpty() && (st == listOf("return null;") || st.isEmpty() || st == listOf("break;"))) continue
                return null
            }
            val stmts = entry.statements
            if (stmts.isEmpty()) {
                pendingLabels.addAll(entry.labels)
                continue
            }
            val created: String = if (assign) {
                if (stmts.size != 2 || stmts[1].toString() != "break;") return null
                val a = (stmts[0] as? ExpressionStmt)?.expression as? AssignExpr ?: return null
                if (a.target.toString() != "result") return null
                (a.value as? ObjectCreationExpr)?.takeIf { it.arguments.isEmpty() && !it.anonymousClassBody.isPresent }?.typeAsString ?: return null
            } else {
                if (stmts.size != 1) return null
                val r = (stmts[0] as? ReturnStmt)?.expression?.orElse(null) as? ObjectCreationExpr ?: return null
                if (r.arguments.isNotEmpty() || r.anonymousClassBody.isPresent) return null
                r.typeAsString
            }
            val cls = sources.resolve(c, created) ?: return null
            for (label in pendingLabels + entry.labels) {
                val ls = label.toString()
                if (ls == "${created}.constructor" || ls == "${cls.name}.constructor" || ls == "${cls.qualifiedName}.constructor") {
                    cases.add(cls.qualifiedName to null)
                    continue
                }
                val lit = label as? IntegerLiteralExpr
                if (lit != null) {
                    val magic = lit.asInt().toUInt()
                    cases.add(cls.qualifiedName to (if (magic == cls.constructorId) null else magic))
                    continue
                }
                // X.constructor of another class creating this one
                val other = Regex("^([A-Za-z0-9_.]+)\\.constructor$").find(ls)?.groupValues?.get(1)?.let { sources.resolve(c, it) } ?: return null
                cases.add(cls.qualifiedName to (other.constructorId ?: return null))
            }
            pendingLabels.clear()
        }
        if (pendingLabels.isNotEmpty()) return null
        return RawDeser.Cases(cases)
    }

    /**
     * Type returned by `X.TLdeserialize(stream, constructor, exception)` written in [from]: a class without its own
     * static TLdeserialize inherits the one of its superclass (`TL_auth_sentCode.TLdeserialize` is
     * `auth_SentCode.TLdeserialize` and returns `auth_SentCode`).
     */
    fun deserializerType(from: JClass, ref: String): String {
        val start = sources.resolve(from, ref) ?: return qualifyType(from, ref)
        for (k in listOf(start) + ancestors(start)) {
            val m = k.method("TLdeserialize").firstOrNull { m -> m.isStatic && m.parameters.size == 3 && m.parameters[1].typeAsString == "int" }
            if (m != null) return qualifyType(k, m.typeAsString)
        }
        return qualifyType(from, ref)
    }

    /**
     * Response of a method. Only one-type responses are supported: `T.TLdeserialize(...)`, `Vector.TLDeserialize(..., T::TLdeserialize)`
     * and `Vector.TLDeserializeInt|Long(...)`, and they must agree with the return type in the scheme.
     */
    private fun inferResponse(c: JClass, def: TlDef, reasons: MutableList<Reason>): ResponseSpec? {
        fun border(code: String, detail: String = "") = reasons.add(Reason(Verdict.BORDERLINE, code, detail))
        fun bad(code: String, detail: String = "") = reasons.add(Reason(Verdict.UNSUITABLE, code, detail))
        // TLMethod<T> and methods extending such a method declare deserializeResponseT
        val typed = c.superName == "TLMethod" || c.method("deserializeResponseT").isNotEmpty()
        val m = (if (typed) c.method("deserializeResponseT") else c.method("deserializeResponse")).singleOrNull()
        if (m == null) {
            border("no-deserializeResponse")
            return null
        }
        if (c.method("deserializeResponse").isNotEmpty() && typed) border("both-response-methods")
        val ret = (m.body.orElse(null)?.statements?.singleOrNull() as? ReturnStmt)?.expression?.orElse(null) as? MethodCallExpr
        val args = ret?.arguments?.map { it.toString() }
        val scope = ret?.scope?.orElse(null)?.toString()
        val response: ResponseSpec? = when {
            ret == null || scope == null -> null
            ret.nameAsString == "TLdeserialize" && args == listOf("stream", "constructor", "exception") -> ResponseSpec.Obj(deserializerType(c, scope))
            scope == "Vector" && ret.nameAsString == "TLDeserialize" && args?.take(3) == listOf("stream", "constructor", "exception") && args.size == 4 -> {
                val ref = ret.arguments[3] as? MethodReferenceExpr
                if (ref != null && ref.identifier == "TLdeserialize") ResponseSpec.Vec(deserializerType(c, ref.scope.toString())) else null
            }
            scope == "Vector" && ret.nameAsString in setOf("TLDeserializeInt", "TLDeserializeLong", "TLDeserializeString") && args == listOf("stream", "constructor", "exception") ->
                ResponseSpec.VecPrimitive(ret.nameAsString.removePrefix("TLDeserialize"))
            else -> null
        }
        if (response == null) {
            bad("custom-deserializeResponse", m.body.toString().replace(Regex("\\s+"), " ").take(160))
            return null
        }
        val vec = Regex("^[Vv]ector<(.+)>$").find(def.type)?.groupValues?.get(1)
        val agrees = when (response) {
            is ResponseSpec.VecPrimitive -> vec == response.suffix.lowercase()
            is ResponseSpec.Vec -> vec != null && vec != "int" && vec != "long"
            is ResponseSpec.Obj, is ResponseSpec.Enum -> vec == null
            is ResponseSpec.OfQuery -> def.type == "X"
        }
        if (!agrees) bad("response-type-mismatch", "scheme returns ${def.type}, code returns $response")
        if (c.superName == "TLMethod") {
            val arg = c.decl.extendedTypes.first().typeArguments.orElse(null)?.singleOrNull()?.toString()?.let { qualifyType(c, it) }
            if (arg != response.javaType) border("tlmethod-type-differs", "TLMethod<$arg> returns $response")
        }
        return response
    }

    // ---------------------------------------------------------------------------------------------------------------

    private fun compareBodies(c: JClass, spec: ClassSpec, reasons: MutableList<Reason>) {
        val emitted = JavaEmitter().emit(spec)
        val result = parser.parse("class ${c.outerName} {\n$emitted}")
        val parsed = result.result.orElse(null)
        if (!result.isSuccessful || parsed == null || parsed.types.isEmpty()) {
            reasons.add(Reason(Verdict.UNSUITABLE, "emit-parse-error", result.problems.firstOrNull()?.message?.take(200) + "\n" + emitted))
            return
        }
        val gen = parsed.types[0].members.filterIsInstance<ClassOrInterfaceDeclaration>().single()
        val norm = normalizer(c)

        fun body(cls: ClassOrInterfaceDeclaration, name: String) = cls.methods.firstOrNull { it.nameAsString == name }?.body?.orElse(null)

        if (spec.read) {
            val a = norm.read(c.method("readParams").first().body.orElse(null))
            val g = norm.read(body(gen, "readParams"))
            if (a != g) reasons.add(Reason(Verdict.UNSUITABLE, "custom-read", diff(a, g)))
        }
        if (spec.write) {
            val a = norm.write(c.method("serializeToStream").first().body.orElse(null))
            val g = norm.write(body(gen, "serializeToStream"))
            if (a != g) reasons.add(Reason(Verdict.UNSUITABLE, "custom-write", diff(a, g)))
        }
    }

    private fun diff(actual: List<String>, generated: List<String>): String {
        val i = actual.indices.firstOrNull { it >= generated.size || actual[it] != generated[it] } ?: actual.size
        val a = actual.getOrNull(i) ?: "<end>"
        val g = generated.getOrNull(i) ?: "<end>"
        return "at op $i: actual `$a` vs generated `$g`"
    }
}
