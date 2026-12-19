package com.wukonganimation

import com.wukonganimation.tween.Tween
import com.wukonganimation.tween.TweenManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TweenLifecycleTest {
    class Target {
        @JvmField var x = 0.0
    }

    @Test
    fun fixedNanosecondIntervalsDoNotAddAnExtraFrame() {
        for (hz in listOf(60, 90, 120, 144)) {
            val interval = (1_000_000_000L / hz) / 1_000_000.0
            val tween = Tween(Target()).time(1000).start()
            repeat(hz - 1) { tween.update(interval) }
            assertFalse(tween.isEnded)
            tween.update(interval)
            assertTrue(tween.isEnded)
        }
    }

    @Test
    fun delayCompletesOnTheBoundaryAndCarriesOverRemainingTime() {
        val target = Target()
        val timer = Tween(target).delay(600).to(mutableMapOf("x" to 2)).start()
        repeat(36) { timer.update(16.666666) }
        assertTrue(timer.isEnded)
        assertEquals(2.0, target.x, 0.0)

        val tween = Tween(target).delay(25).time(100).to(mutableMapOf("x" to 102)).start()
        tween.update(24.99)
        assertEquals(2.0, target.x, 0.0)
        tween.update(10.01)
        assertEquals(12.0, target.x, 1e-9)
        tween.update(89.99)
        assertFalse(tween.isEnded)
        tween.update(0.01)
        assertTrue(tween.isEnded)
    }

    @Test
    fun pingPongCompletesBothDirectionsAndRestoresOriginalEndpoints() {
        val target = Target()
        val updates = mutableListOf<MutableList<Any>>()
        var turns = 0
        var ends = 0
        val tween = Tween(target).time(101).pingPong(true).repeat(1)
            .to(mutableMapOf("x" to 10.0))
            .on(TweenManager.EVENT_UPDATE) { updates.add(it) }
            .on(TweenManager.EVENT_PINGPONG) { turns++ }
            .on(TweenManager.EVENT_END) { ends++ }
            .start()

        repeat(2) {
            tween.update(50.5)
            assertEquals(10.0, target.x, 0.0)
            tween.update(50.5)
            assertEquals(0.0, target.x, 0.0)
        }
        assertEquals(listOf(50.5, 101.0, 50.5, 101.0), updates.map { it.single() })
        assertEquals(2, turns)
        assertEquals(1, ends)
        assertFalse(tween.active)
        assertTrue(tween.isEnded)

        tween.reset().start().update(25.25)
        assertEquals(5.0, target.x, 0.0)
    }

    @Test
    fun resetDuringReturnRestoresForwardDirection() {
        val target = Target()
        val tween = Tween(target).time(100).pingPong(true)
            .to(mutableMapOf("x" to 20.0)).start()
        tween.update(50.0)
        tween.update(10.0)
        assertEquals(16.0, target.x, 0.0)
        tween.stop().reset().start().update(10.0)
        assertEquals(4.0, target.x, 0.0)
    }
}
