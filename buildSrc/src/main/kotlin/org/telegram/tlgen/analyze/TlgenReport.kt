package org.telegram.tlgen.analyze

import org.telegram.tlgen.java.JavaSources

/** Markdown report of the classification (TMessagesProj/src/main/tlgen/REPORT.md). */
class TlgenReport(
    private val sources: JavaSources,
    private val analysis: Analysis,
) {
    private val descriptions = linkedMapOf(
        // unsuitable
        "custom-read" to "readParams does something else than the scheme says (extra code, conversions, try/catch, another order)",
        "custom-write" to "serializeToStream does something else than the scheme says",
        "type-mismatch" to "the field type does not match the param type (usually an `int` of an old layer read into a `long` field)",
        "param-without-field" to "a param of the scheme is not stored in any field (read and dropped, or not supported)",
        "not-linked" to "the constructor id is in no layer of tlscheme/*.json",
        "read-without-params" to "readParams of a constructor without params has code",
        "overloaded-read-write" to "several overloads of readParams / serializeToStream",
        "abstract-read-write" to "an abstract class reads or writes data itself",
        "custom-deserializeResponse" to "the method response is not one type (`T.TLdeserialize` / `Vector.TLDeserialize`)",
        "response-type-mismatch" to "the method response does not match the return type in the scheme",
        "emit-parse-error" to "internal generator error",
        // borderline
        "custom-field" to "a field that is not in the scheme and has a comment, a modifier or an annotation",
        "field-shadowed" to "a field is declared both in the class and in its superclass",
        "field-comment" to "a comment on a field (would be lost)",
        "comments" to "comments inside the class (would be lost)",
        "class-comment" to "a comment on the class (would be lost)",
        "extra-method" to "extra methods (JSON, equals, helpers)",
        "extra-member" to "Java constructors, initializer blocks",
        "nested-class" to "nested classes",
        "static-field" to "static fields other than constructor (constructorName, ...)",
        "implements" to "implements interfaces (TLJsonBuilder.Serializable, ...)",
        "field-modifiers" to "a field that is not just public (final / private / protected)",
        "field-annotation" to "annotations on fields (@Nullable, @Deprecated)",
        "class-annotation" to "annotations on the class other than @Keep",
        "method-annotation" to "annotations on methods other than @Override",
        "class-modifiers" to "unusual class modifiers",
        "constructor-modifiers" to "the constructor field is not public static final",
        "multi-variable-field" to "several fields in one declaration",
        "unresolved-field-type" to "a field type outside of the scheme (Bitmap, Path, MessageObject, ...)",
        "deserializer-custom" to "a custom TLdeserialize (extra logic or params)",
        "deserializer-signature" to "TLdeserialize with an unusual signature",
        "deserializer-return-type" to "TLdeserialize returns another class than its own",
        "deserializer-cases" to "the cases of the parent's deserializer are not exactly the constructors of the family (aliases, missing classes)",
        "deserializer-overload" to "an extra TLdeserialize(stream, exception) overload",
        "deserializer-on-subclass" to "a subclass with its own switch deserializer",
        "fromConstructor-not-private" to "fromConstructor is not private (may be used from outside)",
        "fromConstructor-unused" to "fromConstructor exists but TLdeserialize is custom",
        "fromConstructor-overloads" to "several fromConstructor methods",
        "inherits-readParams" to "inherits readParams of a class with other params",
        "inherits-serializeToStream" to "inherits serializeToStream of another class",
        "no-serializeToStream" to "no serializeToStream",
        "no-deserializeResponse" to "a method without deserializeResponse",
        "both-response-methods" to "both deserializeResponse and deserializeResponseT",
        "response-on-constructor" to "deserializeResponse on a constructor",
        "tlmethod-type-differs" to "the type argument of TLMethod differs from the response type",
        "unresolved-super" to "the superclass is not found",
        "partially-updated" to "the constructor id has a newer variant in the scheme, and the class implements it partially",
        "generic-class" to "a generic class",
        "method-throws" to "throws clauses on methods",
        // info
        "older-variant" to "the class matches an older variant of the same constructor id (not updated to the actual layer)",
    )

    fun render(): String {
        val fams = analysis.families
        val sb = StringBuilder()
        fun line(s: String = "") = sb.append(s).append('\n')

        line("# Classification of the scheme classes")
        line()
        line("Written by `./gradlew tlgenAnalyze`. Every hand-written class of `TLRPC.java` and `tl/TL_*.java` that has a constructor id")
        line("(or is a parent of such classes) is compared with the scheme:")
        line()
        line("- **ideal**: readParams / serializeToStream do exactly what the scheme says, no custom logic, members or comments;")
        line("- **borderline**: reading and writing match the scheme, but there are custom fields, methods, comments, ...;")
        line("- **unsuitable**: custom reading / writing logic or a mismatch with the scheme.")
        line()
        line("The family is an abstract (or base) parent with all its subclasses including `_layerN`; its verdict is the worst")
        line("verdict of its classes. Ideal families are the first candidates for `classes.tlgen`.")
        line()
        line("| | families | classes |")
        line("|---|---:|---:|")
        for (v in Verdict.values()) {
            val f = fams.filter { it.verdict == v }
            line("| ${title(v)} | ${f.size} | ${f.sumOf { it.members.size }} |")
        }
        line("| total | ${fams.size} | ${fams.sumOf { it.members.size }} |")
        line()
        val (methods, helpers) = analysis.nonScheme.partition { it.isGeneratedMethod }
        line("Classes outside of the scheme (helpers without a constructor id): ${helpers.size}.")
        line("Methods that only extend a class generated from the scheme (`TL_x extends TLMethod_x {}`), not counted here: ${methods.size}.")
        line()

        line("## Files")
        line()
        line("The number of classes and the verdict of the families they belong to.")
        line()
        line("| file | classes | ideal families | borderline | unsuitable |")
        line("|---|---:|---:|---:|---:|")
        for (f in sources.files) {
            val members = fams.flatMap { fam -> fam.members.filter { it.jclass.jfile === f }.map { it to fam.verdict } }
            val classes = members.map { it.second }
            line("| ${f.relPath} | ${members.size} | ${classes.count { it == Verdict.IDEAL }} | ${classes.count { it == Verdict.BORDERLINE }} | ${classes.count { it == Verdict.UNSUITABLE }} |")
        }
        line()

        line("## Reasons")
        line()
        line("The number of classes with each reason (a class may have several).")
        line()
        line("| verdict | code | classes | description | examples |")
        line("|---|---|---:|---|---|")
        val all = fams.flatMap { it.members }
        val byCode = all.flatMap { r -> r.reasons.map { it to r } }.groupBy { it.first.verdict to it.first.code }
        for ((key, list) in byCode.entries.sortedWith(compareByDescending<Map.Entry<Pair<Verdict, String>, List<*>>> { it.key.first }.thenByDescending { it.value.size })) {
            val examples = list.map { it.second.jclass.qualifiedName }.distinct().take(3).joinToString(", ")
            line("| ${title(key.first)} | `${key.second}` | ${list.map { it.second }.distinct().size} | ${descriptions[key.second] ?: ""} | $examples |")
        }
        line()

        line("## Families blocked by a few classes")
        line()
        line("Large families where almost every class is ideal. Fixing or removing the blocking classes would make")
        line("the whole family ideal.")
        line()
        line("| family | classes | ideal | blocked by |")
        line("|---|---:|---:|---|")
        val nearly = fams.filter { it.verdict != Verdict.IDEAL && it.members.size >= 5 }
            .map { f -> f to f.members.count { it.verdict == Verdict.IDEAL } }
            .filter { (f, ideal) -> ideal * 10 >= f.members.size * 7 }
            .sortedByDescending { it.first.members.size }
        for ((f, ideal) in nearly) {
            val blockers = f.members.filter { it.verdict != Verdict.IDEAL }
            val list = blockers.take(6).joinToString(", ") { b -> "`${b.jclass.name}` (" + b.reasons.filter { it.verdict == b.verdict }.map { it.code }.distinct().joinToString(", ") + ")" }
            line("| `${f.root.qualifiedName}` | ${f.members.size} | $ideal | $list${if (blockers.size > 6) ", ... ${blockers.size - 6} more" else ""} |")
        }
        line()

        line("## Behind the actual layer")
        line()
        line("Classes that match an older variant of their constructor id. A generated class always has")
        line("the newest one.")
        line()
        for (r in all.filter { r -> r.reasons.any { it.code == "older-variant" || it.code == "partially-updated" } }) {
            line("- `${r.jclass.qualifiedName}`: " + r.reasons.filter { it.code == "older-variant" || it.code == "partially-updated" }.joinToString("; ") { it.detail })
        }
        line()

        line("## Borderline families")
        line()
        line("Reading and writing match the scheme, but there are custom fields, methods, comments, ...")
        line()
        for (f in fams.filter { it.verdict == Verdict.BORDERLINE }) familyEntry(f, Verdict.BORDERLINE, ::line)
        line()

        line("## Unsuitable families")
        line()
        line("Custom reading / writing logic or a mismatch with the scheme. Only the unsuitable-level reasons are listed.")
        line()
        for (f in fams.filter { it.verdict == Verdict.UNSUITABLE }) familyEntry(f, Verdict.UNSUITABLE, ::line)
        return sb.toString()
    }

    private fun familyEntry(f: FamilyResult, level: Verdict, line: (String) -> Unit) {
        val tl = f.tlType?.let { " ($it)" } ?: ""
        line("- **`${f.root.qualifiedName}`**$tl, ${f.members.size} classes")
        for (m in f.members.filter { r -> r.reasons.any { it.verdict == level } }.take(12)) {
            val rs = m.reasons.filter { it.verdict == level }.joinToString("; ") { r -> r.toString().replace("`", "'").replace("\n", " ").take(160) }
            line("  - `${m.jclass.name}`: $rs")
        }
        val more = f.members.count { r -> r.reasons.any { it.verdict == level } } - 12
        if (more > 0) line("  - ... $more more")
    }

    private fun title(v: Verdict) = when (v) {
        Verdict.IDEAL -> "ideal"
        Verdict.BORDERLINE -> "borderline"
        Verdict.UNSUITABLE -> "unsuitable"
    }
}
