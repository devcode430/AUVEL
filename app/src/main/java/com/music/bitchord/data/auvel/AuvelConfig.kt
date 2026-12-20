package com.music.bitchord.data.auvel

import android.content.Context
import java.io.File

object AuvelConfig {

    const val FORMAT = "auvel-config"
    const val FORMAT_VERSION = 1

    val textOverrides: Map<String, Pair<String, Int>> = mapOf(
        "connected.text.boot_signature" to ("> AUVÉL" to 48),
        "connected.text.optimized_line" to ("Beyond the Sound" to 64),
        "connected.text.hidden_title" to ("AUVÉL" to 48),
        "connected.text.built_by" to ("AUVÉL — Beyond the Sound" to 80),
        "connected.text.app_display_name" to ("AUVÉL" to 48),
    )

    private val hiddenKeys = setOf(
        "hidden.beast_lock", "hidden.glass_overdrive", "hidden.stats_overlay",
        "hidden.crimson_skin", "hidden.focus_mode", "hidden.panel",
    )

    fun text(key: String): String {
        val (default, max) = textOverrides[key] ?: return ""
        val stored = AuvelSettings.string(key)
        val blocked = emptyList<String>()
        return if (stored.isBlank() || blocked.any { stored.contains(it, ignoreCase = true) }) {
            default
        } else {
            stored.take(max)
        }
    }

    fun exportJson(appVersion: String): String {
        val values = AuvelSettings.values.value
        val entries = mutableListOf<String>()
        for (item in AuvelCatalog.allItems) {
            val value = values[item.key] ?: continue
            entries += "\"${item.key}\":\"${value.escape()}\""
        }
        for (key in hiddenKeys) {
            val value = values[key] ?: continue
            entries += "\"$key\":\"${value.escape()}\""
        }
        for ((key, pair) in textOverrides) {
            entries += "\"$key\":\"${text(key).escape()}\""

            require(pair.second > 0)
        }
        return "{\n" +
            "  \"format\": \"$FORMAT\",\n" +
            "  \"version\": $FORMAT_VERSION,\n" +
            "  \"appVersion\": \"${appVersion.escape()}\",\n" +
            "  \"signature\": \"AUVÉL\",\n" +
            "  \"type\": \"config\",\n" +
            "  \"settings\": {\n    " +
            entries.joinToString(",\n    ") +
            "\n  }\n}\n"
    }

    data class ImportResult(
        val applied: Int,
        val rejected: List<String>,
        val error: String? = null,
        val type: String = "config",
        val note: String? = null,
    )

    fun importJson(context: Context, json: String): ImportResult {
        if (json.length > 512_000) {
            return ImportResult(0, emptyList(), "File too large (max 512 KB)")
        }
        val pairs = parsePairs(json)
            ?: return ImportResult(0, emptyList(), "Not a valid config file")
        val format = pairs["format"]
        if (format != null && format != FORMAT) {
            return ImportResult(0, emptyList(), "Unknown format: $format")
        }
        val version = pairs["version"]?.toIntOrNull()
        if (version != null && version > FORMAT_VERSION) {
            return ImportResult(0, emptyList(), "Config version $version is newer than this app")
        }

        val type = pairs["type"] ?: "config"
        if (type !in setOf("config", "fix")) {
            return ImportResult(0, emptyList(), "Unknown file type: $type")
        }
        val note = pairs["note"]?.filter { it.code >= 32 && it.code != 127 }?.take(200)

        val catalogByKey = AuvelCatalog.allItems.associateBy { it.key }
        val accepted = mutableMapOf<String, String>()
        val rejected = mutableListOf<String>()

        for ((key, raw) in pairs) {
            if (key in setOf("format", "version", "appVersion", "signature", "settings", "type", "note", "fixId")) continue
            when {
                key in textOverrides -> {
                    val max = textOverrides.getValue(key).second
                    val cleaned = raw.filter { it.code >= 32 && it.code != 127 }.trim()
                    val blocked = emptyList<String>()
                    if (cleaned.isEmpty() || cleaned.length > max ||
                        blocked.any { cleaned.contains(it, ignoreCase = true) }
                    ) rejected += key
                    else accepted[key] = cleaned
                }
                key in hiddenKeys -> {
                    val parsed = raw.toBooleanStrictOrNull()
                    if (parsed == null) rejected += key else accepted[key] = parsed.toString()
                }
                else -> {
                    when (val item = catalogByKey[key]) {
                        is DevToggle -> {
                            val parsed = raw.toBooleanStrictOrNull()
                            if (parsed == null) rejected += key
                            else accepted[key] = parsed.toString()
                        }
                        is DevChoice -> {
                            if (raw in item.options) accepted[key] = raw else rejected += key
                        }
                        is DevSlider -> {
                            val parsed = raw.toFloatOrNull()
                            if (parsed == null || parsed.isNaN() || parsed.isInfinite()) {
                                rejected += key
                            } else {
                                accepted[key] = parsed.coerceIn(item.min, item.max).toString()
                            }
                        }

                        is DevAction, is DevInfo, null -> rejected += key
                    }
                }
            }
        }
        if (accepted.isEmpty()) {
            return ImportResult(0, rejected, "No valid settings in that file")
        }

        runCatching {
            val dir = File(context.filesDir, "auvel-backups").apply { mkdirs() }
            File(dir, "pre-config-import-${System.currentTimeMillis()}.json")
                .writeText(AuvelSettings.exportJson())
        }
        accepted.forEach { (key, value) -> AuvelSettings.set(key, value) }
        AuvelSettings.set("connected.last_import_at", System.currentTimeMillis().toString())
        AuvelLog.event(
            "import",
            "$type file applied=${accepted.size} rejected=${rejected.size}" +
                (pairs["fixId"]?.let { " fixId=$it" } ?: "") +
                (note?.let { " note=$it" } ?: ""),
        )
        AuvelLog.count("import.$type")
        return ImportResult(accepted.size, rejected, type = type, note = note)
    }

    private fun parsePairs(json: String): Map<String, String>? {
        val trimmed = json.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null
        val pairRegex = Regex("\"([A-Za-z0-9_.]+)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        val pairs = linkedMapOf<String, String>()
        for (match in pairRegex.findAll(trimmed)) {
            val key = match.groupValues[1]
            val value = match.groupValues[2]
                .replace("\\\"", "\"")
                .replace("\\n", "\n")
                .replace("\\\\", "\\")

            pairs[key] = value
        }
        if (pairs.isEmpty()) return null

        val keyRegex = Regex("\"([A-Za-z0-9_.]+)\"\\s*:")
        val allKeys = keyRegex.findAll(trimmed).map { it.groupValues[1] }.toSet()
        val unparsed = allKeys - pairs.keys - setOf("settings")
        if (unparsed.any { it != "version" }) return null

        if ("version" in unparsed) {
            val numeric = Regex("\"version\"\\s*:\\s*(\\d+)").find(trimmed)
                ?: return null
            pairs["version"] = numeric.groupValues[1]
        }
        return pairs
    }

    private fun String.escape(): String =
        replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
}
