package com.wukonganimation

import android.app.Application
import android.content.Context
import android.widget.Button
import android.widget.FrameLayout
import androidx.test.annotation.UiThreadTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wukonganimation.action.ActionManager
import com.wukonganimation.action.extend.PreparedViewAction
import com.wukonganimation.action.extend.isRunningAction
import com.wukonganimation.action.extend.prepareWukong
import com.wukonganimation.action.extend.stopAction
import com.wukonganimation.action.extend.wukong
import com.wukonganimation.tween.TweenManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmallViewActionTest {
    private class TestCard(context: Context) : FrameLayout(context) {
        var onReadX: (() -> Unit)? = null
        var onWriteX: (() -> Unit)? = null

        override fun getX(): Float {
            onReadX?.invoke()
            return super.getX()
        }

        override fun setX(x: Float) {
            super.setX(x)
            onWriteX?.invoke()
        }
    }

    private fun withControls(block: (Button, TestCard, TweenManager) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ActionManager.init(context.applicationContext as Application)
        val button = Button(context)
        val card = TestCard(context).apply { layout(32, 48, 192, 144) }
        val probe = TweenManager.builder(button)
        val manager = requireNotNull(probe.manager)
        probe.remove()
        val speed = TweenManager.speed
        val paused = TweenManager.isPause
        try {
            TweenManager.resume()
            TweenManager.speed = 1.0
            block(button, card, manager)
        } finally {
            button.stopAction()
            card.stopAction()
            TweenManager.speed = speed
            if (paused) TweenManager.pause() else TweenManager.resume()
            manager.upDate(0)
        }
    }

    @Test
    @UiThreadTest
    fun buttonFadeAndCardSpawnRespectPauseAndSpeedChanges() = withControls { button, card, manager ->
        button.alpha = 0.25f
        card.translationY = 12f
        card.alpha = 0.5f
        var completions = 0
        button.wukong { fadeTo(120, 0.75f) }
        card.wukong {
            spawn {
                moveBy(240, y = -12f)
                fadeTo(240, 1f)
            }
            callFunc { completions++ }
        }
        manager.upDate(60)
        TweenManager.pause()
        manager.upDate(500)
        assertEquals(0.5f, button.alpha, 0f)
        assertEquals(9f, card.translationY, 0f)
        assertEquals(0.625f, card.alpha, 0f)

        TweenManager.speed = 2.0
        TweenManager.resume()
        manager.upDate(30)
        assertEquals(0.75f, button.alpha, 0f)
        assertFalse(button.isRunningAction())
        assertTrue(card.isRunningAction())
        assertEquals(6f, card.translationY, 0f)
        assertEquals(0, completions)
        manager.upDate(60)
        assertEquals(0f, card.translationY, 0f)
        assertEquals(1f, card.alpha, 0f)
        assertEquals(1, completions)
        assertFalse(card.isRunningAction())
    }

    @Test
    @UiThreadTest
    fun replacementCallbackStartsStoppableButtonScale() = withControls { button, _, manager ->
        val events = mutableListOf<String>()
        button.wukong {
            fadeTo(100, 0f)
            callFunc { events.add("replaced") }
        }
        manager.upDate(50)
        assertEquals(0.5f, button.alpha, 0f)
        button.wukong {
            fadeTo(100, 1f)
            callFunc {
                events.add("completed")
                button.wukong {
                    scaleTo(100, 0.75f, 0.75f)
                    callFunc { events.add("cancelled") }
                }
            }
        }
        manager.upDate(50)
        assertEquals(0.75f, button.alpha, 0f)
        assertTrue(events.isEmpty())
        manager.upDate(50)
        assertEquals(1f, button.alpha, 0f)
        assertTrue(button.isRunningAction())
        manager.upDate(50)
        button.stopAction()
        manager.upDate(100)
        assertEquals(0.875f, button.scaleX, 0f)
        assertEquals(0.875f, button.scaleY, 0f)
        assertEquals(listOf("completed"), events)
        assertFalse(button.isRunningAction())
    }

    @Test
    @UiThreadTest
    fun appendedActionsRunUntilCallbackReplacesSequence() = withControls { button, _, manager ->
        val chain = button.wukong { fadeOut(100) }
        manager.upDate(50)
        chain.fadeIn(100)
            .callFunc { button.wukong { rotateTo(100, 90f) } }
            .callFunc { error("替换后不应继续旧序列") }
        manager.upDate(50)
        assertEquals(0f, button.alpha, 0f)
        manager.upDate(100)
        assertEquals(1f, button.alpha, 0f)
        assertTrue(button.isRunningAction())
        manager.upDate(100)
        assertEquals(90f, button.rotation, 0f)
        assertFalse(button.isRunningAction())
    }

    @Test
    @UiThreadTest
    fun replacementDuringRelativeTargetReadRemainsStoppable() = withControls { _, card, manager ->
        card.onReadX = {
            card.onReadX = null
            card.wukong { fadeOut(100) }
        }
        card.wukong {
            moveBy(100, x = 20f)
            callFunc { error("读取起点时已替换旧动画") }
        }
        manager.upDate(50)
        assertEquals(0.5f, card.alpha, 0f)
        assertTrue(card.isRunningAction())
        card.stopAction()
        manager.upDate(100)
        assertEquals(0f, card.translationX, 0f)
        assertEquals(0.5f, card.alpha, 0f)
        assertFalse(card.isRunningAction())
    }

    @Test
    @UiThreadTest
    fun stopInFinalSetterSkipsSecondAxisAndCallback() = withControls { _, card, manager ->
        card.onWriteX = { card.stopAction() }
        for (duration in listOf(0L, 100L)) {
            val targetX = card.x + 10f
            card.wukong {
                moveTo(duration, x = targetX, y = 80f)
                callFunc { error("末帧写入时已取消动画") }
            }
            if (duration > 0) manager.upDate(duration)
            assertEquals(targetX, card.x, 0f)
            assertEquals(0f, card.translationY, 0f)
            assertFalse(card.isRunningAction())
        }
    }

    @Test
    @UiThreadTest
    fun preparedMoveReadsCurrentOriginAndStopsOnlyItsOwnRun() = withControls { _, card, manager ->
        val move = card.prepareWukong { moveBy(100, x = 20f) }
        assertFalse(move.isRunning)
        assertFalse(card.isRunningAction())
        card.translationX = 10f
        move.start()
        manager.upDate(100)
        assertEquals(30f, card.translationX, 0f)
        assertFalse(move.isRunning)

        card.translationX = -8f
        move.start()
        manager.upDate(50)
        assertEquals(2f, card.translationX, 0f)
        move.stop()
        manager.upDate(50)
        assertFalse(card.isRunningAction())
        assertEquals(2f, card.translationX, 0f)

        move.start()
        card.wukong { fadeOut(100) }
        assertFalse(move.isRunning)
        move.stop()
        assertTrue(card.isRunningAction())
        manager.upDate(100)
        assertEquals(0f, card.alpha, 0f)
        assertEquals(2f, card.translationX, 0f)
    }

    @Test
    @UiThreadTest
    fun preparedRestartInCallbackSkipsOldTailAndKeepsNewRun() = withControls { button, _, manager ->
        lateinit var turn: PreparedViewAction
        var turns = 0
        var completions = 0
        turn = button.prepareWukong {
            rotateBy(100, 90f)
            callFunc { if (++turns == 1) turn.start() }
            callFunc { completions++ }
        }
        turn.start()
        manager.upDate(100)
        assertEquals(0, completions)
        assertTrue(turn.isRunning)
        assertTrue(button.isRunningAction())
        manager.upDate(50)
        assertEquals(135f, button.rotation, 0f)
        manager.upDate(50)
        assertEquals(180f, button.rotation, 0f)
        assertEquals(2, turns)
        assertEquals(1, completions)
        assertFalse(turn.isRunning)
        assertFalse(button.isRunningAction())
    }
}
