package com.wukonganimation.tween

import android.os.Build
import android.view.View
import com.wukonganimation.tween.targetvalue.TargetValueAbstract
import com.wukonganimation.tween.targetvalue.TargetValueView

/**
 * 一组一起播放的 View，共用 Tween 的时长、缓动、终值和事件。
 * 构造时复制成员列表，首次更新时才读取各 View 的起点。
 */
class ViewTargets(views: Collection<View>) {
    internal val members = views.toTypedArray()

    // 只有相对动作需要额外标记，普通 Tween 的 to 仍表示统一终值。
    internal class ActionValues : LinkedHashMap<String, Number>() {
        private var relativeAxes = 0

        fun putRelative(name: String, delta: Float) {
            relativeAxes = relativeAxes or (1 shl TargetValueView.requirePropertyId(name))
            put(name, delta)
        }

        fun isRelative(id: Int) = relativeAxes and (1 shl id) != 0
    }

    init {
        require(members.isNotEmpty()) { "ViewTargets requires at least one View" }
    }

    internal class Adapter(targets: ViewTargets) : TargetValueAbstract() {
        private val views = targets.members

        override fun setTargetValue(fieldName: String, value: Double) {
            val id = TargetValueView.requirePropertyId(fieldName)
            TargetValueView.writeAll(views, id, value.toFloat())
        }

        override fun getTargetValue(fieldName: String, toValue: Double): Number {
            val id = TargetValueView.requirePropertyId(fieldName)
            val value = TargetValueView.read(views[0], id)
            for (index in 1 until views.size) {
                require(TargetValueView.read(views[index], id) == value) {
                    "ViewTargets has different values for $fieldName"
                }
            }
            return value
        }

        fun bindBatch(to: Map<String, Number>, from: Map<String, Number>): Batch {
            val properties = ArrayList<Property>(to.size)
            for ((name, end) in to) {
                val id = TargetValueView.requirePropertyId(name)
                val explicit = from[name]?.toFloat()
                val first = explicit ?: TargetValueView.read(views[0], id)
                // 同一起点只保存一个值，遇到不同起点时才为该属性分配数组。
                var starts: FloatArray? = null
                if (explicit == null) {
                    for (index in 1 until views.size) {
                        val value = TargetValueView.read(views[index], id)
                        if (value != first) {
                            if (starts == null) starts = FloatArray(views.size) { first }
                            starts[index] = value
                        }
                    }
                }
                val relative = to is ActionValues && to.isRelative(id)
                properties.add(Property(name, id, first, starts, end.toFloat(), relative))
            }
            return Batch(views, properties)
        }
    }

    internal class Property(
        val name: String,
        val id: Int,
        val start: Float,
        val starts: FloatArray?,
        val end: Float,
        private val relative: Boolean
    ) {
        fun value(progress: Float, origin: Float = start): Float =
            when {
                relative -> origin + end * progress
                progress == 1f -> end
                else -> origin + (end - origin) * progress
            }

        private fun isConstant(origin: Float) = if (relative) end == 0f else origin == end

        fun apply(views: Array<View>, progress: Float, repeated: Boolean, batch: Batch) {
            if (starts == null) {
                val value = value(progress)
                if (!repeated && !isConstant(start)) {
                    TargetValueView.writeAll(views, id, value) {
                        if (batch.interrupted) return
                    }
                    return
                }
                for (view in views) {
                    if (TargetValueView.read(view, id) == value) continue
                    TargetValueView.write(view, id, value)
                    if (batch.interrupted) return
                }
            } else {
                for (i in views.indices) {
                    val value = value(progress, starts[i])
                    val view = views[i]
                    if ((repeated || isConstant(starts[i])) && TargetValueView.read(view, id) == value) continue
                    TargetValueView.write(view, id, value)
                    if (batch.interrupted) return
                }
            }
        }
    }

    internal class Batch(private val views: Array<View>, private val properties: List<Property>) {
        private var lastProgress = 0f
        private var matrix: SharedViewMatrix? = null
        private var matrixUnavailable = false
        var interrupted = false
            private set

        // 某个成员的 setter 可能停止整组，并立即给后面的成员启动新动作。
        fun interrupt() {
            commitMatrix()
            interrupted = true
        }

        fun apply(progress: Float, useMatrix: Boolean) {
            interrupted = false
            val repeated = lastProgress == progress
            if (useMatrix && !matrixUnavailable && progress.isFinite() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val shared = matrix ?: SharedViewMatrix.create(views, properties)
                if (shared != null && shared.apply(progress, repeated, firstFrame = matrix == null)) {
                    matrix = shared
                    lastProgress = progress
                    shared.alpha?.apply(views, progress, repeated, this)
                    return
                }
                // 不能共享时沿用同一组起点，不在每帧重复尝试绑定。
                matrixUnavailable = true
            }
            matrix?.release()
            matrix = null
            for (index in properties.indices) {
                properties[index].apply(views, progress, repeated, this)
                if (interrupted) return
            }
            lastProgress = progress
        }

        fun commitMatrix() {
            if (matrix != null) apply(lastProgress, false)
        }
    }
}
