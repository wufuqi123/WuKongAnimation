# WuKongAnimation 性能复测

通过 Demo 的真实控件启动动画。每个场景、数量和时长组合都先为两侧各预热一次。正式轮次交替改变先后顺序。计时结束后、视图复位前检查每个方块的平移、缩放、旋转和透明度。两侧同一位置的终值允许 0.001 以内的浮点差异。矩阵模式还会检查预热期间的矩阵以及动画结束后的清理。

| 测试参数 | 负载 | 每侧正式轮数 |
| --- | --- | ---: |
| `smoke` | 10 个 View，独立参数、DSL 矩阵及复杂编排，每段 150 ms | 2 |
| `full` | 12 个场景，各测 10、100、1000、2000、3000 个 View，每段 600 ms | 4 |
| `extra` | DSL 逐个和独立参数，各测 1000 和 3000 个 View，每段 150、600、1000 ms | 4、12、4 |
| `lifecycle` | 独立动画的启动、首次更新、替换、停止、排空队列，分别测 1、10、100、1000、3000 个 View | 30 |

## 在本地运行

使用 Android 10 及以上设备并保持屏幕亮起、Demo 在前台。库支持的最低系统版本不变。测试页校准了系统动画时长倍率，系统需要启用动画。原始数据写入 Demo 的私有目录。测试 APK 使用 AndroidJUnitRunner。仅在显式传入 `perf` 参数时运行这组长测试。 测试窗口会请求保持亮屏和当前方向。请让 Demo 留在前台，避免旋转、切换应用或触摸屏幕影响采样。

默认使用系统调度。要复测高刷新率，可将下方 `$refreshArgs` 改为 `@('-e','refreshHz','120')`，并使用另一输出目录。此参数只向测试窗口申请刷新率，不修改系统设置。面板刷新率与应用收到的 VSYNC 频率可能不同，请结合 `cadence.csv` 和原始时间戳核对。

以下 PowerShell 示例使用本地 MuMu 端口、JDK 11 和 Node.js 18 及以上版本。根据实际设备替换序列号。完整测试和加测通常需要约 12 分钟。

```powershell
$serial = '127.0.0.1:16384'
$refreshArgs = @()
$out = 'build/wukong-check/comprehensive'
New-Item -ItemType Directory -Path $out -Force | Out-Null
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
if ($LASTEXITCODE -ne 0) { throw 'Build failed' }
adb -s $serial install -r app/build/outputs/apk/debug/app-debug.apk
if ($LASTEXITCODE -ne 0) { throw 'Demo install failed' }
adb -s $serial install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
if ($LASTEXITCODE -ne 0) { throw 'Test install failed' }
foreach ($suite in 'smoke','full','extra','lifecycle') {
    $testClass = if ($suite -eq 'lifecycle') { 'ActionLifecyclePerformanceTest' } else { 'AnimationPerformanceTest' }
    $log = adb -s $serial shell am instrument -w -e class "com.example.hehe.$testClass" -e perf $suite @refreshArgs com.example.hehe.test/androidx.test.runner.AndroidJUnitRunner
    $log | Set-Content -Encoding UTF8 "$out/$suite.log"
    if (!($log -match 'OK \(1 test\)')) { throw "Failed $suite" }
    adb -s $serial exec-out run-as com.example.hehe cat "files/animation-$suite.csv" | Set-Content -Encoding ASCII "$out/$suite.csv"
}
node benchmarks/analyze.mjs $out
```

## 单独复测按钮与卡片

使用上面的构建、安装和设备变量。下面的命令独立运行 `SmallViewPerformanceTest`。用不同的目录保存每种代码版本、刷新率和复测批次。

```powershell
$smallOut = Join-Path $out 'small'
New-Item -ItemType Directory -Path $smallOut -Force | Out-Null
$log = adb -s $serial shell am instrument -w -e class com.example.hehe.SmallViewPerformanceTest -e perf small @refreshArgs com.example.hehe.test/androidx.test.runner.AndroidJUnitRunner
$log | Set-Content -Encoding UTF8 "$smallOut/test.log"
if (!($log -match 'OK \(1 test\)')) { throw 'Small view test failed' }
foreach ($name in 'views','batches') {
    adb -s $serial exec-out run-as com.example.hehe cat "files/small-$name.csv" | Set-Content -Encoding ASCII "$smallOut/$name.csv"
    if ($LASTEXITCODE -ne 0) { throw "Extraction failed for $name" }
}
```

- `views.csv` 共 80 行样本。4 个场景在同一批带文字的控件上交替启动 WuKong 和 `ViewPropertyAnimator`，每侧预热 2 轮、正式 10 轮。每轮核对焦点、可见性、完成次数和属性终值。启动取中位数，主线程 CPU 取均值，时间字段的原始单位是纳秒。帧率按下方 `fps` 的方法计算。
- `batches.csv` 共 21 行样本，只测 WuKong。每个场景预热 2 批、正式 7 批。每批在同一未挂载的 View 上执行 512 次复位、启动和手动推进至起点、中点、终点。每批的进程分配增量和主线程 CPU 时间各除以 512，分别取均值和中位数。它们反映的是 DSL 调用开销，不能代表实际绘制耗时。
- [平板原始数据](results/2026-12-19-sm-x710-small/)在合并文件前增加三列，分别标明代码版本 `version`、窗口刷新率请求 `mode` 和复测批次 `pass`。详见[测试结果](../README_TWEEN.md#按钮与卡片实测)。

## 非调试包与反复播放

启用 `-PprofileAnimations` 会额外构建 `benchmark` 变体，使用本地测试签名，关闭调试，启用 R8。普通构建和发布签名保持原设置。此变体和 Debug 使用相同的应用 ID，安装会更新设备上的 Demo。以下命令沿用前面的 `$serial`、`$out`、`$refreshArgs`，测试预建动作时使用 `$reuse = 'true'`，每次都重新定义动作时使用 `'false'`。

```powershell
.\gradlew.bat --offline -PprofileAnimations :app:assembleBenchmark :app:assembleBenchmarkAndroidTest
if ($LASTEXITCODE) { throw 'Build failed' }
foreach ($apk in 'app/build/outputs/apk/benchmark/app-benchmark.apk','app/build/outputs/apk/androidTest/benchmark/app-benchmark-androidTest.apk') {
    adb -s $serial install -r $apk
    if ($LASTEXITCODE) { throw 'Install failed' }
}
$reuse = 'true'
$log = adb -s $serial shell am instrument -w -r -e class com.example.hehe.SmallViewPerformanceTest -e perf small -e reuse $reuse -e exportCsv true @refreshArgs com.example.hehe.test/androidx.test.runner.AndroidJUnitRunner
if (!($log -match 'OK \(1 test\)')) { throw 'Small view test failed' }
foreach ($name in 'views','batches') {
    $line = $log | Where-Object { $_ -match "^INSTRUMENTATION_STATUS: small_$name=" } | Select-Object -First 1
    if (!$line) { throw "Missing $name" }
    $bytes = [Convert]::FromBase64String(($line -split '=', 2)[1].Trim())
    [IO.File]::WriteAllBytes((Join-Path $out "$name.csv"), $bytes)
}
```

`exportCsv` 在全部采样后通过 instrumentation 返回 CSV。预建模式下，悟空为每个控件复用动作定义和 ActionSet。原生复用 `ViewPropertyAnimator`、时长、插值器和 Runnable，每次重新指定要播放的属性和结束回调。两边都在点击模拟前完成准备。`setup_ns` 只在每个场景、引擎、批次的第一轮记录一次准备时间，后续填 0。首次加载类可计入准备时间，不能把它当作每次播放成本。分配批测始终只统计 WuKong，预建模式把构建放在批次外。

[启动专项数据](results/2026-12-19-sm-x710-startup/)的 `version` 列区分 `debug`（普通 DSL）、`r8_before` 和 `r8_after`（按属性编号绑定等优化前后）、`r8_reuse`（预建）与 `speed_reuse`（预建加提前编译）。`mode` 为刷新率请求，`pass` 为复测批次。普通 DSL 在归档时将 `setup_ns` 补为 0。每种配置和模式复测两批，分别取 20 轮的启动中位数和 CPU 均值。预建测试复用了定义，普通测试每次都定义动作。

要复现单独列出的提前编译实验，在安装非调试包后、运行测试前，分别对 Demo 和测试包执行 `adb -s $serial shell cmd package compile -m speed -f com.example.hehe` 和 `adb -s $serial shell cmd package compile -m speed -f com.example.hehe.test`。普通安装对照直接运行测试即可。

## 主线程 CPU 分段诊断

[平板分段汇总](results/2026-12-19-sm-x710-cpu/summary.csv)与[三批逐轮数据](results/2026-12-19-sm-x710-cpu/)来自 SM-X710 上的独立诊断。启用 R8，预建动画，窗口请求 120 Hz。每批 4 个场景，每侧每场景测 10 轮，共 240 轮。临时测试在每帧动画回调的前后读取主线程 CPU 时间，检查首个控件的属性变化和全部完成回调是否落在计时区间内。常规跑分不含这些额外计时操作。

`wukong_minus_native` 表示悟空减去原生。汇总表中 `launch_ms` 为启动时的主线程 CPU 用时，`middle_us_per_frame` 为去掉首尾帧后的平均每帧用时，`outside_ms` 为整轮扣除启动和帧内计时区间后的剩余 CPU 用时。计时区间可能包含其他主线程任务，不能据此确定某个函数的耗时。

## 解读数据

- `lifecycle.csv` 单独记录动作管理 CPU 时间，单位为 ns。每档预热 5 轮，正式测试 30 轮。在未挂载窗口的 View 上手动推进 300 ms，替换原动画，再推进 100 ms 后停止并清理。测试检查取消回调、位置及队列状态，不统计屏幕帧率。省略该测试时，请使用不含旧版 `lifecycle.csv` 的新目录。

- `full.csv` 和 `extra.csv` 共 640 条正式采样。`frame_gaps_ns` 按时间顺序以竖线分隔每次 VSYNC 回调间隔。每次运行同一套测试会更新对应的文件。短测单独保存。
- `analyze.mjs` 核对样本数量、执行顺序、帧间隔和终值异常计数。通过后生成 `performance.html`、`summary.csv` 和 `cadence.csv`。用浏览器本地打开报告，可按场景、数量或时长查看对照。
- `cadence.csv` 按组记录回调间隔分布，分为小于 12.5 ms、12.5 至 24 ms、超过 24 ms 三档。12.5 ms 是 120 Hz 与 60 Hz 单个刷新周期的中点，用于描述节奏分布。三个区间都不能直接换算成屏幕丢帧数。
- `first_over24`、`interior_over24` 和 `last_over24` 分别统计每轮首个、中间和末尾间隔超过 24 ms 的次数。去掉每轮首尾后仍有间隔的轮数记为 `interior_runs`。中段 FPS 先逐轮计算剩余间隔的均值，再以 1000 除以这些均值的平均数。中段 P95 和 P99 合并剩余间隔计算，仍可能包含推迟的绑定及复杂编排中的等待。
- 原生单项对照为 `ObjectAnimator`，六属性为 `ViewPropertyAnimator`，复杂编排为 `AnimatorSet`。复杂编排合计 3400 ms，包含 1000 ms 等待。独立参数模式按索引计算各 View 的属性终值，时长为输入值的 70% 至 100%。Demo 使用无重叠绘制的纯色方块。
- `launch` 是创建和启动整批动画调用的墙钟时间。延迟到首帧的绑定计入 `cpu` 和 `elapsed`。`cpu` 为主线程累计 CPU 时间，`elapsed` 为整轮到结束后下一帧的墙钟耗时，均以 ms 计。`alloc` 是 ART 进程分配差值，单位为 KiB，受计数粒度和进程内其他分配影响。零读数也可能来自采样粒度。`gc` 汇总该组全部正式轮次的 GC 次数。
- `fps` 为 1000 除以各轮平均帧间隔的均值。`p95` 和 `p99` 使用本组全部间隔的最近秩分位数。`slow` 统计超过 24 ms 的间隔，`slowPct` 为其占比，`jank` 为每轮平均次数。该阈值针对 60 Hz 环境。Choreographer 反映主线程回调节奏，不能直接测出 GPU 呈现帧数。
- 两侧在采样之前取得相同数量的 View 引用，计时区间不包含测试页面复制列表、复位、终值核对或写文件。旧版页面的单项原生封装、缓动及列表分配口径有差异，跨版本比较请在同一套测试工具下重新测量。
