package com.music.bitchord.data.auvel

import android.app.ActivityManager
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.view.Choreographer
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

object AuvelLog {

    private const val MAX_LINES = 4000
    private const val MAX_FILE_BYTES = 1_000_000L

    @Volatile private var appContext: Context? = null
    @Volatile private var logDir: File? = null
    @Volatile private var logFile: File? = null
    @Volatile private var logDay: String = ""
    @Volatile private var crashFile: File? = null

    @Volatile private var externalDir: File? = null

    const val RETENTION_DAYS = 7
    private val startedAt = System.currentTimeMillis()
    private val lines = ArrayDeque<String>()
    private val writer = Executors.newSingleThreadExecutor { r ->
        Thread(r, "auvel-log").apply { isDaemon = true }
    }

    private class Agg {
        val count = AtomicLong(0)
        val totalMs = AtomicLong(0)
        val worstMs = AtomicLong(0)
    }

    private val timings = ConcurrentHashMap<String, Agg>()
    private val counters = ConcurrentHashMap<String, AtomicLong>()

    private val frameCount = AtomicLong(0)
    private val framesOver16 = AtomicLong(0)
    private val framesOver32 = AtomicLong(0)
    private val worstFrameMs = AtomicLong(0)
    @Volatile private var sampling = false
    private var lastFrameNanos = 0L

    @Volatile private var lastSnapshotAt = 0L

    fun init(context: Context) {
        if (appContext != null) return
        val ctx = context.applicationContext
        appContext = ctx
        val dir = File(ctx.filesDir, "auvel-logs").apply { mkdirs() }
        logDir = dir
        logDay = dayStamp()
        logFile = File(dir, "auvel-log-$logDay.txt")
        crashFile = File(dir, "auvel-crash.txt")
        externalDir = runCatching {
            ctx.getExternalFilesDir(null)?.let { File(it, "auvel-logs").apply { mkdirs() } }
        }.getOrNull()

        runCatching {
            val ext = externalDir ?: return@runCatching
            crashFile?.takeIf { it.exists() }?.copyTo(File(ext, "auvel-crash.txt"), overwrite = true)
            logFile?.takeIf { it.exists() }
                ?.copyTo(File(ext, "auvel-log-$logDay.txt"), overwrite = true)
        }
        pruneOldLogs()
        installCrashHandler()
        val version = runCatching {
            val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            "${info.versionName} (${info.longVersionCode})"
        }.getOrDefault("?")
        event(
            "startup",
            "session start · AUVÉL $version · ${Build.MANUFACTURER} ${Build.MODEL} · " +
                "Android ${Build.VERSION.RELEASE} · process up ${uptimeMs()}ms",
        )
        if (crashFile?.exists() == true) {
            event("crash", "previous crash file present — included in next export")
            count("crash.previous_present")
        }
        snapshot(ctx, force = true)
    }

    fun uptimeMs(): Long = System.currentTimeMillis() - startedAt

    fun event(tag: String, message: String) {
        val line = "${stamp()} [$tag] $message"
        synchronized(lines) {
            lines.addLast(line)
            while (lines.size > MAX_LINES) lines.removeFirst()
        }
        val dir = logDir ?: return
        writer.execute {
            runCatching {

                val today = dayStamp()
                if (today != logDay) {
                    logDay = today
                    logFile = File(dir, "auvel-log-$today.txt")
                    pruneOldLogs()
                }
                val file = logFile ?: return@runCatching

                if (file.length() > MAX_FILE_BYTES) {
                    val text = file.readText()
                    file.writeText(text.takeLast(700_000).substringAfter("\n", text.takeLast(700_000)))
                }
                file.appendText(line + "\n")
                externalDir?.let { ext ->
                    runCatching { File(ext, file.name).appendText(line + "\n") }
                }
            }
        }
    }

    fun error(tag: String, message: String, throwable: Throwable? = null) {
        count("error.$tag")
        val detail = throwable?.let {
            " · ${it.javaClass.simpleName}: ${it.message}\n" +
                it.stackTraceToString().lines().take(12).joinToString("\n")
        } ?: ""
        event("error:$tag", message + detail)
    }

    fun measure(name: String, durationMs: Long) {
        val agg = timings.getOrPut(name) { Agg() }
        agg.count.incrementAndGet()
        agg.totalMs.addAndGet(durationMs)
        agg.worstMs.updateAndGet { maxOf(it, durationMs) }
        if (durationMs >= 1000) event("slow", "$name took ${durationMs}ms")
    }

    fun count(name: String, by: Long = 1) {
        counters.getOrPut(name) { AtomicLong(0) }.addAndGet(by)
    }

    fun snapshot(context: Context, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSnapshotAt < 5 * 60_000L) return
        lastSnapshotAt = now
        val battery = (context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val runtime = Runtime.getRuntime()
        val heapMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
        val pssMb = Debug.getPss() / 1024
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
        val availMb = memInfo.availMem / (1024 * 1024)
        event(
            "snapshot",
            "battery $battery% · heap ${heapMb}MB · pss ${pssMb}MB · " +
                "system avail ${availMb}MB · lowMemory=${memInfo.lowMemory} · " +
                "uptime ${uptimeMs() / 1000}s",
        )
        measure("snapshot.pss_mb", pssMb.toLong())
    }

    fun startFrameSampler() {
        if (sampling) return
        sampling = true
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    fun stopFrameSampler() {
        sampling = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!sampling) return
            if (lastFrameNanos != 0L) {
                val ms = (frameTimeNanos - lastFrameNanos) / 1_000_000L
                frameCount.incrementAndGet()
                if (ms > 16) framesOver16.incrementAndGet()
                if (ms > 32) framesOver32.incrementAndGet()
                if (ms in 1..10_000) worstFrameMs.updateAndGet { maxOf(it, ms) }
            }
            lastFrameNanos = frameTimeNanos
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val report = buildString {
                    appendLine("AUVÉL crash · ${stamp()} · thread ${thread.name}")
                    appendLine("uptime ${uptimeMs()}ms")
                    appendLine(throwable.stackTraceToString())
                    appendLine("--- last events ---")
                    synchronized(lines) { lines.takeLast(60).forEach { appendLine(it) } }
                }
                crashFile?.writeText(report)
                externalDir?.let { runCatching { File(it, "auvel-crash.txt").writeText(report) } }
                logFile?.appendText("${stamp()} [crash] ${throwable.javaClass.simpleName}: ${throwable.message}\n")
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun hasCrashFile(): Boolean = crashFile?.exists() == true

    fun previousCrashReport(): String? = runCatching {
        crashFile?.takeIf { it.exists() && it.length() > 0 }?.readText()
    }.getOrNull()

    fun clearCrashFile() {
        runCatching {
            val file = crashFile
            if (file != null && file.exists()) {
                file.renameTo(File(file.parentFile, "auvel-crash-seen.txt"))
            }
        }
    }

    fun listLogDays(): List<Pair<String, Long>> {
        val dir = logDir ?: return emptyList()
        return dir.listFiles { f -> f.name.startsWith("auvel-log-") && f.name.endsWith(".txt") }
            ?.map { it.name.removePrefix("auvel-log-").removeSuffix(".txt") to it.length() }
            ?.sortedByDescending { it.first }
            ?: emptyList()
    }

    private fun pruneOldLogs() {
        val dir = logDir ?: return
        val cutoff = dayStamp(System.currentTimeMillis() - (RETENTION_DAYS - 1) * 86_400_000L)
        dir.listFiles { f -> f.name.startsWith("auvel-log-") && f.name.endsWith(".txt") }
            ?.forEach { f ->
                val day = f.name.removePrefix("auvel-log-").removeSuffix(".txt")
                if (day < cutoff) runCatching { f.delete() }
            }
    }

    private fun dayStamp(at: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(at))

    fun dailySummary(context: Context): String {
        val frames = frameCount.get()
        val pct32 = if (frames > 0) framesOver32.get() * 100 / frames else 0
        val errors = counters.entries.filter { it.key.startsWith("error.") }
            .sumOf { it.value.get() }
        val plays = counters["playback.track_start"]?.get() ?: 0
        val skips = counters["playback.quick_skip"]?.get() ?: 0
        val splashWorst = timings["splash.visible_ms"]?.worstMs?.get() ?: 0
        val suggestion = when {
            errors > 0 -> "Errors dikhe hain ($errors) — log export karke share kar de."
            pct32 > 5 -> "Frame drops zyada hain ($pct32% frames 32ms+) — Balanced mode ya touch glow spread kam karke dekh."
            splashWorst > 2500 -> "Startup slow laga — splash ${splashWorst}ms tak raha. Log bhej, dekhta hu."
            plays > 0 && skips * 2 > plays -> "Skips zyada hain — smart shuffle / anti-repeat on karke dekh."
            else -> "Sab smooth chal raha hai Kuch badalne ki zaroorat nahi."
        }
        return buildString {
            appendLine("AUVÉL daily report card · ${dayStamp()}")
            appendLine("Plays $plays · quick skips $skips · errors $errors")
            appendLine("Frames $frames · drops>32ms $pct32% · worst frame ${worstFrameMs.get()}ms")
            appendLine("Splash worst ${splashWorst}ms · session ${uptimeMs() / 60000} min")
            appendLine()
            append("Suggestion: $suggestion")
        }
    }

    fun exportReport(context: Context, days: Int = 1): File {
        val ctx = context.applicationContext
        snapshot(ctx, force = true)
        val version = runCatching {
            val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            "${info.versionName} (${info.longVersionCode})"
        }.getOrDefault("?")
        val sb = StringBuilder()
        sb.appendLine("AUVÉL one-day usage report — AUVÉL")
        sb.appendLine("Exported ${stamp()} · app $version")
        sb.appendLine("Phone ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}")
        sb.appendLine("Session uptime ${uptimeMs() / 1000}s · settings keys ${AuvelSettings.values.value.size}")
        sb.appendLine()
        sb.appendLine("== TIMINGS (count · average · worst) ==")
        if (timings.isEmpty()) sb.appendLine("(none yet)")
        timings.entries.sortedBy { it.key }.forEach { (name, agg) ->
            val n = agg.count.get()
            val avg = if (n > 0) agg.totalMs.get() / n else 0
            sb.appendLine("$name · n=$n · avg ${avg}ms · worst ${agg.worstMs.get()}ms")
        }
        sb.appendLine()
        sb.appendLine("== COUNTERS ==")
        if (counters.isEmpty()) sb.appendLine("(none yet)")
        counters.entries.sortedBy { it.key }.forEach { (name, value) ->
            sb.appendLine("$name = ${value.get()}")
        }
        sb.appendLine()
        sb.appendLine("== FRAMES (while app in front) ==")
        val frames = frameCount.get()
        val pct16 = if (frames > 0) framesOver16.get() * 100 / frames else 0
        val pct32 = if (frames > 0) framesOver32.get() * 100 / frames else 0
        sb.appendLine(
            "frames=$frames · >16ms ${framesOver16.get()} ($pct16%) · " +
                ">32ms ${framesOver32.get()} ($pct32%) · worst ${worstFrameMs.get()}ms",
        )
        sb.appendLine()
        val crash = crashFile
        if (crash != null && crash.exists()) {
            sb.appendLine("== LAST CRASH ==")
            sb.appendLine(runCatching { crash.readText() }.getOrDefault("(unreadable)"))
            sb.appendLine()
        }
        sb.appendLine("== EVENT LOG (oldest first) ==")
        val dayFiles = listLogDays().take(days.coerceIn(1, RETENTION_DAYS))
            .sortedBy { it.first }
        sb.appendLine("Days included: " + dayFiles.joinToString(", ") { it.first }.ifBlank { dayStamp() })
        val fileLines = runCatching {
            dayFiles.flatMap { (day, _) ->
                val f = File(logDir, "auvel-log-$day.txt")
                listOf("--- $day ---") + if (f.exists()) f.readLines() else emptyList()
            }
        }.getOrDefault(emptyList())
        val memoryLines = synchronized(lines) { lines.toList() }

        val all = if (fileLines.size >= memoryLines.size) fileLines else memoryLines
        all.takeLast(MAX_LINES).forEach { sb.appendLine(it) }

        val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
        val out = File(dir, "auvel-report-${dayStamp()}-${days}d.txt")
        out.writeText(sb.toString())
        event("export", "usage report exported (${out.length()} bytes)")
        return out
    }

    private fun stamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).format(Date())
}
