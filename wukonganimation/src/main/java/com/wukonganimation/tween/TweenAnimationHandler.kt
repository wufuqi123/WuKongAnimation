package com.wukonganimation.tween


import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import java.util.concurrent.atomic.AtomicBoolean

internal fun frameDeltaMillis(previousNanos: Long, frameNanos: Long): Double =
    if (previousNanos == 0L) 0.0 else (frameNanos - previousNanos) / 1_000_000.0

class TweenAnimationHandler(var mTweenManager: TweenManager) {

    private var lastFrameTimeNanos: Long = 0L

    @Volatile
    private var isDestroy = false
    private val running = AtomicBoolean(false)
    private val mHandler = Handler(Looper.getMainLooper())

    // 仅在主线程首次调度时获取，后续帧复用同一个 Choreographer。
    private var choreographer: Choreographer? = null

    private val doFrame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (isDestroy) return
            val dt = frameDeltaMillis(lastFrameTimeNanos, frameTimeNanos)
            lastFrameTimeNanos = frameTimeNanos
            if (mTweenManager.updateFrame(dt) && !isDestroy) {
                choreographer?.postFrameCallback(this)
                return
            }

            lastFrameTimeNanos = 0L
            running.set(false)
            // 后台可能在本帧排空队列后入队。先释放调度权再检查，避免丢失唤醒。
            if (mTweenManager.hasPendingOperations()) start()
        }
    }

    fun postToMain(action: () -> Unit) {
        mHandler.post(action)
    }

    private fun scheduleFirstFrame() {
        if (isDestroy) return
        val clock = choreographer ?: Choreographer.getInstance().also { choreographer = it }
        clock.postFrameCallback(doFrame)
    }

    fun start() {
        if (isDestroy || running.get() || !running.compareAndSet(false, true)) return
        if (Looper.myLooper() === mHandler.looper) scheduleFirstFrame()
        else postToMain { scheduleFirstFrame() }
    }

    fun destroy() {
        isDestroy = true
        if (Looper.myLooper() == Looper.getMainLooper()) {
            choreographer?.removeFrameCallback(doFrame)
        } else {
            postToMain { choreographer?.removeFrameCallback(doFrame) }
        }
    }
}
