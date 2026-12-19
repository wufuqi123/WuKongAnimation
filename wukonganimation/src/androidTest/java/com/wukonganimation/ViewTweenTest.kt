package com.wukonganimation

import android.content.Context
import android.view.View
import androidx.test.annotation.UiThreadTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wukonganimation.action.Action
import com.wukonganimation.action.ActionParse
import com.wukonganimation.tween.Tween
import com.wukonganimation.tween.TweenManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ViewTweenTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    class CountingView(context: Context) : View(context) {
        var xWrites = 0
        var alphaWrites = 0
        @JvmField var custom = 2.0

        override fun setX(value: Float) {
            xWrites++
            super.setX(value)
        }

        override fun setAlpha(value: Float) {
            alphaWrites++
            super.setAlpha(value)
        }
    }

    @Test
    @UiThreadTest
    fun sixPropertiesAreVisibleTogetherInUpdate() {
        val view = View(context).apply { layout(10, 20, 110, 120) }
        var updates = 0
        val tween = Tween(view).time(100).to(mutableMapOf(
            "x" to 50f, "y" to 80f, "scaleX" to 2f, "scaleY" to 3f,
            "rotation" to 180f, "alpha" to 0f
        )).easing { it * it }.on(TweenManager.EVENT_UPDATE) {
            updates++
            assertEquals(50.0, it.single())
            assertEquals(20f, view.x, 0f)
            assertEquals(35f, view.y, 0f)
            assertEquals(1.25f, view.scaleX, 0f)
            assertEquals(1.5f, view.scaleY, 0f)
            assertEquals(45f, view.rotation, 0f)
            assertEquals(0.75f, view.alpha, 0f)
        }.start()
        tween.update(50.0)
        assertEquals(1, updates)
    }

    @Test
    @UiThreadTest
    fun constantAndRepeatedValuesSkipWritesButRespectExternalChanges() {
        val view = CountingView(context)
        val tween = Tween(view).time(100).to(mutableMapOf("x" to 60f, "alpha" to 1f)).start()
        tween.update(0.0)
        assertEquals(0, view.xWrites)
        tween.update(50.0)
        tween.update(0.0)
        assertEquals(1, view.xWrites)
        assertEquals(0, view.alphaWrites)

        view.translationX = 12f
        view.alpha = 0.2f
        tween.update(0.0)
        assertEquals(30f, view.x, 0f)
        assertEquals(1f, view.alpha, 0f)
        assertEquals(2, view.xWrites)
        assertEquals(2, view.alphaWrites)
    }

    @Test
    @UiThreadTest
    fun explicitFromAndMixedReflectionKeepSetterOrderAfterReuse() {
        val view = CountingView(context).apply { layout(10, 0, 110, 100) }
        val tween = Tween(view).time(100)
            .from(mutableMapOf("translationX" to 8f))
            .to(mutableMapOf("translationX" to 16f, "rotationY" to 45f))
            .start()
        tween.update(0.0)
        assertEquals(18f, view.x, 0f)
        tween.update(100.0)
        assertEquals(45f, view.rotationY, 0f)

        tween.clear().time(100).to(mutableMapOf(
            "x" to 90f, "custom" to 12.0, "translationX" to 20f
        )).start()
        tween.update(50.0)
        assertEquals(7.0, view.custom, 0.0)
        assertEquals(28f, view.x, 0f)
        tween.update(50.0)
        assertEquals(30f, view.x, 0f)
        assertTrue(tween.isEnded)
    }

    @Test
    @UiThreadTest
    fun parallelSingleAxisActionsDoNotOverwriteEachOther() {
        val view = View(context).apply { layout(10, 20, 110, 120) }
        val parse = ActionParse(view)
        val x = parse.paresTween(Action.moveBy(100, x = 40f)()).start()
        val y = parse.paresTween(Action.moveTo(100, y = 80f)()).start()
        try {
            repeat(2) {
                x.update(50.0)
                y.update(50.0)
            }
            assertEquals(50f, view.x, 0f)
            assertEquals(80f, view.y, 0f)
        } finally {
            x.remove()
            y.remove()
        }
    }
}
