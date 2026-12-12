package com.buffer.timemanager.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.AppContainer
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

/**
 * 开屏不是装饰：这几秒同时把常用表读进 Room 的缓存、让 DataStore 完成首帧，
 * 首页/记录/统计第一次切换就不用再等磁盘。
 *
 * 时长随机 3–5 秒——固定时长会让人记住节奏，随机一点更像「它在准备」。
 */
@Composable
fun StartupSplash(
    container: AppContainer,
    onFinished: () -> Unit,
    onStartExit: () -> Unit = {},
) {
    // 整块开屏从第一帧就是实心的：先把页面完全盖住，再在结束时整体撤走。
    val fade = remember { Animatable(1f) }
    val content = remember { Animatable(0f) }
    val line = remember { Animatable(0f) }
    var dismissing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch(Dispatchers.IO) { warmUp(container) }
            launch { content.animateTo(1f, tween(620)) }
            launch { line.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
            delay(Random.nextLong(3_000L, 5_000L))
        }
        dismissing = true
        onStartExit()
        fade.animateTo(0f, tween(480, easing = FastOutSlowInEasing))
        onFinished()
    }

    if (dismissing && fade.value <= 0.001f) return

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fade.value }
            // 液态主题把 surface 设成了透明（壁纸要透出来），开屏不能跟着透：
            // 这里用一块自己的实色，把页面彻底盖住。
            .background(if (LocalIsDarkTheme.current) Color(0xFF171C20) else Color(0xFFF7F2E8)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.graphicsLayer { alpha = content.value },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "Buffer",
                fontSize = 62.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-2.4).sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "自若",
                fontSize = 38.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 10.sp,
                // 深色底上 20% 几乎看不见，深色模式单独提一档
                color = MaterialTheme.colorScheme.onSurface.copy(
                    alpha = if (LocalIsDarkTheme.current) 0.46f else 0.20f,
                ),
            )
            Spacer(Modifier.height(18.dp))
            val accent = MaterialTheme.colorScheme.primary
            Canvas(Modifier.width(120.dp).height(3.dp)) {
                drawRoundRect(
                    color = accent.copy(alpha = 0.18f),
                    cornerRadius = CornerRadius(size.height / 2),
                )
                drawRoundRect(
                    color = accent.copy(alpha = 0.72f),
                    size = Size(width = size.width * line.value, height = size.height),
                    cornerRadius = CornerRadius(size.height / 2),
                )
            }
        }
    }
}

/** 只读常用 Flow，把 Room 的语句缓存与首屏数据一起热起来。 */
private suspend fun warmUp(container: AppContainer) = withContext(Dispatchers.IO) {
    runCatching {
        val repo = container.repository
        repo.tags.first()
        repo.allExacts.first()
        repo.allFuzzies.first()
        repo.allLogs.first()
        repo.todos.first()
        // 第二遍命中缓存，代价很小，却能让首页第一次组合时少一次磁盘等待
        repo.allExacts.first()
    }
}
