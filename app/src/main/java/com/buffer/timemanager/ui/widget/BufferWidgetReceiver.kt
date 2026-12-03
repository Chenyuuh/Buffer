package com.buffer.timemanager.ui.widget

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * 系统 AppWidget 生命周期 ↔ [BufferWidget] 的桥。
 *
 * 这里刻意不放任何逻辑：刷新策略统一走 [refreshWidgets]，
 * 这样「谁在什么时候刷新」只有一个入口。
 */
class BufferWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BufferWidget()
}
