package com.buffer.timemanager.ui.widget

import android.content.Context
import androidx.glance.appwidget.updateAll

/**
 * 重建所有 Buffer 小组件（0 个实例时是空操作）。
 *
 * 调用方约定：**永远在业务写库成功之后调用，并且容忍它失败**。
 * 小组件刷新失败最多让桌面慢一拍，绝不能让「保存日程」这类写操作跟着失败，
 * 所以这里自己吞掉异常，不向调用方抛。
 */
suspend fun refreshWidgets(context: Context) {
    runCatching { BufferWidget().updateAll(context) }
}
