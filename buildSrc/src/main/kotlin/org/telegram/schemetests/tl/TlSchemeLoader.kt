package org.telegram.schemetests.tl

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File

/**
 * Reads `<dir>/1.json ... <dir>/<layer>.json` and `<dir>/end-to-end-json.json`, the format of
 * core.telegram.org/schema/json. Files of later layers are ignored.
 */
object TlSchemeLoader {
    private const val END_TO_END_FILE = "end-to-end-json.json"

    fun load(dir: File, layer: Int): TlHistory {
        require(layer >= 1) { "layer $layer" }
        val layers = (1..layer).map { number ->
            val file = File(dir, "$number.json")
            check(file.isFile) { "$file is missing, the scheme of layer $number is needed to test layer $layer" }
            toLayer(number, read(file))
        }

        val endToEndJson = read(File(dir, END_TO_END_FILE))
        val endToEnd = toLayer(0, endToEndJson)
        return TlHistory(layers, endToEnd, endToEndVersions(endToEndJson, endToEnd))
    }

    // The end-to-end scheme lists a constructor once per secret chat layer it was (re)defined in.
    private fun endToEndVersions(json: SchemeJson, layer: TlLayer): List<TlVersioned> {
        val byId = layer.constructors.groupBy { it.id }
        val byKey = LinkedHashMap<TlKey, TlVersioned>()
        for (entry in json.constructors) {
            val secretLayer = entry.layer ?: error("end-to-end constructor ${entry.predicate} has no layer")
            val combinator = byId.getValue(parseId(entry.id)).first()
            val first = byKey[combinator.key]?.firstLayer ?: secretLayer
            byKey[combinator.key] = TlVersioned(combinator, first, secretLayer)
        }
        return byKey.values.toList()
    }

    private fun toLayer(number: Int, json: SchemeJson): TlLayer {
        val typeOfPredicate = json.constructors.associate { it.predicate to it.type }
        return TlLayer(
            number = number,
            constructors = json.constructors.map { toCombinator(it.id, it.predicate, it.type, it.params, typeOfPredicate) },
            methods = json.methods.map { toCombinator(it.id, it.method, it.type, it.params, typeOfPredicate) },
        )
    }

    private fun toCombinator(
        id: String,
        name: String,
        type: String,
        params: List<ParamJson>,
        typeOfPredicate: Map<String, String>,
    ): TlCombinator {
        val flagFields = params.filter { it.type == "#" }.mapTo(HashSet()) { it.name }
        return TlCombinator(
            key = TlKey(TlName(type = type, predicate = name), parseId(id)),
            params = params.map { TlParam(it.name, resolveBare(TlType.parse(it.type, flagFields), typeOfPredicate)) },
        )
    }

    // A param typed by a constructor predicate (`agent.settings`) is a bare type:
    // keep the boxed type as the name, so dependencies see a real type.
    private fun resolveBare(type: TlType, typeOfPredicate: Map<String, String>): TlType = when (type) {
        is TlType.Object -> typeOfPredicate[type.name]?.let { TlType.Object(it, bareConstructor = type.name) } ?: type
        is TlType.Vector -> TlType.Vector(resolveBare(type.element, typeOfPredicate) as TlType.Value)
        is TlType.FlagOptional -> type.copy(type = resolveBare(type.type, typeOfPredicate) as TlType.Value)
        else -> type
    }

    private fun parseId(id: String): UInt = id.toInt().toUInt()

    private fun read(file: File): SchemeJson = adapter.fromJson(file.readText()) ?: error("empty scheme $file")

    private val adapter by lazy {
        Moshi.Builder().add(KotlinJsonAdapterFactory()).build().adapter(SchemeJson::class.java)
    }

    internal class SchemeJson(
        val constructors: List<ConstructorJson>,
        val methods: List<MethodJson>,
    )

    internal class ConstructorJson(
        val id: String,
        val predicate: String,
        val params: List<ParamJson>,
        val type: String,
        val layer: Int? = null,
    )

    internal class MethodJson(
        val id: String,
        val method: String,
        val params: List<ParamJson>,
        val type: String,
    )

    internal class ParamJson(
        val name: String,
        val type: String,
    )
}
