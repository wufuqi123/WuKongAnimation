package com.wukonganimation

import android.app.Application
import android.view.View
import androidx.test.annotation.UiThreadTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wukonganimation.action.Action
import com.wukonganimation.action.ActionData
import com.wukonganimation.action.ActionManager
import com.wukonganimation.action.ActionSet
import com.wukonganimation.action.RunAction
import com.wukonganimation.action.extend.createAction
import com.wukonganimation.tween.Easing
import com.wukonganimation.tween.TweenManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActionSetTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun checkSet(
        action: () -> ActionData,
        view: View = View(context),
        block: (ActionSet) -> Unit
    ) {
        val set = ActionSet(view, action)
        try {
            block(set)
        } finally {
            set.stop()
        }
    }

    @Test
    @UiThreadTest
    fun compatibleSpawnUsesOneTweenAndAdvancesSequenceOnce() {
        val view = View(context).apply {
            layout(10, 20, 110, 120)
            rotation = 20f
        }
        val parallel = Action.spawn(
            Action.moveBy(100, 40f, -10f),
            Action.scaleTo(100, 3f, 2f),
            Action.rotateBy(100, 80f),
            Action.fadeTo(100, 0.5f)
        )
        var callbacks = 0
        checkSet(Action.sequence(parallel, Action.callFunc { callbacks++ }), view) { set ->
            set.start()
            assertEquals(1, set.mRunTweenList.size)
            val tween = set.mRunTweenList.single()
            tween.update(50.0)
            assertEquals(30f, view.x, 0f)
            assertEquals(15f, view.y, 0f)
            assertEquals(2f, view.scaleX, 0f)
            assertEquals(1.5f, view.scaleY, 0f)
            assertEquals(60f, view.rotation, 0f)
            assertEquals(0.75f, view.alpha, 0f)
            assertEquals(0, callbacks)
            tween.update(50.0)
            assertEquals(50f, view.x, 0f)
            assertEquals(10f, view.y, 0f)
            assertEquals(3f, view.scaleX, 0f)
            assertEquals(2f, view.scaleY, 0f)
            assertEquals(100f, view.rotation, 0f)
            assertEquals(0.5f, view.alpha, 0f)
            assertEquals(1, callbacks)
            assertTrue(set.mRunTweenList.isEmpty())
            assertFalse(set.mIsStart)
        }
    }

    @Test
    @UiThreadTest
    fun overlappingPropertiesDifferentDurationsOrDifferentEasingsStaySeparate() {
        val cases = listOf(
            Action.spawn(Action.moveTo(100, 5f, 6f), Action.moveBy(100, y = 10f)),
            Action.spawn(Action.fadeOut(100), Action.rotateTo(200, 90f)),
            Action.spawn(Action.fadeOut(100, Easing.inQuad()), Action.rotateTo(100, 90f, Easing.outQuad()))
        )
        for (action in cases) {
            checkSet(action) { set ->
                set.start()
                assertEquals(2, set.mRunTweenList.size)
            }
        }
    }

    @Test
    @UiThreadTest
    fun customFactoryRunsOnceInDeclarationOrderWithoutMerging() {
        val view = View(context)
        var calls = 0
        val custom = {
            calls++
            view.x = 40f
            Action.fadeOut(100)()
        }
        checkSet(Action.spawn(Action.moveBy(100, x = 5f), custom), view) { set ->
            assertEquals(0, calls)
            set.start()
            assertEquals(1, calls)
            assertEquals(2, set.mRunTweenList.size)
            set.mRunTweenList.toList().forEach { it.update(100.0) }
            // moveBy 在工厂更改位置之前解析，终点应为 0 + 5。
            assertEquals(5f, view.x, 0f)
            assertEquals(0f, view.alpha, 0f)
        }
    }

    @Test
    @UiThreadTest
    fun emptyAndSynchronousActionsCompleteOnce() {
        val nested = Action.sequence(
            Action.spawn(), Action.sequence(), Action.fadeOut(0),
            Action.callFunc {}, Action.callFunc {}
        )
        for (action in listOf(Action.spawn(), Action.sequence(), nested)) {
            checkSet(action) { set ->
                val events = mutableListOf<String>()
                set.on(ActionSet.EVENT_START) { events.add("start") }
                set.on(ActionSet.EVENT_END) { events.add("end") }
                set.start()
                assertEquals(listOf("start", "end"), events)
                assertFalse(set.mIsStart)
                assertTrue(set.mRunTweenList.isEmpty())
            }
        }
    }

    @Test
    @UiThreadTest
    fun synchronousChildDoesNotFinishSpawnBeforeTimedSibling() {
        var calls = 0
        var ends = 0
        checkSet(Action.spawn(Action.callFunc { calls++ }, Action.fadeOut(100))) { set ->
            set.on(ActionSet.EVENT_END) { ends++ }
            set.start()
            assertEquals(1, calls)
            assertEquals(0, ends)
            assertTrue(set.mIsStart)
            set.mRunTweenList.single().update(100.0)
            assertEquals(1, ends)
            assertFalse(set.mIsStart)
        }
    }

    @Test
    @UiThreadTest
    fun stopPreventsCompletionAndReuseResolvesRotationFromCurrentValue() {
        val view = View(context).apply { rotation = 30f }
        checkSet(Action.rotateBy(100, 10f), view) { set ->
            var ends = 0
            set.on(ActionSet.EVENT_END) { ends++ }
            set.start()
            val old = set.mRunTweenList.single()
            old.update(50.0)
            set.stop()
            old.update(50.0)
            assertEquals(35f, view.rotation, 0f)
            assertEquals(0, ends)
            assertTrue(set.mRunTweenList.isEmpty())
            repeat(2) {
                set.start()
                set.mRunTweenList.single().update(100.0)
            }
            assertEquals(55f, view.rotation, 0f)
            assertEquals(2, ends)
        }
    }

    @Test
    @UiThreadTest
    fun stopListenerMayStartAnotherRunWithoutLosingItsBranches() {
        checkSet(Action.spawn(Action.fadeOut(100), Action.rotateBy(200, 45f))) { set ->
            set.start()
            set.mRunTweenList.last().on(TweenManager.EVENT_STOP) {
                set.stop()
                set.start()
            }
            set.stop()
            assertEquals(2, set.mRunTweenList.size)
            set.mRunTweenList.toList().forEach { it.update(200.0) }
            assertFalse(set.mIsStart)
        }
    }

    @Test
    @UiThreadTest
    fun sameBuiltInEasingMergesWhileStatefulEasingRemainsIndependent() {
        val easing = Easing.inSine()
        checkSet(Action.spawn(Action.fadeOut(100, easing), Action.rotateBy(100, 50f, easing))) { set ->
            set.start()
            assertEquals(1, set.mRunTweenList.size)
        }
        var calls = 0
        val custom = { t: Double -> calls++; t }
        checkSet(Action.spawn(Action.fadeOut(100, custom), Action.rotateBy(100, 50f, custom))) { set ->
            set.start()
            assertEquals(2, set.mRunTweenList.size)
            set.mRunTweenList.forEach { it.update(50.0) }
            assertEquals(2, calls)
        }
    }

    @Test
    @UiThreadTest
    fun customAttachedActionRunsAfterAdvancingSequenceAndBeforeCompletion() {
        val order = mutableListOf<String>()
        val leaf = {
            Action.fadeOut(100)().apply {
                animationDataArray = listOf(Action.callFunc { order.add("extra") })
            }
        }
        val actions = Action.sequence(leaf, Action.callFunc { order.add("next") })
        checkSet(actions) { set ->
            set.on(ActionSet.EVENT_END) { order.add("end") }
            set.start()
            set.mRunTweenList.single().update(100.0)
            assertEquals(listOf("next", "extra", "end"), order)
        }
    }

    @Test
    @UiThreadTest
    fun chainMayAppendAnActionBeforeTheCurrentOneFinishes() {
        val actions = View(context).createAction().fadeOut(100)
        val root = ActionData().apply {
            type = ActionData.sequence
            animationDataArray = actions.animationDataArray
        }
        checkSet({ root }) { set ->
            set.start()
            actions.fadeIn(100)
            set.mRunTweenList.single().update(100.0)
            assertEquals(0f, set.component.alpha, 0f)
            set.mRunTweenList.single().update(100.0)
            assertEquals(1f, set.component.alpha, 0f)
            assertFalse(set.mIsStart)
        }
    }

    @Test
    @UiThreadTest
    fun setterMayCancelMergedActionBeforeItsNextWrite() {
        lateinit var owner: ActionSet
        val view = object : View(context) {
            override fun setX(x: Float) {
                super.setX(x)
                owner.stop()
                alpha = 0.8f
            }
        }
        checkSet(Action.spawn(Action.moveTo(100, x = 30f), Action.fadeOut(100)), view) { set ->
            owner = set
            set.start()
            set.mRunTweenList.single().update(50.0)
            assertEquals(0.8f, view.alpha, 0f)
            assertFalse(set.mIsStart)
        }
    }

    @Test
    @UiThreadTest
    fun incompatibleSpawnReadsRelativeOriginOnlyOnceBeforePlay() {
        val view = object : View(context) {
            var reads = 0
            override fun getX(): Float {
                reads++
                return super.getX()
            }
        }
        checkSet(Action.spawn(Action.moveBy(100, x = 20f), Action.fadeOut(200)), view) { set ->
            view.reads = 0
            set.start()
            assertEquals(1, view.reads)
        }
    }

    @Test
    @UiThreadTest
    fun resetOfActionTweenRestoresCapturedStarts() {
        val view = View(context).apply { rotation = 10f }
        checkSet(Action.spawn(Action.rotateTo(100, 90f), Action.fadeOut(100)), view) { set ->
            set.start()
            val tween = set.mRunTweenList.single()
            tween.update(50.0)
            assertEquals(50f, view.rotation, 0f)
            tween.reset().update(0.0)
            assertEquals(10f, view.rotation, 0f)
            assertEquals(1f, view.alpha, 0f)
        }
    }

    @Test
    @UiThreadTest
    fun restartInsideCallbackDoesNotContinueOldSequence() {
        var restart = true
        lateinit var owner: ActionSet
        val action = Action.sequence(
            Action.callFunc {
                if (restart) {
                    restart = false
                    owner.stop()
                    owner.start()
                }
            },
            Action.fadeOut(100)
        )
        checkSet(action) { set ->
            owner = set
            set.start()
            assertTrue(set.mIsStart)
            assertEquals(1, set.mRunTweenList.size)
            set.mRunTweenList.single().update(100.0)
            assertFalse(set.mIsStart)
        }
    }

    @Test
    @UiThreadTest
    fun runActionReplacementSurvivesOldCallbacksAndRemainsStoppable() {
        ActionManager.init(context.applicationContext as Application)
        val view = View(context)
        var staleCallbacks = 0
        try {
            RunAction.runAction(view, Action.sequence(
                Action.callFunc { RunAction.runAction(view, Action.fadeOut(100)) },
                Action.callFunc { staleCallbacks++ }
            ))
            assertEquals(0, staleCallbacks)
            assertTrue(RunAction.isRunning(view))
            RunAction.stopAction(view)
            assertFalse(RunAction.isRunning(view))
            RunAction.runAction(view, Action.spawn())
            assertFalse(RunAction.isRunning(view))
        } finally {
            RunAction.stopAction(view)
        }
    }
}
