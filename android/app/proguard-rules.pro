# ---------------------------------------------------------------------------
# R8 / 资源压缩规则
#
# Room 生成的实现类通过反射实例化，AGP 已经带了对应的 consumer rules，
# 这里只补几条 Kotlin / 协程相关的保守规则。
# ---------------------------------------------------------------------------
-dontwarn org.jetbrains.annotations.**
-dontwarn kotlinx.coroutines.**

# 保留 Room 数据库实现类（防止极端混淆下找不到 IMPL）
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# 保留通知/Worker 的构造函数（系统会反射创建）
-keep class com.buffer.timemanager.notify.** { *; }
