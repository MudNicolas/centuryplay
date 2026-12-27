package com.airplay.streamer.engine

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class SpeakerVolumeSenderTest {
    @Test fun slowReceiverGetsOnlyLatestPendingLevel() = exerciseSlowReceiver(false)

    @Test fun disconnectDiscardsPendingLevel() = exerciseSlowReceiver(true)

    private fun exerciseSlowReceiver(disconnect: Boolean) {
        val sent = CopyOnWriteArrayList<Int>()
        val level = AtomicInteger(25)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val caughtUp = CountDownLatch(1)
        runBlocking {
            val sender = SpeakerVolumeSender(this) {
                sent.add(level.get())
                if (sent.size == 1) {
                    started.countDown()
                    assertTrue(release.await(4, TimeUnit.SECONDS))
                } else caughtUp.countDown()
            }
            try {
                sender.request()
                assertTrue(started.await(2, TimeUnit.SECONDS))
                // While the first network write is blocked, the UI can reach 80%.
                for (value in 30..80 step 5) {
                    level.set(value)
                    sender.request()
                }
                assertEquals(80, level.get())
                assertEquals(listOf(25), sent)
                if (disconnect) sender.cancel()
                release.countDown()
                if (!disconnect) assertTrue(caughtUp.await(2, TimeUnit.SECONDS))
            } finally {
                release.countDown()
                sender.cancel()
            }
        }
        assertEquals(if (disconnect) listOf(25) else listOf(25, 80), sent)
    }
}
