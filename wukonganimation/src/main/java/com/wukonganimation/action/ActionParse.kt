package com.wukonganimation.action

import android.view.View
import com.wukonganimation.tween.Easing
import com.wukonganimation.tween.Tween
import com.wukonganimation.tween.TweenManager
import com.wukonganimation.tween.ViewTargets
import com.wukonganimation.tween.targetvalue.TargetValueView

// 外部可修改工厂返回的 ActionData，按播放时的实际内容解析。
internal fun ActionData.propertyAction(): PropertyAction? {
    val kind = PropertyKind.of(type) ?: return null
    return when (kind.id) {
        TargetValueView.X -> PropertyAction(kind, time, easingProperty, x, y)
        TargetValueView.SCALE_X -> PropertyAction(kind, time, easingProperty, scaleX, scaleY)
        TargetValueView.ALPHA -> PropertyAction(kind, time, easingProperty, alpha)
        TargetValueView.ROTATION -> PropertyAction(kind, time, easingProperty, rotation)
        TargetValueView.ROTATION_X -> PropertyAction(kind, time, easingProperty, rotationX)
        TargetValueView.ROTATION_Y -> PropertyAction(kind, time, easingProperty, rotationY)
        else -> null
    }
}

// 每条轴只绑定一次，省略的轴留给其他并行动作。
internal inline fun ActionData.axisTargets(
    currentX: () -> Float,
    currentY: () -> Float
): MutableMap<String, Number> = linkedMapOf<String, Number>().also {
    val action = requireNotNull(propertyAction())
    action.forView({ id -> if (id == action.kind.id) currentX() else currentY() }) { id, value ->
        it[TargetValueView.propertyName(id)] = value
    }
}

// 只展开指定的轴。没有指定单属性终值时，单 View 保持原值，分组忽略该项。
internal inline fun PropertyAction.forProperties(put: (Int, Float) -> Unit) {
    if (kind.secondId == 0 || !first.isNaN()) put(kind.id, first)
    if (!second.isNaN()) put(kind.secondId, second)
}

internal inline fun PropertyAction.forView(read: (Int) -> Float, put: (Int, Float) -> Unit) {
    forProperties { id, value ->
        val end = when {
            value.isNaN() -> read(id)
            kind.relative -> read(id) + value
            else -> value
        }
        put(id, end)
    }
}

class ActionParse private constructor(val component: View, private val group: ViewTargets?) {
    constructor(view: View) : this(view, null)
    internal constructor(targets: ViewTargets) : this(targets.members.first(), targets)

    fun paresFunction(func: () -> ActionData): ActionData = func()

    fun paresTween(animationData: ActionData): Tween = createTween(animationData, false)

    // 在读取相对位移后才注册 Tween。用户自定义的 getter 可能在此期间替换动画。
    private fun buildTween(time: Long, easing: ((Double) -> Double)?, matrix: Boolean): Tween {
        val tween = TweenManager.builderOne(group ?: component).time(time)
        easing?.let { tween.easing(it) }
        if (matrix) tween.useAnimationMatrix(true)
        return tween
    }

    internal fun createTween(data: ActionData, matrix: Boolean): Tween {
        data.propertyAction()?.let { return createTween(it, matrix) }
        if (data.type != ActionData.callFunc) paresExtraAmin(data)
        val tween = buildTween(data.time, data.easingProperty, matrix)
        if (data.type == ActionData.callFunc) {
            data.callback?.let { callback -> tween.on(TweenManager.EVENT_END) { callback() } }
        } else {
            bindExtraAmin(data, tween)
        }
        return tween
    }

    internal fun createTween(data: PropertyAction, matrix: Boolean): Tween {
        if (group == null) {
            val batch = TargetValueView.Batch(component, Integer.bitCount(data.propertyMask()))
            batch.addAction(data)
            return batch.toTween(data)
        }
        val values = ViewTargets.ActionValues()
        values.addAction(data)
        return buildTween(data.time, data.easingProperty, matrix).to(values)
    }

    // 只检查内置属性工厂。自定义工厂和有状态的缓动保持原有的调用顺序与次数。
    internal fun mergeSpawn(children: List<() -> ActionData>, matrix: Boolean): Tween? {
        if (children.size < 2) return null
        val first = children[0] as? PropertyAction ?: return null
        val time = first.time
        val easing = first.easingProperty ?: Easing.linear()
        if (time <= 0 || !Easing.isBuiltIn(easing)) return null
        // 先验证全部分支，再读取 View。回退时不会额外调用自定义 getter。
        var occupied = first.propertyMask()
        for (index in 1 until children.size) {
            val action = children[index] as? PropertyAction ?: return null
            if (action.time != time || (action.easingProperty ?: Easing.linear()) !== easing) return null
            val axes = action.propertyMask()
            if (occupied and axes != 0) return null
            occupied = occupied or axes
        }

        // 无需为每个子动作构造 ActionData，也不需要把单 View 的 Float 装箱进 Map。
        if (group == null) {
            val batch = TargetValueView.Batch(component, Integer.bitCount(occupied))
            for (index in children.indices) {
                batch.addAction(children[index] as PropertyAction)
            }
            return batch.toTween(first)
        }
        val values = ViewTargets.ActionValues()
        for (index in children.indices) {
            values.addAction(children[index] as PropertyAction)
        }
        return buildTween(time, first.easingProperty, matrix).to(values)
    }

    private fun TargetValueView.Batch.toTween(action: PropertyAction): Tween {
        val tween = TweenManager.viewTween(this).time(action.time)
        action.easingProperty?.let { tween.easing(it) }
        return tween
    }

    private fun TargetValueView.Batch.addAction(action: PropertyAction) {
        action.forView({ id -> TargetValueView.read(component, id) }) { id, value -> add(id, value) }
    }

    private fun ViewTargets.ActionValues.addAction(action: PropertyAction) {
        action.forProperties { id, value ->
            if (!value.isNaN()) {
                if (action.kind.relative) {
                    // 相对移动使用平移量，以便不同布局位置的成员共享矩阵。
                    val name = when (id) {
                        TargetValueView.X -> "translationX"
                        TargetValueView.Y -> "translationY"
                        else -> TargetValueView.propertyName(id)
                    }
                    putRelative(name, value)
                } else {
                    this[TargetValueView.propertyName(id)] = value
                }
            }
        }
    }

    fun paresExtraAmin(animationData: ActionData) {}
    fun bindExtraAmin(animationData: ActionData, tween: Tween) {}
}
