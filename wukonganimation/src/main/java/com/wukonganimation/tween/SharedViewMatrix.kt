package com.wukonganimation.tween

import android.annotation.TargetApi
import android.graphics.Matrix
import android.os.Build
import android.view.View
import com.wukonganimation.tween.ViewTargets.Property

/** 每组只持有一个可复用的二维矩阵。由 ViewTargets 在 API 29 及以上创建。 */
@TargetApi(Build.VERSION_CODES.Q)
internal class SharedViewMatrix private constructor(
    private val views: Array<View>,
    private val pivotX: Float,
    private val pivotY: Float,
    private val translationX: Property?,
    private val translationY: Property?,
    private val scaleX: Property?,
    private val scaleY: Property?,
    private val rotation: Property?,
    val alpha: Property?
) {
    private val matrix = Matrix()
    private var applied = false

    private fun compatible(view: View): Boolean {
        if (view.animation != null || (view.isAttachedToWindow && !view.isHardwareAccelerated)) return false
        // 默认中心由布局尺寸确定。奇数尺寸保留半像素，显式中心仍以实际值为准。
        return if (view.isPivotSet) view.pivotX == pivotX && view.pivotY == pivotY
        else view.width * 0.5f == pivotX && view.height * 0.5f == pivotY
    }

    fun apply(progress: Float, repeated: Boolean, firstFrame: Boolean): Boolean {
        if (!firstFrame) {
            // 重新布局可能改变默认旋转中心。先检查整组，再改写共用矩阵。
            for (view in views) {
                if (!compatible(view)) return false
            }
        }
        if (firstFrame || !repeated) {
            val sx = scaleX?.value(progress) ?: 1f
            val sy = scaleY?.value(progress) ?: 1f
            val angle = rotation?.value(progress) ?: 0f
            val tx = translationX?.value(progress) ?: 0f
            val ty = translationY?.value(progress) ?: 0f
            if (!sx.isFinite() || !sy.isFinite() || !angle.isFinite() || !tx.isFinite() || !ty.isFinite()) return false
            matrix.setScale(sx, sy, pivotX, pivotY)
            if (angle != 0f) matrix.postRotate(angle, pivotX, pivotY)
            matrix.postTranslate(tx, ty)
            // VSYNC 的首次回调通常是 0 ms。单位矩阵不会改变显示，无需让整组失效。
            if (!applied && matrix.isIdentity) return true
            for (view in views) view.animationMatrix = matrix
            applied = true
        }
        return true
    }

    fun release() {
        if (!applied) return
        // Android 返回矩阵副本。仅退出时检查所有权，避免每帧为每个 View 分配对象。
        for (view in views) {
            if (view.animationMatrix == matrix) view.animationMatrix = null
        }
    }

    companion object {
        fun create(views: Array<View>, properties: List<Property>): SharedViewMatrix? {
            val alpha = properties.firstOrNull { it.name == "alpha" }
            if (properties.size - (if (alpha == null) 0 else 1) < 2) return null
            for (property in properties) {
                if (property === alpha) continue
                if (property.starts != null || !property.start.isFinite() || !property.end.isFinite()) return null
                when (property.name) {
                    "translationX", "translationY", "scaleX", "scaleY", "rotation" -> Unit
                    else -> return null
                }
            }

            val first = views[0]
            val shared = SharedViewMatrix(
                views, first.pivotX, first.pivotY,
                properties.firstOrNull { it.name == "translationX" },
                properties.firstOrNull { it.name == "translationY" },
                properties.firstOrNull { it.name == "scaleX" },
                properties.firstOrNull { it.name == "scaleY" },
                properties.firstOrNull { it.name == "rotation" },
                alpha
            )
            if (!shared.pivotX.isFinite() || !shared.pivotY.isFinite()) return null
            val tx = if (shared.translationX != null) first.translationX else 0f
            val ty = if (shared.translationY != null) first.translationY else 0f
            val sx = if (shared.scaleX != null) first.scaleX else 1f
            val sy = if (shared.scaleY != null) first.scaleY else 1f
            val angle = if (shared.rotation != null) first.rotation else 0f
            for (view in views) {
                if (!shared.compatible(view) ||
                    view.translationX != tx || view.translationY != ty ||
                    view.scaleX != sx || view.scaleY != sy || view.rotation != angle ||
                    view.rotationX != 0f || view.rotationY != 0f ||
                    view.animationMatrix != null) return null
            }
            // animationMatrix 会叠加在 View 属性上。全部通过检查后才能归一化非零起点。
            if (tx != 0f) for (view in views) view.translationX = 0f
            if (ty != 0f) for (view in views) view.translationY = 0f
            if (sx != 1f) for (view in views) view.scaleX = 1f
            if (sy != 1f) for (view in views) view.scaleY = 1f
            if (angle != 0f) for (view in views) view.rotation = 0f
            return shared
        }
    }
}
