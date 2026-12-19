package com.wukonganimation

import com.wukonganimation.tween.Tween
import com.wukonganimation.tween.TweenManager
import com.wukonganimation.tween.frameDeltaMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.concurrent.thread

class TweenManagerTest {
    private val manager = TweenManager(autoSchedule = false)
    private val target = Any()

    @Test
    fun cancellingOnlyPendingTweenBeforeFirstFrameClearsQueue() {
        val tween = manager.createTween(target).time(10).start()
        manager.addTween(tween)
        assertFalse(manager.isEmpty())
        tween.remove()
        assertNull(tween.manager)
        assertTrue(manager.isEmpty())
        assertFalse(manager.updateFrame(10.0))
        assertFalse(tween.isEnded)
    }

    @Test
    fun replacingPendingFirstTweenPreservesOrderAcrossSlots() {
        val first = manager.createTween(target).time(10).start()
        val second = manager.createTween(target).time(10).start()
        manager.removeTween(first)
        val third = manager.createTween(target).time(10).start()
        manager.addTween(first)
        manager.addTween(second)
        assertFalse(manager.updateFrame(10.0))
        assertEquals(listOf(second, third, first), manager.getTweensForTarget(target))
    }

    @Test
    fun destroyDetachesPendingAndRegisteredTweens() {
        val active = manager.createTween(target).time(20).start()
        assertTrue(manager.updateFrame(10.0))
        val first = manager.createTween(target).time(10).start()
        val second = manager.createTween(target).time(10).start()
        manager.destroy()
        assertNull(active.manager)
        assertNull(first.manager)
        assertNull(second.manager)
        assertTrue(manager.isEmpty())
        assertFalse(manager.updateFrame(10.0))
    }

    @Test
    fun batchKeepsRegistrationOrderAndIgnoresDuplicateAdds() {
        val updates = mutableListOf<Int>()
        val batch = List(128) { i ->
            manager.createTween(target).time(20)
                .on(TweenManager.EVENT_UPDATE) { updates.add(i) }
                .start()
        }
        batch.forEach { manager.addTween(it) }
        batch[1].remove()
        assertNull(batch[1].manager)
        assertTrue(manager.updateFrame(10.0))
        assertEquals(batch.indices.filter { it != 1 }, updates)

        updates.clear()
        batch[2].remove()
        manager.removeTween(batch[3])
        manager.addTween(batch[3])
        manager.addTween(batch[4])
        assertFalse(manager.updateFrame(10.0))
        assertEquals(batch.indices.filter { it != 1 && it != 2 }, updates)
        assertEquals(batch.filterIndexed { i, _ -> i != 1 && i != 2 }, manager.getTweensForTarget(target))
    }

    @Test
    fun stoppedAndCompletedTweensStayReusableWithoutRequestingFrames() {
        val tween = manager.createTween(target).time(100).start()
        assertTrue(manager.updateFrame(25.0))
        tween.stop()
        assertFalse(manager.updateFrame(10.0))
        tween.start()
        assertFalse(manager.updateFrame(75.0))
        assertTrue(tween.isEnded)
        assertFalse(manager.isEmpty())

        tween.reset().start()
        assertTrue(manager.updateFrame(50.0))
        assertFalse(manager.updateFrame(50.0))
        tween.remove()
        assertFalse(manager.updateFrame(0.0))
        assertTrue(manager.isEmpty())
        assertNull(tween.manager)
    }

    @Test
    fun chainedTweenStartsUpdatingOnNextFrame() {
        val next = Tween(target).time(10).setExpire(true)
        manager.createTween(target).time(10).setExpire(true).chain(next).start()
        assertTrue(manager.updateFrame(10.0))
        assertTrue(next.active)
        assertFalse(next.isEnded)
        assertFalse(manager.updateFrame(10.0))
        assertTrue(next.isEnded)
        assertTrue(manager.isEmpty())
    }

    @Test
    fun endCallbackCanStartTweenAlreadyVisitedInSameFrame() {
        val earlier = manager.createTween(target).time(10)
        manager.createTween(target).time(10)
            .on(TweenManager.EVENT_END) { earlier.start() }
            .start()
        assertTrue(manager.updateFrame(10.0))
        assertFalse(manager.updateFrame(10.0))
        assertTrue(earlier.isEnded)
    }

    @Test
    fun endCallbackCanRemoveEarlierRunningTweenWithoutAnExtraFrame() {
        val earlier = manager.createTween(target).time(20).start()
        manager.createTween(target).time(10).setExpire(true)
            .on(TweenManager.EVENT_END) { earlier.remove() }
            .start()
        assertFalse(manager.updateFrame(10.0))
        assertNull(earlier.manager)
        assertTrue(manager.isEmpty())
    }

    @Test
    fun backgroundStartAtEndOfFrameIsDrainedOnNextFrame() {
        val next = manager.createTween(target).time(10)
        manager.createTween(target).time(10).setExpire(true)
            .on(TweenManager.EVENT_END) { thread { next.start() }.join() }
            .start()
        assertTrue(manager.updateFrame(10.0))
        assertTrue(manager.hasPendingOperations())
        assertFalse(next.active)
        assertFalse(manager.updateFrame(10.0))
        assertFalse(manager.hasPendingOperations())
        assertTrue(next.isEnded)
    }

    @Test
    fun pausedFrameDoesNotAdvanceTimeAndResumePreservesSpeed() {
        val oldSpeed = TweenManager.speed
        val wasPaused = TweenManager.isPause
        try {
            TweenManager.speed = 0.5
            val tween = manager.createTween(target).time(10).start()
            TweenManager.pause()
            assertTrue(manager.updateFrame(100.0))
            TweenManager.resume()
            manager.upDate(10L)
            assertTrue(tween.active)
            assertFalse(manager.updateFrame(10.0))
            assertTrue(tween.isEnded)
        } finally {
            TweenManager.speed = oldSpeed
            if (wasPaused) TweenManager.pause() else TweenManager.resume()
        }
    }

    @Test
    fun fractionalFrameTimesTrackVsyncAcrossRefreshRates() {
        for (hz in listOf(30, 60, 90, 120, 144)) {
            assertFrameTiming(hz, seconds = 1)
            assertFrameTiming(hz, seconds = 3)
        }
    }

    private fun assertFrameTiming(hz: Int, seconds: Int) {
        val start = 1_000_000_000L
        val intervals = hz * seconds
        var elapsed = Double.NaN
        val tween = manager.createTween(target).time(seconds * 1000L).setExpire(true)
            .on(TweenManager.EVENT_UPDATE) { elapsed = it.single() as Double }
            .start()

        // 首次回调只确定起点。用绝对时间戳模拟 VSYNC，避免模拟器自身逐帧截断。
        var previous = 0L
        for (frame in 0..intervals) {
            val now = start + frame * 1_000_000_000L / hz
            val running = manager.updateFrame(frameDeltaMillis(previous, now))
            val label = "${hz}Hz ${seconds}s frame $frame"
            assertEquals(label, (now - start) / 1_000_000.0, elapsed, 1e-6)
            assertEquals(label, frame < intervals, running)
            previous = now
        }
        assertTrue(tween.isEnded)
        assertTrue(manager.isEmpty())
    }
}
