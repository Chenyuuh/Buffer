package com.buffer.timemanager.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * 12 个时段的设计规格。背景不是「同一张图换个色」，而是每个时段一套语言：
 * 底色、晕染块数/位置/半径/浓度、雾带、星点、涟漪频率、流线暗部都不同。
 *
 * 过渡：每两小时的最后 15 分钟（f ∈ [0.875, 1]）用 smoothstep 做交叉，
 * 元素按槽位 id 逐项 lerp；槽位数不同时，多出来的槽位 alpha 从 0 渐入，不会凭空出现。
 */
data class PaintSpec(
    val top: Color,
    val bottom: Color,
    val washCount: Int,
    val washColor: List<Color>,
    val washCenterX: List<Float>,
    val washCenterY: List<Float>,
    val washRadius: List<Float>,
    val washAlpha: List<Float>,
    val bandCount: Int,
    val bandAlpha: Float,
    val bandWidth: Float,
    val bandAngle: Float,
    val starCount: Int,
    val starAlpha: Float,
    val rippleSources: Int,
    val rippleInterval: Float,
    val rippleAlpha: Float,
    val veinAlpha: Float,
)

private const val SLOTS = 4

/** 槽位 id 固定 0..3：0 主晕染、1 副晕染、2 第三块、3 黄昏第四块。 */
fun lerpSpec(a: PaintSpec, b: PaintSpec, t: Float): PaintSpec {
    val k = t.coerceIn(0f, 1f)
    fun f(x: Float, y: Float) = x + (y - x) * k
    val colors = List(SLOTS) { i -> lerp(a.washColor[i], b.washColor[i], k) }
    // 槽位数不同：先把超出 count 的 alpha 视为 0，再逐槽插值——多出来的块是「渐显」，不是突然出现。
    val alphas = List(SLOTS) { i ->
        val aa = if (i < a.washCount) a.washAlpha[i] else 0f
        val ba = if (i < b.washCount) b.washAlpha[i] else 0f
        f(aa, ba)
    }
    return PaintSpec(
        top = lerp(a.top, b.top, k),
        bottom = lerp(a.bottom, b.bottom, k),
        washCount = maxOf(a.washCount, b.washCount),
        washColor = colors,
        washCenterX = List(SLOTS) { i -> f(a.washCenterX[i], b.washCenterX[i]) },
        washCenterY = List(SLOTS) { i -> f(a.washCenterY[i], b.washCenterY[i]) },
        washRadius = List(SLOTS) { i -> f(a.washRadius[i], b.washRadius[i]) },
        washAlpha = alphas,
        bandCount = Math.round(f(a.bandCount.toFloat(), b.bandCount.toFloat())),
        bandAlpha = f(a.bandAlpha, b.bandAlpha),
        bandWidth = f(a.bandWidth, b.bandWidth),
        bandAngle = f(a.bandAngle, b.bandAngle),
        starCount = Math.round(f(a.starCount.toFloat(), b.starCount.toFloat())),
        starAlpha = f(a.starAlpha, b.starAlpha),
        rippleSources = Math.round(f(a.rippleSources.toFloat(), b.rippleSources.toFloat())),
        rippleInterval = f(a.rippleInterval, b.rippleInterval),
        rippleAlpha = f(a.rippleAlpha, b.rippleAlpha),
        veinAlpha = f(a.veinAlpha, b.veinAlpha),
    )
}

/** wash 有效 alpha 的全局增益：设计值 × 1.35，并压进 0.14–0.34。 */
const val WASH_GAIN = 1.35f

private fun normalize(spec: PaintSpec): PaintSpec = spec.copy(
    washAlpha = spec.washAlpha.map { alpha ->
        if (alpha <= 0f) 0f else (alpha * WASH_GAIN).coerceIn(0.14f, 0.34f)
    },
    washRadius = spec.washRadius.map { radius -> radius.coerceAtLeast(0.62f) },
    bandAlpha = spec.bandAlpha.coerceAtLeast(0.035f),
)

fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** 当前小时的规格：i = 每两小时一档，最后 15 分钟交叉到下一档。 */
fun specAt(hour: Float, dark: Boolean): PaintSpec {
    val t = ((hour % 24f) + 24f) % 24f
    val i = (t / 2f).toInt() % 12
    val f = (t % 2f) / 2f
    val p = smoothstep(0.875f, 1f, f)
    val keys = if (dark) DarkKeys else LightKeys
    val spec = if (p <= 0f) keys[i] else lerpSpec(keys[i], keys[(i + 1) % 12], p)
    return normalize(spec)
}

// ---------------------------------------------------------------- keyframes

private class W(
    val color: Color,
    val cx: Float,
    val cy: Float,
    val radius: Float,
    val alpha: Float,
    val dark: Color? = null,
)

private class Key(
    val lightTop: Color,
    val lightBottom: Color,
    val darkTop: Color,
    val darkBottom: Color,
    val washes: List<W>,
    val bands: Int = 0,
    val bandAlpha: Float = 0.04f,
    val bandWidth: Float = 0.12f,
    val bandAngle: Float = 0f,
    val stars: Int = 0,
    val starAlpha: Float = 0.05f,
    val ripples: Int = 0,
    val rippleInterval: Float = 6f,
    val rippleAlpha: Float = 0.05f,
    val vein: Float = 0f,
)

private fun c(hex: Long) = Color(hex)

private val Keys = listOf(
    Key(
        c(0xFFEDF0F7), c(0xFFF7F9FD), c(0xFF10121A), c(0xFF07080C),
        listOf(
            W(c(0xFFB6C1DC), 0.50f, 0.40f, 0.80f, 0.20f, dark = c(0xFF6F747F))
        ),
        bands = 2, bandAlpha = 0.035f, bandWidth = 0.12f,
        stars = 26, starAlpha = 0.05f,
    ),
    Key(
        c(0xFFE8EDF6), c(0xFFF5F7FC), c(0xFF0E1018), c(0xFF06070A),
        listOf(
            W(c(0xFFB9C2DE), 0.30f, 0.48f, 0.70f, 0.20f, dark = c(0xFF6F747F)),
            W(c(0xFFCBD2E6), 0.76f, 0.30f, 0.60f, 0.14f, dark = c(0xFF797D85))
        ),
        bands = 2, bandAlpha = 0.04f, bandWidth = 0.12f,
        stars = 14, starAlpha = 0.04f,
    ),
    Key(
        c(0xFFF7E6E7), c(0xFFFCF2EF), c(0xFF241C22), c(0xFF100C10),
        listOf(
            W(c(0xFFE3B7BC), 0.50f, 0.56f, 0.90f, 0.30f, dark = c(0xFF866F6D)),
            W(c(0xFFF0CDC6), 0.22f, 0.30f, 0.70f, 0.22f, dark = c(0xFF8A7B75)),
            W(c(0xFFEFDCC2), 0.82f, 0.74f, 0.68f, 0.18f, dark = c(0xFF887F6F))
        ),
        bands = 3, bandAlpha = 0.06f, bandWidth = 0.16f,
        ripples = 1, rippleInterval = 8f, rippleAlpha = 0.04f,
    ),
    Key(
        c(0xFFE8F0F4), c(0xFFF6FAF8), c(0xFF14181C), c(0xFF0A0C0E),
        listOf(
            W(c(0xFFB4CFE0), 0.45f, 0.42f, 0.90f, 0.30f, dark = c(0xFF737D82)),
            W(c(0xFFCFE4EC), 0.16f, 0.70f, 0.70f, 0.20f, dark = c(0xFF79827E)),
            W(c(0xFFDCEBE4), 0.86f, 0.24f, 0.64f, 0.16f, dark = c(0xFF808683))
        ),
        bands = 4, bandAlpha = 0.05f, bandWidth = 0.18f,
        ripples = 2, rippleInterval = 7f, rippleAlpha = 0.05f,
    ),
    Key(
        c(0xFFEBF4E7), c(0xFFF8FCF3), c(0xFF121614), c(0xFF080A09),
        listOf(
            W(c(0xFFABCD9B), 0.50f, 0.44f, 0.95f, 0.32f, dark = c(0xFF737D6F)),
            W(c(0xFFC6DDB4), 0.18f, 0.20f, 0.76f, 0.22f, dark = c(0xFF7B8276)),
            W(c(0xFFD8E6C4), 0.86f, 0.80f, 0.80f, 0.18f, dark = c(0xFF82867B))
        ),
        bands = 2, bandAlpha = 0.04f, bandWidth = 0.12f,
        ripples = 2, rippleInterval = 6f, rippleAlpha = 0.05f,
        vein = 0.04f,
    ),
    Key(
        c(0xFFF2F6E6), c(0xFFFBFDF3), c(0xFF15170F), c(0xFF0A0B08),
        listOf(
            W(c(0xFFCFD9A8), 0.50f, 0.42f, 0.90f, 0.28f, dark = c(0xFF828679)),
            W(c(0xFFE2E7C2), 0.80f, 0.76f, 0.70f, 0.18f, dark = c(0xFF86877E))
        ),
        bands = 2, bandAlpha = 0.04f, bandWidth = 0.12f,
        ripples = 3, rippleInterval = 4.5f, rippleAlpha = 0.06f,
    ),
    Key(
        c(0xFFF2F6EA), c(0xFFFBFDF3), c(0xFF171A14), c(0xFF0B0C0A),
        listOf(
            W(c(0xFFEFD79F), 0.55f, 0.34f, 0.92f, 0.30f, dark = c(0xFF8F897B))
        ),
        bands = 2, bandAlpha = 0.04f, bandWidth = 0.12f,
        ripples = 3, rippleInterval = 4f, rippleAlpha = 0.10f,
    ),
    Key(
        c(0xFFF3EDDD), c(0xFFFCF8ED), c(0xFF181510), c(0xFF0C0A08),
        listOf(
            W(c(0xFFD9BC8C), 0.50f, 0.56f, 0.95f, 0.30f, dark = c(0xFF7F7563)),
            W(c(0xFFEBD5B6), 0.20f, 0.26f, 0.70f, 0.20f, dark = c(0xFF867E71)),
            W(c(0xFFF0E2C8), 0.84f, 0.78f, 0.66f, 0.16f, dark = c(0xFF878277))
        ),
        bands = 3, bandAlpha = 0.05f, bandWidth = 0.16f, bandAngle = 18f,
        ripples = 2, rippleInterval = 6f, rippleAlpha = 0.05f,
    ),
    Key(
        c(0xFFF7E7DB), c(0xFFFDF5EE), c(0xFF1C1512), c(0xFF0E0A09),
        listOf(
            W(c(0xFFD89F7E), 0.50f, 0.60f, 0.95f, 0.32f, dark = c(0xFF795D4E)),
            W(c(0xFFE9C0A6), 0.24f, 0.34f, 0.70f, 0.22f, dark = c(0xFF826D5F)),
            W(c(0xFFF0D6C2), 0.82f, 0.20f, 0.62f, 0.16f, dark = c(0xFF86786D))
        ),
        bands = 4, bandAlpha = 0.06f, bandWidth = 0.18f,
        ripples = 2, rippleInterval = 5.5f, rippleAlpha = 0.05f,
        vein = 0.03f,
    ),
    Key(
        c(0xFFF6E3EA), c(0xFFFDF3F6), c(0xFF201520), c(0xFF0F0A0F),
        listOf(
            W(c(0xFFCF9DB6), 0.46f, 0.56f, 0.92f, 0.30f, dark = c(0xFF6F4D5D)),
            W(c(0xFFE6C0C4), 0.76f, 0.30f, 0.70f, 0.22f, dark = c(0xFF826A63)),
            W(c(0xFFE3B8C8), 0.16f, 0.34f, 0.62f, 0.18f, dark = c(0xFF7F666F))
        ),
        bands = 3, bandAlpha = 0.05f, bandWidth = 0.15f,
        ripples = 3, rippleInterval = 5f, rippleAlpha = 0.08f,
        vein = 0.05f,
    ),
    Key(
        c(0xFFECEEF6), c(0xFFF7F8FC), c(0xFF141428), c(0xFF08080F),
        listOf(
            W(c(0xFFA3ABD0), 0.50f, 0.46f, 0.90f, 0.24f, dark = c(0xFF4C485C)),
            W(c(0xFFC0C6DD), 0.20f, 0.70f, 0.70f, 0.16f, dark = c(0xFF5C596D))
        ),
        bands = 2, bandAlpha = 0.04f, bandWidth = 0.12f,
        stars = 10, starAlpha = 0.04f,
        ripples = 1, rippleInterval = 9f, rippleAlpha = 0.04f,
    ),
    Key(
        c(0xFFEEF0F7), c(0xFFF6F8FC), c(0xFF0E0F18), c(0xFF05060A),
        listOf(
            W(c(0xFFB4BCD8), 0.50f, 0.40f, 0.80f, 0.20f, dark = c(0xFF5C606F)),
            W(c(0xFFCBD0E4), 0.78f, 0.70f, 0.60f, 0.14f, dark = c(0xFF6B6E7B))
        ),
        bands = 2, bandAlpha = 0.035f, bandWidth = 0.12f,
        stars = 22, starAlpha = 0.05f,
    ),
)

private fun Key.toSpec(dark: Boolean): PaintSpec {
    val colors = List(SLOTS) { i ->
        val w = washes.getOrNull(i)
        if (w == null) Color.Transparent else if (dark) lerp(w.color, Color.Black, 0.35f) else w.color
    }
    val alphas = List(SLOTS) { i -> washes.getOrNull(i)?.alpha ?: 0f }
    return PaintSpec(
        top = if (dark) darkTop else lightTop,
        bottom = if (dark) darkBottom else lightBottom,
        washCount = washes.size,
        washColor = colors,
        washCenterX = List(SLOTS) { i -> washes.getOrNull(i)?.cx ?: 0.5f },
        washCenterY = List(SLOTS) { i -> washes.getOrNull(i)?.cy ?: 0.5f },
        washRadius = List(SLOTS) { i -> washes.getOrNull(i)?.radius ?: 0.5f },
        washAlpha = alphas,
        bandCount = bands,
        bandAlpha = bandAlpha,
        bandWidth = bandWidth,
        bandAngle = bandAngle,
        starCount = stars,
        starAlpha = starAlpha,
        rippleSources = ripples,
        rippleInterval = rippleInterval,
        rippleAlpha = rippleAlpha,
        veinAlpha = vein,
    )
}

val LightKeys: List<PaintSpec> = Keys.map { it.toSpec(dark = false) }
val DarkKeys: List<PaintSpec> = Keys.map { it.toSpec(dark = true) }
