package com.wukonganimation.action

import com.wukonganimation.tween.targetvalue.TargetValueView

/**
 * action 动画集合
 */
object Action {

    /**
     * 透明度渐变到指定值
     * @param time 时间毫秒数
     * @param alpha 透明度 0 - 1
     * @param easing 缓动函数  Easing.linear()
     */
    fun fadeTo(
        time: Long,
        alpha: Float,
        easing: ((t: Double) -> Double)? = null
    ): () -> ActionData {
        return PropertyAction(PropertyKind.FADE_TO, time, easing, alpha)
    }

    /**
     * 透明度渐变到指定值
     * @param time 时间毫秒数
     * @param alpha 透明度 0 - 1
     */
    fun fadeTo(
        time: Long,
        alpha: Float
    ): () -> ActionData {
        return fadeTo(time, alpha, null)
    }

    /**
     *  透明度渐入
     * @param time 时间毫秒数
     * @param easing 缓动函数  Easing.linear()
     */
    fun fadeIn(time: Long, easing: ((t: Double) -> Double)? = null): () -> ActionData {
        return PropertyAction(PropertyKind.FADE_IN, time, easing, 1f)
    }

    /**
     *  透明度渐入
     * @param time 时间毫秒数
     */
    fun fadeIn(time: Long): () -> ActionData {
        return fadeIn(time, null)
    }

    /**
     *  透明度渐入
     * @param time 时间毫秒数
     * @param easing 缓动函数  Easing.linear()
     */
    fun fadeOut(time: Long, easing: ((t: Double) -> Double)? = null): () -> ActionData {
        return PropertyAction(PropertyKind.FADE_OUT, time, easing, 0f)
    }

    /**
     *  透明度渐入
     * @param time 时间毫秒数
     */
    fun fadeOut(time: Long): () -> ActionData {
        return fadeOut(time, null)
    }


    /**
     *  移动到目标位置
     * @param time 时间毫秒数
     * @param x x位置
     * @param y y位置
     * @param easing 缓动函数  Easing.linear()
     */
    fun moveTo(
        time: Long,
        x: Float = Float.NaN,
        y: Float = Float.NaN,
        easing: ((t: Double) -> Double)? = null
    ): () -> ActionData {
        return PropertyAction(PropertyKind.MOVE_TO, time, easing, x, y)
    }

    /**
     *  移动到目标位置
     * @param time 时间毫秒数
     * @param x x位置
     * @param y y位置
     */
    fun moveTo(
        time: Long,
        x: Float = Float.NaN,
        y: Float = Float.NaN
    ): () -> ActionData {
        return moveTo(time, x, y, null)
    }


    /**
     *  继续移动多少位置
     * @param time 时间毫秒数
     * @param x x位置
     * @param y y位置
     * @param easing 缓动函数  Easing.linear()
     */
    fun moveBy(
        time: Long,
        x: Float = Float.NaN,
        y: Float = Float.NaN,
        easing: ((t: Double) -> Double)? = null
    ): () -> ActionData {
        return PropertyAction(PropertyKind.MOVE_BY, time, easing, x, y)
    }

    /**
     *  继续移动多少位置
     * @param time 时间毫秒数
     * @param x x位置
     * @param y y位置
     */
    fun moveBy(
        time: Long,
        x: Float = Float.NaN,
        y: Float = Float.NaN
    ): () -> ActionData {
        return moveBy(time, x, y, null)
    }


    /**
     *  缩放到指定大小
     * @param time 时间毫秒数
     * @param x x缩放
     * @param y y缩放
     * @param easing 缓动函数  Easing.linear()
     */
    fun scaleTo(
        time: Long,
        x: Float = Float.NaN,
        y: Float = Float.NaN,
        easing: ((t: Double) -> Double)? = null
    ): () -> ActionData {
        return PropertyAction(PropertyKind.SCALE_TO, time, easing, x, y)
    }

    /**
     *  缩放到指定大小
     * @param time 时间毫秒数
     * @param x x缩放
     * @param y y缩放
     */
    fun scaleTo(
        time: Long,
        x: Float = Float.NaN,
        y: Float = Float.NaN
    ): () -> ActionData {
        return scaleTo(time, x, y, null)
    }


    /**
     *  继续缩放多少大小
     * @param time 时间毫秒数
     * @param x x缩放
     * @param y y缩放
     * @param easing 缓动函数  Easing.linear()
     */
    fun scaleBy(
        time: Long,
        x: Float = Float.NaN,
        y: Float = Float.NaN,
        easing: ((t: Double) -> Double)? = null
    ): () -> ActionData {
        return PropertyAction(PropertyKind.SCALE_BY, time, easing, x, y)
    }

    /**
     *  继续缩放多少大小
     * @param time 时间毫秒数
     * @param x x缩放
     * @param y y缩放
     */
    fun scaleBy(
        time: Long,
        x: Float = Float.NaN,
        y: Float = Float.NaN
    ): () -> ActionData {
        return scaleBy(time, x, y, null)
    }


    /**
     *  旋转到目标角度
     * @param time 时间毫秒数
     * @param rotation 角度 0 - 360
     * @param easing 缓动函数  Easing.linear()
     */
    fun rotateTo(
        time: Long,
        rotation: Float,
        easing: ((t: Double) -> Double)? = null
    ): () -> ActionData {
        return PropertyAction(PropertyKind.ROTATE_TO, time, easing, rotation)
    }


    /**
     *  旋转到目标角度
     * @param time 时间毫秒数
     * @param rotation 角度 0 - 360
     */
    fun rotateTo(
        time: Long,
        rotation: Float
    ): () -> ActionData {
        return rotateTo(time, rotation, null)
    }


    /**
     *  继续旋转多少角度
     * @param time 时间毫秒数
     * @param rotation 角度 0 - 360
     * @param easing 缓动函数  Easing.linear()
     */
    fun rotateBy(
        time: Long,
        rotation: Float,
        easing: ((t: Double) -> Double)? = null
    ): () -> ActionData {
        return PropertyAction(PropertyKind.ROTATE_BY, time, easing, rotation)
    }

    /**
     *  继续旋转多少角度
     * @param time 时间毫秒数
     * @param rotation 角度 0 - 360
     */
    fun rotateBy(
        time: Long,
        rotation: Float
    ): () -> ActionData {
        return rotateBy(time, rotation, null)
    }


    /**
     *  旋转到目标角度
     * @param time 时间毫秒数
     * @param rotation 角度 0 - 360
     * @param easing 缓动函数  Easing.linear()
     */
    fun rotateXTo(
        time: Long,
        rotation: Float,
        easing: ((t: Double) -> Double)? = null
    ): () -> ActionData {
        return PropertyAction(PropertyKind.ROTATE_X_TO, time, easing, rotation)
    }

    /**
     *  旋转到目标角度
     * @param time 时间毫秒数
     * @param rotation 角度 0 - 360
     */
    fun rotateXTo(
        time: Long,
        rotation: Float
    ): () -> ActionData {
        return rotateXTo(time, rotation, null)
    }


    /**
     *  继续旋转多少角度
     * @param time 时间毫秒数
     * @param rotation 角度 0 - 360
     * @param easing 缓动函数  Easing.linear()
     */
    fun rotateXBy(
        time: Long,
        rotation: Float,
        easing: ((t: Double) -> Double)? = null
    ): () -> ActionData {
        return PropertyAction(PropertyKind.ROTATE_X_BY, time, easing, rotation)
    }

    /**
     *  继续旋转多少角度
     * @param time 时间毫秒数
     * @param rotation 角度 0 - 360
     */
    fun rotateXBy(
        time: Long,
        rotation: Float
    ): () -> ActionData {
        return rotateXBy(time, rotation, null)
    }


    /**
     *  旋转到目标角度
     * @param time 时间毫秒数
     * @param rotation 角度 0 - 360
     * @param easing 缓动函数  Easing.linear()
     */
    fun rotateYTo(
        time: Long,
        rotation: Float,
        easing: ((t: Double) -> Double)? = null
    ): () -> ActionData {
        return PropertyAction(PropertyKind.ROTATE_Y_TO, time, easing, rotation)
    }

    /**
     *  旋转到目标角度
     * @param time 时间毫秒数
     * @param rotation 角度 0 - 360
     */
    fun rotateYTo(
        time: Long,
        rotation: Float
    ): () -> ActionData {
        return rotateYTo(time, rotation, null)
    }


    /**
     *  继续旋转多少角度
     * @param time 时间毫秒数
     * @param rotation 角度 0 - 360
     * @param easing 缓动函数  Easing.linear()
     */
    fun rotateYBy(
        time: Long,
        rotation: Float,
        easing: ((t: Double) -> Double)? = null
    ): () -> ActionData {
        return PropertyAction(PropertyKind.ROTATE_Y_BY, time, easing, rotation)
    }


    /**
     *  继续旋转多少角度
     * @param time 时间毫秒数
     * @param rotation 角度 0 - 360
     */
    fun rotateYBy(
        time: Long,
        rotation: Float
    ): () -> ActionData {
        return rotateYBy(time, rotation, null)
    }


    /**
     *  回调
     * @param callback 回调函数
     */
    fun callFunc(
        callback: () -> Unit
    ): () -> ActionData {
        return CallbackAction(callback)
    }

    /**
     *  同步动画
     * @param adArr Action.moveTo()  ...  等等方法
     */
    fun spawn(
        vararg adArr: () -> ActionData
    ): () -> ActionData {
        return {
            val animationData = ActionData()
            animationData.type = ActionData.spawn
            animationData.animationDataArray = adArr.toList()
            animationData
        }
    }

    /**
     *  顺序动画
     * @param adArr Action.moveTo()  ...  等等方法
     */
    fun sequence(
        vararg adArr: () -> ActionData
    ): () -> ActionData {
        return {
            val animationData = ActionData()
            animationData.type = ActionData.sequence
            animationData.animationDataArray = adArr.toList()
            animationData
        }
    }

    /**
     *  等待
     * @param time 时间毫秒
     */
    fun wait(
        time: Long
    ): () -> ActionData {
        return {
            val animationData = ActionData()
            animationData.time = time
            animationData
        }
    }
}

// 工厂已知属性及其相对/绝对语义，单 View 播放时直接使用与 Tween 相同的属性编号。
internal enum class PropertyKind(
    @JvmField val type: String,
    @JvmField val id: Int,
    @JvmField val secondId: Int = 0,
    @JvmField val relative: Boolean = false
) {
    FADE_TO(ActionData.fadeTo, TargetValueView.ALPHA),
    FADE_IN(ActionData.fadeIn, TargetValueView.ALPHA),
    FADE_OUT(ActionData.fadeOut, TargetValueView.ALPHA),
    MOVE_TO(ActionData.moveTo, TargetValueView.X, TargetValueView.Y),
    MOVE_BY(ActionData.moveBy, TargetValueView.X, TargetValueView.Y, relative = true),
    SCALE_TO(ActionData.scaleTo, TargetValueView.SCALE_X, TargetValueView.SCALE_Y),
    SCALE_BY(ActionData.scaleBy, TargetValueView.SCALE_X, TargetValueView.SCALE_Y, relative = true),
    ROTATE_TO(ActionData.rotateTo, TargetValueView.ROTATION),
    ROTATE_BY(ActionData.rotateBy, TargetValueView.ROTATION, relative = true),
    ROTATE_X_TO(ActionData.rotateXTo, TargetValueView.ROTATION_X),
    ROTATE_X_BY(ActionData.rotateXBy, TargetValueView.ROTATION_X, relative = true),
    ROTATE_Y_TO(ActionData.rotateYTo, TargetValueView.ROTATION_Y),
    ROTATE_Y_BY(ActionData.rotateYBy, TargetValueView.ROTATION_Y, relative = true);

    companion object {
        private val all = values()
        fun of(type: String?): PropertyKind? = all.firstOrNull { it.type == type }
    }
}

internal class PropertyAction(
    @JvmField val kind: PropertyKind,
    @JvmField val time: Long,
    @JvmField val easingProperty: ((Double) -> Double)?,
    @JvmField val first: Float,
    @JvmField val second: Float = Float.NaN
) : () -> ActionData {
    val type: String get() = kind.type

    // 两个并行动作可以各写一条轴，但不能同时写入同一个属性。
    fun propertyMask(): Int {
        if (kind.secondId == 0) return 1 shl kind.id
        return (if (first.isNaN()) 0 else 1 shl kind.id) or
            (if (second.isNaN()) 0 else 1 shl kind.secondId)
    }

    override fun invoke() = ActionData().also { data ->
        data.type = type
        data.time = time
        data.easingProperty = easingProperty
        when (type) {
            ActionData.moveTo, ActionData.moveBy -> {
                data.x = first
                data.y = second
            }
            ActionData.scaleTo, ActionData.scaleBy -> {
                data.scaleX = first
                data.scaleY = second
            }
            ActionData.fadeIn, ActionData.fadeOut, ActionData.fadeTo -> data.alpha = first
            ActionData.rotateTo, ActionData.rotateBy -> data.rotation = first
            ActionData.rotateXTo, ActionData.rotateXBy -> data.rotationX = first
            ActionData.rotateYTo, ActionData.rotateYBy -> data.rotationY = first
        }
    }
}

// 链式和 DSL 执行器可直接遍历已有的子动作，公开的工厂调用仍返回全新的描述。
internal class ActionBranch(val type: String, val children: List<() -> ActionData>) : () -> ActionData {
    override fun invoke() = ActionData().also {
        it.type = type
        it.animationDataArray = children
    }
}

internal class CallbackAction(val callback: () -> Unit) : () -> ActionData {
    override fun invoke() = ActionData().also {
        it.type = ActionData.callFunc
        it.callback = callback
    }
}
