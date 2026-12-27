package com.airplay.streamer.service

import android.media.AudioManager
import android.view.KeyEvent

/** Foreground windows can address our own session even if Android prioritizes another player. */
internal class SpeakerKeys {
    private val held = mutableSetOf<Int>()

    fun focus(hasFocus: Boolean) {
        if (hasFocus) focused = this
        else {
            held.clear()
            if (focused === this) focused = null
        }
    }

    fun handle(event: KeyEvent): Boolean {
        val direction = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> AudioManager.ADJUST_RAISE
            KeyEvent.KEYCODE_VOLUME_DOWN -> AudioManager.ADJUST_LOWER
            else -> return false
        }
        if (event.action == KeyEvent.ACTION_UP) return held.remove(event.keyCode)
        if (event.action != KeyEvent.ACTION_DOWN) return false
        if (event.repeatCount == 0) {
            held.remove(event.keyCode)
            if (AudioCaptureService.instance?.adjustFromActivity(direction) != true) return false
            held.add(event.keyCode)
        } else if (event.keyCode in held) {
            AudioCaptureService.instance?.adjustFromActivity(direction)
        }
        return event.keyCode in held
    }

    companion object {
        private var focused: SpeakerKeys? = null
        val inApp get() = focused != null
    }
}
