package com.wukonganimation.action

import android.util.Log
import android.view.View
import com.wukonganimation.event.EventEmitter
import com.wukonganimation.tween.Tween
import com.wukonganimation.tween.ViewTargets

/** 一个 View 或一组 View 的动作树。只有根节点完成才发出一次结束事件。 */
class ActionSet private constructor(
    val component: View,
    internal val targets: ViewTargets?,
    private val useAnimationMatrix: Boolean,
    func: () -> ActionData
) : EventEmitter() {
    companion object {
        const val EVENT_START = "start"
        const val EVENT_END = "end"
    }

    constructor(view: View, func: () -> ActionData) : this(view, null, false, func)

    @JvmOverloads
    constructor(targets: ViewTargets, func: () -> ActionData, useAnimationMatrix: Boolean = false) :
        this(targets.members.first(), targets, useAnimationMatrix, func)

    val TAG = this::class.java.name
    // 内置 builder 已经持有子动作列表。仅当外部访问可变的根节点时才构造它。
    private var builtIn = func.takeIf { it is ActionBranch || it is PropertyAction }
    private var root = if (builtIn == null) func() else null
    var mStartActionData: ActionData
        get() = root ?: requireNotNull(builtIn).invoke().also { mStartActionData = it }
        set(value) {
            builtIn = null
            root = value
        }
    var mAnimationParse = if (targets == null) ActionParse(component) else ActionParse(targets)
    var mIsStart = false
    // 顺序动作和合并后的并行动作只有一个活动 Tween。出现第二个或外部访问时再展开。
    private var singleTween: Tween? = null
    private var runningList: MutableList<Tween>? = null
    val mRunTweenList: MutableList<Tween>
        get() = runningList ?: ArrayList<Tween>(2).also { list ->
            singleTween?.let { list.add(it) }
            singleTween = null
            runningList = list
        }
    internal var managed = false
    private var generation = 0
    private var pendingRoots = 0

    fun start() {
        if (mIsStart) {
            Log.w(TAG, "当前动画集合正在运行中")
            return
        }
        mIsStart = true
        val run = ++generation
        pendingRoots = 1
        emit(EVENT_START)
        if (!current(run)) return
        val built = builtIn
        when (built) {
            is ActionBranch -> runBranch(built.type, built.children, run, useAnimationMatrix, null)
            null -> runNode(mStartActionData, run, useAnimationMatrix, null)
            else -> runChild(built, run, useAnimationMatrix, null)
        }
    }

    fun stop() {
        mIsStart = false
        generation++
        if (managed) RunAction.unregister(this)
        // 先移出再调用 stop，避免 STOP 监听器重启动作时误删新一轮的 Tween。
        val list = runningList
        if (list == null) {
            val running = singleTween
            singleTween = null
            running?.stop()?.remove()
            return
        }
        when (list.size) {
            0 -> return
            1 -> list.removeAt(0).stop().remove()
            else -> {
                val previous = list.toTypedArray()
                list.clear()
                for (tween in previous) tween.stop().remove()
            }
        }
    }

    private fun current(run: Int) = mIsStart && generation == run

    private fun complete(run: Int, next: (() -> Unit)?) {
        if (!current(run)) return
        if (next != null) {
            next()
        } else if (--pendingRoots == 0) {
            mIsStart = false
            if (managed) RunAction.unregister(this)
            emit(EVENT_END)
        }
    }

    private fun runChild(child: () -> ActionData, run: Int, matrix: Boolean, next: (() -> Unit)?) {
        if (!current(run)) return
        when (child) {
            is PropertyAction -> play(mAnimationParse.createTween(child, matrix), run, next)
            is ActionBranch -> runBranch(child.type, child.children, run, matrix, next)
            is CallbackAction -> {
                child.callback()
                complete(run, next)
            }
            else -> runNode(child(), run, matrix, next)
        }
    }

    private fun runBranch(
        type: String?, children: List<() -> ActionData>?, run: Int, matrix: Boolean, next: (() -> Unit)?
    ) {
        when {
            children.isNullOrEmpty() -> complete(run, next)
            type == ActionData.sequence -> runSequence(children, 0, run, matrix, next)
            children.size == 1 -> runChild(children[0], run, matrix, next)
            else -> runSpawn(children, run, matrix, next)
        }
    }

    private fun runNode(data: ActionData, run: Int, matrix: Boolean, next: (() -> Unit)?) {
        if (!current(run)) return
        when (data.type) {
            ActionData.spawn, ActionData.sequence ->
                runBranch(data.type, data.animationDataArray, run, matrix, next)
            ActionData.callFunc -> {
                data.callback?.invoke()
                complete(run, next)
            }
            else -> play(mAnimationParse.createTween(data, matrix), run, next, data.animationDataArray?.firstOrNull())
        }
    }

    private fun play(tween: Tween, run: Int, next: (() -> Unit)?, extra: (() -> ActionData)? = null) {
        playUntilEnd(tween, run) {
            // 自定义叶子可以挂载额外动作。先推进原序列，再并行开始挂载项。
            if (extra != null) pendingRoots++
            complete(run, next)
            if (extra != null && current(run)) runNode(extra(), run, false, null)
        }
    }

    // 将顺序动作的下一步直接放进 Tween 的结束通知，省去中转回调。
    private inline fun playUntilEnd(tween: Tween, run: Int, crossinline onEnd: () -> Unit) {
        if (!current(run)) {
            tween.remove()
            return
        }
        tween.actionEnd = { ended ->
            if (singleTween === ended) singleTween = null else runningList?.remove(ended)
            if (current(run)) onEnd()
        }
        if (singleTween == null && runningList == null) singleTween = tween else mRunTweenList.add(tween)
        tween.start()
    }

    private fun runSpawn(
        children: List<() -> ActionData>, run: Int, matrix: Boolean, next: (() -> Unit)?
    ) {
        val merged = mAnimationParse.mergeSpawn(children, matrix)
        if (merged != null) {
            play(merged, run, next)
            return
        }

        runParallel(children, run, next)
    }

    private fun runParallel(children: List<() -> ActionData>, run: Int, next: (() -> Unit)?) {
        // 独立分支不能同时占用一个 View 的 animationMatrix。
        var remaining = children.size
        val branchDone: () -> Unit = {
            if (--remaining == 0) complete(run, next)
        }
        for (i in children.indices) {
            if (!current(run)) return
            runChild(children[i], run, false, branchDone)
        }
    }

    private fun runSequence(
        children: List<() -> ActionData>, index: Int, run: Int, matrix: Boolean, next: (() -> Unit)?
    ) {
        // 连续的同步回调无需递归或创建后续闭包。每次重新检查长度，允许动态追加。
        var cursor = index
        while (cursor < children.size) {
            val child = children[cursor]
            if (child !is CallbackAction) {
                val following = cursor + 1
                val tween = when {
                    child is PropertyAction -> mAnimationParse.createTween(child, matrix)
                    child is ActionBranch && child.type == ActionData.spawn ->
                        mAnimationParse.mergeSpawn(child.children, matrix)
                    else -> null
                }
                if (tween != null) {
                    playUntilEnd(tween, run) { runSequence(children, following, run, matrix, next) }
                } else if (child is ActionBranch && child.type == ActionData.spawn && child.children.size > 1) {
                    runParallel(child.children, run) { runSequence(children, following, run, matrix, next) }
                } else {
                    runChild(child, run, matrix) { runSequence(children, following, run, matrix, next) }
                }
                return
            }
            child.callback()
            if (!current(run)) return
            cursor++
        }
        complete(run, next)
    }
}
