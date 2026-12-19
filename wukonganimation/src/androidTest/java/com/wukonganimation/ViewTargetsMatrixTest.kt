package com.wukonganimation

import android.graphics.Matrix
import android.view.View
import androidx.test.annotation.UiThreadTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.wukonganimation.tween.Tween
import com.wukonganimation.tween.TweenManager
import com.wukonganimation.tween.ViewTargets
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@SdkSuppress(minSdkVersion = 29)
@RunWith(AndroidJUnit4::class)
class ViewTargetsMatrixTest {
    private class RecordingView : View(InstrumentationRegistry.getInstrumentation().targetContext) {
        var submissions = 0
        var submitted: Matrix? = null

        override fun setAnimationMatrix(matrix: Matrix?) {
            if (matrix != null) submissions++
            submitted = matrix
            super.setAnimationMatrix(matrix)
        }
    }

    @Test
    @UiThreadTest
    fun firstIdentityFrameSkipsSubmissionAndUsesHalfPixelPivotAfterwards() {
        val views = List(3) { RecordingView().apply { layout(0, 0, 15, 19) } }
        val tween = Tween(ViewTargets(views)).time(100).useAnimationMatrix(true)
            .to(mutableMapOf("scaleX" to 2f, "rotation" to 180f, "alpha" to 0.5f)).start()
        tween.update(0.0)
        tween.update(0.0)
        for (view in views) {
            assertEquals(0, view.submissions)
            assertNull(view.animationMatrix)
        }
        tween.update(50.0)
        for (view in views) {
            val points = floatArrayOf(7.5f, 9.5f, 8.5f, 9.5f)
            requireNotNull(view.animationMatrix).mapPoints(points)
            assertArrayEquals(floatArrayOf(7.5f, 9.5f, 7.5f, 11f), points, 1e-4f)
            assertEquals(1, view.submissions)
            assertEquals(0.75f, view.alpha, 0f)
        }
        views.last().layout(0, 0, 17, 19)
        tween.update(25.0)
        for (view in views) {
            assertNull(view.animationMatrix)
            assertEquals(1.75f, view.scaleX, 0f)
            assertEquals(135f, view.rotation, 0f)
        }
    }

    @Test
    @UiThreadTest
    fun pivotChangedAfterSkippedStartDoesNotInstallAMatrix() {
        val views = List(2) { RecordingView().apply { layout(0, 0, 40, 40) } }
        val tween = Tween(ViewTargets(views)).time(100).useAnimationMatrix(true)
            .to(mutableMapOf("scaleY" to 3f, "rotation" to 90f)).start()
        tween.update(0.0)
        views.first().pivotX = 2f
        tween.update(50.0)
        for (view in views) {
            assertEquals(0, view.submissions)
            assertEquals(2f, view.scaleY, 0f)
            assertEquals(45f, view.rotation, 0f)
        }
    }

    @Test
    @UiThreadTest
    fun oneMatrixInstanceAcrossViewsAndFramesWithIndependentAlphaStarts() {
        val views = List(3) { RecordingView().apply { alpha = it * 0.5f } }
        val tween = Tween(ViewTargets(views)).time(100).useAnimationMatrix(true)
            .to(mutableMapOf("translationX" to 20f, "translationY" to 12f, "alpha" to 0f)).start()
        tween.update(25.0)
        val shared = requireNotNull(views.first().submitted)
        tween.update(0.0)
        for (view in views) {
            assertSame(shared, view.submitted)
            assertEquals(1, view.submissions)
        }
        tween.update(25.0)
        views.forEachIndexed { index, view ->
            assertSame(shared, view.submitted)
            assertEquals(2, view.submissions)
            assertEquals(index * 0.25f, view.alpha, 0f)
        }
        tween.useAnimationMatrix(false)
        assertTranslation(views, 10f, 6f)
        tween.update(50.0)
        assertTranslation(views, 20f, 12f)
    }

    @Test
    @UiThreadTest
    fun changedPivotFallsBackWithOriginalProgressAndNoStaleMatrix() {
        val views = views()
        val tween = Tween(ViewTargets(views)).time(100).useAnimationMatrix(true)
            .to(mutableMapOf("scaleX" to 3f, "rotation" to 90f)).start()
        tween.update(25.0)
        assertNotNull(views.first().animationMatrix)
        views.last().pivotX = 5f
        tween.update(25.0)
        for (view in views) {
            assertNull(view.animationMatrix)
            assertEquals(2f, view.scaleX, 0f)
            assertEquals(45f, view.rotation, 0f)
        }
    }

    @Test
    @UiThreadTest
    fun directManagerRemovalCommitsAndEndCallbackSeesFinalProperties() {
        val views = views()
        val manager = TweenManager()
        val tween = manager.createTween(ViewTargets(views)).time(100).useAnimationMatrix(true)
            .to(mutableMapOf("translationX" to 20f, "translationY" to 12f)).start()
        manager.upDate(25)
        assertNotNull(views.first().animationMatrix)
        manager.removeTween(tween)
        assertTranslation(views, 5f, 3f)
        manager.addTween(tween)
        var seen = false
        tween.on(TweenManager.EVENT_END) {
            assertTranslation(views, 20f, 12f)
            seen = true
        }
        manager.upDate(25)
        assertNotNull(views.first().animationMatrix)
        manager.upDate(50)
        assertTrue(seen)
        manager.destroy()
    }

    private fun views() = List(2) {
        View(InstrumentationRegistry.getInstrumentation().targetContext).apply {
            layout(0, 0, 80, 60)
            pivotX = 10f
            pivotY = 20f
        }
    }

    @Test
    @UiThreadTest
    fun matchesAndroidViewMatrixFromNonIdentityStartAndAfterStop() {
        val views = views()
        val reference = views().first()
        for (view in views + reference) {
            view.translationX = -14f
            view.translationY = 7f
            view.scaleX = 0.8f
            view.scaleY = 1.2f
            view.rotation = 16f
        }
        val target = mutableMapOf<String, Number>(
            "translationX" to 30f, "translationY" to -5f,
            "scaleX" to 2.4f, "scaleY" to 0.6f, "rotation" to 132f
        )
        val grouped = Tween(ViewTargets(views)).time(100).useAnimationMatrix(true).to(target).start()
        val plain = Tween(reference).time(100).to(target.toMutableMap()).start()
        for (delta in listOf(0.0, 25.0, 50.0)) {
            grouped.update(delta)
            plain.update(delta)
            val corners = floatArrayOf(0f, 0f, 80f, 0f, 0f, 60f, 80f, 60f)
            val expected = corners.copyOf().also { reference.matrix.mapPoints(it) }
            for (view in views) {
                assertTrue(view.matrix.isIdentity)
                val actual = corners.copyOf()
                requireNotNull(view.animationMatrix).mapPoints(actual)
                assertArrayEquals(expected, actual, 1e-4f)
            }
        }
        grouped.stop()
        for (view in views) {
            assertNull(view.animationMatrix)
            assertEquals(reference.matrix, view.matrix)
        }
    }

    @Test
    @UiThreadTest
    fun zeroDurationSkipsMatrixAndStopDoesNotClearAReplacementMatrix() {
        val views = List(2) { RecordingView() }
        val tween = Tween(ViewTargets(views)).useAnimationMatrix(true)
            .to(mutableMapOf("translationX" to 20f, "translationY" to 12f)).start()
        assertTranslation(views, 20f, 12f)
        for (view in views) assertEquals(0, view.submissions)
        tween.time(100).reset().start().update(25.0)
        val replacement = Matrix().apply { setScale(3f, 2f) }
        views.last().animationMatrix = replacement
        tween.stop()
        assertNull(views.first().animationMatrix)
        assertEquals(replacement, views.last().animationMatrix)
    }

    @Test
    @UiThreadTest
    fun matrixScalesThenRotatesAroundPivotBeforeTranslation() {
        val views = views()
        val tween = Tween(ViewTargets(views)).useAnimationMatrix(true).time(100)
            .to(mutableMapOf(
                "translationX" to 20f, "translationY" to -8f, "scaleX" to 3f,
                "scaleY" to 5f, "rotation" to 180f, "alpha" to 0f
            )).start()
        tween.update(50.0)
        for (view in views) {
            // 中点的缩放为 (2, 3)，旋转 90°，平移 (10, -4)。
            val points = floatArrayOf(10f, 20f, 12f, 23f)
            requireNotNull(view.animationMatrix).mapPoints(points)
            assertArrayEquals(floatArrayOf(20f, 16f, 11f, 20f), points, 1e-4f)
            assertEquals(0.5f, view.alpha, 0f)
        }
        tween.update(50.0)
        for (view in views) {
            assertNull(view.animationMatrix)
            assertEquals(20f, view.translationX, 0f)
            assertEquals(-8f, view.translationY, 0f)
            assertEquals(3f, view.scaleX, 0f)
            assertEquals(5f, view.scaleY, 0f)
            assertEquals(180f, view.rotation, 0f)
            assertEquals(0f, view.alpha, 0f)
        }
    }

    @Test
    @UiThreadTest
    fun stopCommitsCurrentValuesAndResumeContinuesFromThere() {
        val views = views()
        val tween = Tween(ViewTargets(views)).useAnimationMatrix(true).time(100)
            .to(mutableMapOf("translationX" to 20f, "translationY" to 12f)).start()
        tween.update(25.0)
        assertNotNull(views.first().animationMatrix)
        tween.stop()
        assertTranslation(views, 5f, 3f)
        tween.start().update(25.0)
        tween.stop()
        assertTranslation(views, 10f, 6f)
    }

    @Test
    @UiThreadTest
    fun removeAndClearEachCommitAndReleaseTheMatrix() {
        for (remove in listOf(false, true)) {
            val views = views()
            val tween = Tween(ViewTargets(views)).useAnimationMatrix(true).time(100)
                .to(mutableMapOf("translationX" to 20f, "translationY" to 12f)).start()
            tween.update(25.0)
            assertNotNull(views.first().animationMatrix)
            if (remove) tween.remove() else tween.clear()
            assertTranslation(views, 5f, 3f)
        }
    }

    @Test
    @UiThreadTest
    fun commonNonzeroStartIsNotAppliedTwice() {
        val views = views()
        views.forEach { it.translationX = 10f }
        val tween = Tween(ViewTargets(views)).useAnimationMatrix(true).time(100)
            .to(mutableMapOf("translationX" to 90f, "translationY" to 12f)).start()
        tween.update(50.0)
        for (view in views) {
            val point = floatArrayOf(0f, 0f)
            requireNotNull(view.animationMatrix).mapPoints(point)
            assertEquals(50f, point[0] + view.translationX, 0f)
            assertEquals(6f, point[1] + view.translationY, 0f)
        }
        tween.update(50.0)
        assertTranslation(views, 90f, 12f)
    }

    private fun assertTranslation(views: List<View>, x: Float, y: Float) {
        for (view in views) {
            assertNull(view.animationMatrix)
            assertEquals(x, view.translationX, 0f)
            assertEquals(y, view.translationY, 0f)
        }
    }

    @Test
    @UiThreadTest
    fun repeatedPingPongReturnsToExplicitStart() {
        val views = views()
        val tween = Tween(ViewTargets(views)).useAnimationMatrix(true).time(100)
            .from(mutableMapOf("translationX" to 4f, "translationY" to 2f))
            .to(mutableMapOf("translationX" to 12f, "translationY" to 10f))
            .pingPong(true).repeat(1).start()
        tween.update(25.0)
        val point = floatArrayOf(0f, 0f)
        requireNotNull(views.first().animationMatrix).mapPoints(point)
        assertArrayEquals(floatArrayOf(8f, 6f), point, 0f)
        tween.update(25.0)
        repeat(3) { tween.update(50.0) }
        assertTrue(tween.isEnded)
        assertTranslation(views, 4f, 2f)
    }

    @Test
    @UiThreadTest
    fun incompatibleMemberOr3dPropertyFallsBackForTheWholeGroup() {
        for (condition in listOf("pivot", "existingScale", "externalMatrix", "rotationX", "differentStarts")) {
            val views = views()
            val last = views.last()
            val values = mutableMapOf<String, Number>("translationX" to 20f, "scaleY" to 3f)
            when (condition) {
                "pivot" -> last.pivotY = 5f
                "existingScale" -> last.scaleX = 2f
                "externalMatrix" -> last.animationMatrix = Matrix().apply { setTranslate(7f, 8f) }
                "rotationX" -> values["rotationX"] = 90f
                "differentStarts" -> last.translationX = 4f
            }
            val external = last.animationMatrix
            val tween = Tween(ViewTargets(views)).useAnimationMatrix(true).time(100).to(values).start()
            tween.update(50.0)
            for (view in views) {
                val x = if (condition == "differentStarts" && view === last) 12f else 10f
                assertEquals(condition, x, view.translationX, 0f)
                assertEquals(condition, 2f, view.scaleY, 0f)
                if (condition == "rotationX") assertEquals(45f, view.rotationX, 0f)
            }
            assertNull(condition, views.first().animationMatrix)
            assertEquals(condition, external, last.animationMatrix)
            tween.update(50.0)
            assertEquals(condition, external, last.animationMatrix)
        }
    }
}
