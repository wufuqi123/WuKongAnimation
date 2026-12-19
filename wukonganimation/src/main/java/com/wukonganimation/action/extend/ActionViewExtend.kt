package com.wukonganimation.action.extend

import android.app.Activity
import android.view.View
import com.wukonganimation.action.ActionData
import com.wukonganimation.action.RunAction
import com.wukonganimation.action.chained.SequenceActionRunBuild
import com.wukonganimation.action.chained.SpawnActionRunBuild
import com.wukonganimation.tween.ViewTargets

/**
 * 运行动画
 * @param action Action.fadeIn(500) 等action 动画
 */
fun View.runAction(action: () -> ActionData) {
    RunAction.runAction(this, action)
}

/**
 * 是否正在执行动画，检测单个view
 */
fun View.isRunningAction():Boolean {
    return RunAction.isRunning(this)
}

/**
 * 是否正在执行动画,检测整个activity
 */
fun Activity.isRunningAction():Boolean {
    return RunAction.isRunning(this)
}


/**
 * 创建一个链式的action动画
 * 返回的是顺序执行动画的action
 */
fun View.createAction() : SequenceActionRunBuild {
    return SequenceActionRunBuild(this)
}

/**
 * 创建一个链式的action动画
 * 返回的是顺序执行动画的action
 */
fun View.createSequenceAction() : SequenceActionRunBuild {
    return createAction()
}

/**
 * 创建一个链式的action动画
 * 返回的是同步执行动画的action
 */
fun View.createSpawnAction() : SpawnActionRunBuild {
    return SpawnActionRunBuild(this)
}

/**
 * 停止动作
 */
fun View.stopAction() {
    RunAction.stopAction(this)
}

fun View.stopWukong() {
    RunAction.stopAction(this)
}

/** 为一组非空的 View 构建一条时间线。组员共享回调和停止操作。 */
@JvmOverloads
fun Collection<View>.createAction(useAnimationMatrix: Boolean = false): SequenceActionRunBuild =
    SequenceActionRunBuild(ViewTargets(this), useAnimationMatrix)

@JvmOverloads
fun Collection<View>.createSequenceAction(useAnimationMatrix: Boolean = false): SequenceActionRunBuild =
    createAction(useAnimationMatrix)

@JvmOverloads
fun Collection<View>.createSpawnAction(useAnimationMatrix: Boolean = false): SpawnActionRunBuild =
    SpawnActionRunBuild(ViewTargets(this), useAnimationMatrix)

fun Collection<View>.runAction(action: () -> ActionData) {
    RunAction.runAction(ViewTargets(this), action)
}

fun Collection<View>.runAction(useAnimationMatrix: Boolean, action: () -> ActionData) {
    RunAction.runAction(ViewTargets(this), useAnimationMatrix, action)
}
