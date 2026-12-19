```
    一个优雅的代码动画库。支持直接函数调用和链式调用。内部封装Tween来作为动画内核。
```

#### 文档导航

- [Kotlin 使用文档](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)
- [Java 使用文档（当前页）](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)
- [Tween 使用文档](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_TWEEN.md)
- [Tween 性能对比说明](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_TWEEN.md#tween-性能对比说明)

#### 图片和动画看不到
##### [码云链接请进入](https://gitee.com/wu_fuqi/WuKongAnimation/blob/master/README_JAVA.md)


#### 当前介绍java使用方式
##### [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)
[java使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_JAVA.md)


#### 性能说明

如果你是看 Demo 里的性能对比页，请先看 [`README_TWEEN.md`](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_TWEEN.md#tween-性能对比说明)。

Demo 的六属性 DSL 场景覆盖逐个启动、独立参数、整组启动和整组共享矩阵。Java 链式调用与 Kotlin DSL 共用动作执行逻辑。对每个 View 调用 `new SpawnActionRunBuild(view)` 时，同一个 View 内时长相同且大于零、共用同一个内置缓动实例、属性轴互不冲突的内置并行动作会合并为一个 Tween。不同 View 可以使用不同参数并单独停止。

#### 多个 View 共用一段动作

请使用仓库的本地模块或从当前源码构建的 AAR。`SpawnActionRunBuild` 和 `SequenceActionRunBuild` 都支持传入 `ViewTargets`。初始化 `ActionManager` 后，在主线程传入非空的 View 集合。

```java
import com.wukonganimation.action.chained.SpawnActionRunBuild;
import com.wukonganimation.tween.ViewTargets;

// 第二个参数可省略，默认通过属性 setter 更新。
SpawnActionRunBuild animation = new SpawnActionRunBuild(new ViewTargets(tiles), true)
    .moveBy(600L, 60f, 35f)
    .scaleTo(600L, 1.35f, 1.35f)
    .rotateBy(600L, 180f)
    .fadeTo(600L, 0.35f)
    .start();
```

`moveBy` 和 `rotateBy` 在各成员起点上加上增量。每个回调节点整组执行一次。`animation.stop()`、停止任一成员或替换其 Action 都会停止整组。若需独立控制，请逐个启动。传入 `true` 可在 Android 10 及以上尝试[共享矩阵](README_TWEEN.md#多个-view-共享矩阵)。需要读取逐帧属性值或处理变换后的点击位置时请保留默认模式。

#### 动画使用
    接下来介绍 <链式动画> 和 <action动画> 的使用方式。
##### [Tween动画](https://github.com/wufuqi123/WuKongAnimation/blob/main/README_TWEEN.md)不在当前文档讲述。

#### 透明度渐变动画

#### ![fade](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/gif/fade.gif)

1. 链式使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)

     ``` java
        //当前为java代码
        //执行渐入动画
        new SequenceActionRunBuild(view)
            .fadeIn(time)
            .start()

        
        //执行渐入动画
        new SequenceActionRunBuild(view)
            .fadeOut(time)
            .start()

        //指定透明度
        new SequenceActionRunBuild(view)
            .fadeTo(time,0f) //透明度传入 0-1
            .start()
    ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```


2. runAction使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)
    ``` java
        //当前为java代码
        //执行渐入动画
        RunAction.INSTANCE.runAction(view, Action.fadeIn(time))

        //执行渐出动画
        RunAction.INSTANCE.runAction(view, Action.fadeOut(time))

        //指定透明度
        RunAction.INSTANCE.runAction(view, Action.fadeTo(time,0f))//透明度传入 0-1
     ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```


#### 位移动画

#### ![move](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/gif/move.gif)

1. 链式使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)

     ``` java
        //当前为java代码
        //位移到指定位置
        new SequenceActionRunBuild(view)
            .moveTo(time,x,y)
            .start()

        
        //根据当前位置，位移偏移
        new SequenceActionRunBuild(view)
            .moveBy(time,x,y)
            .start()

    ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```
    

2. runAction使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)
    ``` java
        //当前为java代码
        //位移到指定位置
        RunAction.INSTANCE.runAction(view, Action.moveTo(time,x,y))

        //根据当前位置，位移偏移
        RunAction.INSTANCE.runAction(view, Action.moveBy(time,x,y))

     ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```


#### 缩放动画

#### ![move](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/gif/scale.gif)

1. 链式使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)

     ``` java
        //当前为java代码
        //缩放到指定大小
        new SequenceActionRunBuild(view)
            .scaleTo(time,x,y)
            .start()

        
        //根据当前大小，大小偏移
        new SequenceActionRunBuild(view)
            .scaleBy(time,x,y)
            .start()

    ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```


2. runAction使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)
    ``` java
        //当前为java代码
        //缩放到指定大小
        RunAction.INSTANCE.runAction(view, Action.scaleTo(time,x,y))

        //根据当前大小，大小偏移
        RunAction.INSTANCE.runAction(view, Action.scaleBy(time,x,y))

     ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```


#### 旋转动画

#### ![move](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/gif/rotate.gif)


1. 链式使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)

     ``` java
        //当前为java代码
        //旋转到指定角度
        new SequenceActionRunBuild(view)
            .rotateTo(time,rotation)
            .start()

        
        //根据当前角度，角度偏移
        new SequenceActionRunBuild(view)
            .rotateBy(time,rotation)
            .start()

    ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```


2. runAction使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)
    ``` java
        //当前为java代码
        //旋转到指定角度
        RunAction.INSTANCE.runAction(view, Action.rotateTo(time,rotation))

        //根据当前角度，角度偏移
        RunAction.INSTANCE.runAction(view, Action.rotateBy(time,rotation))

     ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```


#### 旋转X坐标动画

#### ![move](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/gif/rotateX.gif)


1. 链式使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)

     ``` java
        //当前为java代码
        //旋转到指定角度
        new SequenceActionRunBuild(view)
            .rotateXTo(time,rotateX)
            .start()

        
        //根据当前角度，角度偏移
        new SequenceActionRunBuild(view)
            .rotateXBy(time,rotateX)
            .start()

    ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```


2. runAction使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)
    ``` java
        //当前为java代码
        //旋转到指定角度
        RunAction.INSTANCE.runAction(view, Action.rotateXTo(time,rotateX))

        //根据当前角度，角度偏移
        RunAction.INSTANCE.runAction(view, Action.rotateXBy(time,rotateX))

     ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```


#### 旋转Y坐标动画

#### ![move](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/gif/rotateY.gif)


1. 链式使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)

     ``` java
        //当前为java代码
        //旋转到指定角度
        new SequenceActionRunBuild(view)
            .rotateYTo(time,rotateY)
            .start()

        
        //根据当前角度，角度偏移
        new SequenceActionRunBuild(view)
            .rotateYBy(time,rotateY)
            .start()

    ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```


2. runAction使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)
    ``` java
        //当前为java代码
        //旋转到指定角度
        RunAction.INSTANCE.runAction(view, Action.rotateYTo(time,rotateY))

        //根据当前角度，角度偏移
        RunAction.INSTANCE.runAction(view, Action.rotateYBy(time,rotateY))

     ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```


#### 顺序动画

#### ![move](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/gif/sequence.gif)


1. 链式使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)

     ``` java
        //当前为java代码
        //透明度渐入后渐出
        new SequenceActionRunBuild(view)
            .fadeIn(time)
            .fadeOut(time)
            .start()

    ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```

2. runAction使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)
    ``` java
        //当前为java代码
        //透明度渐入后渐出
        RunAction.INSTANCE.runAction(view, Action.sequence(Action.fadeIn(time), Action.fadeOut(time)))

     ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```


#### 同步动画

#### ![move](https://github.com/wufuqi123/WuKongAnimation/raw/main/assets/gif/spawn.gif)


1. 链式使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)

     ``` java
        //当前为java代码
        //同时执行位移和旋转动画
        new SpawnActionRunBuild(view)
            .moveBy(time, x, y)
            .rotateBy(time, rotation)
            .start()

    ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```

2. runAction使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)
    ``` java
        //当前为java代码
        //同时执行位移和旋转动画
        RunAction.INSTANCE.runAction(view, 
            Action.spawn(
                Action.moveBy(time, x, y),
                Action.rotateBy(time, rotation)
            )
        )

     ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```


#### 使用回调

1. 链式使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)

     ``` java
        //当前为java代码
        //渐入后  执行打印
        new SequenceActionRunBuild(view)
            .fadeIn(time)
            .callFunc(() -> {
                Log.i(CallbackActivity.this.getClass().getName(),"fadeIn 执行完成");
                return null;
            })
            .start()

    ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```


2. runAction使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)
    ``` java
        //当前为java代码
        //渐入后  执行打印
        RunAction.INSTANCE.runAction(runView, Action.INSTANCE.sequence(Action.INSTANCE.fadeIn(time), Action.INSTANCE.callFunc(() -> {
            Log.i(CallbackActivity.this.getClass().getName(),"fadeIn 执行完成");
            return null;
        })));

     ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```


#### wait调用

1. 链式使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)

     ``` java
        //当前为java代码
        //等待1秒后执行渐入
        new SequenceActionRunBuild(view)
            .wait(1000)
            .fadeIn(time)
            .start()

    ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```


2. runAction使用方式   [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)
    ``` java
        //当前为java代码
        //等待1秒后执行渐入
        RunAction.INSTANCE.runAction(view, Action.sequence(Action.wait(1000),Action.fadeIn(time)))

     ```

    停止动画
    ``` java
        //当前为java代码
        RunAction.INSTANCE.stopAction(view)
    ```



#### 使用缓动函数

缓动函数计算引用 [tween.js](http://tweenjs.github.io/tween.js/) 的缓动函数。

// adapted from https://github.com/tweenjs/tween.js/blob/9f8c56c4d5856a970b45895bb58cd9d1d56cf3ea/src/Easing.ts

[缓动效果](http://tweenjs.github.io/tween.js/examples/03_graphs.html)

默认的缓动函数为 Easing.linear() 

1. 链式使用方式  [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)

     ``` java
        //当前为java代码
        new SequenceActionRunBuild(view)
            .fadeIn(time,Easing.linear()) //使用线性缓动函数
            .start()

    ```



2. runAction使用方式  [kotlin使用方式请进入](https://github.com/wufuqi123/WuKongAnimation/blob/main/README.md)
    ``` java
        //当前为java代码
        RunAction.INSTANCE.runAction(view, Action.fadeIn(time,Easing.linear())) //使用线性缓动函数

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


