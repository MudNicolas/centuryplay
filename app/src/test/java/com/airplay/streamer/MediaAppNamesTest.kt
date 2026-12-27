package com.airplay.streamer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaAppNamesTest {
    @Test fun recognizesMediaByPackageOrLocalizedName() {
        assertTrue(MediaAppNames.matches("com.apple.android.music", "Apple Music"))
        assertTrue(MediaAppNames.matches("tv.danmaku.bili", "哔哩哔哩"))
        assertTrue(MediaAppNames.matches("org.example", "PODCAST"))
    }

    @Test fun bankingAndPartialWordMatchesAreExcluded() {
        assertFalse(MediaAppNames.matches("com.example.bank.music", "手机银行", true))
        assertFalse(MediaAppNames.matches("org.example", "信用卡视频"))
        assertFalse(MediaAppNames.matches("org.example.radiology", "Radiology"))
        assertTrue(MediaAppNames.matches("org.example", "A player with a category", true))
    }

    @Test fun explicitRemovalWinsUntilTheUserAddsTheAppBack() {
        assertFalse(MediaAppNames.listed(hidden = true, added = true, detected = true))
        assertFalse(MediaAppNames.listed(hidden = true, added = false, detected = true))
        assertTrue(MediaAppNames.listed(hidden = false, added = true, detected = false))
        assertTrue(MediaAppNames.listed(hidden = false, added = false, detected = true))
    }

    @Test fun ordinaryToolsAreNotListedByName() {
        assertFalse(MediaAppNames.matches("com.android.settings", "设置"))
        assertFalse(MediaAppNames.matches("org.example.notes", "Notes"))
    }
}
