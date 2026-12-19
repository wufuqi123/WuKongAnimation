package com.wukonganimation.action

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import com.wukonganimation.tween.TweenManager
import com.wukonganimation.tween.ViewTargets
import java.util.IdentityHashMap

/** 主线程上的动作注册表。每个 View 至多归属一个正在播放的 ActionSet。 */
object RunAction {
    private val running = IdentityHashMap<View, ActionSet>()

    fun runAction(view: View, action: () -> ActionData) {
        checkInitialized()
        stopAction(view)
        start(ActionSet(view, action))
    }

    // 仅供单 View 的预建动作使用。重放时重新注册，仍然允许回调替换当前动作。
    internal fun playPrepared(set: ActionSet) {
        checkInitialized()
        stopAction(set.component)
        start(set)
    }

    fun runAction(targets: ViewTargets, action: () -> ActionData) = runAction(targets, false, action)

    fun runAction(targets: ViewTargets, useAnimationMatrix: Boolean, action: () -> ActionData) {
        checkInitialized()
        for (view in targets.members) stopAction(view)
        start(ActionSet(targets, action, useAnimationMatrix))
    }

    private fun checkInitialized() {
        if (!ActionManager.isInit()) {
            throw Error("请先调用 ActionManager.init(application)，否则无法开始执行动画！")
        }
    }

    private inline fun ActionSet.forEachMember(block: (View) -> Unit) {
        val members = targets?.members
        if (members == null) block(component) else for (view in members) block(view)
    }

    private fun start(set: ActionSet) {
        // 自定义工厂也可能启动新动作，此时保留后启动的动作。
        set.forEachMember { if (running.containsKey(it)) return }
        set.forEachMember { running[it] = set }
        set.managed = true
        try {
            set.start()
        } catch (error: Throwable) {
            set.stop()
            throw error
        }
    }

    internal fun unregister(set: ActionSet) {
        set.managed = false
        set.forEachMember { if (running[it] === set) running.remove(it) }
    }

    /** 停止一个组员时，整组一起停止并写回当前变换。 */
    fun stopAction(view: View) {
        running[view]?.stop()
    }

    fun stopAction(targets: ViewTargets) {
        val set = running[targets.members.first()]
        if (set?.targets === targets) set.stop()
    }

    private fun belongsTo(view: View, activity: Activity): Boolean {
        var context: Context = view.context
        while (context is ContextWrapper && context !== activity) {
            val base = context.baseContext ?: return false
            if (context === base) return false
            context = base
        }
        return context === activity
    }

    fun stopAction(activity: Activity) {
        // 停止整组会同时删除多个条目，不在遍历注册表时修改它。
        val sets = HashSet<ActionSet>()
        for ((view, set) in running) {
            if (belongsTo(view, activity)) sets.add(set)
        }
        for (set in sets) set.stop()
    }

    fun isRunning(activity: Activity): Boolean =
        !TweenManager.isPause && running.keys.any { belongsTo(it, activity) }

    fun isRunning(view: View): Boolean = running.containsKey(view)
}

