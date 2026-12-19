package com.wukonganimation.tween.targetvalue

import android.view.View

/** 常用 View 属性直接读写，其他属性按需使用反射。 */
class TargetValueView(private val target: View) : TargetValueAbstract() {
    private var reflection: TargetValueReflect? = null

    private fun reflect(): TargetValueReflect =
        reflection ?: TargetValueReflect(target).also { reflection = it }

    companion object {
        private const val OTHER = 0
        internal const val X = 1
        internal const val Y = 2
        internal const val SCALE_X = 3
        internal const val SCALE_Y = 4
        internal const val ROTATION = 5
        internal const val ROTATION_X = 6
        internal const val ROTATION_Y = 7
        internal const val ALPHA = 8
        private const val TRANSLATION_X = 9
        private const val TRANSLATION_Y = 10

        private val names = arrayOf("", "x", "y", "scaleX", "scaleY", "rotation", "rotationX", "rotationY", "alpha", "translationX", "translationY")

        internal fun propertyName(id: Int) = names[id]

        private fun propertyId(name: String): Int = when (name) {
            "x" -> X
            "y" -> Y
            "scaleX" -> SCALE_X
            "scaleY" -> SCALE_Y
            "rotation" -> ROTATION
            "rotationX" -> ROTATION_X
            "rotationY" -> ROTATION_Y
            "alpha" -> ALPHA
            "translationX" -> TRANSLATION_X
            "translationY" -> TRANSLATION_Y
            else -> OTHER
        }

        internal fun requirePropertyId(name: String): Int = propertyId(name).also {
            require(it != OTHER) { "Unsupported ViewTargets property: $name" }
        }

        internal fun read(target: View, id: Int): Float = when (id) {
            X -> target.x
            Y -> target.y
            SCALE_X -> target.scaleX
            SCALE_Y -> target.scaleY
            ROTATION -> target.rotation
            ROTATION_X -> target.rotationX
            ROTATION_Y -> target.rotationY
            ALPHA -> target.alpha
            TRANSLATION_X -> target.translationX
            TRANSLATION_Y -> target.translationY
            else -> error("Unknown View property id $id")
        }

        @Suppress("NOTHING_TO_INLINE")
        internal inline fun write(target: View, id: Int, value: Float) {
            when (id) {
                X -> target.x = value
                Y -> target.y = value
                SCALE_X -> target.scaleX = value
                SCALE_Y -> target.scaleY = value
                ROTATION -> target.rotation = value
                ROTATION_X -> target.rotationX = value
                ROTATION_Y -> target.rotationY = value
                ALPHA -> target.alpha = value
                TRANSLATION_X -> target.translationX = value
                TRANSLATION_Y -> target.translationY = value
            }
        }

        // 同一起点的分组把属性分派移到循环外，每个 View 只需一次直接写入。
        internal inline fun writeAll(views: Array<View>, id: Int, value: Float, afterWrite: () -> Unit = {}) {
            when (id) {
                X -> views.forEach { it.x = value; afterWrite() }
                Y -> views.forEach { it.y = value; afterWrite() }
                SCALE_X -> views.forEach { it.scaleX = value; afterWrite() }
                SCALE_Y -> views.forEach { it.scaleY = value; afterWrite() }
                ROTATION -> views.forEach { it.rotation = value; afterWrite() }
                ROTATION_X -> views.forEach { it.rotationX = value; afterWrite() }
                ROTATION_Y -> views.forEach { it.rotationY = value; afterWrite() }
                ALPHA -> views.forEach { it.alpha = value; afterWrite() }
                TRANSLATION_X -> views.forEach { it.translationX = value; afterWrite() }
                TRANSLATION_Y -> views.forEach { it.translationY = value; afterWrite() }
            }
        }
    }

    private fun read(id: Int) = read(target, id)
    private fun write(id: Int, value: Float) = write(target, id, value)

    override fun setTargetValue(fieldName: String, value: Double) {
        val id = propertyId(fieldName)
        if (id == OTHER) reflect().setTargetValue(fieldName, value) else write(id, value.toFloat())
    }

    override fun getTargetValue(fieldName: String, toValue: Double): Number {
        val id = propertyId(fieldName)
        return if (id == OTHER) reflect().getTargetValue(fieldName, toValue) else read(id)
    }

    override fun clear() {
        super.clear()
        reflection = null
    }

    override fun bindProperty(fieldName: String): BoundPropertyAccessor {
        val id = propertyId(fieldName)
        if (id == OTHER) return reflect().bindProperty(fieldName)
        return object : FloatBoundPropertyAccessor {
            override fun setFloat(value: Float) = write(id, value)
            override fun getFloat(toValue: Float): Float = read(id)
        }
    }

    // 仅在全部属性都能直接读写时使用。混合属性仍按原顺序走通用绑定。
    internal fun bindBatch(to: Map<String, Number>, from: MutableMap<String, Number>): Batch? {
        val batch = Batch(target, to.size)
        for ((name, end) in to) {
            val id = propertyId(name)
            if (id == OTHER) return null
            batch.bind(id, from.getOrPut(name) { read(id) }.toFloat(), end.toFloat())
        }
        return batch
    }

    internal fun targets(view: View) = target === view

    internal abstract class Batch(@JvmField val view: View) {
        companion object {
            operator fun invoke(view: View, count: Int): Batch =
                if (count <= 2) SmallBatch(view) else ArrayBatch(view, count)
        }

        @JvmField protected var captured = false
        @JvmField protected var lastProgress = 0f
        @JvmField protected var interrupted = false

        fun bind(id: Int, start: Float, end: Float) {
            append(id, start, end)
            captured = true
        }

        fun add(id: Int, end: Float) = append(id, 0f, end)

        protected abstract fun append(id: Int, start: Float, end: Float)
        abstract fun captureStarts()
        abstract fun unpack(to: MutableMap<String, Number>, from: MutableMap<String, Number>)
        abstract fun apply(progress: Float)

        fun interrupt() {
            interrupted = true
        }
    }

    // 按钮淡入、双轴缩放等最多写两个属性。直接保存数值，省去两个数组。
    private class SmallBatch(view: View) : Batch(view) {
        private var first = OTHER
        private var second = OTHER
        private var start1 = 0f
        private var start2 = 0f
        private var change1 = 0f
        private var change2 = 0f
        private var end1 = 0f
        private var end2 = 0f

        override fun append(id: Int, start: Float, end: Float) {
            if (first == OTHER) {
                first = id
                start1 = start
                change1 = end - start
                end1 = end
            } else {
                check(second == OTHER)
                second = id
                start2 = start
                change2 = end - start
                end2 = end
            }
        }

        override fun captureStarts() {
            if (captured) return
            if (first != OTHER) {
                start1 = read(view, first)
                change1 = end1 - start1
            }
            if (second != OTHER) {
                start2 = read(view, second)
                change2 = end2 - start2
            }
            captured = true
        }

        override fun unpack(to: MutableMap<String, Number>, from: MutableMap<String, Number>) {
            if (first != OTHER) {
                to[names[first]] = end1
                if (captured) from[names[first]] = start1
            }
            if (second != OTHER) {
                to[names[second]] = end2
                if (captured) from[names[second]] = start2
            }
        }

        @Suppress("NOTHING_TO_INLINE")
        private inline fun writeValue(id: Int, start: Float, change: Float, end: Float, progress: Float) {
            val value = if (progress == 1f) end else start + change * progress
            // 首帧、停留帧和常量属性才回读，保留布局或其他动画对 View 的改动。
            if ((progress == lastProgress || change == 0f) && read(view, id) == value) return
            write(view, id, value)
        }

        override fun apply(progress: Float) {
            if (first == OTHER) return
            interrupted = false
            writeValue(first, start1, change1, end1, progress)
            if (interrupted) return
            if (second != OTHER) writeValue(second, start2, change2, end2, progress)
            if (!interrupted) lastProgress = progress
        }
    }

    private class ArrayBatch(view: View, count: Int) : Batch(view) {
        private val ids = IntArray(count)
        private val values = FloatArray(count * 3)
        private var size = 0

        override fun append(id: Int, start: Float, end: Float) {
            ids[size] = id
            values[size * 2] = start
            values[size * 2 + 1] = end - start
            values[ids.size * 2 + size] = end
            size++
        }

        // 相对终值在创建时确定，起点延迟到首帧读取。
        override fun captureStarts() {
            if (captured) return
            for (index in 0 until size) {
                val start = read(view, ids[index])
                values[index * 2] = start
                values[index * 2 + 1] = values[ids.size * 2 + index] - start
            }
            captured = true
        }

        override fun unpack(to: MutableMap<String, Number>, from: MutableMap<String, Number>) {
            for (index in 0 until size) {
                val name = names[ids[index]]
                to[name] = values[ids.size * 2 + index]
                if (captured) from[name] = values[index * 2]
            }
        }

        override fun apply(progress: Float) {
            interrupted = false
            val repeated = progress == lastProgress
            for (index in 0 until size) {
                val id = ids[index]
                val change = values[index * 2 + 1]
                val value = if (progress == 1f) values[ids.size * 2 + index]
                    else values[index * 2] + change * progress
                // 首帧、停留帧和常量属性才回读，避免漏掉布局或其他动画对 View 的改动。
                if ((repeated || change == 0f) && read(view, id) == value) continue
                write(view, id, value)
                // 自定义 setter 可以停止这次动作并立即启动新动作。
                if (interrupted) return
            }
            lastProgress = progress
        }
    }
}
