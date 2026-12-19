package com.wukonganimation.tween

import com.wukonganimation.event.EventEmitter
import com.wukonganimation.tween.targetvalue.TargetValueAbstract
import com.wukonganimation.tween.targetvalue.TargetValueManager
import com.wukonganimation.tween.targetvalue.TargetValueView

class Tween {
    companion object {
        private val DEFAULT_EASING = Easing.linear()
        // VSYNC 周期使用整数纳秒，36 × 16,666,666 ns 会比 600 ms 短 24 ns。
        // 仅在结束边界容许 1 微秒的累计误差，以免多等一帧。
        private const val TIME_EPSILON_MS = 0.001
        private val EMPTY_ACCESSORS = arrayOfNulls<TargetValueAbstract.BoundPropertyAccessor>(0)
        private val EMPTY_FLOAT_ACCESSORS = arrayOfNulls<TargetValueAbstract.FloatBoundPropertyAccessor>(0)
        private val EMPTY_DOUBLES = DoubleArray(0)
        private val EMPTY_FLOATS = FloatArray(0)
        private val EMPTY_FLAGS = BooleanArray(0)
    }

    //要修改的对象
    var target: Any
    var mTargetValueInterface: TargetValueAbstract

    @JvmField
    var manager: TweenManager? = null

    private var eventEmitter: EventEmitter? = null

    // Action 的内部完成通知无需为每个叶子注册 EventEmitter 和参数列表。
    internal var actionEnd: ((Tween) -> Unit)? = null

    private fun notifyEnd() {
        val done = actionEnd
        actionEnd = null
        done?.invoke(this)
        emitEvent(TweenManager.EVENT_END)
    }

    private fun getOrCreateEventEmitter(): EventEmitter {
        val existing = eventEmitter
        if (existing != null) {
            return existing
        }
        val created = EventEmitter()
        eventEmitter = created
        return created
    }

    private fun emitEvent(eventName: String) {
        eventEmitter?.emit(eventName)
    }

    private fun emitEvent(eventName: String, param: Any) {
        eventEmitter?.emit(eventName, param)
    }

    //执行的总时间
    private var countTime: Long = 0

    //是否已激活状态
    @JvmField
    var active: Boolean = false

    //使用的算法
    private var easingProperty: (t: Double) -> Double = DEFAULT_EASING
    private var easingDoubleProperty: Easing.DoubleEasing? = DEFAULT_EASING as? Easing.DoubleEasing
    private var easingFloatProperty: Easing.FloatEasing? = DEFAULT_EASING as? Easing.FloatEasing
    private var useLinearEasingFastPath: Boolean = true

    @JvmField internal var pendingDeletion: Boolean = false

    //执行完一次后  是否从内存内清理出来
    @JvmField
    var expire: Boolean = false

    //重复执行的次数，负数为无线循环
    private var countRepeat: Int = 0

    //是否为循环
    private var loop: Boolean = false

    //等待时间
    private var delayProperty: Long = 0

    //是否为pingPong 效果
    private var pingPongProperty: Boolean = false

    //是否已开启
    private var isStarted: Boolean = false

    /**
     * 是否正在执行
     */
    val isRunning:Boolean get() {
        if(TweenManager.isPause){
            return false
        }
        return !isEnded
    }

    //是否已结束
    @JvmField
    var isEnded: Boolean = false

    //是否调用了 start方法，用来判断restart回调
    private var isUseStartFun: Boolean = false

    //要执行到某个值的参数容器
    private var toData: MutableMap<String, Number>? = null

    //从哪里开始的值，不写从target的原值开始
    private var fromData: MutableMap<String, Number>? = null

    //当前等待时间
    private var currDelayTime: Double = 0.0

    //当前运行的时间
    private var currElapsedTime: Double = 0.0

    //当前重复的次数
    private var currRepeat: Int = 0

    //当前是不是PingPong
    private var currPingPong: Boolean = false

    //扩展的Tween，当前的Tween执行完成后会立刻执行此扩展的Tween
    private var chainTween: Tween? = null

    private var _updateDeltaOffsetFun: ((t: Double) -> Double)? = null

    private var viewBatch: TargetValueView.Batch? = null
    private var groupBatch: ViewTargets.Batch? = null
    private var useSharedMatrix = false
    private var propertyStateCount = 0
    private var propertyAccessors = EMPTY_ACCESSORS
    private var propertyFloatAccessors = EMPTY_FLOAT_ACCESSORS
    private var propertyBeginValues = EMPTY_DOUBLES
    private var propertyChangeValues = EMPTY_DOUBLES
    private var propertyBeginFloatValues = EMPTY_FLOATS
    private var propertyChangeFloatValues = EMPTY_FLOATS
    private var propertyUseFloatPath = EMPTY_FLAGS
    private var propertyFloatStateCount = 0
    private var propertyDoubleStateCount = 0

    private fun ensurePropertyStateCapacity(requiredSize: Int) {
        if (propertyAccessors.size >= requiredSize) {
            return
        }
        val newSize = maxOf(requiredSize, propertyAccessors.size * 2)
        propertyAccessors = propertyAccessors.copyOf(newSize)
        propertyFloatAccessors = propertyFloatAccessors.copyOf(newSize)
        propertyBeginValues = propertyBeginValues.copyOf(newSize)
        propertyChangeValues = propertyChangeValues.copyOf(newSize)
        propertyBeginFloatValues = propertyBeginFloatValues.copyOf(newSize)
        propertyChangeFloatValues = propertyChangeFloatValues.copyOf(newSize)
        propertyUseFloatPath = propertyUseFloatPath.copyOf(newSize)
    }

    private fun clearPropertyTweenStates() {
        viewBatch = null
        commitAnimationMatrix()
        groupBatch = null
        var index = 0
        while (index < propertyStateCount) {
            propertyAccessors[index] = null
            propertyFloatAccessors[index] = null
            propertyUseFloatPath[index] = false
            index++
        }
        propertyStateCount = 0
        propertyFloatStateCount = 0
        propertyDoubleStateCount = 0
    }

    constructor(target: Any, manager: TweenManager? = null) {
        this.target = target
        mTargetValueInterface = TargetValueManager.createTargetValue(target)
        if (manager != null) this.addTo(manager)
    }


    //把当前Tween对象添加到  TweenManager 队列里去
    private fun addTo(manager: TweenManager): Tween {
        this.manager = manager
        this.manager?.addTween(this)
        return this
    }

    private fun startChainedTween() {
        val nextTween = chainTween ?: return
        val currentManager = manager
        if (currentManager != null && nextTween.manager !== currentManager) {
            nextTween.addTo(currentManager)
        }
        nextTween.start()
    }

    /**
     * 设置执行的总时间
     * @param time
     */
    fun time(time: Long): Tween {
        this.countTime = time
        return this
    }

    /**
     * 设置使用的算法
     * @param easingProperty
     */
    fun easing(easingProperty: (t: Double) -> Double): Tween {
        this.easingProperty = easingProperty
        this.easingDoubleProperty = easingProperty as? Easing.DoubleEasing
        this.easingFloatProperty = easingProperty as? Easing.FloatEasing
        this.useLinearEasingFastPath = easingProperty === DEFAULT_EASING
        return this
    }

    /**
     * 设置pingPong
     * @param pingPong
     */
    fun pingPong(pingPong: Boolean): Tween {
        this.pingPongProperty = pingPong
        return this
    }

    /**
     * 设置等待时间
     * @param delay
     */
    fun delay(delay: Long): Tween {
        this.delayProperty = delay
        return this
    }

    /**
     * 负数 无线循环
     * @param repeat
     */
    fun repeat(repeat: Int): Tween {
        this.loop = repeat < 0
        this.countRepeat = repeat
        return this
    }

    /**
     * 扩展Tween，当前Tween执行完成之后会执行此扩展的Tween
     * @param tween
     */
    fun chain(tween: Tween): Tween {
        this.chainTween = tween
        return this
    }

    /**
     * 开始动画
     */
    fun start(): Tween {
        if (enqueueOnManagerThread { start() }) {
            return this
        }
        if (this.active) {
            return this
        }
        this.active = true
        this.isEnded = false
        this.isUseStartFun = true
        if (this.delayProperty <= 0 && this.countTime <= 0) {
            this.setAllVal()
        }
        this.manager?.runAnimation()
        return this
    }

    /**
     * 结束动画
     */
    fun stop(): Tween {
        if (enqueueOnManagerThread { stop() }) {
            return this
        }
        // 零时长动画在写入最后一帧前已标记为 inactive，setter 中的 stop 仍应中断写入。
        val wasActive = active
        active = false
        viewBatch?.interrupt()
        groupBatch?.interrupt()
        if (!wasActive) return this
        emitEvent(TweenManager.EVENT_STOP)
        return this
    }

    /**
     * 允许 [ViewTargets] 在 Android 10 及以上共享二维变换矩阵，默认关闭。
     * 播放时由本组独占变换，普通 View 属性在停止或结束时才同步。条件不符时自动回退。
     */
    fun useAnimationMatrix(enabled: Boolean): Tween {
        if (enqueueOnManagerThread { useAnimationMatrix(enabled) }) return this
        useSharedMatrix = enabled
        if (!enabled) commitAnimationMatrix()
        return this
    }

    internal fun commitAnimationMatrix() {
        groupBatch?.commitMatrix()
    }

    // 内置单 View 动作已按声明顺序绑定数值，只在调用通用 API 时补回两张属性表。
    internal fun toViewBatch(batch: TargetValueView.Batch): Tween {
        viewBatch = batch
        return this
    }

    private fun unpackViewBatch() {
        if (toData != null) return
        val batch = viewBatch ?: return
        val to = LinkedHashMap<String, Number>()
        val from = LinkedHashMap<String, Number>()
        batch.unpack(to, from)
        toData = to
        fromData = from
    }

    /**
     * 设置最终的值
     * @param data
     */
    fun to(data: MutableMap<String, Number>): Tween {
        // 分组仅支持直接读写的 View 属性，在配置时报告错误，避免在 VSYNC 回调中才失败。
        if (mTargetValueInterface is ViewTargets.Adapter) {
            for (name in data.keys) TargetValueView.requirePropertyId(name)
        }
        unpackViewBatch()
        this.toData = data
        clearPropertyTweenStates()
        return this
    }

    /**
     * 设置最开始的值
     * @param data
     */
    fun from(data: MutableMap<String, Number>): Tween {
        unpackViewBatch()
        this.fromData = data
        clearPropertyTweenStates()
        return this
    }

    /**
     * 从任务队列里删除
     */
    fun remove(): Tween {
        if (enqueueOnManagerThread { remove() }) {
            return this
        }
        if (this.manager == null) {
            if (useSharedMatrix && groupBatch != null) stop()
            return this
        }
        stop()
        this.manager?.removeTween(this)
        actionEnd = null
        mTargetValueInterface.clear()
        offAll()
        return this
    }

    /**
     * 设置为true则会从内存中清理出来，默认为false
     * Tween会只执行一次
     * @param expire
     */
    fun setExpire(expire: Boolean): Tween {
        this.expire = expire
        return this
    }

    /**
     * 为指定事件注册一个监听器，接受一个字符串 event 和一个回调函数。
     * 请注意  调用2次一样的listener  会触发2次
     * @param eventName 事件名
     * @param listener 事件触发回调
     */
    fun on(eventName: String, listener: (param: MutableList<Any>) -> Unit): Tween {
        if (enqueueOnManagerThread { on(eventName, listener) }) {
            return this
        }
        getOrCreateEventEmitter().on(eventName, listener)
        return this
    }

    /**
     * 为指定事件注册一个单次监听器，即 监听器最多只会触发一次，触发后立刻解除该监听器。
     * 请注意  调用2次一样的listener  会触发2次
     * @param eventName 事件名
     * @param listener 事件触发回调
     */
    fun once(eventName: String, listener: (param: MutableList<Any>) -> Unit): Tween {
        if (enqueueOnManagerThread { once(eventName, listener) }) {
            return this
        }
        getOrCreateEventEmitter().once(eventName, listener)
        return this
    }

    /**
     * 取消一个事件,当前事件下的一个对应事件
     * @param eventName 事件名
     * @param listener 事件触发回调
     */
    fun off(eventName: String, listener: (param: MutableList<Any>) -> Unit): Tween {
        if (enqueueOnManagerThread { off(eventName, listener) }) {
            return this
        }
        eventEmitter?.off(eventName, listener)
        return this
    }

    /**
     * 取消一个事件,当前事件下的全部事件
     * @param eventName 事件名
     */
    fun off(eventName: String): Tween {
        if (enqueueOnManagerThread { off(eventName) }) {
            return this
        }
        eventEmitter?.off(eventName)
        return this
    }

    /**
     * 取消全部事件
     */
    fun offAll(): Tween {
        if (enqueueOnManagerThread { offAll() }) {
            return this
        }
        eventEmitter?.offAll()
        eventEmitter = null
        return this
    }


    /**
     * 把Tween清空到初始化的地步，如果没有重新设置参数，start无法开启
     */
    fun clear(): Tween {
        actionEnd = null
        countTime = 0
        active = false
        useSharedMatrix = false
        easing(DEFAULT_EASING)
        expire = false
        countRepeat = 0
        loop = false
        delayProperty = 0
        pingPongProperty = false
        isStarted = false
        isEnded = false
        pendingDeletion = false
        toData?.clear()
        fromData?.clear()
        clearPropertyTweenStates()
        currDelayTime = 0.0
        currElapsedTime = 0.0
        currRepeat = 0
        currPingPong = false
        chainTween = null
        return this
    }

    /**
     * 重置Tween，保留参数可以重新执行动画
     */
    fun reset(): Tween {
        commitAnimationMatrix()
        unpackViewBatch()
        currElapsedTime = 0.0
        currRepeat = 0
        currDelayTime = 0.0
        isStarted = false
        isEnded = false
        if (pingPongProperty && currPingPong) {
            reverseDirection()
        }
        return this
    }

    private fun reverseDirection() {
        currPingPong = !currPingPong
        // 每个 View 的起点可能不同，反向时复用整组起点，不能交换两张标量表。
        if (groupBatch != null) return
        unpackViewBatch()
        val previousTarget = toData
        toData = fromData
        fromData = previousTarget
        rebuildPropertyTweenStates()
    }

    //设置参数
    private fun apply(time: Double, ended: Boolean = true) {
        if (viewBatch == null && groupBatch == null && propertyStateCount == 0) {
            return
        }
        val progress = this.currElapsedTime / time
        if (propertyDoubleStateCount == 0) {
            val progressFloat = progress.toFloat()
            val easedProgressFloat = when {
                useLinearEasingFastPath -> progressFloat
                easingFloatProperty != null -> easingFloatProperty!!.applyFloat(progressFloat)
                easingDoubleProperty != null -> easingDoubleProperty!!.apply(progress).toFloat()
                else -> this.easingProperty(progress).toFloat()
            }
            viewBatch?.let {
                it.apply(easedProgressFloat)
                return
            }
            groupBatch?.let {
                val finishing = ended && (!pingPongProperty || currPingPong) && !loop && currRepeat >= countRepeat
                val value = if (currPingPong) 1f - easedProgressFloat else easedProgressFloat
                it.apply(value, useSharedMatrix && active && !pendingDeletion && !finishing)
                return
            }
            var index = 0
            while (index < propertyStateCount) {
                propertyFloatAccessors[index]!!.setFloat(
                    propertyBeginFloatValues[index] + propertyChangeFloatValues[index] * easedProgressFloat
                )
                index++
            }
            return
        }

        val easedProgress = when {
            useLinearEasingFastPath -> progress
            easingDoubleProperty != null -> easingDoubleProperty!!.apply(progress)
            else -> this.easingProperty(progress)
        }
        if (propertyFloatStateCount == 0) {
            var index = 0
            while (index < propertyStateCount) {
                propertyAccessors[index]!!.set(
                    propertyBeginValues[index] + propertyChangeValues[index] * easedProgress
                )
                index++
            }
            return
        }

        val easedProgressFloat = when {
            useLinearEasingFastPath -> progress.toFloat()
            easingFloatProperty != null -> easingFloatProperty!!.applyFloat(progress.toFloat())
            else -> easedProgress.toFloat()
        }
        var index = 0
        while (index < propertyStateCount) {
            if (propertyUseFloatPath[index]) {
                propertyFloatAccessors[index]!!.setFloat(
                    propertyBeginFloatValues[index] + propertyChangeFloatValues[index] * easedProgressFloat
                )
            } else {
                propertyAccessors[index]!!.set(
                    propertyBeginValues[index] + propertyChangeValues[index] * easedProgress
                )
            }
            index++
        }
    }

    //直接设置全部值
    fun setAllVal() {
        if (!isStarted) {
            rebuildPropertyTweenStates()
            isStarted = true
            emitEvent(TweenManager.EVENT_START)
        } else {
            if (isUseStartFun) {
                emitEvent(TweenManager.EVENT_RESTART)
            }
        }
        isUseStartFun = false
        emitEvent(TweenManager.EVENT_UPDATE, 0)
        if (pingPongProperty) {
            emitEvent(TweenManager.EVENT_PINGPONG)
            emitEvent(TweenManager.EVENT_UPDATE, 0)
        }
        isEnded = true
        active = false
        if (!pingPongProperty) {
            currElapsedTime = 1.0
            this.apply(1.0)
            startChainedTween()
        } else {
            commitAnimationMatrix()
        }
        notifyEnd()
    }


    fun setUpdateDeltaOffsetFun(updateDeltaOffsetFun: (t: Double) -> Double): Tween {
        this._updateDeltaOffsetFun = updateDeltaOffsetFun
        return this
    }


    fun update(_deltaMS: Double) {
        if (!active) return
        var deltaMS = _deltaMS
        if (countTime > 0) {
            _updateDeltaOffsetFun?.let { deltaMS += it(deltaMS) }
        }
        if (delayProperty > currDelayTime) {
            currDelayTime += deltaMS
            if (currDelayTime < delayProperty - TIME_EPSILON_MS) return
            // 跨过延迟边界时，剩余时间仍属于当前帧。
            deltaMS = (currDelayTime - delayProperty).coerceAtLeast(0.0)
            currDelayTime = delayProperty.toDouble()
        }
        if (countTime <= 0) {
            setAllVal()
            return
        }

        if (!this.isStarted) {
            this.rebuildPropertyTweenStates()
            this.isStarted = true
            emitEvent(TweenManager.EVENT_START)
        } else {
            if (this.isUseStartFun) {
                emitEvent(TweenManager.EVENT_RESTART)
            }
        }
        this.isUseStartFun = false
        val time = if (this.pingPongProperty) countTime / 2.0 else countTime.toDouble()
        if (time > this.currElapsedTime) {
            val t = this.currElapsedTime + deltaMS
            val ended = t >= time - TIME_EPSILON_MS

            this.currElapsedTime = if (ended) time else t
            val batch = viewBatch
            if (batch != null && useLinearEasingFastPath) {
                batch.apply((currElapsedTime / time).toFloat())
            } else {
                apply(time, ended)
            }

            eventEmitter?.emitDouble(
                TweenManager.EVENT_UPDATE,
                if (currPingPong) time + currElapsedTime else currElapsedTime
            )

            if (ended) {
                if (this.pingPongProperty && !this.currPingPong) {
                    reverseDirection()
                    emitEvent(TweenManager.EVENT_PINGPONG)
                    this.currElapsedTime = 0.0
                    return
                }

                if (this.loop || this.countRepeat > this.currRepeat) {
                    this.currRepeat++
                    emitEvent(TweenManager.EVENT_ERPEAT, this.currRepeat)
                    this.currElapsedTime = 0.0

                    if (currPingPong) reverseDirection()
                    return
                }

                this.isEnded = true
                this.active = false
                commitAnimationMatrix()
                this.currElapsedTime = 0.0
                if (currPingPong) reverseDirection()
                notifyEnd()
                startChainedTween()
            }
            return
        }
    }

    private fun rebuildPropertyTweenStates() {
        // 与普通 Tween 一样，reset() 保留首次捕获的起点，to/from/clear 会使绑定失效。
        if (groupBatch != null) return
        val adapter = mTargetValueInterface
        val batch = viewBatch
        if (batch != null && toData == null) {
            if (adapter is TargetValueView && adapter.targets(batch.view)) {
                batch.captureStarts()
                return
            }
            // 用户注册的属性适配器优先于内置的 View 写入路径。
            unpackViewBatch()
        }
        clearPropertyTweenStates()
        val toData = this.toData ?: return
        if (toData.isEmpty()) return
        val fromData = this.fromData ?: LinkedHashMap<String, Number>().also { this.fromData = it }
        if (adapter is ViewTargets.Adapter) {
            groupBatch = adapter.bindBatch(toData, fromData)
            return
        }
        viewBatch = (adapter as? TargetValueView)?.bindBatch(toData, fromData)
        if (viewBatch != null) return

        ensurePropertyStateCapacity(toData.size)
        for ((fieldName, toValue) in toData) {
            val beginNumber = fromData.getOrPut(fieldName) {
                mTargetValueInterface.getTargetValue(fieldName, toValue.toDouble())
            }
            val accessor = mTargetValueInterface.bindProperty(fieldName)
            val index = propertyStateCount
            propertyAccessors[index] = accessor
            val floatAccessor = accessor as? TargetValueAbstract.FloatBoundPropertyAccessor
            propertyFloatAccessors[index] = floatAccessor
            val useFloatPath = floatAccessor != null
            propertyUseFloatPath[index] = useFloatPath
            if (useFloatPath) {
                propertyFloatStateCount++
            } else {
                propertyDoubleStateCount++
            }

            val beginDouble = beginNumber.toDouble()
            propertyBeginValues[index] = beginDouble
            propertyChangeValues[index] = toValue.toDouble() - beginDouble

            val beginFloat = beginNumber.toFloat()
            propertyBeginFloatValues[index] = beginFloat
            propertyChangeFloatValues[index] = toValue.toFloat() - beginFloat
            propertyStateCount++
        }
    }

    private inline fun enqueueOnManagerThread(crossinline action: () -> Unit): Boolean {
        val currentManager = this.manager ?: return false
        if (currentManager.isMainThread()) {
            return false
        }
        currentManager.enqueueOperation { action() }
        return true
    }
}
