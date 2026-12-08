package tw.nekomimi.nekogram.tlv

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.telegram.schemetests.tl.TlCombinator
import org.telegram.schemetests.tl.TlHistory
import org.telegram.schemetests.tl.TlLayer
import org.telegram.schemetests.tl.TlPrimitive
import org.telegram.schemetests.tl.TlSchemeLoader
import org.telegram.schemetests.tl.TlType
import java.io.File
import java.util.ArrayDeque
import java.util.Locale

abstract class GenerateTlReadersTask : DefaultTask() {

    companion object {
        private val TYPES_TO_ADD = listOf(
            "message",
            "messageService",
            "messageEmpty",

            "channel",
            "channelForbidden",
            "channelFull",

            "chatEmpty",
            "chat",
            "chatForbidden",
            "chatFull",

            "userEmpty",
            "user",
            "userFull",

            "channelAdminLogEvent",
        )

        private val BUILTIN_OBJECT_TYPES = setOf(
            "Bool",
            "True",
            "Null",
        )
    }

    @get:InputDirectory
    abstract val schemaDir: DirectoryProperty

    @get:InputFile
    abstract val tlrpcFile: RegularFileProperty

    @get:OutputFile
    abstract val outputFile: Property<String>

    @get:OutputDirectory
    abstract val outputFolder: DirectoryProperty

    @get:Input
    val typesToAdd: List<String> = TYPES_TO_ADD

    @TaskAction
    fun generate() {
        val layer = readLayer(tlrpcFile.get().asFile)
        val history: TlHistory = TlSchemeLoader.load(schemaDir.get().asFile, layer)
        val currentLayer = history.layer(layer)

        val currentObjects = resolveObjects(currentLayer, requireRoots = true)
        val currentIds = currentObjects.map { it.id }.toSet()

        val legacyObjectsById = linkedMapOf<UInt, LegacyEntry>()
        legacyLayers(history, layer).forEach { (legacyLayerNumber, legacyLayer) ->
            resolveObjects(legacyLayer, requireRoots = false)
                .asSequence()
                .filter { it.id !in currentIds }
                .forEach { entry ->
                    legacyObjectsById[entry.id] = LegacyEntry(legacyLayerNumber, entry)
                }
        }

        val targetFile = outputFolder.get().file(outputFile.get()).asFile
        targetFile.parentFile.mkdirs()
        targetFile.writeText(
            generateJavaReaders(
                layer,
                currentObjects,
                legacyObjectsById.values.toList()
            )
        )

        logger.lifecycle(
            "Generated ${targetFile.absolutePath} with ${currentObjects.size} current readers and ${legacyObjectsById.size} legacy readers"
        )
    }

    private fun legacyLayers(history: TlHistory, currentLayer: Int): List<Pair<Int, TlLayer>> {
        val startLayer = (currentLayer - 2).coerceAtLeast(1)
        if (startLayer >= currentLayer) return emptyList()
        return (startLayer until currentLayer).map { number ->
            number to history.layer(number)
        }
    }

    private fun readLayer(file: File): Int {
        val content = file.readText()
        val match = Regex("""public\s+static\s+final\s+int\s+LAYER\s*=\s*(\d+)\s*;""")
            .find(content)
            ?: throw GradleException("Could not find TLRPC.LAYER in ${file.absolutePath}")
        return match.groupValues[1].toInt()
    }

    private fun resolveObjects(tlLayer: TlLayer, requireRoots: Boolean): List<TlCombinator> {
        val constructorsByPredicate = tlLayer.constructors.associateBy { it.predicate }
        val constructorsByType = tlLayer.constructors.groupBy { it.type }
        val queue = ArrayDeque<TlCombinator>()

        for (predicate in typesToAdd) {
            val root = constructorsByPredicate[predicate]
            if (root == null) {
                if (requireRoots) {
                    throw GradleException("Root predicate '$predicate' was not found in layer ${tlLayer.number}")
                }
                continue
            }
            queue.addLast(root)
        }

        val resolved = linkedMapOf<UInt, TlCombinator>()

        while (queue.isNotEmpty()) {
            val entry = queue.removeLast()
            if (resolved.putIfAbsent(entry.id, entry) != null) {
                continue
            }

            entry.params.forEach { param ->
                for (typeName in collectReferencedTypes(param.type)) {
                    if (typeName in BUILTIN_OBJECT_TYPES) {
                        continue
                    }
                    constructorsByType[typeName].orEmpty().forEach(queue::addLast)
                }
            }
        }

        return resolved.values.toList()
    }

    private fun collectReferencedTypes(type: TlType): Set<String> {
        return when (type) {
            TlType.Flags,
            is TlType.FlagTrue,
            is TlType.Primitive,
            TlType.Generic -> emptySet()

            is TlType.FlagOptional -> collectReferencedTypes(type.type)
            is TlType.Vector -> collectReferencedTypes(type.element)
            is TlType.Object -> setOf(type.name)
        }
    }

    private fun generateJavaReaders(
        layer: Int,
        currentObjects: List<TlCombinator>,
        legacyObjects: List<LegacyEntry>,
    ): String {
        val out = StringBuilder()

        out.appendLine("package tw.nekomimi.nekogram.tlv;")
        out.appendLine()
        out.appendLine("import android.util.Base64;")
        out.appendLine()
        out.appendLine("import com.google.gson.JsonObject;")
        out.appendLine()
        out.appendLine("import org.telegram.tgnet.TLObject;")
        out.appendLine()
        out.appendLine("public final class TlReaders {")
        out.appendLine()
        out.appendLine("    public static JsonObject read(int c, TlBinaryReader r) {")
        out.appendLine("        return switch (c) {")

        currentObjects.forEach { entry ->
            out.appendLine(
                "            case 0x${entry.id.toString(16)} -> ${
                    javaReadMethodName(
                        entry.predicate
                    )
                }(r);"
            )
        }
        legacyObjects.forEach { legacy ->
            out.appendLine(
                "            case 0x${legacy.entry.id.toString(16)} -> ${
                    javaReadMethodName(
                        legacy.entry.predicate
                    )
                }Layer${legacy.layer}(r);"
            )
        }
        out.appendLine("            default ->")
        out.appendLine("                    throw new IllegalStateException(\"Unknown constructor: 0x\" + Integer.toUnsignedString(c, 16));")
        out.appendLine("        };")
        out.appendLine("    }")
        out.appendLine()

        currentObjects.forEach { entry ->
            appendReaderMethod(out, entry, null)
            out.appendLine()
        }
        legacyObjects.forEachIndexed { index, legacy ->
            appendReaderMethod(out, legacy.entry, legacy.layer)
            if (index != legacyObjects.lastIndex) {
                out.appendLine()
            }
        }

        out.appendLine("}")
        out.appendLine("// LAYER $layer")
        return out.toString()
    }

    private fun appendReaderMethod(out: StringBuilder, entry: TlCombinator, layer: Int?) {
        val methodName = if (layer == null) {
            javaReadMethodName(entry.predicate)
        } else {
            "${javaReadMethodName(entry.predicate)}Layer$layer"
        }

        out.appendLine("    private static JsonObject $methodName(TlBinaryReader r) {")
        out.appendLine("        var o = new JsonObject();")
        out.appendLine("        o.addProperty(\"_\", \"${entry.predicate}\");")

        entry.params.forEach { param ->
            appendParamRead(out, param.name, param.type)
        }

        out.appendLine("        return o;")
        out.appendLine("    }")
    }

    private fun appendParamRead(out: StringBuilder, fieldName: String, type: TlType) {
        when (type) {
            TlType.Flags -> {
                out.appendLine("        var $fieldName = r.readInt();")
                out.appendLine("        o.addProperty(\"$fieldName\", $fieldName);")
            }

            is TlType.FlagTrue -> {
                out.appendLine(
                    "        o.addProperty(\"$fieldName\", ${
                        flagCondition(
                            type.flags,
                            type.bit
                        )
                    });"
                )
            }

            is TlType.FlagOptional -> {
                out.appendLine("        if (${flagCondition(type.flags, type.bit)}) {")
                val readExpr = readExpression(type.type)
                val addMethod = if (isPrimitiveJsonValue(type.type)) "addProperty" else "add"
                out.appendLine("            o.$addMethod(\"$fieldName\", $readExpr);")
                out.appendLine("        }")
            }

            else -> {
                val readExpr = readExpression(type)
                val addMethod = if (isPrimitiveJsonValue(type)) "addProperty" else "add"
                out.appendLine("        o.$addMethod(\"$fieldName\", $readExpr);")
            }
        }
    }

    private fun readExpression(type: TlType): String {
        return when (type) {
            TlType.Flags -> error("Flags cannot be read as a value")
            is TlType.FlagTrue -> error("FlagTrue cannot be read as a value")
            is TlType.FlagOptional -> readExpression(type.type)
            is TlType.Vector -> "r.readVector(${vectorReader(type.element)})"
            is TlType.Primitive -> when (type.primitive) {
                TlPrimitive.INT -> "r.readInt()"
                TlPrimitive.LONG -> "r.readLong()"
                TlPrimitive.DOUBLE -> "r.readDouble()"
                TlPrimitive.STRING -> "r.readString()"
                TlPrimitive.BYTES,
                TlPrimitive.INT256 -> "Base64.encodeToString(r.readBytes(), Base64.NO_WRAP)"
            }

            is TlType.Object -> when (type.name) {
                "Bool" -> "r.readBoolean()"
                else -> "r.readObject()"
            }

            TlType.Generic -> "r.readObject()"
        }
    }

    private fun vectorReader(type: TlType.Value): String {
        return when (type) {
            is TlType.Primitive -> when (type.primitive) {
                TlPrimitive.INT -> "TlBinaryReader::readInt"
                TlPrimitive.LONG -> "TlBinaryReader::readLong"
                TlPrimitive.DOUBLE -> "TlBinaryReader::readDouble"
                TlPrimitive.STRING -> "TlBinaryReader::readString"
                TlPrimitive.BYTES,
                TlPrimitive.INT256 -> "TlBinaryReader::readBytes"
            }

            is TlType.Vector -> "TlBinaryReader::readObject"
            is TlType.Object -> when (type.name) {
                "Bool" -> "TlBinaryReader::readBoolean"
                else -> "TlBinaryReader::readObject"
            }

            TlType.Generic -> "TlBinaryReader::readObject"
        }
    }

    private fun isPrimitiveJsonValue(type: TlType): Boolean {
        return when (type) {
            TlType.Flags,
            is TlType.FlagTrue -> true
            is TlType.FlagOptional -> isPrimitiveJsonValue(type.type)
            is TlType.Primitive -> true
            is TlType.Vector -> false
            is TlType.Object -> type.name == "Bool"
            TlType.Generic -> false
        }
    }

    private fun flagCondition(flagName: String, flagNum: Int): String {
        return "TLObject.hasFlag($flagName, TLObject.FLAG_$flagNum)"
    }

    private fun javaReadMethodName(name: String): String {
        val normalized = name.replace('.', '_')
        val capitalized = normalized.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString()
        }
        return "read$capitalized"
    }

    private data class LegacyEntry(
        val layer: Int,
        val entry: TlCombinator,
    )
}