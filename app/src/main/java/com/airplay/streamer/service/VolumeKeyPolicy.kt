package com.airplay.streamer.service

import kotlin.math.roundToInt

/** The phone's music slider is available as an absolute control during exclusive rerouting. */
internal class ReroutedVolumeMirror(private val max: Int) {
    private var lastPhone = -1
    private var lastGroup = -1

    fun sync(group: Float, readPhone: () -> Int, writePhone: (Int) -> Unit, writeGroup: (Float) -> Unit) {
        val target = (group * max).roundToInt().coerceIn(0, max)
        val phone = readPhone()
        if (phone !in 0..max) return
        if (target != lastGroup) {
            // Initial connection, in-app slider, remote session or a group membership change.
            if (phone != target) writePhone(target)
            // Some devices clamp the requested index. Never feed that back to the speakers.
            lastPhone = if (phone == target) phone else readPhone()
            lastGroup = target
        } else if (phone != lastPhone) {
            // A delayed broadcast may cover several key presses or a slider drag.
            lastPhone = phone
            lastGroup = phone
            writeGroup(phone.toFloat() / max)
        }
    }
}

/** Pure volume-key policy for MediaProjection capture on high-resolution Android TVs. */
internal object VolumeKeyPolicy {
    const val SYSTEM = 0
    const val PHONE = 1
    const val SPEAKERS = 2

    fun target(foreground: String?, owner: String, selected: String, home: Boolean,
               playingMedia: () -> Boolean?): Int = when {
        foreground == null -> SYSTEM
        foreground == owner || foreground == selected || home -> SPEAKERS
        else -> when (playingMedia()) {
            true -> PHONE
            false -> SPEAKERS
            null -> SYSTEM
        }
    }

    // Android predicts one native tick per key. Match our 5% speaker step.
    const val TICKS = 20
    fun tick(volume: Float) = (volume * TICKS).roundToInt().coerceIn(0, TICKS)
    fun step(volume: Float, direction: Int) =
        (volume + direction.coerceIn(-1, 1) / TICKS.toFloat()).coerceIn(0f, 1f)

    fun remote(enabled: Boolean, foreground: Boolean, target: Int) =
        enabled && (foreground || target == SPEAKERS)

    const val DUPLICATE_WINDOW_MS = 150L
    fun parkedIndex(maxIndex: Int): Int = if (maxIndex >= 50) 1 else 0
    fun stepFraction(maxIndex: Int): Float = maxOf(1f / maxIndex.coerceAtLeast(1), 0.05f)
    fun isDuplicate(direction: Int, previous: Int, nowMs: Long, previousMs: Long) =
        direction == previous && nowMs >= previousMs && nowMs - previousMs < DUPLICATE_WINDOW_MS
}
