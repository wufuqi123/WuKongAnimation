package com.wukonganimation

import android.app.Application
import android.view.View
import androidx.test.annotation.UiThreadTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wukonganimation.action.Action
import com.wukonganimation.action.ActionManager
import com.wukonganimation.action.ActionParse
import com.wukonganimation.action.extend.isRunningAction
import com.wukonganimation.action.extend.stopAction
import com.wukonganimation.action.extend.wukong
import com.wukonganimation.tween.TweenManager
import com.wukonganimation.tween.targetvalue.TargetValueAbstract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IndependentActionTest {
    private fun withViews(block: (View, View, TweenManager) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ActionManager.init(context.applicationContext as Application)
        val a = View(context)
        val b = View(context)
        // 在同一主线程任务里手动推进 DSL 使用的调度器，避免依赖设备帧率。
        val probe = TweenManager.builder(a)
        val manager = requireNotNull(probe.manager)
        probe.remove()
        try {
            block(a, b, manager)
        } finally {
            a.stopAction()
            b.stopAction()
            manager.upDate(0)
        }
    }

    @Test
    @UiThreadTest
    fun reconfigurationAndReversePreserveExactTargetsAndFirstFrameStarts() = withViews { view, _, _ ->
        val tween = ActionParse(view).paresTween(Action.rotateTo(100, 1f)())
        try {
            // 大起点与小终值相减可能丢失精度，反向播放需要保留原终值。
            view.rotation = 100_000_000f
            tween.pingPong(true).start()
            tween.update(50.0)
            assertEquals(1f, view.rotation, 0f)
            tween.update(50.0)
            assertEquals(100_000_000f, view.rotation, 0f)

            tween.reset().pingPong(false).from(mutableMapOf("rotation" to 11f)).start()
            tween.update(50.0)
            assertEquals(6f, view.rotation, 0f)
            tween.stop().reset().to(mutableMapOf("rotation" to 31f)).start()
            tween.update(50.0)
            assertEquals(21f, view.rotation, 0f)
        } finally {
            tween.remove()
        }
    }

    @Test
    @UiThreadTest
    fun explicitFromAndCustomAdapterOverridePackedActionDefaults() = withViews { view, _, _ ->
        val parse = ActionParse(view)
        val x = parse.paresTween(Action.moveTo(100, x = 35f)())
        val y = parse.paresTween(Action.moveTo(100, y = 80f)())
        try {
            x.from(mutableMapOf("x" to 15f)).start()
            x.update(50.0)
            assertEquals(25f, view.x, 0f)
            var written = 0.0
            y.mTargetValueInterface = object : TargetValueAbstract() {
                override fun getTargetValue(fieldName: String, toValue: Double): Number {
                    assertEquals("y", fieldName)
                    return 20.0
                }
                override fun setTargetValue(fieldName: String, value: Double) {
                    assertEquals("y", fieldName)
                    written = value
                }
            }
            y.start().update(50.0)
            assertEquals(50.0, written, 0.0)
            assertEquals(0f, view.y, 0f)
        } finally {
            x.remove()
            y.remove()
        }
    }

    @Test
    @UiThreadTest
    fun simultaneousSpawnsKeepIndependentStartsTargetsAndDurations() = withViews { a, b, manager ->
        a.layout(10, 20, 60, 70)
        b.layout(100, 50, 150, 100)
        b.translationX = 8f
        b.rotation = 30f
        b.scaleY = 2f
        b.alpha = 0.5f
        a.wukong {
            spawn {
                moveBy(600, 60f, 35f)
                scaleTo(600, 1.35f, 1.35f)
                rotateBy(600, 180f)
                fadeTo(600, 0.35f)
            }
        }
        b.wukong {
            spawn {
                moveBy(1200, -40f, -10f)
                scaleTo(1200, 2f, 1f)
                rotateBy(1200, -90f)
                fadeTo(1200, 1f)
            }
        }
        manager.upDate(600)
        assertFalse(a.isRunningAction())
        assertTrue(b.isRunningAction())
        assertEquals(70f, a.x, 0f)
        assertEquals(55f, a.y, 0f)
        assertEquals(1.35f, a.scaleX, 1e-5f)
        assertEquals(180f, a.rotation, 0f)
        assertEquals(0.35f, a.alpha, 1e-5f)
        assertEquals(88f, b.x, 0f)
        assertEquals(45f, b.y, 0f)
        assertEquals(1.5f, b.scaleX, 0f)
        assertEquals(1.5f, b.scaleY, 0f)
        assertEquals(-15f, b.rotation, 0f)
        assertEquals(0.75f, b.alpha, 0f)
        manager.upDate(600)
        assertFalse(b.isRunningAction())
        assertEquals(68f, b.x, 0f)
        assertEquals(-60f, b.rotation, 0f)
        assertEquals(180f, a.rotation, 0f)
    }

    @Test
    @UiThreadTest
    fun stoppingReplacingAndReplayingIdenticalSpawnsKeepsCallbacksSeparate() = withViews { a, b, manager ->
        val ends = mutableListOf<View>()
        fun View.animateIndependently() = wukong {
            spawn {
                moveBy(600, 60f, 35f)
                scaleTo(600, 1.35f, 1.35f)
                rotateBy(600, 180f)
                fadeTo(600, 0.35f)
            }
            callFunc { ends.add(this@animateIndependently) }
        }
        val first = a.animateIndependently()
        b.animateIndependently()
        manager.upDate(300)
        first.stop()
        manager.upDate(150)
        assertFalse(a.isRunningAction())
        assertTrue(b.isRunningAction())
        assertEquals(30f, a.x, 0f)
        assertEquals(45f, b.x, 0f)

        first.start()
        b.wukong {
            spawn {
                moveBy(150, x = -10f)
                rotateBy(150, -45f)
            }
            callFunc { ends.add(b) }
        }
        manager.upDate(150)
        assertEquals(listOf(b), ends)
        assertEquals(35f, b.x, 0f)
        assertEquals(90f, b.rotation, 0f)
        assertFalse(b.isRunningAction())
        assertTrue(a.isRunningAction())
        manager.upDate(450)
        assertEquals(listOf(b, a), ends)
        assertFalse(a.isRunningAction())
        assertEquals(90f, a.x, 0f)
        assertEquals(270f, a.rotation, 0f)
    }
}
