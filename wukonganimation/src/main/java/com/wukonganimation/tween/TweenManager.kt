package com.wukonganimation.tween

import android.os.Looper
import com.wukonganimation.tween.targetvalue.TargetValueView
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentLinkedQueue

class TweenManager internal constructor(autoSchedule: Boolean) {

    constructor() : this(true)

    // 手动推进时只在构造线程处理队列，便于在 JVM 上验证帧调度。
    private val mainThread = if (autoSchedule) Looper.getMainLooper().thread else Thread.currentThread()

    // 逐帧按注册顺序遍历数组，集合只用于增删时去重。
    private val tweens = ArrayList<Tween>()
    private val registered = Collections.newSetFromMap(IdentityHashMap<Tween, Boolean>())
    private var needsCompaction = false

    // 首个待启动的 Tween 单独存放，只有同帧再添加其他 Tween 才需要有序集合。
    private var pendingFirst: Tween? = null
    private var pendingRest: LinkedHashSet<Tween>? = null

    private val pendingOperations = ConcurrentLinkedQueue<() -> Unit>()
    var mTweenAnimationHandler: TweenAnimationHandler? = if (autoSchedule) TweenAnimationHandler(this) else null


    companion object {
        const val EVENT_START = "start"
        const val EVENT_RESTART = "restart"
        const val EVENT_UPDATE = "update"
        const val EVENT_PINGPONG = "pingpong"
        const val EVENT_ERPEAT = "repeat"
        const val EVENT_END = "end"
        const val EVENT_STOP = "stop"


        private val instance by lazy {
            TweenManager()
        }

        /**
         * 创建一个可以重复使用的tween
         * 最后调用  .remove() 销毁tween
         */
        fun builder(target: Any): Tween {
            return instance.createTween(target)
        }

        /**
         * 创建使用一次的tween
         */
        fun builderOne(target: Any): Tween {
            return instance.createTween(target).setExpire(true)
        }

        // 新建的动作不会已在活动集合中，主线程可直接入队。
        internal fun viewTween(batch: TargetValueView.Batch): Tween {
            val manager = instance
            val tween = Tween(batch.view).toViewBatch(batch)
            tween.expire = true
            tween.manager = manager
            if (manager.isMainThread()) manager.queueTween(tween) else manager.addTween(tween)
            return tween
        }

        /**
         * 是否暂停
         */
        @Volatile
        var isPause = false
            private set


        /**
         * 动画速度
         */
        @Volatile
        var speed = 1.0

        /**
         * 暂停动画
         */
        fun pause() {
            isPause = true
        }

        /**
         * 恢复动画
         */
        fun resume() {
            isPause = false
        }

    }


    internal fun isMainThread(): Boolean {
        return Thread.currentThread() === mainThread
    }

    internal inline fun enqueueOperation(crossinline operation: () -> Unit) {
        if (isMainThread()) {
            operation.invoke()
            return
        }
        postOperation { operation() }
    }

    private fun postOperation(operation: () -> Unit) {
        pendingOperations.add(operation)
        runAnimation()
    }

    private fun drainPendingOperations() {
        while (true) {
            val operation = pendingOperations.poll() ?: break
            operation.invoke()
        }
    }

    internal fun hasPendingOperations(): Boolean = pendingOperations.isNotEmpty()

    private fun hasPendingTweens() = pendingFirst != null || !pendingRest.isNullOrEmpty()

    private fun queueTween(tween: Tween) {
        if (pendingFirst === tween) return
        // 首项取消后，后续新项仍要排在已入队的其他 Tween 后面。
        if (!hasPendingTweens()) {
            pendingFirst = tween
        } else {
            val rest = pendingRest ?: LinkedHashSet<Tween>().also { pendingRest = it }
            rest.add(tween)
        }
    }

    private inline fun drainPendingTweens(consume: (Tween) -> Unit) {
        pendingFirst?.let {
            pendingFirst = null
            consume(it)
        }
        val rest = pendingRest
        if (!rest.isNullOrEmpty()) {
            for (tween in rest) consume(tween)
            rest.clear()
        }
    }

    /**
     * 当前是否还有任务
     */
    fun isEmpty(): Boolean {
        return tweens.isEmpty() && !hasPendingTweens() && pendingOperations.isEmpty()
    }

    fun upDate(dtl: Long) {
        updateFrame(dtl.toDouble())
    }

    /** 返回是否需要下一帧。可复用的 Tween 停止后保留注册，但不再请求帧。 */
    internal fun updateFrame(deltaMillis: Double): Boolean {
        drainPendingOperations()
        if (isPause) return finishFrame(false)
        val dt = deltaMillis * speed
        drainPendingTweens { tween ->
            registered.add(tween)
            tweens.add(tween)
        }

        var keepRunning = false
        var index = 0
        while (index < tweens.size) {
            val tween = tweens[index++]
            if (tween.pendingDeletion) continue
            if (tween.active) {
                tween.update(dt)
                if (tween.active) keepRunning = true
            }
            if (tween.isEnded && tween.expire) {
                tween.remove()
            }
        }

        return finishFrame(keepRunning)
    }

    private fun finishFrame(keepRunning: Boolean): Boolean {
        // 回调可能重新启动或删除本帧已遍历的 Tween。压缩时直接统计，否则仅在即将停帧时复查。
        val active = if (needsCompaction) compactDeletedTweens() else keepRunning || hasActiveTween()
        return active || hasPendingTweens() || hasPendingOperations()
    }

    private fun hasActiveTween(): Boolean {
        for (i in tweens.indices) {
            if (tweens[i].active) return true
        }
        return false
    }

    private fun compactDeletedTweens(): Boolean {
        var active = false
        var writeIndex = 0
        var readIndex = 0
        while (readIndex < tweens.size) {
            val tween = tweens[readIndex]
            if (!tween.pendingDeletion) {
                if (tween.active) active = true
                if (writeIndex != readIndex) {
                    tweens[writeIndex] = tween
                }
                writeIndex++
            } else {
                registered.remove(tween)
                tween.pendingDeletion = false
                if (tween.manager === this) {
                    tween.manager = null
                }
            }
            readIndex++
        }
        if (writeIndex == 0) {
            tweens.clear()
        } else if (writeIndex < tweens.size) {
            tweens.subList(writeIndex, tweens.size).clear()
        }
        needsCompaction = false
        return active
    }

    /**
     * 开始运行动画，如果有动画正在执行，则不再执行
     */
    fun runAnimation() {
        mTweenAnimationHandler?.start()
    }

    /**
     * 根据target找任务池里的tween
     */
    fun getTweensForTarget(target: Any): MutableList<Tween> {
        val tweens = mutableListOf<Tween>()
        var index = 0
        while (index < this.tweens.size) {
            val tween = this.tweens[index]
            if (tween.target == target) {
                tweens.add(tween)
            }
            index++
        }
        return tweens
    }

    /**
     * 创建一个跟TweenManager 绑定的Tween
     */
    fun createTween(target: Any): Tween {
        return Tween(target, this)
    }

    //把Tween 添加到 任务池里
    fun addTween(tween: Tween) {
        enqueueOperation {
            tween.pendingDeletion = false
            tween.manager = this
            if (tween !in registered) queueTween(tween)
            if (tween.active) runAnimation()
        }
    }

    // 标记后在帧尾统一压缩，回调内重新加入可取消删除。
    fun removeTween(tween: Tween) {
        enqueueOperation {
            if (pendingFirst === tween || pendingRest?.remove(tween) == true) {
                if (pendingFirst === tween) pendingFirst = null
                tween.commitAnimationMatrix()
                tween.pendingDeletion = false
                if (tween.manager === this) {
                    tween.manager = null
                }
                return@enqueueOperation
            }
            if (tween in registered && !tween.pendingDeletion) {
                tween.commitAnimationMatrix()
                tween.pendingDeletion = true
                if (!needsCompaction) {
                    needsCompaction = true
                    // 可复用 Tween 已停帧时，仍需唤醒一次以释放引用。
                    runAnimation()
                }
            }
        }
    }


    private fun destroyInternal() {
        pendingOperations.clear()
        var index = 0
        while (index < tweens.size) {
            tweens[index].remove()
            index++
        }
        drainPendingTweens { tween ->
            tween.commitAnimationMatrix()
            if (tween.manager === this) tween.manager = null
        }
        if (needsCompaction) compactDeletedTweens()
        registered.clear()
        tweens.clear()
        mTweenAnimationHandler?.destroy()
        mTweenAnimationHandler = null
    }

    fun destroy() {
        if (isMainThread()) {
            destroyInternal()
        } else {
            mTweenAnimationHandler?.postToMain {
                destroyInternal()
            }
        }
    }

}
