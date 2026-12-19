```
    一个优雅的代码动画库。支持直接函数调用和链式调用。内部封装Tween来作为动画内核。
```

#### 文档导航

- [Kotlin 使用文档（当前页）](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)
- [Java 使用文档](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)
- [Tween 使用文档](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_TWEEN.md)
- [Tween 性能对比说明](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_TWEEN.md#tween-性能对比说明)

#### Demo展示

##### [github Demo apk下载](https://github.com/wufuqi123/WuKongAnimation/raw/main/apk/app-release.apk)   [码云 Demo apk下载](https://gitee.com/wu_fuqi/WuKongAnimation/raw/master/apk/app-release.apk)
1. github Demo apk 二维码

    ![下载二维码](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/img/github_apk.png)

1. 国内 Demo apk 二维码

    ![下载二维码](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/img/QRCode_258.png)

#### 图片和动画看不到
##### [码云链接请进入](https://gitee.com/wu_fuqi/WuKongAnimation/blob/master/README.md)

#### 性能对比说明（摘要）

如果你要看性能，请优先看 `Demo` 里的原生动画 vs WuKong 页面，并结合 [`README_TWEEN.md`](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_TWEEN.md) 的说明自己在本地复测。

参数参考：
- `scenario` 支持单项动画、六属性动画和 `complex-combo`。所有六属性场景都与 `ViewPropertyAnimator` 对照。业务层可选择「六属性 DSL 逐个」「六属性 DSL 独立参数」「六属性 DSL 分组」或「六属性 DSL 矩阵」。
- `duration(ms)`：单段动画时长
- `iterations`：预热 1 次后，正式统计的轮数
- `view count`：同一轮里同时执行动画的 view 数量

历史 `complex-combo` 数据的测试环境：
- Android 16
- 存储 6G
- 内存 512MB
- CPU cores 14

DSL 场景包含动作构建、启动、逐帧更新和完成回调。其余场景直接使用 Tween。比较不同写法时，请保持时长、轮数和 View 数量一致，并一起观察主线程 CPU 时间、分配量和帧间隔。

更完整的性能对比说明见：[`README_TWEEN.md`](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_TWEEN.md#tween-性能对比说明)

#### 当前介绍kotlin使用方式
##### [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)
[java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)


#### 基础功能
1. 添加依赖

    请在 build.gradle 下添加依赖。

    ``` 
        implementation 'cn.wufuqi:WuKongAnimation:1.1.0'
    ```

    本文的集合 DSL、并行动作自动合并和共享矩阵改动尚未发布。体验这些功能时，请使用本仓库 Demo 的本地模块依赖 `implementation project(path: ':wukonganimation')`，或使用从当前源码构建的 AAR。只选一种依赖方式。

2. 设置jdk8或更高版本

    因为本sdk使用了jdk8才能使用的 Lambda 表达式，所以要在 build.gradle 下面配置jdk8或以上版本。

    ``` 
    android {
        ....

        compileOptions {
            sourceCompatibility JavaVersion.VERSION_1_8
            targetCompatibility JavaVersion.VERSION_1_8
        }
        
    }
    ```

3. 初始化SDK
    ``` java
        ActionManager.init(mApplication) // 尽可能早，推荐在Application中初始化
    ```

4. view.wukong 方式使用动画
    ``` java
        //当前为kotlin代码
        //默认顺序执行，并且会自动 start()
        view.wukong {
            fadeIn(time)
        }
    ```

5. runAction方式使用动画  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)
    ``` java
        //当前为kotlin代码
        view.runAction(Action.fadeIn(time))//执行渐入动画
    ```

6. 链式动画  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)
     ``` java
        //当前为kotlin代码
        //执行渐入动画
        view.createAction()
            .fadeIn(time)
            .start()
    ```

7. Tween 动画  [Tween动画请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_TWEEN.md)
    ``` java
        //当前为kotlin代码
        //执行渐入动画
        //当前动画不会重复使用建议调用 setExpire(true)
        TweenManager.builder(runView)
            .to(mutableMapOf("alpha" to 1))
            .time(time)
            .setExpire(true)
            .start()
    ```

#### 动画使用
    接下来介绍 <链式动画> 和 <action动画> <WuKong Kotlin DSL>的使用方式。
##### [Tween动画](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_TWEEN.md)不在当前文档讲述。

##### WuKong Kotlin DSL

使用时建议导入：`com.wukonganimation.action.extend.*`

```kotlin
view.wukong {
    fadeIn(300)

    // 这里是并行执行
    spawn {
        fadeOut(300)
        rotateBy(300, 180f)

        // 如果这里想要“里面顺序执行”，请用 sequence
        sequence {
            moveTo(300, 100f, 100f)
            scaleTo(300, 1.2f, 1.2f)
            wait(1000)
            callFunc {
                // 回调
            }
        }
    }

    rotateBy(300, 360f)
    callFunc {
        // 整段顺序动画结束后的回调节点
    }
}
```

说明：
- `view.wukong {}` 顶层默认是顺序执行，并且会自动 `start()`。
- `spawn {}` 内部是并行执行。
- `sequence {}` 内部是顺序执行。
- 如果你需要顶层并行，可以使用 `view.wukongSpawn { ... }`。

##### 按钮与卡片

按钮按下和松开时可以复用同一个函数。新动作会替换这个按钮的旧动作，从当前缩放继续播放。

```kotlin
fun showPressed(button: View, pressed: Boolean) {
    val scale = if (pressed) 0.92f else 1f
    button.wukong { scaleTo(160, scale, scale) }
}
```

单个 View 的淡入淡出或双轴缩放会自动使用更少的临时对象，保留 Tween 的暂停、调速和取消能力。卡片同时移动、缩放和淡出时，用同一时长的 `spawn` 即可。参见[按钮与卡片实测](README_TWEEN.md#按钮与卡片实测)。

反复触发相同的反馈时，可以在绑定 View 时调用 `prepareWukong`，把动作定义保存在控件或 ViewHolder 中。每次触发只调用 `start()`。配置块只执行一次，`callFunc` 在每次播放到对应步骤时执行。

```kotlin
import com.wukonganimation.action.extend.prepareWukong

val press = button.prepareWukong { scaleTo(160, 0.92f, 0.92f) }
val release = button.prepareWukong { scaleTo(160, 1f, 1f) }

// 在已有的按下和松开事件中调用
fun updatePressed(pressed: Boolean) {
    if (pressed) press.start() else release.start()
}
```

预建时不启动动画。重播会替换同一 View 的旧动作，重新读取当前属性并计算相对目标。`press.stop()` 只停止这份预建动作，`button.stopAction()` 停止该 View 当前的动作。预建对象持有 View 引用，建议与 View 同生命周期。每次都要改变目标或时长时，直接使用 `wukong`。参见[启动与 CPU 实测](README_TWEEN.md#启动与-cpu-实测)。

##### 每个 View 独立播放

当前源码中，单个 View 的 `spawn` 会自动把兼容的内置属性动作合并到一个 Tween。`runAction(Action.spawn(...))`、`createSpawnAction()` 和 DSL 都能使用这个优化。动作需具有相同的正时长、共用同一个内置缓动实例，且写入的属性轴互不冲突。默认缓动也能合并。含有自定义缓动、回调、嵌套动作或不满足上述条件时，各分支独立运行。

例如在每个列表项上调用以下函数。每个 View 都有自己的时长、起点、终值和完成回调。重复调用只替换当前 View 上的独立动作，取消时调用 `view.stopAction()`。

```kotlin
fun animateItem(view: View, duration: Long, dx: Float, angle: Float, onEnd: () -> Unit) {
    view.wukong {
        spawn {
            moveBy(duration, dx, 35f)
            scaleTo(duration, 1.35f, 1.35f)
            rotateBy(duration, angle)
            fadeTo(duration, 0.35f)
        }
        callFunc { onEnd() }
    }
}
```

这四个动作在每个 View 内合并成一个 Tween，直接保存属性顺序和数值。每个 View 仍通过 setter 更新，播放期间可读取真实属性。不同 View 之间无需匹配参数，也不会自动共享矩阵。

##### 多个 View 共用一段动作

如果一组 View 同步运动，可以直接对非空集合调用 `wukong`。以下四个动作合并后，整组只需要一个 Tween。

```kotlin
import com.wukonganimation.action.extend.*

// tiles 是非空的 List<View>。移除参数即可使用普通属性更新。
val animation = tiles.wukong(useAnimationMatrix = true) {
    spawn {
        moveBy(600, 60f, 35f)
        scaleTo(600, 1.35f, 1.35f)
        rotateBy(600, 180f)
        fadeTo(600, 0.35f)
    }
    callFunc { /* 整组完成一次 */ }
}
```

- 请先初始化 `ActionManager`，在主线程启动动画。集合会在构造时复制。`moveBy`、`scaleBy` 和 `rotateBy` 按每个成员的起点加上增量。`moveTo` 指定父容器内的目标坐标。
- 集合也可调用 `wukongSequence`、`wukongSpawn`、`createAction`、`createSequenceAction`、`createSpawnAction` 和 `runAction`。整组共享进度，每个 `callFunc` 节点执行一次。
- `animation.stop()`、对任一成员调用 `stopAction()` 或为该成员启动新 Action，都会停止整组。需要逐个取消、错峰或独立回调时，继续使用单 View 写法。
- 默认通过属性 setter 更新。需要在播放时读取真实属性值或根据变换位置处理点击时，保留默认设置。Android 10 及以上的大量相同二维变换可显式开启[共享矩阵](README_TWEEN.md#多个-view-共享矩阵)。变换起点、终值或旋转中心不兼容时自动使用普通属性更新。

#### 透明度渐变动画

#### ![fade](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/gif/fade.gif)

1. WuKong Kotlin DSL使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //执行渐入动画
        view.wukong {
             fadeIn(time)
        }
        
        //执行渐出动画
        view.wukong {
             fadeOut(time)
        }
   
        //指定透明度
        view.wukong {
             fadeTo(time,0f) //透明度传入 0-1
        }

    ```

   停止动画
    ``` java
        //当前为kotlin代码
        view.stopWukong()
        //或者
        view.stopAction()
    ```

1. 链式使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //执行渐入动画
        view.createAction()
            .fadeIn(time)
            .start()

        
        //执行渐出动画
        view.createAction()
            .fadeOut(time)
            .start()

        //指定透明度
        view.createAction()
            .fadeTo(time,0f) //透明度传入 0-1
            .start()
    ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```


2. runAction使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)
    ``` java
        //当前为kotlin代码
        //执行渐入动画
        view.runAction(Action.fadeIn(time))

        //执行渐出动画
        view.runAction(Action.fadeOut(time))

        //指定透明度
        view.runAction(Action.fadeTo(time,0f))//透明度传入 0-1
     ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```


#### 位移动画

#### ![move](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/gif/move.gif)



1. WuKong Kotlin DSL使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //位移到指定位置
        view.wukong {
             moveTo(time,x,y)
        }
        
        //根据当前位置，位移偏移
        view.wukong {
            moveBy(time,x,y)
        }

    ```

   停止动画
    ``` java
        //当前为kotlin代码
        view.stopWukong()
        //或者
        view.stopAction()
    ```


2. 链式使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //位移到指定位置
        view.createAction()
            .moveTo(time,x,y)
            .start()

        
        //根据当前位置，位移偏移
        view.createAction()
            .moveBy(time,x,y)
            .start()

    ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```
    

3. runAction使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)
    ``` java
        //当前为kotlin代码
        //位移到指定位置
        view.runAction(Action.moveTo(time,x,y))

        //根据当前位置，位移偏移
        view.runAction(Action.moveBy(time,x,y))

     ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```


#### 缩放动画

#### ![move](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/gif/scale.gif)


1. WuKong Kotlin DSL使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //缩放到指定大小
        view.wukong {
            scaleTo(time,x,y)
        }
        
        //根据当前大小，大小偏移
        view.wukong {
            scaleeBy(time,x,y)
        }

    ```

   停止动画
    ``` java
        //当前为kotlin代码
        view.stopWukong()
        //或者
        view.stopAction()
    ```

1. 链式使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //缩放到指定大小
        view.createAction()
            .scaleTo(time,x,y)
            .start()

        
        //根据当前大小，大小偏移
        view.createAction()
            .scaleBy(time,x,y)
            .start()

    ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```


2. runAction使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)
    ``` java
        //当前为kotlin代码
        //缩放到指定大小
        view.runAction(Action.scaleTo(time,x,y))

        //根据当前大小，大小偏移
        view.runAction(Action.scaleBy(time,x,y))

     ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```


#### 旋转动画

#### ![move](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/gif/rotate.gif)



1. WuKong Kotlin DSL使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //旋转到指定角度
        view.wukong {
            rotateTo(time,rotation)
        }
        
        //根据当前角度，角度偏移
        view.wukong {
            rotateBy(time,rotation)
        }

    ```

   停止动画
    ``` java
        //当前为kotlin代码
        view.stopWukong()
        //或者
        view.stopAction()
    ```


2. 链式使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //旋转到指定角度
        view.createAction()
            .rotateTo(time,rotation)
            .start()

        
        //根据当前角度，角度偏移
        view.createAction()
            .rotateBy(time,rotation)
            .start()

    ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```


3. runAction使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)
    ``` java
        //当前为kotlin代码
        //旋转到指定角度
        view.runAction(Action.rotateTo(time,rotation))

        //根据当前角度，角度偏移
        view.runAction(Action.rotateBy(time,rotation))

     ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```


#### 旋转X坐标动画

#### ![move](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/gif/rotateX.gif)



1. WuKong Kotlin DSL使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //旋转到指定角度
        view.wukong {
            rotateXTo(time,rotateX)
        }
        
        //根据当前角度，角度偏移
        view.wukong {
            rotateXBy(time,rotateX)
        }

    ```

   停止动画
    ``` java
        //当前为kotlin代码
        view.stopWukong()
        //或者
        view.stopAction()
    ```


2. 链式使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //旋转到指定角度
        view.createAction()
            .rotateXTo(time,rotateX)
            .start()

        
        //根据当前角度，角度偏移
        view.createAction()
            .rotateXBy(time,rotateX)
            .start()

    ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```


3. runAction使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)
    ``` java
        //当前为kotlin代码
        //旋转到指定角度
        view.runAction(Action.rotateXTo(time,rotateX))

        //根据当前角度，角度偏移
        view.runAction(Action.rotateXBy(time,rotateX))

     ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```


#### 旋转Y坐标动画

#### ![move](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/gif/rotateY.gif)





1. WuKong Kotlin DSL使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //旋转到指定角度
        view.wukong {
            rotateYTo(time,rotateY)
        }
        
        //根据当前角度，角度偏移
        view.wukong {
            rotateYBy(time,rotateY)
        }

    ```

   停止动画
    ``` java
        //当前为kotlin代码
        view.stopWukong()
        //或者
        view.stopAction()
    ```


2. 链式使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //旋转到指定角度
        view.createAction()
            .rotateYTo(time,rotateY)
            .start()

        
        //根据当前角度，角度偏移
        view.createAction()
            .rotateYBy(time,rotateY)
            .start()

    ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```


3. runAction使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)
    ``` java
        //当前为kotlin代码
        //旋转到指定角度
        view.runAction(Action.rotateYTo(time,rotateY))

        //根据当前角度，角度偏移
        view.runAction(Action.rotateYBy(time,rotateY))

     ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```


#### 顺序动画

#### ![move](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/gif/sequence.gif)



1. WuKong Kotlin DSL使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //透明度渐入后渐出
        view.wukong {
            fadeIn(time)
            fadeOut(time)
        }
   
        //或者
        view.wukongSequence{
            fadeIn(time)
            fadeOut(time)
        }

    ```

   停止动画
    ``` java
        //当前为kotlin代码
        view.stopWukong()
        //或者
        view.stopAction()
    ```



2. 链式使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //透明度渐入后渐出
        view.createSequenceAction()
            .fadeIn(time)
            .fadeOut(time)
            .start()

    ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```

3. runAction使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)
    ``` java
        //当前为kotlin代码
        //透明度渐入后渐出
        runView.runAction(Action.sequence(Action.fadeIn(time), Action.fadeOut(time)))

     ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```


#### 同步动画

#### ![move](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/gif/spawn.gif)


1. WuKong Kotlin DSL使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //同时执行位移和旋转动画
        view.wukongSpawn {
            moveBy(time, x, y)
            rotateBy(time, rotation)
        }

    ```

   停止动画
    ``` java
        //当前为kotlin代码
        view.stopWukong()
        //或者
        view.stopAction()
    ```


2. 链式使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //同时执行位移和旋转动画
        view.createSpawnAction()
            .moveBy(time, x, y)
            .rotateBy(time, rotation)
            .start()

    ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```

3. runAction使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)
    ``` java
        //当前为kotlin代码
        //同时执行位移和旋转动画
        runView.runAction(
            Action.spawn(
                Action.moveBy(time, x, y),
                Action.rotateBy(time, rotation)
            )
        )

     ```

    停止动画  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```


#### 使用回调



1. WuKong Kotlin DSL使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        view.wukong {
            fadeIn(time)
            callFunc {
                Log.i(this::class.java.name, "fadeIn 执行完成")
            }
        }

    ```

   停止动画
    ``` java
        //当前为kotlin代码
        view.stopWukong()
        //或者
        view.stopAction()
    ```


2. 链式使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //渐入后  执行打印
        view.createSequenceAction()
            .fadeIn(time)
            .callFunc {
                Log.i(this::class.java.name, "fadeIn 执行完成")
            }
            .start()

    ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```


3. runAction使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)
    ``` java
        //当前为kotlin代码
        //渐入后  执行打印
        runView.runAction(Action.sequence(Action.fadeIn(time), Action.callFunc {
            Log.i(this::class.java.name, "fadeIn 执行完成")
        }))

     ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```


#### wait调用



1. WuKong Kotlin DSL使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        view.wukong {
            wait(1000)
            fadeIn(time)
        }

    ```

   停止动画
    ``` java
        //当前为kotlin代码
        view.stopWukong()
        //或者
        view.stopAction()
    ```


2. 链式使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        //等待1秒后执行渐入
        view.createSequenceAction()
            .wait(1000)
            .fadeIn(time)
            .start()

    ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```


3. runAction使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)
    ``` java
        //当前为kotlin代码
        //等待1秒后执行渐入
        runView.runAction(Action.sequence(Action.wait(1000),Action.fadeIn(time)))

     ```

    停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```

#### 复杂动画

1. WuKong Kotlin DSL使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        view.wukong {
            //立刻执行渐入动画
            fadeIn(100)
            //100毫秒后执行
            spawn {
                //fadeOut 和 sequence 是并行执行的
                //总时间100毫秒后执行fadeOut
                fadeOut(120)
                sequence {
                    //总时间100毫秒后执行moveTo
                    moveTo(200, 10f, 20f)
                    //总时间300毫秒后执行scaleTo
                    scaleTo(220, 2f, 3f)
                    //总时间520毫秒后执行
                    wait(300)
                    //总时间820毫秒后执行回调
                    callFunc {
                        //820毫秒后打印 callback invoked
                        Log.i("wukong", "callback invoked")
                    }
                }
            }
            //总时间820毫秒后执行rotateBy
            rotateBy(180, 90f)
            //总时间1000毫秒后执行回调
            callFunc {
                //1000毫秒后打印 animation completed
                Log.i("wukong", "animation completed")
            }
        }

    ```

   停止动画
    ``` java
        //当前为kotlin代码
        view.stopWukong()
        //或者
        view.stopAction()
    ```


2. 链式使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        view.createAction()
            .fadeIn(100)
            .spawn(
                SpawnActionBuild()
                    .fadeOut(120)
                    .sequence(
                        SequenceActionBuild()
                            .moveTo(200, 10f, 20f)
                            .scaleTo(220, 2f, 3f)
                            .wait(300)
                            .callFunc {
                                Log.i("wukong", "callback invoked")
                            }
                    )
            )
            .rotateBy(180, 90f)
            .callFunc {
                Log.i("wukong", "animation completed")
            }
            .start()

    ```

   停止动画
    ``` java
        //当前为kotlin代码
        view.stopAction()
    ```



#### 使用缓动函数

缓动函数计算引用 [tween.js](http://tweenjs.github.io/tween.js/) 的缓动函数。

// adapted from https://github.com/tweenjs/tween.js/blob/9f8c56c4d5856a970b45895bb58cd9d1d56cf3ea/src/Easing.ts

[缓动效果](http://tweenjs.github.io/tween.js/examples/03_graphs.html)

默认的缓动函数为 Easing.linear() 



1. WuKong Kotlin DSL使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        view.wukong {
           fadeIn(time,Easing.linear()) //使用线性缓动函数
        }

    ```

   停止动画
    ``` java
        //当前为kotlin代码
        view.stopWukong()
        //或者
        view.stopAction()
    ```


2. 链式使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)

     ``` java
        //当前为kotlin代码
        view.createSequenceAction()
            .fadeIn(time,Easing.linear()) //使用线性缓动函数
            .start()

    ```



3. runAction使用方式  [java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)
    ``` java
        //当前为kotlin代码
        runView.runAction(Action.fadeIn(time,Easing.linear())) //使用线性缓动函数

     ```



#### 设置全局速度


设置全部动画的速度为1倍


``` java

    //设置全部动画的速度为1倍
    TweenManager.speed = 1.0

```


#### 设置全局暂停动画


设置动画全局暂停


``` java

    //设置动画全局暂停
    TweenManager.pause()

```


#### 设置全局恢复动画


设置动画全局恢复


``` java

    //设置动画全局恢复
    TweenManager.pause()

```


#### 检测动画是否正在运行



tween检测是否运行

``` java
    //kotlin 写法
    tween.isRunning
    
    //java写法
    tween.isRunning()
```

action检测是否运行

``` java
    //kotlin 写法
    //只检测单个控件
    view.isRunningAction()
    //检测整个界面
    activity.isRunningAction()
    
    //java写法
    //只检测单个控件
    RunAction.isRunning(view)
    //检测整个界面
    RunAction.isRunning(activity)
```
