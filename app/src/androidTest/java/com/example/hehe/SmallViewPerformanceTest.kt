package com.example.hehe

import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Debug
import android.provider.Settings
import android.util.Base64
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.ViewPropertyAnimator
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.wukonganimation.action.extend.WukongSequenceScope
import com.wukonganimation.action.extend.prepareWukong
import com.wukonganimation.action.extend.isRunningAction
import com.wukonganimation.action.extend.stopAction
import com.wukonganimation.action.extend.wukong
import com.wukonganimation.tween.TweenManager
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToLong

/** 在同一批带文字的控件上交替运行 DSL 和原生动画。仅显式指定 -e perf small 时运行。 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class SmallViewPerformanceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var activity: MainActivity
    private val linear = LinearInterpolator()
    private var dy = 0f
    private var scale = 1f
    private var reuse = false

    private enum class Scene(val count: Int, val duration: Long) {
        BUTTON_SCALE(1, 160), BUTTON_FADE(1, 180), CARD(1, 220), CARDS(10, 220)
    }

    @Test
    fun compare() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("perf") == "small")
        reuse = args.getString("reuse") == "true"
        val hz = args.getString("refreshHz")?.toFloat()
        val context = instrumentation.targetContext
        scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        check(scale > 0)
        activity = instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as MainActivity
        val csv = StringBuilder("scene,views,ms,round,order,engine,launch_ns,cpu_ns,elapsed_ns,frame_gaps_ns\n")
        if (reuse) csv.insert(csv.length - 1, ",setup_ns")
        try {
            instrumentation.runOnMainSync {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
                val window = activity.window
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (hz != null) window.attributes = window.attributes.apply { preferredRefreshRate = hz }
                dy = -12f * activity.resources.displayMetrics.density
            }
            for (scene in Scene.values()) {
                lateinit var views: Array<View>
                var prepared: PreparedScene? = null
                instrumentation.runOnMainSync {
                    views = createControls(scene)
                    if (reuse) prepared = PreparedScene(scene, views)
                }
                instrumentation.waitForIdleSync()
                for (round in -1..10) {
                    for (order in 1..2) {
                        val native = (round % 2 == 0) == (order == 1)
                        val sample = Sample(scene, views, native, prepared)
                        instrumentation.runOnMainSync {
                            views.forEach { reset(it) }
                            // 让上一轮的复位和布局先完成。
                            Choreographer.getInstance().postFrameCallback {
                                Choreographer.getInstance().postFrameCallback { sample.start(it) }
                            }
                        }
                        check(sample.done.await(5, TimeUnit.SECONDS)) { "Timeout $scene $round $native" }
                        instrumentation.runOnMainSync { sample.verify() }
                        if (round > 0) {
                            val engine = if (native) "native" else "wukong"
                            csv.append("$scene,${views.size},${scene.duration},$round,$order,$engine,")
                            csv.append("${sample.launch},${sample.cpu},${sample.elapsed},")
                            csv.append(sample.gaps.take(sample.size).joinToString("|"))
                            prepared?.let {
                                val setup = if (native) it.nativeSetup else it.wukongSetup
                                csv.append(',').append(if (round == 1) setup else 0L)
                            }
                            csv.append('\n')
                        }
                    }
                }
            }
            File(context.filesDir, "small-views.csv").writeText(csv.toString())
            measureDslBatches()
            // 非调试包无法使用 run-as。全部采样结束后再通过 instrumentation 返回数据。
            if (args.getString("exportCsv") == "true") {
                for (name in listOf("views", "batches")) {
                    val bytes = File(context.filesDir, "small-$name.csv").readBytes()
                    instrumentation.sendStatus(0, Bundle().apply {
                        putString("small_$name", Base64.encodeToString(bytes, Base64.NO_WRAP))
                    })
                }
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    private fun createControls(scene: Scene): Array<View> {
        val density = activity.resources.displayMetrics.density
        fun dp(value: Int) = (density * value).toInt()
        val grid = GridLayout(activity).apply { columnCount = if (scene.count > 1) 2 else 1 }
        val views = Array<View>(scene.count) { index ->
            val view = when (scene) {
                Scene.BUTTON_SCALE, Scene.BUTTON_FADE -> Button(activity).apply { text = "Continue" }
                else -> FrameLayout(activity).apply {
                    background = GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat()
                        setColor(Color.WHITE)
                    }
                    elevation = dp(3).toFloat()
                    addView(TextView(activity).apply {
                        text = "Card ${index + 1}"
                        gravity = Gravity.CENTER
                        setTextColor(Color.DKGRAY)
                    })
                }
            }
            grid.addView(view, GridLayout.LayoutParams().apply {
                width = dp(130)
                height = dp(64)
                setMargins(dp(8), dp(14), dp(8), dp(6))
            })
            view
        }
        activity.setContentView(FrameLayout(activity).apply {
            addView(grid, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        })
        return views
    }

    private fun reset(view: View) {
        view.animate().cancel()
        view.stopAction()
        view.alpha = 1f
        view.scaleX = 1f
        view.scaleY = 1f
        view.translationY = 0f
    }

    private fun animator(view: View, scene: Scene) =
        view.animate().setDuration((scene.duration / scale.toDouble()).roundToLong()).setInterpolator(linear)

    private fun ViewPropertyAnimator.targets(scene: Scene) = when (scene) {
        Scene.BUTTON_SCALE -> scaleX(.92f).scaleY(.92f)
        Scene.BUTTON_FADE -> alpha(.35f)
        else -> yBy(dy).alpha(.65f).scaleX(.96f).scaleY(.96f)
    }

    private fun WukongSequenceScope.targets(scene: Scene, end: () -> Unit) {
        val duration = scene.duration
        when (scene) {
            Scene.BUTTON_SCALE -> scaleTo(duration, .92f, .92f)
            Scene.BUTTON_FADE -> fadeTo(duration, .35f)
            else -> spawn {
                moveBy(duration, y = dy)
                fadeTo(duration, .65f)
                scaleTo(duration, .96f, .96f)
            }
        }
        callFunc(end)
    }

    private fun launch(view: View, scene: Scene, native: Boolean, end: () -> Unit) {
        if (native) animator(view, scene).targets(scene).withEndAction { end() }.start()
        else view.wukong { targets(scene, end) }
    }

    // 两边都提前保存可复用的配置和回调。原生的属性目标与结束回调每次启动后会被消费。
    private inner class PreparedScene(private val scene: Scene, views: Array<View>) {
        private lateinit var end: () -> Unit
        private val onEnd = { end() }
        private val nativeEnd = Runnable { end() }
        private val start = System.nanoTime()
        private val animators = Array(views.size) { animator(views[it], scene) }
        val nativeSetup = System.nanoTime() - start
        private val wukongStart = System.nanoTime()
        private val actions = Array(views.size) { views[it].prepareWukong { targets(scene, onEnd) } }
        val wukongSetup = System.nanoTime() - wukongStart

        fun play(native: Boolean, callback: () -> Unit) {
            end = callback
            if (native) {
                for (animator in animators) animator.targets(scene).withEndAction(nativeEnd).start()
            } else {
                for (action in actions) action.start()
            }
        }
    }

    private inner class Sample(
        val scene: Scene, val views: Array<View>, val native: Boolean, val prepared: PreparedScene?
    ) :
        Choreographer.FrameCallback {
        val done = CountDownLatch(1)
        val gaps = LongArray(256)
        var size = 0
        var launch = 0L
        var cpu = 0L
        var elapsed = 0L
        private var last = 0L
        private var completed = 0
        private val end: () -> Unit = {
            if (++completed == views.size) Choreographer.getInstance().postFrameCallback { now ->
                record(now)
                cpu = Debug.threadCpuTimeNanos() - cpu
                elapsed = System.nanoTime() - elapsed
                Choreographer.getInstance().removeFrameCallback(this)
                done.countDown()
            }
        }

        fun start(now: Long) {
            last = now
            Choreographer.getInstance().postFrameCallback(this)
            cpu = Debug.threadCpuTimeNanos()
            elapsed = System.nanoTime()
            if (prepared != null) prepared.play(native, end)
            else for (v in views) launch(v, scene, native, end)
            launch = System.nanoTime() - elapsed
        }

        override fun doFrame(frameTimeNanos: Long) {
            record(frameTimeNanos)
            if (completed < views.size) Choreographer.getInstance().postFrameCallback(this)
        }

        private fun record(now: Long) {
            if (now > last) gaps[size++] = now - last
            last = now
        }

        fun verify() {
            check(activity.hasWindowFocus() && completed == views.size && size > 2)
            val card = scene == Scene.CARD || scene == Scene.CARDS
            val expectedScale = if (card) .96f else if (scene == Scene.BUTTON_SCALE) .92f else 1f
            val alpha = if (card) .65f else if (scene == Scene.BUTTON_FADE) .35f else 1f
            for (v in views) {
                check(v.isShown && v.width > 0 && !v.isRunningAction())
                check(abs(v.alpha - alpha) < .001f && abs(v.translationY - (if (card) dy else 0f)) < .001f)
                check(abs(v.scaleX - expectedScale) < .001f && abs(v.scaleY - expectedScale) < .001f)
            }
        }
    }

    // 放大分配量以越过 ART 的计数粒度。独立于界面测量，只比较 DSL 修改前后。
    private fun measureDslBatches() {
        val csv = StringBuilder("scene,round,count,allocated_bytes,cpu_ns\n")
        val context = instrumentation.targetContext
        for (scene in Scene.values().take(3)) {
            instrumentation.runOnMainSync {
                val view = View(context).apply { layout(0, 0, 120, 60) }
                val probe = TweenManager.builder(view)
                val manager = requireNotNull(probe.manager)
                probe.remove()
                val end = {}
                val prepared = if (reuse) view.prepareWukong { targets(scene, end) } else null
                fun bytes() = Debug.getRuntimeStat("art.gc.bytes-allocated")!!.toLong()
                for (round in -1..7) {
                    val before = bytes()
                    val start = Debug.threadCpuTimeNanos()
                    repeat(512) {
                        view.scaleX = 1f
                        view.scaleY = 1f
                        view.translationY = 0f
                        view.alpha = 1f
                        if (prepared != null) prepared.start() else launch(view, scene, false, end)
                        manager.upDate(0)
                        manager.upDate(scene.duration / 2)
                        manager.upDate(scene.duration - scene.duration / 2)
                    }
                    val elapsed = Debug.threadCpuTimeNanos() - start
                    val allocated = bytes() - before
                    check(manager.isEmpty() && !view.isRunningAction())
                    if (round > 0) csv.append("$scene,$round,512,$allocated,$elapsed\n")
                }
            }
        }
        File(context.filesDir, "small-batches.csv").writeText(csv.toString())
    }
}
