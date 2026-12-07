package dev.agentic.core.network.diagnostics

import android.os.Looper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.atomic.AtomicLong

/**
 * Lightweight, privacy-safe in-app performance diagnostics tracker.
 * Records only event names, durations (ms), thread names, and frame jank counts.
 * Never logs prompts, API keys, tokens, or chat content.
 */
object PerformanceDiagnosticsTracker {

    data class TimingEvent(
        val timestampMs: Long,
        val category: String,
        val name: String,
        val durationMs: Long,
        val threadName: String,
        val isMainThread: Boolean
    )

    private const val MAX_EVENTS = 500
    private val events = ConcurrentLinkedDeque<TimingEvent>()

    private val totalFrames = AtomicLong(0)
    private val slowFrames = AtomicLong(0)     // > 16.67ms
    private val frozenFrames = AtomicLong(0)   // > 700ms
    private val maxFrameMs = AtomicLong(0)

    fun recordTiming(category: String, name: String, durationMs: Long) {
        val currentThread = Thread.currentThread()
        val isMain = Looper.myLooper() == Looper.getMainLooper()
        events.addLast(
            TimingEvent(
                timestampMs = System.currentTimeMillis(),
                category = category,
                name = name,
                durationMs = durationMs,
                threadName = currentThread.name,
                isMainThread = isMain
            )
        )
        while (events.size > MAX_EVENTS) {
            events.pollFirst()
        }
    }

    inline fun <T> measure(category: String, name: String, block: () -> T): T {
        val start = System.nanoTime()
        return try {
            block()
        } finally {
            val elapsedMs = (System.nanoTime() - start) / 1_000_000L
            recordTiming(category, name, elapsedMs)
        }
    }

    fun recordFrameDurationMs(durationMs: Long) {
        totalFrames.incrementAndGet()
        if (durationMs > 16L) {
            slowFrames.incrementAndGet()
        }
        if (durationMs > 700L) {
            frozenFrames.incrementAndGet()
        }
        var prev = maxFrameMs.get()
        while (durationMs > prev && !maxFrameMs.compareAndSet(prev, durationMs)) {
            prev = maxFrameMs.get()
        }
    }

    fun getEventsSnapshot(): List<TimingEvent> = events.toList()

    fun getFrameStats(): Triple<Long, Long, Long> =
        Triple(totalFrames.get(), slowFrames.get(), frozenFrames.get())

    fun getMaxFrameMs(): Long = maxFrameMs.get()

    fun clear() {
        events.clear()
        totalFrames.set(0)
        slowFrames.set(0)
        frozenFrames.set(0)
        maxFrameMs.set(0)
    }

    fun buildReportText(): String {
        val sdf = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        val (total, slow, frozen) = getFrameStats()
        val maxFrame = getMaxFrameMs()
        val slowPct = if (total > 0) String.format(Locale.US, "%.1f", (slow * 100.0) / total) else "0.0"

        val sb = StringBuilder()
        sb.appendLine("=== Antigravity Performance Diagnostics Report ===")
        sb.appendLine("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
        sb.appendLine()
        sb.appendLine("--- UI Frame Metrics ---")
        sb.appendLine("Total Frames : $total")
        sb.appendLine("Slow Frames (>16ms)   : $slow ($slowPct%)")
        sb.appendLine("Frozen Frames (>700ms): $frozen")
        sb.appendLine("Max Frame Time        : ${maxFrame}ms")
        sb.appendLine()
        sb.appendLine("--- Recorded Events (Latest ${events.size}) ---")
        for (e in events) {
            val timeStr = sdf.format(Date(e.timestampMs))
            val mainTag = if (e.isMainThread) "MAIN" else "BG"
            sb.appendLine("[$timeStr] [$mainTag:${e.threadName}] [${e.category}] ${e.name} -> ${e.durationMs}ms")
        }
        return sb.toString()
    }
}
