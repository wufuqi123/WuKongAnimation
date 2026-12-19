package com.wukonganimation

import android.app.Application
import android.view.View
import androidx.test.annotation.UiThreadTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.wukonganimation.action.Action
import com.wukonganimation.action.ActionManager
import com.wukonganimation.action.ActionSet
import com.wukonganimation.action.RunAction
import com.wukonganimation.action.chained.SequenceActionRunBuild
import com.wukonganimation.action.chained.SpawnActionRunBuild
import com.wukonganimation.action.extend.isRunningAction
import com.wukonganimation.action.extend.stopAction
import com.wukonganimation.action.extend.wukong
import com.wukonganimation.action.extend.wukongSpawn
import com.wukonganimation.tween.Easing
import com.wukonganimation.tween.ViewTargets
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GroupedActionTest {
    companion object {
        private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

        @JvmStatic
        @BeforeClass
        fun initialize() {
            ActionManager.init(context.applicationContext as Application)
        }
    }

    private fun views() = List(2) { index ->
        val left = 10 + 60 * index
        View(context).apply {
            layout(left, 20, left + 40, 40)
            pivotX = 20f
            pivotY = 10f
        }
    }

    // 结束回调可能创建下一段动画，当前帧只推进原有的 Tween。
    private fun ActionSet.advance(ms: Double) = mRunTweenList.toList().forEach { it.update(ms) }

    @Test
    @UiThreadTest
    @SdkSuppress(minSdkVersion = 29)
    fun equalDurationSpawnSharesOneMatrixAcrossDifferentLayoutPositions() {
        val views = views()
        val actions = Action.spawn(
            Action.moveBy(100, 20f, 10f), Action.scaleTo(100, 2f, 3f),
            Action.rotateBy(100, 90f), Action.fadeTo(100, 0.5f)
        )
        val set = ActionSet(ViewTargets(views), actions, true)
        set.start()
        try {
            assertTrue(set.mRunTweenList.single().target is ViewTargets)
            set.advance(50.0)
            for (view in views) {
                val pivot = floatArrayOf(20f, 10f)
                requireNotNull(view.animationMatrix).mapPoints(pivot)
                assertArrayEquals(floatArrayOf(30f, 15f), pivot, 1e-4f)
                assertEquals(0.75f, view.alpha, 0f)
            }
            set.advance(50.0)
            for (view in views) {
                assertNull(view.animationMatrix)
                assertEquals(view.left + 20f, view.x, 0f)
                assertEquals(30f, view.y, 0f)
                assertEquals(2f, view.scaleX, 0f)
                assertEquals(3f, view.scaleY, 0f)
                assertEquals(90f, view.rotation, 0f)
                assertEquals(0.5f, view.alpha, 0f)
            }
        } finally {
            set.stop()
        }
    }

    @Test
    @UiThreadTest
    fun relativeActionsUseIndividualOriginsAndFollowingMoveToIsAbsolute() {
        val views = views()
        val (a, b) = views
        a.translationX = 4f
        b.translationX = -6f
        b.translationY = 5f
        b.scaleX = 2f
        b.rotation = -30f
        val actions = Action.sequence(
            Action.spawn(Action.moveBy(100, x = 10f), Action.scaleBy(100, x = 0.5f), Action.rotateBy(100, 40f)),
            Action.moveTo(100, x = 100f)
        )
        val set = ActionSet(ViewTargets(views), actions, true)
        set.start()
        try {
            set.advance(100.0)
            assertEquals(14f, a.translationX, 0f)
            assertEquals(4f, b.translationX, 0f)
            assertEquals(1.5f, a.scaleX, 0f)
            assertEquals(2.5f, b.scaleX, 0f)
            assertEquals(40f, a.rotation, 0f)
            assertEquals(10f, b.rotation, 0f)
            set.advance(100.0)
            assertEquals(100f, a.x, 0f)
            assertEquals(100f, b.x, 0f)
            assertEquals(5f, b.translationY, 0f)
            assertFalse(set.mIsStart)
        } finally {
            set.stop()
        }
    }

    @Test
    @UiThreadTest
    fun sequenceWaitsForLongestBranchAndCallsBackOnceForGroup() {
        val views = views()
        var callbacks = 0
        val actions = Action.sequence(
            Action.spawn(Action.fadeOut(100), Action.rotateTo(200, 80f, Easing.inQuad())),
            Action.callFunc { callbacks++ }
        )
        val set = ActionSet(ViewTargets(views), actions, false)
        set.start()
        try {
            set.advance(100.0)
            assertEquals(0, callbacks)
            for (view in views) {
                assertEquals(0f, view.alpha, 0f)
                assertEquals(20f, view.rotation, 0f)
            }
            set.advance(100.0)
            assertEquals(1, callbacks)
            assertFalse(set.mIsStart)
            assertTrue(set.mRunTweenList.isEmpty())
        } finally {
            set.stop()
        }
    }

    @Test
    @UiThreadTest
    fun memberStopAndSingleViewReplacementCancelWholeGroup() {
        val views = views()
        var callbacks = 0
        try {
            val sequence: SequenceActionRunBuild = views.wukong(useAnimationMatrix = true) {
                spawn {
                    moveBy(100, 20f, 10f)
                    scaleTo(100, 2f, 3f)
                    rotateBy(100, 90f)
                    fadeTo(100, 0.5f)
                }
                callFunc { callbacks++ }
            }
            assertTrue(views.all { it.isRunningAction() })
            views[1].stopAction()
            assertFalse(views.any { it.isRunningAction() })
            sequence.stop()
            val spawn: SpawnActionRunBuild = views.wukongSpawn { fadeOut(100) }
            assertTrue(views.all { it.isRunningAction() })
            spawn.stop()
            assertFalse(views.any { it.isRunningAction() })

            RunAction.runAction(ViewTargets(views), Action.fadeOut(100))
            assertTrue(views.all { it.isRunningAction() })
            views[1].wukong { rotateTo(100, 90f) }
            assertFalse(views[0].isRunningAction())
            assertTrue(views[1].isRunningAction())
            assertEquals(0, callbacks)
        } finally {
            views.forEach { it.stopAction() }
        }
    }

    @Test
    @UiThreadTest
    fun stoppingFromFirstSetterPreservesFollowingMembersAndProperties() {
        for (duration in listOf(100L, 0L)) {
            for (offset in listOf(0f, 10f)) {
                val last = View(context).apply { translationX = offset }
                lateinit var set: ActionSet
                val first = object : View(context) {
                    override fun setTranslationX(value: Float) {
                        super.setTranslationX(value)
                        set.stop()
                        last.translationX = 70f
                    }
                }
                set = ActionSet(ViewTargets(listOf(first, last)), Action.spawn(
                    Action.moveBy(duration, x = 30f), Action.fadeOut(duration)
                ))
                try {
                    set.start()
                    if (duration > 0) set.advance(50.0)
                    assertFalse(set.mIsStart)
                    assertEquals(70f, last.translationX, 0f)
                    assertEquals(1f, first.alpha, 0f)
                    assertEquals(1f, last.alpha, 0f)
                } finally {
                    set.stop()
                }
            }
        }
    }

    @Test
    @UiThreadTest
    fun emptyBranchesAndInstantActionsLeaveNoRunningMembers() {
        val views = views()
        var callbacks = 0
        try {
            views.wukongSpawn {}
            assertFalse(views.any { it.isRunningAction() })
            views.wukong {
                spawn {}
                sequence {}
                fadeTo(0, 0.25f)
                callFunc { callbacks++ }
            }
            assertEquals(1, callbacks)
            views.forEach { assertEquals(0.25f, it.alpha, 0f) }
            assertFalse(views.any { it.isRunningAction() })
        } finally {
            views.forEach { it.stopAction() }
        }
    }
}
