# The instrumentation APK calls these public APIs directly after the app is optimized.
-keep,allowoptimization class com.wukonganimation.action.extend.** { public *; }
-keep,allowoptimization class com.wukonganimation.tween.TweenManager** { public *; }
-keep,allowoptimization class com.wukonganimation.tween.Tween { public *; }
-keep,allowoptimization class com.wukonganimation.action.chained.** { public *; }
# The test APK shares the app's Kotlin runtime, including captured local variables.
-keep,allowoptimization class kotlin.** { public *; }
