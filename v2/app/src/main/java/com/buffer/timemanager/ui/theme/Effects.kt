package com.buffer.timemanager.ui.theme

/**
 * 运行时特效开关。
 *
 * 安全模式（崩溃取证页里点「安全模式启动」）会把玻璃模糊整体关掉，
 * 用来二分验证 RenderEffect / GPU 渲染是否参与崩溃。
 */
object Effects {
    @Volatile
    var glassBlurEnabled: Boolean = true
}
