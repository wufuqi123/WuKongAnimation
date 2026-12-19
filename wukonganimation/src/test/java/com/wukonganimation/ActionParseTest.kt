package com.wukonganimation

import com.wukonganimation.action.Action
import com.wukonganimation.action.ActionData
import com.wukonganimation.action.axisTargets
import com.wukonganimation.action.propertyAction
import com.wukonganimation.tween.Tween
import com.wukonganimation.tween.TweenManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.reflect.KMutableProperty1

class ActionParseTest {
    private fun unexpectedRead(): Float = error("Unexpected read of current axis")

    @Test
    fun propertyFactoriesReturnFreshDataAndParseCurrentValues() {
        val ease: (Double) -> Double = { it * it }
        fun checkFactory(
            type: String, factory: () -> ActionData,
            first: KMutableProperty1<ActionData, Float>, expectedFirst: Float,
            second: KMutableProperty1<ActionData, Float>? = null, expectedSecond: Float = Float.NaN
        ) {
            val edited = factory()
            edited.time = 30
            edited.easingProperty = null
            first.set(edited, 13f)
            second?.set(edited, -7f)

            val fresh = factory()
            assertNotSame(edited, fresh)
            assertEquals(type, fresh.type)
            assertEquals(120L, fresh.time)
            assertSame(ease, fresh.easingProperty)
            assertEquals(expectedFirst, first.get(fresh), 0f)
            assertEquals(expectedSecond, second?.get(fresh) ?: Float.NaN, 0f)

            for (data in listOf(edited, fresh)) {
                val action = requireNotNull(data.propertyAction())
                assertEquals(type, action.type)
                assertEquals(data.time, action.time)
                assertSame(data.easingProperty, action.easingProperty)
                assertEquals(first.get(data), action.first, 0f)
                assertEquals(second?.get(data) ?: Float.NaN, action.second, 0f)
            }
        }

        checkFactory(ActionData.fadeIn, Action.fadeIn(120, ease), ActionData::alpha, 1f)
        checkFactory(ActionData.fadeOut, Action.fadeOut(120, ease), ActionData::alpha, 0f)
        checkFactory(ActionData.fadeTo, Action.fadeTo(120, 0.4f, ease), ActionData::alpha, 0.4f)
        checkFactory(ActionData.moveTo, Action.moveTo(120, 0f, -8f, ease), ActionData::x, 0f, ActionData::y, -8f)
        checkFactory(ActionData.moveBy, Action.moveBy(120, y = 3f, easing = ease), ActionData::x, Float.NaN, ActionData::y, 3f)
        checkFactory(ActionData.scaleTo, Action.scaleTo(120, 2f, easing = ease), ActionData::scaleX, 2f, ActionData::scaleY)
        checkFactory(ActionData.scaleBy, Action.scaleBy(120, 1f, -0.5f, ease), ActionData::scaleX, 1f, ActionData::scaleY, -0.5f)
        checkFactory(ActionData.rotateTo, Action.rotateTo(120, 30f, ease), ActionData::rotation, 30f)
        checkFactory(ActionData.rotateBy, Action.rotateBy(120, -5f, ease), ActionData::rotation, -5f)
        checkFactory(ActionData.rotateXTo, Action.rotateXTo(120, 40f, ease), ActionData::rotationX, 40f)
        checkFactory(ActionData.rotateXBy, Action.rotateXBy(120, -6f, ease), ActionData::rotationX, -6f)
        checkFactory(ActionData.rotateYTo, Action.rotateYTo(120, 50f, ease), ActionData::rotationY, 50f)
        checkFactory(ActionData.rotateYBy, Action.rotateYBy(120, -7f, ease), ActionData::rotationY, -7f)
    }

    @Test
    fun absoluteActionsOnlyBindSpecifiedAxesIncludingZero() {
        val move = Action.moveTo(100, x = 0f)()
        val scale = Action.scaleTo(100, y = 2f)()

        assertEquals(mapOf("x" to 0f), move.axisTargets(::unexpectedRead, ::unexpectedRead))
        assertEquals(mapOf("scaleY" to 2f), scale.axisTargets(::unexpectedRead, ::unexpectedRead))
    }

    @Test
    fun relativeActionsOnlyReadSpecifiedAxesAndKeepOriginalOffsets() {
        val move = Action.moveBy(100, y = -3f)()
        val scale = Action.scaleBy(100, x = 0.5f)()

        assertEquals(mapOf("y" to 7f), move.axisTargets(::unexpectedRead) { 10f })
        assertEquals(mapOf("y" to 2f), move.axisTargets(::unexpectedRead) { 5f })
        assertEquals(mapOf("scaleX" to 2.5f), scale.axisTargets({ 2f }, ::unexpectedRead))
    }

    @Test
    fun bothAxesRemainIndependent() {
        val move = Action.moveTo(100, 4f, -8f)()
        val scale = Action.scaleBy(100, 1f, -0.5f)()

        assertEquals(mapOf("x" to 4f, "y" to -8f), move.axisTargets(::unexpectedRead, ::unexpectedRead))
        assertEquals(mapOf("scaleX" to 3f, "scaleY" to 0.5f), scale.axisTargets({ 2f }, { 1f }))
    }

    @Test
    fun noAxesWaitsForDurationAndCompletesOnce() {
        val actions = listOf(Action.moveTo(100), Action.moveBy(100), Action.scaleTo(100), Action.scaleBy(100))
        for (action in actions) {
            val data = action()
            val values = data.axisTargets(::unexpectedRead, ::unexpectedRead)
            assertTrue(values.isEmpty())
            var completed = 0
            val tween = Tween(Any()).time(data.time).to(values)
                .on(TweenManager.EVENT_END) { completed++ }
                .start()

            tween.update(99.0)
            assertEquals(0, completed)
            tween.update(1.0)
            assertEquals(1, completed)
        }
    }
}
