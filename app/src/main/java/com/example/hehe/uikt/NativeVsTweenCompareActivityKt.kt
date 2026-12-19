package com.example.hehe.uikt

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.os.SystemClock
import android.provider.Settings
import android.util.Property
import android.view.Choreographer
import android.view.View
import android.view.ViewPropertyAnimator
import android.view.animation.LinearInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.widget.AppCompatButton
import androidx.core.graphics.toColorInt
import androidx.core.view.doOnPreDraw
import androidx.core.widget.NestedScrollView
import com.example.hehe.R
import com.wukonganimation.action.chained.SequenceActionRunBuild
import com.wukonganimation.action.extend.WukongSequenceScope
import com.wukonganimation.action.extend.stopAction
import com.wukonganimation.action.extend.wukong
import com.wukonganimation.tween.Easing
import com.wukonganimation.tween.Tween
import com.wukonganimation.tween.TweenManager
import com.wukonganimation.tween.ViewTargets
import kotlin.math.ceil
import kotlin.math.roundToLong
import kotlin.math.sqrt

class NativeVsTweenCompareActivityKt : Activity() {

    companion object {
        private const val DEFAULT_DURATION_MS = 600L
        private const val DEFAULT_ITERATIONS = 5

        private const val PREPARE_BATCH_SIZE = 80
    }

    private lateinit var flTweenTargets: FrameLayout
    private lateinit var flNativeTargets: FrameLayout
    private lateinit var tvStatus: TextView
    private lateinit var tvTweenResult: TextView
    private lateinit var tvNativeResult: TextView
    private lateinit var tvPrepareStatus: TextView
    private lateinit var etDuration: EditText
    private lateinit var etIterations: EditText
    private lateinit var rgScenario: RadioGroup
    private lateinit var rgTargetCount: RadioGroup
    private lateinit var btnRunVisual: AppCompatButton
    private lateinit var btnRunBenchmark: AppCompatButton
    private lateinit var btnReset: AppCompatButton

    private val tweenTargets = mutableListOf<View>()
    private val nativeTargets = mutableListOf<View>()
    private val runningTweens = mutableListOf<Tween>()
    private var runningDslTargets: List<View>? = null
    private var runningDslGroup: SequenceActionRunBuild? = null
    private val runningNativeAnimators = mutableListOf<Animator>()
    private val runningViewAnimators = mutableListOf<ViewPropertyAnimator>()
    private val linearInterpolator = LinearInterpolator()
    private var animationGeneration = 0

    private var activeCollector: FrameCollector? = null
    // 自动化测试读取未取整的每轮数据。普通 Demo 不保留逐帧数组。
    internal var onBenchmarkSample: ((Boolean, Int, RunMetrics) -> Unit)? = null
    private var benchmarkCancelled = false
    private var targetsInitialized = false
    private var preparedTargetCount = 0
    private var isPreparingTargets = false
    private var preparationGeneration = 0
    private var resetAfterPreparation = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_native_vs_tween_compare)

        findViewById<TextView>(R.id.tv_title).text = getString(R.string.native_vs_tween_title)
        flTweenTargets = findViewById(R.id.fl_tween_targets)
        flNativeTargets = findViewById(R.id.fl_native_targets)
        tvStatus = findViewById(R.id.tv_status)
        tvTweenResult = findViewById(R.id.tv_tween_result)
        tvNativeResult = findViewById(R.id.tv_native_result)
        tvPrepareStatus = findViewById(R.id.tv_prepare_status)
        etDuration = findViewById(R.id.et_duration)
        etIterations = findViewById(R.id.et_iterations)
        rgScenario = findViewById(R.id.rg_scenario)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            findViewById<View>(R.id.rb_shared_matrix).visibility = View.GONE
            findViewById<View>(R.id.rb_dsl_matrix).visibility = View.GONE
        }
        rgTargetCount = findViewById(R.id.rg_target_count)
        btnRunVisual = findViewById(R.id.btn_run_visual)
        btnRunBenchmark = findViewById(R.id.btn_run_benchmark)
        btnReset = findViewById(R.id.btn_reset)

        btnRunVisual.setOnClickListener {
            runVisualComparison()
        }
        btnRunBenchmark.setOnClickListener {
            runBenchmarkComparison()
        }
        btnReset.setOnClickListener {
            resetTargets()
        }
        rgScenario.setOnCheckedChangeListener { _, _ ->
            if (targetsInitialized && !isPreparingTargets) resetTargets()
        }
        rgTargetCount.setOnCheckedChangeListener { _, _ ->
            if (targetsInitialized) {
                benchmarkCancelled = true
                stopRunningAnimations()
                requestTargetPreparation(selectedTargetCount(), resetWhenReady = true)
            }
        }
        updatePreparationUi(selectedTargetCount())

        flTweenTargets.post {
            initializeTargetsIfNeeded()
        }
    }

    private fun initializeTargetsIfNeeded() {
        if (targetsInitialized || flTweenTargets.width == 0 || flNativeTargets.width == 0) {
            return
        }
        targetsInitialized = true
        requestTargetPreparation(selectedTargetCount(), resetWhenReady = true)
    }

    private fun requestTargetPreparation(targetCount: Int, resetWhenReady: Boolean) {
        if (!targetsInitialized || flTweenTargets.width == 0 || flNativeTargets.width == 0) {
            return
        }
        preparationGeneration++
        val generation = preparationGeneration
        resetAfterPreparation = resetAfterPreparation || resetWhenReady
        if (preparedTargetCount >= targetCount) {
            isPreparingTargets = false
            applyVisibleTargetCount()
            updatePreparationUi(targetCount)
            if (resetAfterPreparation) {
                resetAfterPreparation = false
                resetPreparedTargetsOnly()
                tvStatus.text = getString(R.string.native_vs_tween_status_idle)
                clearResults()
            }
            return
        }
        isPreparingTargets = true
        updatePreparationUi(targetCount)
        schedulePreparationBatch(generation, targetCount)
    }

    private fun schedulePreparationBatch(generation: Int, targetCount: Int) {
        if (generation != preparationGeneration) {
            return
        }
        val remaining = targetCount - preparedTargetCount
        if (remaining <= 0) {
            finishTargetPreparation(generation, targetCount)
            return
        }
        val batchCount = remaining.coerceAtMost(PREPARE_BATCH_SIZE)
        appendTargetBatch(batchCount)
        preparedTargetCount += batchCount
        updatePreparationUi(targetCount)
        if (preparedTargetCount >= targetCount) {
            finishTargetPreparation(generation, targetCount)
            return
        }
        Choreographer.getInstance().postFrameCallback {
            schedulePreparationBatch(generation, targetCount)
        }
    }

    private fun appendTargetBatch(batchCount: Int) {
        repeat(batchCount) {
            appendTarget(flTweenTargets, tweenTargets, "#FF9800".toColorInt())
            appendTarget(flNativeTargets, nativeTargets, "#3F51B5".toColorInt())
        }
    }

    private fun appendTarget(
        container: FrameLayout,
        targetList: MutableList<View>,
        color: Int
    ) {
        // 两边都仅画一块纯色。内容没有重叠，半透明时可直接混合，无需逐块离屏合成。
        val target = object : View(this) {
            override fun hasOverlappingRendering() = false
        }.apply {
            setBackgroundColor(color)
        }
        container.addView(target, FrameLayout.LayoutParams(dp(8), dp(8)))
        targetList.add(target)
    }


    private fun layoutTargets(container: FrameLayout, targets: List<View>, visibleCount: Int) {
        if (container.width == 0 || container.height == 0) {
            return
        }
        targets.forEach { it.visibility = View.INVISIBLE }
        if (visibleCount <= 0) {
            return
        }
        val padding = dp(8)
        // 给右移、下移留出空间，让两边的方块在动画中始终参与绘制。
        val gap = if (visibleCount >= 1000) (dp(1) / 2).coerceAtLeast(1) else dp(4)
        val usableWidth = (container.width - padding * 2 - ceil(computeMoveDeltaX()).toInt()).coerceAtLeast(1)
        val usableHeight = (container.height - padding * 2 - ceil(computeMoveDeltaY()).toInt()).coerceAtLeast(1)
        val columns = calculateColumns(visibleCount, usableWidth, usableHeight)
        val rows = ceil(visibleCount / columns.toDouble()).toInt().coerceAtLeast(1)
        val gapX = minOf(gap, ((usableWidth - columns) / (columns - 1).coerceAtLeast(1)).coerceAtLeast(0))
        val gapY = minOf(gap, ((usableHeight - rows) / (rows - 1).coerceAtLeast(1)).coerceAtLeast(0))
        val cellWidth = ((usableWidth - gapX * (columns - 1)) / columns).coerceAtLeast(1)
        val cellHeight = ((usableHeight - gapY * (rows - 1)) / rows).coerceAtLeast(1)
        val cellSize = minOf(cellWidth, cellHeight).coerceAtLeast(1)

        for (index in 0 until visibleCount.coerceAtMost(targets.size)) {
            val target = targets[index]
            val params = (target.layoutParams as? FrameLayout.LayoutParams)
                ?: FrameLayout.LayoutParams(cellSize, cellSize)
            val row = index / columns
            val column = index % columns
            params.width = cellSize
            params.height = cellSize
            params.leftMargin = padding + column * (cellSize + gapX)
            params.topMargin = padding + row * (cellSize + gapY)
            target.layoutParams = params
            target.visibility = View.VISIBLE
        }
    }

    private fun calculateColumns(count: Int, width: Int, height: Int): Int {
        if (count <= 10) {
            return count.coerceAtLeast(1)
        }
        val ratio = width.toDouble() / height.toDouble().coerceAtLeast(1.0)
        val estimated = sqrt(count * ratio).toInt().coerceAtLeast(1)
        return estimated.coerceAtMost(count)
    }

    private fun finishTargetPreparation(generation: Int, targetCount: Int) {
        if (generation != preparationGeneration) {
            return
        }
        isPreparingTargets = false
        applyVisibleTargetCount()
        updatePreparationUi(targetCount)
        if (resetAfterPreparation) {
            resetAfterPreparation = false
            resetPreparedTargetsOnly()
            tvStatus.text = getString(R.string.native_vs_tween_status_idle)
            clearResults()
        }
    }

    private fun updatePreparationUi(targetCount: Int) {
        val ready = !isPreparingTargets && preparedTargetCount >= targetCount
        btnRunVisual.isEnabled = ready
        btnRunBenchmark.isEnabled = ready
        btnReset.isEnabled = ready
        tvPrepareStatus.text = if (ready) {
            getString(R.string.native_vs_tween_prepare_ready, targetCount)
        } else {
            getString(R.string.native_vs_tween_prepare_progress, preparedTargetCount.coerceAtMost(targetCount), targetCount)
        }
    }

    // 用输入时长作为两边的实际播放目标，不修改模拟器或手机的系统设置。
    @Suppress("DEPRECATION") // API 16 的动画时长倍率仍在 Settings.System 中。
    private fun nativeConfig(config: ScenarioConfig): ScenarioConfig? {
        val scale = if (Build.VERSION.SDK_INT >= 17) {
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        } else {
            Settings.System.getFloat(contentResolver, Settings.System.ANIMATOR_DURATION_SCALE, 1f)
        }
        if (scale <= 0f || !scale.isFinite() || (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled())) {
            tvStatus.text = getString(R.string.native_vs_tween_disabled)
            return null
        }
        if (scale == 1f) return config
        // 独立参数模式要先确定每个 View 的整数毫秒时长，再逐个校准。
        if (config.currentMode == CurrentAnimationMode.DSL_VARIED) return config.copy(nativeDurationScale = scale)
        fun adjusted(ms: Long) = (ms / scale.toDouble()).roundToLong().coerceAtLeast(1L)
        return config.copy(
            durationMs = adjusted(config.durationMs),
            nativePhases = config.nativePhases.map { it.copy(durationMs = adjusted(it.durationMs)) }
        )
    }

    private fun showTargets() {
        val panel = findViewById<View>(R.id.ll_targets)
        val scroll = findViewById<NestedScrollView>(R.id.comparison_scroll)
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(panel.windowToken, 0)
        panel.doOnPreDraw { scroll.scrollTo(0, (panel.top - dp(96)).coerceAtLeast(0)) }
    }

    private fun runVisualComparison() {
        if (!targetsInitialized || isPreparingTargets || preparedTargetCount < selectedTargetCount()) return
        benchmarkCancelled = true
        prepareTargetsForRun()
        clearResults()
        val config = buildScenarioConfig()
        val native = nativeConfig(config) ?: return
        tvStatus.text = getString(R.string.native_vs_tween_status_visual)
        showTargets()
        startCurrentAnimations(visibleTweenTargets(), config, null)
        startNativeAnimations(visibleNativeTargets(), native, null)
    }

    private fun runBenchmarkComparison() {
        val count = selectedTargetCount()
        if (!targetsInitialized || isPreparingTargets || preparedTargetCount < count) return
        stopRunningAnimations()
        clearResults()
        val iterations = parsePositiveInt(etIterations.text.toString(), DEFAULT_ITERATIONS)
        val config = buildScenarioConfig()
        val native = nativeConfig(config) ?: return
        benchmarkCancelled = false
        val label = getString(config.labelRes)
        tvStatus.text = getString(R.string.native_vs_tween_status_benchmark, label, count, iterations)
        showTargets()

        val tweenMetrics = BenchmarkMetrics()
        val nativeMetrics = BenchmarkMetrics()
        // 两侧都在预热前取得本轮的可见列表，避免把测试页面复制列表的成本归入引擎。
        val currentViews = visibleTweenTargets()
        val nativeViews = visibleNativeTargets()
        // 第 0 轮只预热。正式轮次交替更换先后顺序，每轮在新的一帧开始。
        fun runSample(round: Int, second: Boolean) {
            if (benchmarkCancelled) return
            if (round > iterations) {
                val currentStats = tweenMetrics.toStats()
                val nativeStats = nativeMetrics.toStats()
                // 采样已结束，两边一起复位，避免把测试顺序误认为终点不同。
                prepareTargetsForRun()
                tvTweenResult.text = formatStats("$label\nWuKong · $count view", currentStats)
                tvNativeResult.text = formatStats("$label\n原生 · $count view", nativeStats)
                tvStatus.text = buildComparisonSummary(config, count, currentStats, nativeStats)
                val scroll = findViewById<NestedScrollView>(R.id.comparison_scroll)
                findViewById<View>(R.id.ll_results).doOnPreDraw {
                    scroll.scrollTo(0, it.bottom + dp(16) - scroll.height)
                }
                return
            }
            val runNative = if (round == 0 || round % 2 == 1) second else !second
            prepareTargetsForRun()
            val generation = animationGeneration
            Choreographer.getInstance().postFrameCallback { startNanos ->
                if (benchmarkCancelled || generation != animationGeneration) return@postFrameCallback
                val collector = if (round == 0) null else FrameCollector(startNanos).also { it.start() }
                val done: (Long, Long) -> Unit = { elapsedMs, endNanos ->
                    if (collector != null) {
                        val metrics = if (runNative) nativeMetrics else tweenMetrics
                        val sample = collector.stopAndBuild(elapsedMs, endNanos)
                        metrics.add(sample)
                        onBenchmarkSample?.invoke(runNative, round, sample)
                    }
                    runSample(if (second) round + 1 else round, !second)
                }
                if (runNative) startNativeAnimations(nativeViews, native, done)
                else startCurrentAnimations(currentViews, config, done)
                collector?.markLaunched()
            }
        }
        runSample(0, false)
    }

    // 两侧在各自的启动计时区间内按相同索引生成参数，不为每个 View 创建配置对象。
    private inline fun ScenarioConfig.forEachVariedTarget(
        targets: List<View>,
        start: (View, Long, Float, Float, Float, Float, Float) -> Unit
    ) {
        for (index in targets.indices) {
            // 时长为输入值的 70% 到 100%，第一项始终使用完整时长。
            val ms = (durationMs * (1.0 - (index * 7 % 31) / 100.0)).roundToLong().coerceAtLeast(1L)
            val duration = (ms / nativeDurationScale.toDouble()).roundToLong().coerceAtLeast(1L)
            val xWeight = 0.5f + (index % 17) / 32f
            val yWeight = 0.5f + (index % 19) / 36f
            val rotation = rotationDelta * xWeight * (if (index % 2 == 0) 1f else -1f)
            start(
                targets[index], duration, deltaX * xWeight, deltaY * yWeight,
                1f + (scaleTo - 1f) * yWeight, rotation, 1f + (alphaTo - 1f) * xWeight
            )
        }
    }

    private fun WukongSequenceScope.animateSixProperties(config: ScenarioConfig, onEnd: () -> Unit) {
        val duration = config.durationMs
        spawn {
            moveBy(duration, config.deltaX, config.deltaY)
            scaleTo(duration, config.scaleTo, config.scaleTo)
            rotateBy(duration, config.rotationDelta)
            fadeTo(duration, config.alphaTo)
        }
        callFunc { onEnd() }
    }

    private fun startCurrentAnimations(
        targets: List<View>,
        config: ScenarioConfig,
        onAllEnd: ((Long, Long) -> Unit)?
    ) {
        when (config.currentMode) {
            CurrentAnimationMode.DSL_SINGLE -> startAnimationBatch(targets.size, onAllEnd) { onEnd ->
                runningDslTargets = targets
                targets.forEach { view ->
                    view.wukong { animateSixProperties(config, onEnd) }
                }
            }
            CurrentAnimationMode.DSL_VARIED -> startAnimationBatch(targets.size, onAllEnd) { onEnd ->
                runningDslTargets = targets
                config.forEachVariedTarget(targets) { view, duration, dx, dy, scale, rotation, alpha ->
                    view.wukong {
                        spawn {
                            moveBy(duration, dx, dy)
                            scaleTo(duration, scale, scale)
                            rotateBy(duration, rotation)
                            fadeTo(duration, alpha)
                        }
                        callFunc { onEnd() }
                    }
                }
            }
            CurrentAnimationMode.DSL_GROUP -> {
                startAnimationBatch(if (targets.isEmpty()) 0 else 1, onAllEnd) { onEnd ->
                    runningDslGroup = targets.wukong(useAnimationMatrix = config.useAnimationMatrix) {
                        animateSixProperties(config, onEnd)
                    }
                }
            }
            CurrentAnimationMode.TWEEN_SHARED -> {
                // 整组只启动一个 Tween，目标绑定和属性设置都计入总耗时。
                startAnimationBatch(if (targets.isEmpty()) 0 else 1, onAllEnd) { onEnd ->
                    val values = mutableMapOf<String, Number>(
                        "translationX" to config.deltaX,
                        "translationY" to config.deltaY,
                        "scaleX" to config.scaleTo,
                        "scaleY" to config.scaleTo,
                        "rotation" to config.rotationDelta,
                        "alpha" to config.alphaTo
                    )
                    startTweenAnimation(ViewTargets(targets), config.durationMs, values, onEnd, config.useAnimationMatrix)
                }
            }
            CurrentAnimationMode.TWEEN -> startAnimationBatch(targets.size, onAllEnd) { onEnd ->
                val resolve = requireNotNull(config.tweenToValues)
                targets.forEach { startTweenAnimation(it, config.durationMs, resolve(it), onEnd) }
            }
            CurrentAnimationMode.TWEEN_COMPLEX_CHAIN -> startAnimationBatch(targets.size, onAllEnd) { onEnd ->
                targets.forEach { startTweenComplexChainAnimation(it, config, onEnd) }
            }
        }
    }

    private fun startNativeAnimations(
        targets: List<View>,
        config: ScenarioConfig,
        onAllEnd: ((Long, Long) -> Unit)?
    ) {
        startAnimationBatch(targets.size, onAllEnd) { onEnd ->
            if (config.currentMode == CurrentAnimationMode.DSL_VARIED) {
                config.forEachVariedTarget(targets) { view, duration, dx, dy, scale, rotation, alpha ->
                    val animator = view.animate().translationX(dx).translationY(dy)
                        .scaleX(scale).scaleY(scale).rotation(rotation).alpha(alpha)
                    startViewAnimator(animator, duration, onEnd)
                }
            } else {
                targets.forEach { startNativeAnimation(it, config, onEnd) }
            }
        }
    }

    private fun startAnimationBatch(
        animationCount: Int,
        onAllEnd: ((Long, Long) -> Unit)?,
        starter: (onEnd: () -> Unit) -> Unit
    ) {
        if (animationCount == 0) {
            onAllEnd?.invoke(0L, System.nanoTime())
            return
        }
        val batchStartTime = SystemClock.elapsedRealtime()
        val generation = animationGeneration
        var remaining = animationCount
        starter {
            remaining--
            if (remaining == 0 && onAllEnd != null && generation == animationGeneration) {
                Choreographer.getInstance().postFrameCallback { endNanos ->
                    if (generation == animationGeneration) {
                        onAllEnd(SystemClock.elapsedRealtime() - batchStartTime, endNanos)
                    }
                }
            }
        }
    }

    private fun startTweenAnimation(
        target: Any,
        durationMs: Long,
        values: MutableMap<String, Number>,
        onEnd: () -> Unit,
        useAnimationMatrix: Boolean = false
    ) {
        val tween = TweenManager.builderOne(target)
            .time(durationMs)
            .easing(Easing.linear())
            .to(values)
            .on(TweenManager.EVENT_END) { onEnd() }
        if (useAnimationMatrix) tween.useAnimationMatrix(true)
        runningTweens.add(tween)
        tween.start()
    }

    private fun startTweenComplexChainAnimation(
        target: View,
        config: ScenarioConfig,
        onEnd: (() -> Unit)? = null
    ) {
        val baseX = target.x
        val baseY = target.y
        val baseRotation = target.rotation
        val duration = config.durationMs
        val moveAndFade = TweenManager.builder(target)
            .setExpire(true)
            .time(duration)
            .easing(Easing.linear())
            .to(
                mutableMapOf(
                    "alpha" to config.alphaTo,
                    "x" to (baseX + config.deltaX),
                    "y" to (baseY + config.deltaY)
                )
            )
        val rotate = Tween(target)
            .setExpire(true)
            .time(duration)
            .easing(Easing.linear())
            .to(mutableMapOf("rotation" to (baseRotation + config.rotationDelta)))
        val waitTween = Tween(target)
            .setExpire(true)
            .delay(config.waitDurationMs)
            .time(0)
        val moveBack = Tween(target)
            .setExpire(true)
            .time(duration)
            .easing(Easing.linear())
            .to(
                mutableMapOf(
                    "x" to baseX,
                    "y" to baseY
                )
            )
        val scaleAndRotate = Tween(target)
            .setExpire(true)
            .time(duration)
            .easing(Easing.linear())
            .to(
                mutableMapOf(
                    "scaleX" to config.scaleTo,
                    "scaleY" to config.scaleTo,
                    "rotation" to (baseRotation + config.rotationDelta * 2)
                )
            )
            .on(TweenManager.EVENT_END) {
                onEnd?.invoke()
            }
        moveAndFade.chain(rotate)
        rotate.chain(waitTween)
        waitTween.chain(moveBack)
        moveBack.chain(scaleAndRotate)
        runningTweens.add(moveAndFade)
        runningTweens.add(rotate)
        runningTweens.add(waitTween)
        runningTweens.add(moveBack)
        runningTweens.add(scaleAndRotate)
        moveAndFade.start()
    }

    private fun startViewAnimator(animator: ViewPropertyAnimator, duration: Long, onEnd: (() -> Unit)?) {
        animator.setDuration(duration)
            .setInterpolator(linearInterpolator)
            .withEndAction { onEnd?.invoke() }
        runningViewAnimators.add(animator)
        animator.start()
    }

    private fun startNativeAnimation(
        target: View,
        config: ScenarioConfig,
        onEnd: (() -> Unit)? = null
    ) {
        val animateView = config.viewPropertyAnimation
        if (animateView != null) {
            startViewAnimator(animateView(target), config.durationMs, onEnd)
            return
        }
        val phases = config.nativePhases
        val animator = if (phases.size == 1) {
            nativePhaseAnimator(target, phases.single())
        } else {
            AnimatorSet().apply {
                playSequentially(phases.map { nativePhaseAnimator(target, it) })
            }
        }
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                onEnd?.invoke()
            }
        })
        runningNativeAnimators.add(animator)
        animator.start()
    }

    // 同一阶段的多个属性共享一个 ObjectAnimator，仅跨阶段编排使用 AnimatorSet。
    private fun nativePhaseAnimator(target: View, phase: NativePhase): ValueAnimator {
        val animator = when (phase.type) {
            NativePhaseType.WAIT -> ValueAnimator.ofFloat(0f, 1f)
            NativePhaseType.TO_VALUES -> {
                val values = requireNotNull(phase.valueResolver).invoke(target)
                if (values.size == 1) {
                    val (name, value) = values.entries.first()
                    ObjectAnimator.ofFloat(target, viewProperty(name), value.toFloat())
                } else {
                    ObjectAnimator.ofPropertyValuesHolder(target, *values.map { (name, value) ->
                        PropertyValuesHolder.ofFloat(viewProperty(name), value.toFloat())
                    }.toTypedArray())
                }
            }
        }
        animator.duration = phase.durationMs
        animator.interpolator = linearInterpolator
        return animator
    }

    private fun viewProperty(name: String): Property<View, Float> = when (name) {
        "x" -> View.X
        "y" -> View.Y
        "scaleX" -> View.SCALE_X
        "scaleY" -> View.SCALE_Y
        "rotation" -> View.ROTATION
        "alpha" -> View.ALPHA
        else -> error("Unsupported native property $name")
    }

    private fun buildScenarioConfig(): ScenarioConfig {
        val duration = parsePositiveLong(etDuration.text.toString())
        val waitDuration = 1_000L
        val moveDeltaX = computeMoveDeltaX()
        val moveDeltaY = computeMoveDeltaY()
        val alphaTo = 0.35f
        val scaleTo = 1.35f
        val rotationDelta = 180f
        val scenario = rgScenario.checkedRadioButtonId
        val useMatrix = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            (scenario == R.id.rb_shared_matrix || scenario == R.id.rb_dsl_matrix)
        return when (scenario) {
            R.id.rb_alpha -> ScenarioConfig(
                labelRes = R.string.native_vs_tween_scenario_alpha,
                currentMode = CurrentAnimationMode.TWEEN,
                durationMs = duration,
                tweenToValues = { _ -> mutableMapOf("alpha" to alphaTo) },
                nativePhases = listOf(
                    NativePhase(duration, NativePhaseType.TO_VALUES) { mutableMapOf("alpha" to alphaTo) }
                )
            )
            R.id.rb_scale -> ScenarioConfig(
                labelRes = R.string.native_vs_tween_scenario_scale,
                currentMode = CurrentAnimationMode.TWEEN,
                durationMs = duration,
                tweenToValues = { mutableMapOf("scaleX" to scaleTo, "scaleY" to scaleTo) },
                nativePhases = listOf(
                    NativePhase(duration, NativePhaseType.TO_VALUES) { mutableMapOf("scaleX" to scaleTo, "scaleY" to scaleTo) }
                )
            )
            R.id.rb_rotation -> ScenarioConfig(
                labelRes = R.string.native_vs_tween_scenario_rotation,
                currentMode = CurrentAnimationMode.TWEEN,
                durationMs = duration,
                tweenToValues = { state -> mutableMapOf("rotation" to state.rotation + rotationDelta) },
                nativePhases = listOf(
                    NativePhase(duration, NativePhaseType.TO_VALUES) { state -> mutableMapOf("rotation" to state.rotation + rotationDelta) }
                )
            )
            R.id.rb_multi_property -> ScenarioConfig(
                labelRes = R.string.native_vs_tween_scenario_multi_property,
                currentMode = CurrentAnimationMode.TWEEN,
                durationMs = duration,
                tweenToValues = { view ->
                    mutableMapOf(
                        "x" to view.x + moveDeltaX,
                        "y" to view.y + moveDeltaY,
                        "scaleX" to scaleTo,
                        "scaleY" to scaleTo,
                        "rotation" to view.rotation + rotationDelta,
                        "alpha" to alphaTo
                    )
                },
                viewPropertyAnimation = { view ->
                    view.animate()
                        .x(view.x + moveDeltaX)
                        .y(view.y + moveDeltaY)
                        .scaleX(scaleTo)
                        .scaleY(scaleTo)
                        .rotation(view.rotation + rotationDelta)
                        .alpha(alphaTo)
                }
            )
            R.id.rb_dsl_varied -> ScenarioConfig(
                labelRes = R.string.native_vs_tween_scenario_dsl_varied,
                currentMode = CurrentAnimationMode.DSL_VARIED,
                durationMs = duration,
                deltaX = moveDeltaX,
                deltaY = moveDeltaY,
                scaleTo = scaleTo,
                rotationDelta = rotationDelta,
                alphaTo = alphaTo
            )
            R.id.rb_shared_progress, R.id.rb_shared_matrix,
            R.id.rb_dsl_single, R.id.rb_dsl_group, R.id.rb_dsl_matrix -> ScenarioConfig(
                labelRes = when (scenario) {
                    R.id.rb_dsl_single -> R.string.native_vs_tween_scenario_dsl_single
                    R.id.rb_dsl_group -> R.string.native_vs_tween_scenario_dsl_group
                    R.id.rb_dsl_matrix -> R.string.native_vs_tween_scenario_dsl_matrix
                    R.id.rb_shared_matrix -> R.string.native_vs_tween_scenario_shared_matrix
                    else -> R.string.native_vs_tween_scenario_shared_progress
                },
                currentMode = when (scenario) {
                    R.id.rb_dsl_single -> CurrentAnimationMode.DSL_SINGLE
                    R.id.rb_dsl_group, R.id.rb_dsl_matrix -> CurrentAnimationMode.DSL_GROUP
                    else -> CurrentAnimationMode.TWEEN_SHARED
                },
                useAnimationMatrix = useMatrix,
                durationMs = duration,
                deltaX = moveDeltaX,
                deltaY = moveDeltaY,
                scaleTo = scaleTo,
                rotationDelta = rotationDelta,
                alphaTo = alphaTo,
                viewPropertyAnimation = { view ->
                    view.animate()
                        .translationX(moveDeltaX)
                        .translationY(moveDeltaY)
                        .scaleX(scaleTo)
                        .scaleY(scaleTo)
                        .rotation(rotationDelta)
                        .alpha(alphaTo)
                }
            )
            R.id.rb_complex_combo -> ScenarioConfig(
                labelRes = R.string.native_vs_tween_scenario_complex_combo,
                currentMode = CurrentAnimationMode.TWEEN_COMPLEX_CHAIN,
                durationMs = duration,
                waitDurationMs = waitDuration,
                deltaX = moveDeltaX,
                deltaY = moveDeltaY,
                alphaTo = alphaTo,
                scaleTo = scaleTo,
                rotationDelta = rotationDelta,
                nativePhases = listOf(
                    NativePhase(duration, NativePhaseType.TO_VALUES) { state ->
                        mutableMapOf(
                            "alpha" to alphaTo,
                            "x" to state.x + moveDeltaX,
                            "y" to state.y + moveDeltaY
                        )
                    },
                    NativePhase(duration, NativePhaseType.TO_VALUES) { state ->
                        mutableMapOf("rotation" to state.rotation + rotationDelta)
                    },
                    NativePhase(waitDuration, NativePhaseType.WAIT),
                    NativePhase(duration, NativePhaseType.TO_VALUES) { state ->
                        mutableMapOf(
                            "x" to state.x,
                            "y" to state.y
                        )
                    },
                    NativePhase(duration, NativePhaseType.TO_VALUES) { state ->
                        mutableMapOf(
                            "scaleX" to scaleTo,
                            "scaleY" to scaleTo,
                            "rotation" to state.rotation + rotationDelta * 2
                        )
                    }
                )
            )
            else -> ScenarioConfig(
                labelRes = R.string.native_vs_tween_scenario_move,
                currentMode = CurrentAnimationMode.TWEEN,
                durationMs = duration,
                tweenToValues = { state -> mutableMapOf("x" to state.x + moveDeltaX) },
                nativePhases = listOf(
                    NativePhase(duration, NativePhaseType.TO_VALUES) { state -> mutableMapOf("x" to state.x + moveDeltaX) }
                )
            )
        }
    }

    private fun resetTargets() {
        benchmarkCancelled = true
        if (!targetsInitialized) return
        val count = selectedTargetCount()
        if (isPreparingTargets || preparedTargetCount < count) {
            requestTargetPreparation(count, resetWhenReady = true)
            return
        }
        resetPreparedTargetsOnly()
        tvStatus.text = getString(R.string.native_vs_tween_status_idle)
        clearResults()
    }

    private fun prepareTargetsForRun() {
        stopRunningAnimations()
        tweenTargets.forEach { resetView(it) }
        nativeTargets.forEach { resetView(it) }
    }

    private fun resetPreparedTargetsOnly() {
        prepareTargetsForRun()
    }

    private fun resetView(target: View) {
        // 网格坐标由布局决定，不能把布局前读取的 (0, 0) 当作所有 View 的起点。
        target.translationX = 0f
        target.translationY = 0f
        target.alpha = 1f
        target.rotation = 0f
        target.scaleX = 1f
        target.scaleY = 1f
    }

    private fun clearResults() {
        tvTweenResult.text = getString(R.string.native_vs_tween_result_tween_idle)
        tvNativeResult.text = getString(R.string.native_vs_tween_result_native_idle)
    }

    private fun stopRunningAnimations() {
        animationGeneration++
        activeCollector?.cancel()
        activeCollector = null
        runningDslTargets?.forEach { it.stopAction() }
        runningDslTargets = null
        runningDslGroup?.stop()
        runningDslGroup = null
        runningTweens.forEach { it.stop().remove() }
        runningTweens.clear()
        runningNativeAnimators.forEach { it.cancel() }
        runningNativeAnimators.clear()
        runningViewAnimators.forEach { it.cancel() }
        runningViewAnimators.clear()
    }

    private fun buildComparisonSummary(
        config: ScenarioConfig,
        targetCount: Int,
        currentStats: BenchmarkStats,
        nativeStats: BenchmarkStats
    ): String {
        return getString(
            R.string.native_vs_tween_compare_done,
            getString(config.labelRes),
            targetCount,
            currentStats.avgFrameDeltaMs,
            currentStats.avgJankCount,
            config.nativeName,
            nativeStats.avgFrameDeltaMs,
            nativeStats.avgJankCount
        )
    }

    private fun formatStats(title: String, stats: BenchmarkStats): String {
        val summary = getString(
            R.string.native_vs_tween_stats_template,
            title,
            stats.avgElapsedMs,
            stats.avgFrameDeltaMs,
            stats.maxFrameDeltaMs,
            stats.avgFps,
            stats.avgJankCount,
            stats.avgCpuMs
        )
        val allocated = stats.avgAllocatedKiB ?: return summary
        return summary + getString(R.string.native_vs_tween_allocated, allocated)
    }

    private fun visibleTweenTargets(): List<View> = tweenTargets.take(selectedTargetCount().coerceAtMost(preparedTargetCount))

    private fun visibleNativeTargets(): List<View> = nativeTargets.take(selectedTargetCount().coerceAtMost(preparedTargetCount))

    private fun selectedTargetCount(): Int {
        return when (rgTargetCount.checkedRadioButtonId) {
            R.id.rb_target_100 -> 100
            R.id.rb_target_1000 -> 1_000
            R.id.rb_target_2000 -> 2_000
            R.id.rb_target_3000 -> 3_000
            else -> 10
        }
    }

    private fun applyVisibleTargetCount() {
        val count = selectedTargetCount().coerceAtMost(preparedTargetCount)
        layoutTargets(flTweenTargets, tweenTargets, count)
        layoutTargets(flNativeTargets, nativeTargets, count)
    }

    private fun computeMoveDeltaX(): Float {
        val width = flTweenTargets.width.coerceAtLeast(dp(120))
        return (width * 0.25f).coerceAtMost(dp(64).toFloat()).coerceAtLeast(dp(24).toFloat())
    }

    private fun computeMoveDeltaY(): Float {
        val height = flTweenTargets.height.coerceAtLeast(dp(120))
        return (height * 0.16f).coerceAtMost(dp(48).toFloat()).coerceAtLeast(dp(16).toFloat())
    }

    private fun dp(value: Int): Int {
        return (resources.displayMetrics.density * value).toInt()
    }

    private fun parsePositiveLong(text: String, defaultValue: Long = DEFAULT_DURATION_MS): Long {
        return text.toLongOrNull()?.takeIf { it > 0 } ?: defaultValue
    }

    private fun parsePositiveInt(text: String, defaultValue: Int = DEFAULT_ITERATIONS): Int {
        return text.toIntOrNull()?.takeIf { it > 0 } ?: defaultValue
    }

    override fun onDestroy() {
        benchmarkCancelled = true
        onBenchmarkSample = null
        preparationGeneration++
        super.onDestroy()
        stopRunningAnimations()
    }

    private fun allocatedBytes(): Long? = if (Build.VERSION.SDK_INT >= 23) {
        Debug.getRuntimeStat("art.gc.bytes-allocated")?.toLongOrNull()
    } else null

    // 每轮创建一次，在启动动画前计量，包含创建和绑定，排除重置与预热。
    private inner class FrameCollector(private var lastFrameNanos: Long) : Choreographer.FrameCallback {
        private val trace = if (onBenchmarkSample != null) LongArray(1024) else null
        private fun gcCount() = if (trace != null && Build.VERSION.SDK_INT >= 23) {
            Debug.getRuntimeStat("art.gc.gc-count")?.toLongOrNull()
        } else null
        private val gcBefore = gcCount()
        private val allocatedBefore = allocatedBytes()
        private val cpuBefore = Debug.threadCpuTimeNanos()
        private var launchStart = 0L
        private var launchNanos = 0L
        private var totalNanos = 0L
        private var maxNanos = 0L
        private var jankCount = 0
        private var intervals = 0
        private var running = false

        fun start() {
            activeCollector?.cancel()
            activeCollector = this
            running = true
            Choreographer.getInstance().postFrameCallback(this)
            if (trace != null) launchStart = System.nanoTime()
        }

        fun markLaunched() {
            if (trace != null) launchNanos = System.nanoTime() - launchStart
        }

        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            recordFrame(frameTimeNanos)
            Choreographer.getInstance().postFrameCallback(this)
        }

        private fun recordFrame(frameNanos: Long) {
            val delta = frameNanos - lastFrameNanos
            if (delta <= 0L) return
            if (trace != null && intervals < trace.size) trace[intervals] = delta
            intervals++
            totalNanos += delta
            maxNanos = maxOf(maxNanos, delta)
            if (delta > 24_000_000L) jankCount++
            lastFrameNanos = frameNanos
        }

        fun stopAndBuild(elapsedMs: Long, endNanos: Long): RunMetrics {
            val cpuMs = (Debug.threadCpuTimeNanos() - cpuBefore) / 1_000_000.0
            val allocated = allocatedBefore?.let { before -> allocatedBytes()?.minus(before) }
            // 最后一帧的完成回调与采样回调可能先后互换，按 VSYNC 时间戳去重。
            recordFrame(endNanos)
            cancel()
            val safeElapsedMs = elapsedMs.coerceAtLeast(1L).toDouble()
            val avgFrameMs = totalNanos / 1_000_000.0 / intervals.coerceAtLeast(1)
            return RunMetrics(
                elapsedMs = safeElapsedMs,
                avgFrameDeltaMs = avgFrameMs,
                maxFrameDeltaMs = maxNanos / 1_000_000.0,
                jankCount = jankCount.toDouble(),
                cpuMs = cpuMs,
                allocatedKiB = allocated?.div(1024.0),
                launchNanos = launchNanos,
                gcCount = gcBefore?.let { before -> gcCount()?.minus(before) },
                frameGaps = trace?.copyOf(minOf(intervals, trace.size)),
                frameCount = intervals
            )
        }

        fun cancel() {
            running = false
            Choreographer.getInstance().removeFrameCallback(this)
            if (activeCollector === this) activeCollector = null
        }
    }

    private data class ScenarioConfig(
        val labelRes: Int,
        val currentMode: CurrentAnimationMode,
        val durationMs: Long,
        val nativeDurationScale: Float = 1f,
        val useAnimationMatrix: Boolean = false,
        val tweenToValues: ((View) -> MutableMap<String, Number>)? = null,
        val nativePhases: List<NativePhase> = emptyList(),
        val viewPropertyAnimation: ((View) -> ViewPropertyAnimator)? = null,
        val waitDurationMs: Long = 0L,
        val deltaX: Float = 0f,
        val deltaY: Float = 0f,
        val alphaTo: Float = 1f,
        val scaleTo: Float = 1f,
        val rotationDelta: Float = 0f
    ) {
        val nativeName get() = when {
            viewPropertyAnimation != null || currentMode == CurrentAnimationMode.DSL_VARIED -> "ViewPropertyAnimator"
            nativePhases.size == 1 -> "ObjectAnimator"
            else -> "AnimatorSet"
        }
    }

    private enum class CurrentAnimationMode {
        TWEEN,
        TWEEN_SHARED,
        DSL_SINGLE,
        DSL_VARIED,
        DSL_GROUP,
        TWEEN_COMPLEX_CHAIN
    }

    private data class NativePhase(
        val durationMs: Long,
        val type: NativePhaseType,
        val valueResolver: ((View) -> MutableMap<String, Number>)? = null
    )

    private enum class NativePhaseType {
        TO_VALUES,
        WAIT
    }

    internal data class RunMetrics(
        val elapsedMs: Double,
        val avgFrameDeltaMs: Double,
        val maxFrameDeltaMs: Double,
        val jankCount: Double,
        val cpuMs: Double,
        val allocatedKiB: Double?,
        val launchNanos: Long,
        val gcCount: Long?,
        val frameGaps: LongArray?,
        val frameCount: Int
    )

    private class BenchmarkMetrics {
        private val runs = mutableListOf<RunMetrics>()

        fun add(metrics: RunMetrics) {
            runs.add(metrics)
        }

        fun toStats(): BenchmarkStats {
            val avgFrameMs = runs.map { it.avgFrameDeltaMs }.average()
            return BenchmarkStats(
                avgElapsedMs = runs.map { it.elapsedMs }.average(),
                avgFrameDeltaMs = avgFrameMs,
                maxFrameDeltaMs = runs.maxOfOrNull { it.maxFrameDeltaMs } ?: 0.0,
                avgFps = if (avgFrameMs > 0.0) 1000.0 / avgFrameMs else 0.0,
                avgJankCount = runs.map { it.jankCount }.average(),
                avgCpuMs = runs.map { it.cpuMs }.average(),
                avgAllocatedKiB = runs.mapNotNull { it.allocatedKiB }.takeIf { it.isNotEmpty() }?.average()
            )
        }
    }

    private data class BenchmarkStats(
        val avgElapsedMs: Double,
        val avgFrameDeltaMs: Double,
        val maxFrameDeltaMs: Double,
        val avgFps: Double,
        val avgJankCount: Double,
        val avgCpuMs: Double,
        val avgAllocatedKiB: Double?
    )
}
