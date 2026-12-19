package com.wukonganimation.action.chained

import android.view.View
import com.wukonganimation.action.ActionBranch
import com.wukonganimation.action.ActionData
import com.wukonganimation.action.RunAction
import com.wukonganimation.tween.ViewTargets

class SpawnActionRunBuild private constructor(
    private val component: View,
    private val targets: ViewTargets?,
    private val useAnimationMatrix: Boolean
) : AbstractActionBuild<SpawnActionRunBuild>() {
    override val type: ActionBuildTypeEnum
        get() = ActionBuildTypeEnum.SPAWN

    constructor(view: View) : this(view, null, false)

    @JvmOverloads
    constructor(targets: ViewTargets, useAnimationMatrix: Boolean = false) :
        this(targets.members.first(), targets, useAnimationMatrix)

    fun start(): SpawnActionRunBuild {
        val action = ActionBranch(ActionData.spawn, animationDataArray)
        if (targets == null) RunAction.runAction(component, action)
        else RunAction.runAction(targets, useAnimationMatrix, action)
        return this
    }

    fun stop(): SpawnActionRunBuild {
        if (targets == null) RunAction.stopAction(component) else RunAction.stopAction(targets)
        return this
    }
}
