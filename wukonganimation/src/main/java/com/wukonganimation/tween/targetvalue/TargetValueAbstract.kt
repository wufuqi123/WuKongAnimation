package com.wukonganimation.tween.targetvalue

abstract class TargetValueAbstract {
    private var changeFieldNameSet: MutableSet<String>? = null

    interface BoundPropertyAccessor {
        fun set(value: Double)
        fun get(toValue: Double): Number
    }

    interface FloatBoundPropertyAccessor : BoundPropertyAccessor {
        fun setFloat(value: Float)
        fun getFloat(toValue: Float): Float

        override fun set(value: Double) {
            setFloat(value.toFloat())
        }

        override fun get(toValue: Double): Number {
            return getFloat(toValue.toFloat())
        }
    }

    /**
     * 添加更改的属性名
     */
    fun addChangeFieldName(name: String) {
        val names = changeFieldNameSet ?: mutableSetOf<String>().also { changeFieldNameSet = it }
        names.add(name)
    }

    /**
     * 是否包含更改的属性名
     */
    fun containsChangeFieldName(name: String): Boolean {
        return changeFieldNameSet?.contains(name) == true
    }

    open fun bindProperty(fieldName: String): BoundPropertyAccessor {
        return object : BoundPropertyAccessor {
            override fun set(value: Double) {
                setTargetValue(fieldName, value)
            }

            override fun get(toValue: Double): Number {
                return getTargetValue(fieldName, toValue)
            }
        }
    }

    /**
     * 设置值
     */
    abstract fun setTargetValue(fieldName: String, value: Double)

    /**
     * 获取值
     */
    abstract fun getTargetValue(fieldName: String, toValue: Double): Number

    /**
     * 清理
     */
    open fun clear() {
        changeFieldNameSet?.clear()
    }
}
