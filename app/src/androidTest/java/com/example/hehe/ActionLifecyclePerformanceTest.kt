package com.example.hehe

import android.os.Debug
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.wukonganimation.action.extend.isRunningAction
import com.wukonganimation.action.extend.stopAction
import com.wukonganimation.action.extend.wukong
import com.wukonganimation.tween.TweenManager
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** 单独测量主线程动作管理成本。View 不挂到窗口，不把手动推进的结果当作渲染帧率。 */
@RunWith(AndroidJUnit4::class)
@LargeTest
@SdkSuppress(minSdkVersion = 23)
class ActionLifecyclePerformanceTest {
    @Test
    fun replaceAndStop() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("perf") == "lifecycle")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val out = File(context.filesDir, "animation-lifecycle.csv")
        out.writeText("views,round,start_cpu_ns,first_update_cpu_ns,replace_cpu_ns,stop_cpu_ns,drain_cpu_ns,allocated_bytes\n")
        for (count in listOf(1, 10, 100, 1000, 3000)) {
            val data = StringBuilder()
            lateinit var views: Array<View>
            lateinit var manager: TweenManager
            instrumentation.runOnMainSync {
                views = Array(count) { View(context).apply { layout(0, 0, 50, 50) } }
                val probe = TweenManager.builder(views.first())
                manager = requireNotNull(probe.manager)
                probe.remove()
            }
            for (round in -4..30) {
                instrumentation.runOnMainSync {
                    for (view in views) {
                        view.translationX = 0f
                        view.translationY = 0f
                        view.scaleX = 1f
                        view.scaleY = 1f
                        view.rotation = 0f
                        view.alpha = 1f
                    }
                    var completed = 0
                    val onEnd = { completed++; Unit }
                    val bytesBefore = bytes()
                    val start = Debug.threadCpuTimeNanos()
                    startAll(views, 60f, onEnd)
                    val started = Debug.threadCpuTimeNanos()
                    manager.upDate(300)
                    val advanced = Debug.threadCpuTimeNanos()
                    startAll(views, -30f, onEnd)
                    val replaced = Debug.threadCpuTimeNanos()
                    manager.upDate(100)
                    val stopping = Debug.threadCpuTimeNanos()
                    for (view in views) view.stopAction()
                    val stopped = Debug.threadCpuTimeNanos()
                    manager.upDate(0)
                    val drained = Debug.threadCpuTimeNanos()
                    val allocated = bytes() - bytesBefore
                    check(completed == 0 && manager.isEmpty())
                    check(views.all { !it.isRunningAction() && it.x == 25f })
                    if (round > 0) {
                        data.append("$count,$round,${started-start},${advanced-started},")
                        data.append("${replaced-advanced},${stopped-stopping},${drained-stopped},$allocated\n")
                    }
                }
            }
            out.appendText(data.toString())
        }
    }

    private fun bytes() = requireNotNull(Debug.getRuntimeStat("art.gc.bytes-allocated")).toLong()

    private fun startAll(views: Array<View>, dx: Float, onEnd: () -> Unit) {
        for (view in views) view.wukong {
            spawn {
                moveBy(600, dx, 35f)
                scaleTo(600, 1.35f, 1.35f)
                rotateBy(600, 180f)
                fadeTo(600, 0.35f)
            }
            callFunc(onEnd)
        }
    }
}
