package com.wukonganimation.event


/**
 * 事件  发送订阅
 *
 * 注意线程不安全
 */
open class EventEmitter {

    companion object {

        /**
         * 实例化一个  event 方法，方便注册和取消
         */
        fun instanceEventFun(func: (param: MutableList<Any>) -> Unit): (param: MutableList<Any>) -> Unit {
            return func
        }

    }


    private var listeners: MutableMap<String, MutableList<ListenerBean>>? = null


    /**
     * 获取不为null的 事件列表
     * @param eventName 事件名
     */
    private fun getFuncsNoNull(eventName: String): MutableList<ListenerBean> {
        val events = listeners ?: mutableMapOf<String, MutableList<ListenerBean>>().also { listeners = it }
        return events.getOrPut(eventName) { mutableListOf() }
    }


    /**
     * 为指定事件注册一个监听器，接受一个字符串 event 和一个回调函数。
     * 请注意  调用2次一样的listener  会触发2次
     * @param eventName 事件名
     * @param listener 事件触发回调
     */
    fun on(eventName: String, listener: (param: MutableList<Any>) -> Unit) {
        val funcs = getFuncsNoNull(eventName)
        funcs.add(ListenerBean(EventType.REPEAT, listener))
    }

    /**
     * 为指定事件注册一个单次监听器，即 监听器最多只会触发一次，触发后立刻解除该监听器。
     * 请注意  调用2次一样的listener  会触发2次
     * @param eventName 事件名
     * @param listener 事件触发回调
     */
    fun once(eventName: String, listener: (param: MutableList<Any>) -> Unit) {
        val funcs = getFuncsNoNull(eventName)
        funcs.add(ListenerBean(EventType.ONE, listener))
    }

    /**
     * 发出事件
     * @param eventName 事件名
     */
    fun emit(eventName: String) {
        val funcs = listeners?.get(eventName)
        if (funcs.isNullOrEmpty()) {
            return
        }
        emitToListeners(funcs, mutableListOf())
    }

    /**
     * 发出事件，并携带一个参数
     * @param eventName 事件名
     * @param param 携带的参数
     */
    fun emit(eventName: String, param: Any) {
        val funcs = listeners?.get(eventName)
        if (funcs.isNullOrEmpty()) {
            return
        }
        emitToListeners(funcs, mutableListOf(param))
    }

    // Tween 常常只监听结束事件。确认有逐帧监听器后再装箱并创建独立的参数列表。
    internal fun emitDouble(eventName: String, value: Double) {
        val funcs = listeners?.get(eventName)
        if (funcs.isNullOrEmpty()) return
        val params = ArrayList<Any>(1)
        params.add(value)
        emitToListeners(funcs, params)
    }

    /**
     * 发出事件，并携带多个参数
     * @param eventName 事件名
     * @param params 携带的参数
     */
    fun emit(eventName: String, vararg params: Any) {
        val funcs = listeners?.get(eventName)
        if (funcs.isNullOrEmpty()) {
            return
        }
        val paramList = ArrayList<Any>(params.size)
        for (i in params.indices) {
            paramList.add(params[i])
        }
        emitToListeners(funcs, paramList)
    }

    private fun emitToListeners(funcs: MutableList<ListenerBean>, params: MutableList<Any>) {
        var index = 0
        while (index < funcs.size) {
            val listener = funcs[index]
            listener.func.invoke(params)
            if (listener.type == EventType.ONE) {
                funcs.removeAt(index)
            } else {
                index++
            }
        }
    }


    /**
     * 取消一个事件,当前事件下的一个对应事件
     * @param eventName 事件名
     * @param listener 事件触发回调
     */
    fun off(eventName: String, listener: (param: MutableList<Any>) -> Unit) {
        val funcs = listeners?.get(eventName) ?: return
        for (index in funcs.lastIndex downTo 0) {
            if (funcs[index].func == listener) {
                funcs.removeAt(index)
            }
        }
    }

    /**
     * 取消一个事件,当前事件下的全部事件
     * @param eventName 事件名
     */
    fun off(eventName: String) {
        listeners?.get(eventName)?.clear()
    }

    /**
     * 取消全部事件
     */
    fun offAll() {
        listeners?.values?.forEach { it.clear() }
        listeners = null
    }


    /**
     * 获取注册的事件名
     */
    fun eventNames(): MutableList<String> {
        return listeners?.keys?.toMutableList() ?: mutableListOf()
    }

    /**
     * 通过事件名，获取注册的事件数量
     * @param eventName 事件名
     */
    fun listenerCount(eventName: String): Int {
        return listeners?.get(eventName)?.size ?: 0
    }

    /**
     * 获取注册的全部事件数量
     */
    fun listenerCountAll(): Int {
        return listeners?.values?.sumOf { it.size } ?: 0
    }
    /**
     * 事件类型
     */
    private enum class EventType {
        /**
         * 重复触发
         */
        REPEAT,
        /**
         * 触发一次
         */
        ONE
    }
    /**
     * 事件对象
     */
    private data class ListenerBean(var type: EventType, var func: (param: MutableList<Any>) -> Unit)
}
