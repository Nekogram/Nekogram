package org.telegram.tlgen.lang

import org.telegram.tlgen.model.AutoFlag
import org.telegram.tlgen.model.ClassKind
import org.telegram.tlgen.model.ClassSpec
import org.telegram.tlgen.model.DeserializerSpec
import org.telegram.tlgen.model.ExternalSpec
import org.telegram.tlgen.model.FieldSpec
import org.telegram.tlgen.model.FlagRef
import org.telegram.tlgen.model.ParamKind
import org.telegram.tlgen.model.ParamSpec
import org.telegram.tlgen.model.Prim
import org.telegram.tlgen.model.ResponseSpec
import org.telegram.tlgen.model.UpgradeSpec
import org.telegram.tlgen.model.VecItem
import org.telegram.tlgen.model.VecPrim
import org.telegram.schemetests.tl.TlParam
import org.telegram.tlgen.schema.TlDef
import org.telegram.tlgen.schema.flagBit
import org.telegram.schemetests.tl.TlType
import org.telegram.schemetests.tl.TlPrimitive

/** Turns the lines of methods.tlgen and classes.tlgen into [ClassSpec]s using their definitions and types.tlgen. */
class TlgenResolver(private val types: TypeMap) {
    /**
     * @param def the definition of the line in the scheme
     * @param origin the file, for the error messages
     * @param name the class to generate
     * @param parent the class of the type if it has several constructors, null for a method and for a single constructor
     * @param upgrades the definitions of the `upgrade` directives
     */
    fun resolve(e: TlgenEntry, def: TlDef, origin: String, name: String, parent: String?, upgrades: List<Pair<Directive.Upgrade, TlDef>> = emptyList()): ClassSpec {
        fun fail(line: Int, msg: String): Nothing = throw TlgenException("$origin:$line: $msg")

        val renames = HashMap<String, String>()
        val typeOverrides = HashMap<String, String>()
        val boxed = LinkedHashMap<String, Int>()
        val inits = LinkedHashMap<String, String>()
        val extraFields = mutableListOf<FieldSpec>()
        val toggles = mutableSetOf<String>()
        var deserializerDirective: Directive.Deserializer? = null
        val publicFlags = mutableSetOf<String>()
        for (d in e.directives) when (d) {
            is Directive.Rename -> renames[d.tlName] = d.javaName
            is Directive.Type -> typeOverrides[d.param] = d.type
            is Directive.Boxed -> d.params.forEach { boxed[it] = d.line }
            is Directive.Init -> inits[d.name] = d.expr
            is Directive.Custom -> extraFields.add(FieldSpec(d.name, d.type, d.init))
            is Directive.Toggle -> toggles.add(d.name)
            is Directive.Deserializer -> deserializerDirective = d
            is Directive.Public -> publicFlags.addAll(d.fields)
            is Directive.Manual, is Directive.Flag, is Directive.Upgrade, is Directive.Convert, is Directive.Drop, is Directive.External -> {}
        }

        val javaNames = def.params.associate { it.name to (renames[it.name] ?: TlgenNames.defaultJavaName(it.name)) }
        renames.keys.filter { it !in javaNames }.forEach { fail(e.line, "rename of unknown param $it") }
        val params = def.params.map { p ->
            val javaName = javaNames.getValue(p.name)
            val flag = p.type.flagBit?.let { (flags, bit) -> FlagRef(javaNames[flags] ?: flags, bit) }
            val kind = paramKind(p.type, typeOverrides[javaName]) { fail(e.line, "${p.name}: $it") }
            ParamSpec(p.name, javaName, boxed[javaName]?.let { line -> boxedKind(kind, flag) { fail(line, "boxed: $javaName $it") } } ?: kind, flag)
        }
        boxed.forEach { (name, line) -> if (params.none { it.javaName == name }) fail(line, "boxed: unknown param $name") }
        for (p in params) {
            val line = boxed[p.javaName] ?: continue
            val f = p.flag!!
            val sharing = params.filter { it.flag == f && it != p }.ifEmpty { continue }
            if (e.directives.none { it is Directive.Flag && it.field == f.field && it.bit == f.bit }) {
                fail(line, "boxed: the bit of ${p.javaName} also guards ${sharing.joinToString { it.javaName }}, write its condition: flag ${f.field}.${f.bit} = ...")
            }
        }
        typeOverrides.keys.filter { k -> params.none { it.javaName == k } }.forEach { fail(e.line, "type of unknown param $it") }
        inits.keys.filter { k -> params.none { it.javaName == k } }.forEach { fail(e.line, "init of unknown param $it") }
        // a required vector is never null; an optional one stays null, its bit is set by `!= null`
        for (p in def.params) if (p.type is TlType.Vector) inits.putIfAbsent(javaNames.getValue(p.name), "new ArrayList<>()")

        val response = if (e.isMethod) {
            if (def.type == "X") ResponseSpec.OfQuery(javaNames.getValue(def.params.single { it.type == TlType.Generic }.name))
            else defaultResponse(def.type) { fail(e.line, it) }
        } else null
        val superType = response?.let { "TLMethod<${it.javaType}>" } ?: parent ?: "TLObject"

        for (f in publicFlags) {
            if (params.none { it.javaName == f && it.kind == ParamKind.Flags }) fail(e.line, "public: $f is not a flags field")
        }
        extraFields.firstOrNull { f -> params.any { it.javaName == f.name } }?.let { fail(e.line, "custom: ${it.name} is a param of the scheme, it has a field already") }
        val fields = params.map { p ->
            FieldSpec(p.javaName, p.kind.javaType, inits[p.javaName], isPrivate = p.kind == ParamKind.Flags && p.javaName !in publicFlags)
        } + extraFields

        val sameName = params.groupBy { it.javaName }.values.firstOrNull { it.size > 1 }
        if (sameName != null) fail(e.line, "several params have the field ${sameName[0].javaName}")

        val converts = e.directives.filterIsInstance<Directive.Convert>()
        for (c in converts) {
            val p = params.firstOrNull { it.javaName == c.field } ?: fail(c.line, "convert: unknown param ${c.field}")
            if (p.kind == ParamKind.Flags || p.kind == ParamKind.True) fail(c.line, "convert: ${c.field} has no value of its own")
            if (converts.any { it !== c && it.oldName == c.oldName && it.oldType == c.oldType }) fail(c.line, "convert: several lines for ${c.oldName} of this type")
            if (def.params.any { it.name == c.oldName && valueType(it.type) == c.oldType }) fail(c.line, "convert: ${c.oldName} has this type now")
            if (upgrades.none { (_, old) -> old.params.any { c.reads(it) } }) fail(c.line, "convert: no `upgrade` of this constructor has the param ${c.oldName} of this type")
        }
        val drops = e.directives.filterIsInstance<Directive.Drop>().flatMap { d -> d.params.map { it to d.line } }
        for ((name, line) in drops) {
            if (drops.count { it.first == name } > 1) fail(line, "drop: $name is listed twice")
            if (def.params.any { it.name == name }) fail(line, "drop: $name is a param of ${def.name}#${def.magic.toString(16)}")
            if (converts.any { it.oldName == name }) fail(line, "drop: $name has a `convert` line")
            if (upgrades.none { (_, old) -> old.params.any { it.name == name } }) fail(line, "drop: no `upgrade` of this constructor has the param $name")
        }
        val dropped = drops.map { it.first }.toSet()
        val upgradeSpecs = upgrades.map { (d, old) -> upgrade(name, def, old, params, converts, dropped) { fail(d.line, "upgrade ${old.name}#${old.magic.toString(16)}: $it") } }
        val externals = e.directives.filterIsInstance<Directive.External>().map { ExternalSpec(it.name, it.import) }
        val deserializer = if (e.isMethod || parent != null) deserializerDirective?.let { DeserializerSpec.Single } else {
            deserializerDirective?.let { fail(it.line, "deserializer is generated by default for this class") }
            DeserializerSpec.Single
        }

        return ClassSpec(
            name = name,
            kind = if (e.isMethod) ClassKind.METHOD else ClassKind.CONSTRUCTOR,
            superType = superType,
            tlName = def.name,
            magic = def.magic,
            fields = fields,
            params = params,
            read = params.isNotEmpty() && if (e.isMethod) "read" in toggles else "noread" !in toggles,
            write = "nowrite" !in toggles,
            autoFlags = autoFlags(e, params, inits.keys) { line, msg -> fail(line, msg) },
            deserializer = deserializer,
            response = response,
            keep = "keep" in toggles,
            isFinal = !e.open && upgradeSpecs.isEmpty() && externals.isEmpty(),
            upgrades = upgradeSpecs,
            externals = externals,
        )
    }

    /**
     * The params of [old] with the fields of [params], the ones of [def]. The names are the same, a type may only become wider, a required
     * param may become optional. Only optional params and flags words may be added later. A param with a line in [converts] may have any other
     * name and type, its flag follows the same rules. The params of [dropped] are read without a field.
     */
    private fun upgrade(name: String, def: TlDef, old: TlDef, params: List<ParamSpec>, converts: List<Directive.Convert>, dropped: Set<String>, fail: (String) -> Nothing): UpgradeSpec {
        val actual = def.params.associateBy { it.name }
        val fields = params.associateBy { it.tlName }
        val problems = mutableListOf<String>()
        val tlNames = params.associate { it.javaName to it.tlName }
        val convertOf = old.params.associateWith { p -> converts.firstOrNull { it.reads(p) } }
        fun nameNow(p: TlParam) = convertOf[p]?.let { tlNames.getValue(it.field) } ?: p.name
        val names = old.params.filter { it.name !in dropped }.map { nameNow(it) }.toSet()
        old.params.groupBy { nameNow(it) }.filterValues { it.size > 1 }.forEach { (field, all) -> problems.add("$field is read from ${all.joinToString(" and ") { it.name }}") }
        val oldBits = old.params.filter { it.name !in dropped }.mapNotNull { it.type.flagBit }.toSet()
        val droppedParams = old.params.filter { it.name in dropped }
        val droppedBits = droppedParams.mapNotNull { it.type.flagBit }.toSet() - oldBits
        val setBits = LinkedHashSet<FlagRef>()
        val javaFlags = params.associate { it.tlName to it.javaName }
        fun flagRef(bit: Pair<String, Int>) = FlagRef(javaFlags[bit.first] ?: fail("${bit.first} is removed, its bits cannot be read"), bit.second)
        val result = old.params.mapNotNull { p ->
            if (p in droppedParams) return@mapNotNull when (val t = p.type) {
                TlType.Flags -> fail("drop: ${p.name} is a flags word")
                is TlType.FlagTrue -> null
                else -> ParamSpec(p.name, p.name, primaryKind(valueType(t)!!, null) { fail("${p.name}: $it") }, t.flagBit?.let { flagRef(it) }, isDropped = true)
            }
            val now = actual[nameNow(p)]
            val field = fields[nameNow(p)]
            val convert = convertOf[p]
            // the type that the param has after the conversion
            val oldType = if (convert == null || now == null) p.type else valueType(now.type)!!.let { v -> (p.type as? TlType.FlagOptional)?.copy(type = v) ?: v }
            val optional = (now?.type as? TlType.FlagOptional)?.takeIf { p.type is TlType.Value }
            val type = optional?.type ?: now?.type
            when {
                now == null || type == null || field == null -> problems.add("${p.name} is removed")
                type != oldType && !isWider(oldType, type) -> problems.add("${p.name} has another type")
                type != oldType && field.kind.let { it is ParamKind.Primitive && it.boxed } -> problems.add("${p.name} is boxed and has another type")
                optional != null && optional.flags !in names -> problems.add("${p.name} became optional, but there is no ${optional.flags} to set its bit")
                optional != null && optional.flagBit in oldBits -> problems.add("${p.name} became optional with the bit of another param")
                else -> {
                    if (optional != null) setBits.add(field.flag!!)
                    return@mapNotNull field.copy(
                        kind = when {
                            convert != null -> primaryKind(convert.oldType, null) { fail("${p.name}: $it") }
                            type == p.type -> field.kind
                            else -> widened(field.kind)
                        },
                        convert = convert?.method,
                        flag = if (optional == null) field.flag else null,
                    )
                }
            }
            null
        }
        // the bit of a `true` param guards nothing to read
        val clearedBits = droppedBits.filter { bit -> droppedParams.none { it.type.flagBit == bit && it.type !is TlType.FlagTrue } }.mapTo(LinkedHashSet()) { flagRef(it) }
        for (p in def.params) {
            if (p.name in names || p.type == TlType.Flags) continue
            val bit = p.type.flagBit
            when {
                bit == null -> problems.add("${p.name} is added and not optional")
                bit in oldBits || fields.getValue(p.name).flag in setBits -> problems.add("${p.name} is added to the bit of another param")
                // without the flags word of the old constructor its field is 0
                bit.first in names && bit !in droppedBits -> clearedBits.add(fields.getValue(p.name).flag!!)
            }
        }
        if (problems.isNotEmpty()) fail("only optional params that were added, required ones that became optional, `int` that became `long` and `Vector<int>` that became `Vector<long>` are supported, but ${problems.joinToString()}. Write `convert` for a param with another name or type, `drop` for a removed one, or `external` or `constructor deprecated` for the id")
        return UpgradeSpec("${name}_layer${old.lastLayer}", old.magic, result, clearedBits.toList(), setBits.toList(), droppedBits.map { flagRef(it) } - clearedBits)
    }

    private fun valueType(t: TlType): TlType.Value? = when (t) {
        is TlType.FlagOptional -> t.type
        is TlType.Value -> t
        TlType.Flags, is TlType.FlagTrue -> null
    }

    private fun Directive.Convert.reads(old: TlParam) = old.name == oldName && valueType(old.type) == oldType

    /** How a param that became wider was encoded, [now] is the kind of its field. */
    private fun widened(now: ParamKind): ParamKind = if (now is ParamKind.Vec) ParamKind.Vec(VecItem.IntAsLong) else ParamKind.Primitive(Prim.INT)

    /** `int` -> `long`, `Vector<int>` -> `Vector<long>`, also of an optional param. */
    private fun isWider(old: TlType, now: TlType): Boolean = when {
        old is TlType.FlagOptional && now is TlType.FlagOptional -> old.flags == now.flags && old.bit == now.bit && isWider(old.type, now.type)
        old is TlType.Vector && now is TlType.Vector -> old.element is TlType.Primitive && isWider(old.element, now.element)
        old is TlType.Primitive && now is TlType.Primitive -> old.primitive == TlPrimitive.INT && now.primitive == TlPrimitive.LONG
        else -> false
    }

    /** Bits set before writing: by default, unless `manual`; `flag` gives a custom condition. */
    private fun autoFlags(e: TlgenEntry, params: List<ParamSpec>, initialized: Set<String>, fail: (Int, String) -> Nothing): List<AutoFlag> {
        val defaults = defaultFlags(params) { it in initialized }
        val manual = HashSet<FlagRef>()
        val custom = LinkedHashMap<FlagRef, String>()
        for (d in e.directives) when (d) {
            is Directive.Manual -> for (name in d.params) {
                val p = params.firstOrNull { it.javaName == name } ?: fail(d.line, "manual: unknown param $name")
                if (defaults[p.flag] != p) fail(d.line, "manual: the bit of $name is not set by default")
                manual.add(p.flag!!)
            }
            is Directive.Flag -> {
                val f = FlagRef(d.field, d.bit)
                if (custom.put(f, d.condition) != null) fail(d.line, "flag ${d.field}.${d.bit} is set twice")
                if (f in manual) fail(d.line, "flag ${d.field}.${d.bit} is manual")
                defaults[f]?.let { p -> if (autoCondition(p) == d.condition) fail(d.line, "flag ${d.field}.${d.bit} is the default for ${p.javaName}, remove it") }
            }
            else -> {}
        }
        custom.keys.filter { it in manual }.forEach { fail(e.line, "flag ${it.field}.${it.bit} is manual") }
        val result = mutableListOf<AutoFlag>()
        // in the order of the first param guarded by the bit, then bits that guard nothing
        for (f in params.mapNotNull { it.flag }.distinct()) {
            val cond = custom.remove(f) ?: defaults[f]?.takeIf { f !in manual }?.let { autoCondition(it) } ?: continue
            result.add(AutoFlag(f, cond))
        }
        custom.forEach { (f, cond) -> result.add(AutoFlag(f, cond)) }
        return result
    }

    /** Response of a method from the return type in the scheme: `Updates`, `Vector<User>`, `Vector<long>`. */
    private fun defaultResponse(tlType: String, fail: (String) -> Nothing): ResponseSpec {
        val vec = Regex("^[Vv]ector<(.+)>$").find(tlType)?.groupValues?.get(1)
        return when {
            vec == "int" -> ResponseSpec.VecPrimitive("Int")
            vec == "long" -> ResponseSpec.VecPrimitive("Long")
            vec == "string" -> ResponseSpec.VecPrimitive("String")
            vec != null && types.isEnum(vec) -> fail("a vector of the enum $vec as a response is not supported")
            vec != null -> ResponseSpec.Vec(types[vec] ?: fail("no Java class for TL type $vec in types.tlgen"))
            else -> (types[tlType] ?: fail("no Java class for TL type $tlType in types.tlgen")).let { if (types.isEnum(tlType)) ResponseSpec.Enum(it) else ResponseSpec.Obj(it) }
        }
    }

    /** Only for the params whose value does not tell whether they are present. */
    private fun boxedKind(kind: ParamKind, flag: FlagRef?, fail: (String) -> Nothing): ParamKind = when {
        kind == ParamKind.True -> fail("is a `true` param, its value is the bit itself")
        kind !is ParamKind.Primitive || kind.isNullable -> fail("is not an int, long, double or Bool param")
        flag == null -> fail("is a required param")
        else -> kind.copy(boxed = true)
    }

    private fun paramKind(t: TlType, override: String?, fail: (String) -> Nothing): ParamKind = when (t) {
        TlType.Flags -> if (override == null) ParamKind.Flags else fail("`type` can't change a flags word")
        is TlType.FlagTrue -> if (override == null) ParamKind.True else fail("`type` can't change a `true` param")
        is TlType.FlagOptional -> primaryKind(t.type, override, fail)
        is TlType.Value -> primaryKind(t, override, fail)
    }

    private fun primaryKind(t: TlType.Value, override: String?, fail: (String) -> Nothing): ParamKind = when (t) {
        is TlType.Primitive -> if (override != null && !(t.primitive == TlPrimitive.BYTES && override == "NativeByteBuffer")) {
            fail("`type` can only make `bytes` a NativeByteBuffer, see also `boxed`")
        } else when (t.primitive) {
            TlPrimitive.INT -> ParamKind.Primitive(Prim.INT)
            TlPrimitive.LONG -> ParamKind.Primitive(Prim.LONG)
            TlPrimitive.DOUBLE -> ParamKind.Primitive(Prim.DOUBLE)
            TlPrimitive.STRING -> ParamKind.Primitive(Prim.STRING)
            TlPrimitive.BYTES -> if (override == "NativeByteBuffer") ParamKind.Primitive(Prim.BUFFER) else ParamKind.Primitive(Prim.BYTES)
            TlPrimitive.INT256 -> ParamKind.Primitive(Prim.INT256)
        }
        is TlType.Object -> when {
            t.bareConstructor != null -> fail("bare type ${t.bareConstructor} is not supported")
            t.name == "Bool" -> if (override == null) ParamKind.Primitive(Prim.BOOL) else fail("`type` can't change a Bool, see also `boxed`")
            else -> ParamKind.Obj(override ?: types[t.name] ?: fail("no Java class for TL type ${t.name} in types.tlgen"))
        }
        is TlType.Vector -> when (val item = t.element) {
            is TlType.Primitive -> if (override != null) fail("`type` can't change a vector of primitives") else when (item.primitive) {
                TlPrimitive.INT -> ParamKind.Vec(VecItem.Primitive(VecPrim.INT))
                TlPrimitive.LONG -> ParamKind.Vec(VecItem.Primitive(VecPrim.LONG))
                TlPrimitive.STRING -> ParamKind.Vec(VecItem.Primitive(VecPrim.STRING))
                TlPrimitive.BYTES -> ParamKind.Vec(VecItem.Primitive(VecPrim.BYTES))
                else -> fail("Vector<$item> is not supported")
            }
            is TlType.Object -> {
                if (item.bareConstructor != null) fail("bare type ${item.bareConstructor} is not supported")
                val javaItem = override?.let { Regex("^ArrayList<(.+)>$").find(it)?.groupValues?.get(1) ?: fail("vector type must be ArrayList<...>") }
                    ?: types[item.name] ?: fail("no Java class for TL type ${item.name} in types.tlgen")
                ParamKind.Vec(VecItem.Obj(javaItem, isEnum = types.isEnum(item.name)))
            }
            else -> fail("unsupported vector")
        }
        TlType.Generic -> ParamKind.Obj("TLMethod<T>")
    }

    companion object {
        private fun autoCondition(p: ParamSpec): String = if (p.kind == ParamKind.True) p.javaName else "${p.javaName} != null"

        /**
         * Bits that are set from the value before writing when nothing else is said, with the param they guard:
         * a bit that guards exactly one param, a `true` one (`setFlag(flags, FLAG_N, p)`) or one of a nullable Java type
         * whose field has no initializer (`p != null`). Not by default, because the value does not tell whether the param
         * is present: `int` / `long` / `double` / `Bool` params that are not `boxed`, other nullable fields with an initializer, bits shared by
         * several params.
         */
        private fun defaultFlags(params: List<ParamSpec>, hasInit: (String) -> Boolean): Map<FlagRef, ParamSpec> =
            params.filter { it.flag != null }.groupBy { it.flag!! }
                .filterValues { it.size == 1 }
                .mapValues { it.value.single() }
                .filterValues { p ->
                    when (val k = p.kind) {
                        ParamKind.True -> true
                        is ParamKind.Obj, is ParamKind.Vec -> !hasInit(p.javaName)
                        is ParamKind.Primitive -> k.boxed || k.isNullable && !hasInit(p.javaName)
                        ParamKind.Flags -> false
                    }
                }
    }
}
