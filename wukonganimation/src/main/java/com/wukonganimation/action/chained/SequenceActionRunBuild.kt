package com.wukonganimation.action.chained

import android.view.View
import com.wukonganimation.action.ActionBranch
import com.wukonganimation.action.ActionData
import com.wukonganimation.action.RunAction
import com.wukonganimation.tween.ViewTargets

class SequenceActionRunBuild private constructor(
    private val component: View,
    private val targets: ViewTargets?,
    private val useAnimationMatrix: Boolean
) : AbstractActionBuild<SequenceActionRunBuild>() {
    override val type: ActionBuildTypeEnum
        get() = ActionBuildTypeEnum.SEQUENCE

    constructor(view: View) : this(view, null, false)

    @JvmOverloads
    constructor(targets: ViewTargets, useAnimationMatrix: Boolean = false) :
        this(targets.members.first(), targets, useAnimationMatrix)

    fun start(): SequenceActionRunBuild {
        val action = ActionBranch(ActionData.sequence, animationDataArray)
        if (targets == null) RunAction.runAction(component, action)
        else RunAction.runAction(targets, useAnimationMatrix, action)
        return this
    }

    fun stop(): SequenceActionRunBuild {
        if (targets == null) RunAction.stopAction(component) else RunAction.stopAction(targets)
        return this
    }
}
