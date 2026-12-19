package com.example.hehe

import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.RadioGroup
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hehe.uikt.NativeVsTweenCompareActivityKt
import com.example.hehe.uikt.NativeVsTweenCompareActivityKt.RunMetrics
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** 显式传入 -e perf full 或 -e perf extra 才运行，避免普通回归测试启动长时间压力测试。 */
@LargeTest
@SdkSuppress(minSdkVersion = 29)
@RunWith(AndroidJUnit4::class)
class AnimationPerformanceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val scenarios = linkedMapOf(
        "dsl_single" to R.id.rb_dsl_single, "dsl_varied" to R.id.rb_dsl_varied,
        "move" to R.id.rb_move, "alpha" to R.id.rb_alpha, "scale" to R.id.rb_scale,
        "rotation" to R.id.rb_rotation, "multi" to R.id.rb_multi_property,
        "shared" to R.id.rb_shared_progress, "matrix" to R.id.rb_shared_matrix,
        "dsl_group" to R.id.rb_dsl_group, "dsl_matrix" to R.id.rb_dsl_matrix,
        "complex" to R.id.rb_complex_combo
    )
    private val counts = linkedMapOf(10 to R.id.rb_target_10, 100 to R.id.rb_target_100,
        1000 to R.id.rb_target_1000, 2000 to R.id.rb_target_2000, 3000 to R.id.rb_target_3000)
    private lateinit var activity: NativeVsTweenCompareActivityKt

    @Test
    fun compare() {
        val args = InstrumentationRegistry.getArguments()
        val suite = args.getString("perf")
        assumeTrue(suite == "full" || suite == "extra" || suite == "smoke")
        val refreshHz = args.getString("refreshHz")?.toFloat()
        require(refreshHz == null || (refreshHz.isFinite() && refreshHz > 0f))
        val context = instrumentation.targetContext
        val file = File(context.filesDir, "animation-$suite.csv")
        file.writeText("scenario,views,duration_ms,round,order,engine,elapsed_ms,cpu_ms,allocated_kib,launch_ns,gc,errors,frame_gaps_ns\n")
        activity = instrumentation.startActivitySync(
            Intent(context, NativeVsTweenCompareActivityKt::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as NativeVsTweenCompareActivityKt
        try {
            instrumentation.runOnMainSync {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
                val window = activity.window
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                // 只向当前测试窗口请求刷新率。实际回调频率以采样时间戳为准。
                if (refreshHz != null) {
                    window.attributes = window.attributes.apply { preferredRefreshRate = refreshHz }
                }
            }
            for ((count, id) in counts) {
                if (suite == "smoke" && count != 10) continue
                if (suite == "extra" && count != 1000 && count != 3000) continue
                instrumentation.runOnMainSync { activity.findViewById<RadioGroup>(R.id.rg_target_count).check(id) }
                awaitReady()
                val cases = when (suite) {
                    "smoke" -> listOf("dsl_varied", "dsl_matrix", "complex")
                    "extra" -> listOf("dsl_varied", "dsl_single")
                    else -> scenarios.keys.toList()
                }
                for (name in cases) {
                    if (suite == "extra") {
                        for (duration in listOf(150, 1000)) runCase(file, name, count, duration, 4)
                        runCase(file, name, count, 600, 12)
                    } else {
                        runCase(file, name, count, if (suite == "smoke") 150 else 600,
                            if (suite == "smoke") 2 else 4)
                    }
                }
            }
        } finally {
            instrumentation.runOnMainSync {
                activity.onBenchmarkSample = null
                activity.finish()
            }
        }
    }

    private fun awaitReady() {
        val until = SystemClock.uptimeMillis() + 15000
        do {
            SystemClock.sleep(100)
            var ready = false
            instrumentation.runOnMainSync {
                ready = activity.hasWindowFocus() && activity.findViewById<View>(R.id.btn_run_benchmark).isEnabled
            }
            if (ready) return
        } while (SystemClock.uptimeMillis() < until)
        error("Demo did not become ready")
    }

    private data class Row(val native: Boolean, val round: Int, val sample: RunMetrics, val errors: Int)

    private fun runCase(file: File, name: String, count: Int, duration: Int, iterations: Int) {
        val finished = CountDownLatch(1)
        val rows = ArrayList<Row>(2 * iterations)
        val ends = FloatArray(count * 6)
        val matrix = name == "matrix" || name == "dsl_matrix"
        var matrixSeen = false
        instrumentation.runOnMainSync {
            activity.findViewById<RadioGroup>(R.id.rg_scenario).check(scenarios.getValue(name))
            activity.findViewById<EditText>(R.id.et_duration).setText(duration.toString())
            activity.findViewById<EditText>(R.id.et_iterations).setText(iterations.toString())
            val current = activity.findViewById<ViewGroup>(R.id.fl_tween_targets)
            val reference = activity.findViewById<ViewGroup>(R.id.fl_native_targets)
            activity.onBenchmarkSample = { native, round, metrics ->
                // 测量已结束，复位之前核对两侧每个 View 的六个终值和矩阵清理。
                val errors = checkTargets(if (native) reference else current, ends, rows.size % 2 == 0)
                rows.add(Row(native, round, metrics, errors))
                if (rows.size == iterations * 2) finished.countDown()
            }
            activity.findViewById<View>(R.id.btn_run_benchmark).performClick()
            if (matrix) current.postDelayed({
                matrixSeen = current.getChildAt(0).animationMatrix != null
            }, duration / 2L)
        }
        check(finished.await(90, TimeUnit.SECONDS)) { "Benchmark timeout $name $count" }
        instrumentation.runOnMainSync { activity.onBenchmarkSample = null }
        file.appendText(buildString {
            rows.forEachIndexed { index, row ->
                val sample = row.sample
                val gaps = requireNotNull(sample.frameGaps)
                check(gaps.isNotEmpty() && gaps.size == sample.frameCount)
                val engine = if (row.native) "native" else "wukong"
                append("$name,$count,$duration,${row.round},${index % 2 + 1},$engine,")
                append("${sample.elapsedMs},${sample.cpuMs},${sample.allocatedKiB},${sample.launchNanos},")
                append("${sample.gcCount},${row.errors},")
                append(gaps.joinToString("|")).append('\n')
            }
        })
        check(!matrix || matrixSeen) { "Matrix not observed during warmup: $name $count" }
        check(rows.all { it.errors == 0 }) { "Endpoint mismatch: $name $count" }
    }

    private fun checkTargets(container: ViewGroup, ends: FloatArray, first: Boolean): Int {
        var errors = 0
        for (i in 0 until ends.size / 6) {
            val view = container.getChildAt(i)
            if (view.visibility != View.VISIBLE || view.animationMatrix != null ||
                (view.translationX == 0f && view.translationY == 0f && view.rotation == 0f &&
                    view.scaleX == 1f && view.scaleY == 1f && view.alpha == 1f)) errors++
            for (axis in 0..5) {
                val value = when (axis) {
                    0 -> view.translationX
                    1 -> view.translationY
                    2 -> view.scaleX
                    3 -> view.scaleY
                    4 -> view.rotation
                    else -> view.alpha
                }
                val index = i * 6 + axis
                if (!value.isFinite() || (!first && abs(value - ends[index]) > 0.001f)) errors++
                if (first) ends[index] = value
            }
        }
        return errors
    }
}
