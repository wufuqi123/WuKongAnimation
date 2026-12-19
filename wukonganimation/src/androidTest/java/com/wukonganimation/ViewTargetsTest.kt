package com.wukonganimation

import android.view.View
import androidx.test.annotation.UiThreadTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wukonganimation.tween.Tween
import com.wukonganimation.tween.TweenManager
import com.wukonganimation.tween.ViewTargets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ViewTargetsTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    @UiThreadTest
    fun uniformWritesMatchSingleViewForEverySupportedProperty() {
        for (name in listOf("x", "y", "translationX", "translationY", "rotation", "rotationX", "rotationY", "scaleX", "scaleY", "alpha")) {
            val views = List(3) { View(context).apply { layout(10, 20, 30, 40) } }
            val reference = View(context).apply { layout(10, 20, 30, 40) }
            val tween = Tween(ViewTargets(views)).time(100).to(mutableMapOf(name to 0.25f)).start()
            val single = Tween(reference).time(100).to(mutableMapOf(name to 0.25f)).start()
            for (delta in listOf(25.0, 0.0, 75.0)) {
                tween.update(delta)
                single.update(delta)
                for (view in views) {
                    assertEquals(name, reference.matrix, view.matrix)
                    assertEquals(name, reference.alpha, view.alpha, 0f)
                }
            }
        }
    }

    @Test
    @UiThreadTest
    fun sixPropertiesShareOneEasingAndOneUpdatePerFrame() {
        val views = List(3) { View(context) }
        var evaluations = 0
        var updates = 0
        val tween = Tween(ViewTargets(views)).time(100).to(mutableMapOf(
            "translationX" to 40f, "translationY" to 20f, "scaleX" to 2f,
            "scaleY" to 3f, "rotation" to 180f, "alpha" to 0.5f
        )).easing {
            evaluations++
            it * it
        }.on(TweenManager.EVENT_UPDATE) {
            updates++
            val fraction = if (updates == 1) 0.25f else 1f
            for (view in views) {
                assertEquals(40f * fraction, view.translationX, 0f)
                assertEquals(20f * fraction, view.translationY, 0f)
                assertEquals(1f + fraction, view.scaleX, 0f)
                assertEquals(1f + 2f * fraction, view.scaleY, 0f)
                assertEquals(180f * fraction, view.rotation, 0f)
                assertEquals(1f - 0.5f * fraction, view.alpha, 0f)
            }
        }.start()
        tween.update(50.0)
        tween.update(50.0)
        assertEquals(2, evaluations)
        assertEquals(2, updates)
    }

    @Test
    @UiThreadTest
    fun membershipIsFixedButPingPongUsesEachViewsPositionAfterDelay() {
        val a = View(context)
        val b = View(context)
        val c = View(context)
        val source = mutableListOf(a, b)
        val targets = ViewTargets(source)
        source[1] = c
        val tween = Tween(targets).delay(20).time(100).pingPong(true).repeat(1)
            .to(mutableMapOf("translationX" to 20f)).start()
        tween.update(10.0)
        a.translationX = 4f
        b.translationX = 12f
        tween.update(10.0)

        repeat(2) {
            tween.update(25.0)
            assertEquals(12f, a.translationX, 0f)
            assertEquals(16f, b.translationX, 0f)
            tween.update(25.0)
            assertEquals(20f, a.translationX, 0f)
            assertEquals(20f, b.translationX, 0f)
            assertEquals(0f, c.translationX, 0f)
            tween.update(50.0)
            assertEquals(4f, a.translationX, 0f)
            assertEquals(12f, b.translationX, 0f)
        }
        assertTrue(tween.isEnded)
    }

    @Test
    @UiThreadTest
    fun stopAndStartPreserveExplicitAndIndividualStartValues() {
        val a = View(context).apply { rotation = 10f }
        val b = View(context).apply { rotation = 50f }
        val tween = Tween(ViewTargets(listOf(a, b))).time(100)
            .from(mutableMapOf("translationX" to 4f))
            .to(mutableMapOf("translationX" to 20f, "rotation" to 90f)).start()
        tween.update(25.0)
        tween.stop().update(50.0)
        assertEquals(8f, a.translationX, 0f)
        assertEquals(8f, b.translationX, 0f)
        tween.start().update(25.0)
        assertEquals(12f, a.translationX, 0f)
        assertEquals(12f, b.translationX, 0f)
        assertEquals(50f, a.rotation, 0f)
        assertEquals(70f, b.rotation, 0f)
    }

    @Test
    @UiThreadTest
    fun zeroDurationAppliesAllTargetsBeforeSingleEndCallback() {
        val views = List(2) { View(context) }
        var ends = 0
        Tween(ViewTargets(views)).time(0).to(mutableMapOf("alpha" to 0.25f))
            .on(TweenManager.EVENT_END) {
                ends++
                views.forEach { assertEquals(0.25f, it.alpha, 0f) }
            }.start()
        assertEquals(1, ends)
    }

    @Test
    @UiThreadTest
    fun resetKeepsEachStartAndClearAllowsRebinding() {
        val a = View(context).apply { translationY = 2f }
        val b = View(context).apply { translationY = 6f }
        val tween = Tween(ViewTargets(listOf(a, b))).time(100).pingPong(true)
            .to(mutableMapOf("translationY" to 10f)).start()
        tween.update(50.0)
        tween.update(25.0)
        tween.stop().reset().start().update(0.0)
        assertEquals(2f, a.translationY, 0f)
        assertEquals(6f, b.translationY, 0f)
        tween.clear().time(100).to(mutableMapOf("alpha" to 0f)).start().update(50.0)
        assertEquals(0.5f, a.alpha, 0f)
        assertEquals(0.5f, b.alpha, 0f)
        assertEquals(6f, b.translationY, 0f)
    }

    @Test(expected = IllegalArgumentException::class)
    @UiThreadTest
    fun unsupportedPropertiesFailBeforeSchedulingAFrame() {
        Tween(ViewTargets(listOf(View(context)))).to(mutableMapOf("unknown" to 1f))
    }
}
