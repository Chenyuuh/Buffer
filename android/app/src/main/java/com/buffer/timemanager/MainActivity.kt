package com.buffer.timemanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.os.Build
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import com.buffer.timemanager.data.ThemeMode
import com.buffer.timemanager.data.AppSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.core.view.WindowCompat
import com.buffer.timemanager.ui.BufferRoot
import com.buffer.timemanager.ui.StartupSplash
import com.buffer.timemanager.ui.theme.BufferTheme
import com.buffer.timemanager.ui.theme.uiStyleOf
import com.buffer.timemanager.ui.theme.LocalUIStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import com.buffer.timemanager.ui.theme.Effects
import com.buffer.timemanager.ui.theme.PaintBackdrop
import com.buffer.timemanager.ui.theme.UIStyle
import com.buffer.timemanager.ui.liquid.LiquidBackdropHost
import com.buffer.timemanager.ui.liquid.LocalGlassOpacity
import com.buffer.timemanager.ui.theme.WaterTaps
import android.content.Intent
import com.buffer.timemanager.io.CrashLog
import com.buffer.timemanager.ui.CrashActivity
import com.buffer.timemanager.notify.Notifications
import com.buffer.timemanager.ui.widget.EXTRA_OPEN_EXACT_ID

/**
 * 唯一的 Activity。
 *
 * 刻意保持单 Activity + Compose 单页状态机：
 * 返回栈浅、状态好恢复，Activity 重建（旋转、深色切换）时不会丢数据。
 */
class MainActivity : ComponentActivity() {

    /**
     * 小组件点进来时要打开的那条日程 id（字符串形态，契约见 [EXTRA_OPEN_EXACT_ID]）。
     *
     * 放在 Activity 字段里而不是 remember：它要跨过一次 setContent 的首次组合，
     * 而且应用从后台被再次拉起时（onNewIntent）需要能刷新它。
     */
    private val pendingExactId = mutableStateOf<String?>(null)

    /** 通知点进来时要打开的那条模糊事项 id（四段提醒用，契约见 [Notifications.EXTRA_OPEN_FUZZY_ID]）。 */
    private val pendingFuzzyId = mutableStateOf<String?>(null)

    /** 专注通知/服务点进来时要直接进专注覆盖层。 */
    private val pendingFocus = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // 边缘到边缘：内容自己处理 insets（状态栏 / 导航栏 / 键盘）。
        // enableEdgeToEdge 在 API 30+ 已隐式做这件事，这里显式声明，保证 26–29 也一致。
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Application 里起的取证页有可能被 launcher 拉起的本页盖住：
        // 这里在 setContent 之前再顶一次，保证取证页一定在最前面。
        if (CrashLog.hasCrash(this)) {
            startActivity(Intent(this, CrashActivity::class.java))
            finish()
            return
        }

        // 只在「首次创建」时读启动 Intent：旋转 / 深色切换导致的 Activity 重建
        // 不该把编辑弹窗再弹一次（那会让用户以为点坏了）。
        pendingExactId.value = if (savedInstanceState == null) {
            intent?.getStringExtra(EXTRA_OPEN_EXACT_ID)
        } else {
            null
        }
        pendingFuzzyId.value = if (savedInstanceState == null) {
            intent?.getStringExtra(Notifications.EXTRA_OPEN_FUZZY_ID)
        } else {
            null
        }
        pendingFocus.value =
            savedInstanceState == null && intent?.getBooleanExtra(EXTRA_OPEN_FOCUS, false) == true

        try {
            setContent {
                // 主题设置 → DataStore(theme_mode) → 这里读回 → BufferTheme(darkTheme)。
                // 之前这里没读设置，BufferTheme 吃的是默认参数（= 跟随系统），所以三颗胶囊点了没反应。
                val store = applicationContext.appContainer.settings
                val settings by store.settings.collectAsState(initial = null as AppSettings?)
                val dark = when (settings?.themeMode) {
                    ThemeMode.DARK -> true
                    ThemeMode.LIGHT -> false
                    else -> isSystemInDarkTheme()
                }
                // 背景挂在 setContent 的根节点：整个 App 共用一层 PaintBackdrop，
                // 时段在它内部按 60 秒重算、smoothstep 交叉，页面本身一律透明。
                val taps = remember { WaterTaps() }
                val style = uiStyleOf(settings?.uiStyle)
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                // 弹层状态由 BufferRoot 回写：整个根节点（背景 + 内容）一起模糊，
                // Dialog 在独立 window 里，不会被糊到。
                val overlayOpen = remember { mutableStateOf(false) }
                val blurRadius by animateDpAsState(
                    targetValue = if (overlayOpen.value && style != UIStyle.LIQUID) 10.dp else 0.dp,
                    animationSpec = tween(140),
                    label = "bgBlur",
                )
                val backdropModifier = if (style != UIStyle.LIQUID && Build.VERSION.SDK_INT >= 31 && Effects.glassBlurEnabled) {
                    Modifier.blur(blurRadius, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                } else Modifier
                var splashDone by remember { mutableStateOf(false) }
                var pageReveal by remember { mutableStateOf(false) }
                val pageAlpha by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (pageReveal) 1f else 0f,
                    animationSpec = tween(520, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                    label = "pageAlpha",
                )
                val pageScale by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (pageReveal) 1f else 0.985f,
                    animationSpec = tween(520, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                    label = "pageScale",
                )
                LiquidBackdropHost(style == UIStyle.LIQUID, dark, paused = overlayOpen.value) {
                    if (style != UIStyle.LIQUID) {
                        PaintBackdrop(backdropModifier, dark = dark, taps = taps, paused = overlayOpen.value)
                    }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(style) {
                                if (style == UIStyle.LIQUID) return@pointerInput
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        if (event.type == PointerEventType.Press) {
                                            event.changes.firstOrNull()?.let { taps.add(it.position) }
                                        }
                                    }
                                }
                            }
                    ) {
                        CompositionLocalProvider(
                            LocalUIStyle provides style,
                            LocalGlassOpacity provides (settings?.glassOpacity ?: 0.82f),
                        ) {
                            BufferTheme(darkTheme = dark) {
                                Box(Modifier.fillMaxSize()) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                alpha = pageAlpha
                                                scaleX = pageScale
                                                scaleY = pageScale
                                            },
                                    ) {
                                    BufferRoot(
                                        container = applicationContext.appContainer,
                                        initialExactId = pendingExactId.value,
                                        initialFuzzyId = pendingFuzzyId.value,
                                        initialFocus = pendingFocus.value,
                                        overlayFlag = overlayOpen,
                                    )
                                    }
                                    if (!splashDone) {
                                        StartupSplash(
                                            container = applicationContext.appContainer,
                                            onFinished = { splashDone = true },
                                            onStartExit = { pageReveal = true },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            // 组合期就炸：交给纯 View 的取证页，绝不在 Compose 里再走一遍
            CrashLog.record(this, "MainActivity.setContent", t)
            startActivity(Intent(this, CrashActivity::class.java))
            finish()
        }
    }

    /**
     * 应用已在后台时再点小组件走这里（manifest 里 launchMode=singleTop，不会重建 Activity）。
     *
     * 此时 setContent 已经跑过、Compose 树还活着，改 [pendingExactId] 就会让
     * BufferRoot 里那个 LaunchedEffect(initialExactId) 再触发一次。
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingExactId.value = intent.getStringExtra(EXTRA_OPEN_EXACT_ID)
        pendingFuzzyId.value = intent.getStringExtra(Notifications.EXTRA_OPEN_FUZZY_ID)
        if (intent.getBooleanExtra(EXTRA_OPEN_FOCUS, false)) pendingFocus.value = true
    }

    companion object {
        /** 专注服务/通知 → 直接进专注覆盖层。 */
        const val EXTRA_OPEN_FOCUS = "open_focus"
    }
}
