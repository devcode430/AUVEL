package com.music.bitchord.data.auvel

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AuvelSettings {

    private lateinit var prefs: SharedPreferences

    @Volatile
    private var all: Map<String, String> = emptyMap()
    private var settingsMap: Map<String, String> = emptyMap()
    private var dataMap: Map<String, String> = emptyMap()

    private val _values = MutableStateFlow<Map<String, String>>(emptyMap())

    val values: StateFlow<Map<String, String>> = _values.asStateFlow()

    private val _dataValues = MutableStateFlow<Map<String, String>>(emptyMap())

    val dataValues: StateFlow<Map<String, String>> = _dataValues.asStateFlow()

    private fun isData(key: String) = key.startsWith("data.")

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.getSharedPreferences("auvel_settings", Context.MODE_PRIVATE)
        all = prefs.all.mapValues { it.value.toString() }
        settingsMap = all.filterKeys { !isData(it) }
        dataMap = all.filterKeys { isData(it) }
        _values.value = settingsMap
        _dataValues.value = dataMap
    }

    fun raw(key: String): String? = all[key]

    fun bool(key: String, default: Boolean = false): Boolean =
        all[key]?.toBooleanStrictOrNull() ?: default

    fun float(key: String, default: Float = 0f): Float =
        all[key]?.toFloatOrNull() ?: default

    fun int(key: String, default: Int = 0): Int =
        all[key]?.toIntOrNull() ?: default

    fun string(key: String, default: String = ""): String =
        all[key] ?: default

    fun snapshot(): Map<String, String> = all

    fun set(key: String, value: String) {
        if (all[key] == value) return
        val started = System.nanoTime()
        all = all + (key to value)
        if (isData(key)) {
            dataMap = dataMap + (key to value)
            _dataValues.value = dataMap
        } else {
            settingsMap = settingsMap + (key to value)
            _values.value = settingsMap
        }
        if (::prefs.isInitialized) prefs.edit().putString(key, value).apply()

        if (!isData(key)) {
            AuvelLog.event("setting", "$key = $value")
            AuvelLog.count("setting.change")
            AuvelLog.measure(
                "setting.apply", (System.nanoTime() - started) / 1_000_000,
            )
        }
    }

    fun setBool(key: String, value: Boolean) = set(key, value.toString())
    fun setFloat(key: String, value: Float) = set(key, value.toString())
    fun setInt(key: String, value: Int) = set(key, value.toString())

    fun exportJson(): String {
        val body = all.entries.sortedBy { it.key }.joinToString(",") { (k, v) ->
            "\"${k.escapeJson()}\":\"${v.escapeJson()}\""
        }
        return "{\"auvelSettings\":{$body}}"
    }

    fun importJson(json: String): Int {
        val pairs = Regex("\"([^\"]+)\"\\s*:\\s*\"([^\"]*)\"").findAll(json)
            .map { it.groupValues[1] to it.groupValues[2].unescapeJson() }
            .filter { it.first != "auvelSettings" }
            .toList()
        if (pairs.isEmpty()) return 0
        all = all + pairs.toMap()
        settingsMap = all.filterKeys { !isData(it) }
        dataMap = all.filterKeys { isData(it) }
        _values.value = settingsMap
        _dataValues.value = dataMap
        if (::prefs.isInitialized) {
            prefs.edit().apply { pairs.forEach { (k, v) -> putString(k, v) } }.apply()
        }
        return pairs.size
    }

    private fun String.escapeJson(): String =
        replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")

    private fun String.unescapeJson(): String =
        replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\")
}
