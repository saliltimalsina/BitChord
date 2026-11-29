package com.music.bitchord.ui.prism

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.ui.player.MeshGradientBackground
import com.music.bitchord.ui.player.MeshPalette
import kotlin.math.abs
import kotlin.random.Random

/** Deep teal to midnight: Prism's backdrop while nothing gives it colours. */
val PrismDefaultColors = listOf(
    Color(0xFF0E3B4F),
    Color(0xFF123A5C),
    Color(0xFF1C5A63),
    Color(0xFF0A2236),
)

/**
 * Prism's page background: a slow mesh of [colors], dimmed toward the theme's
 * background so text keeps its contrast, with a fine grain over it so the
 * colour reads as frosted glass rather than a flat fill.
 */
@Composable
fun PrismBackdrop(
    colors: List<Color>,
    modifier: Modifier = Modifier,
    key: Any? = null,
    /** How far toward black the colour is taken at the foot. */
    dim: Float = 0.24f,
    paused: Boolean = false,
) {
    // One clean wash rather than a blurred mesh: the lead colour, saturated
    // and deepened, at the head of the page, falling to near-black at its
    // foot. No blur pass, so nothing to redraw while music plays.
    val lead = colors.firstOrNull() ?: PrismDefaultColors.first()
    val second = colors.getOrNull(1) ?: lead
    val top by androidx.compose.animation.animateColorAsState(
        deepen(lead, 0.42f + dim * 0.3f),
        androidx.compose.animation.core.tween(900),
        label = "prismTop",
    )
    val mid by androidx.compose.animation.animateColorAsState(
        deepen(second, 0.72f),
        androidx.compose.animation.core.tween(900),
        label = "prismMid",
    )
    val floor = Color(0xFF0B0B0D)
    Box(
        modifier
            .background(
                Brush.verticalGradient(
                    0f to top,
                    0.45f to mid,
                    1f to floor,
                ),
            )
            .grain(0.045f),
    )
}

/** [color] kept in hue, pushed toward full saturation, darkened by [amount]. */
private fun deepen(color: Color, amount: Float): Color {
    val r = color.red; val g = color.green; val b = color.blue
    val max = maxOf(r, g, b); val min = minOf(r, g, b); val delta = max - min
    val hue = when {
        delta == 0f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val saturation = if (max == 0f) 0f else delta / max
    val sat = if (saturation < 0.08f) saturation else (saturation * 1.25f).coerceAtMost(0.95f)
    return Color.hsv(hue, sat, (max * (1f - amount)).coerceIn(0.06f, 0.6f))
}

/** A faint, fixed noise over the surface — the "frost" in frosted glass. */
fun Modifier.grain(alpha: Float = 0.05f): Modifier = drawWithCache {
    val tile = noiseTile
    val brush = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
    onDrawWithContent {
        drawContent()
        drawRect(brush, alpha = alpha)
    }
}

private val noiseTile: ImageBitmap by lazy {
    val size = 96
    val bitmap = ImageBitmap(size, size)
    val canvas = androidx.compose.ui.graphics.Canvas(bitmap)
    val paint = androidx.compose.ui.graphics.Paint()
    val random = Random(7)
    for (y in 0 until size) for (x in 0 until size) {
        val v = random.nextFloat()
        paint.color = if (v > 0.5f) Color.White.copy(alpha = v) else Color.Black.copy(alpha = 1f - v)
        canvas.drawRect(x.toFloat(), y.toFloat(), x + 1f, y + 1f, paint)
    }
    bitmap
}

/** Four colours picked from [seed], the same every time for the same name. */
fun prismColorsFor(seed: String): List<Color> {
    val hash = abs(seed.lowercase().hashCode())
    val base = (hash % 360).toFloat()
    val spread = 25f + (hash / 360 % 40)
    return listOf(
        Color.hsv(base, 0.62f, 0.95f),
        Color.hsv((base + spread) % 360f, 0.70f, 0.80f),
        Color.hsv((base + 360f - spread) % 360f, 0.55f, 0.70f),
        Color.hsv((base + spread * 2) % 360f, 0.80f, 0.40f),
    )
}

/**
 * Art for something that has none — a playlist of your own, a station: a
 * still mesh in colours drawn from its [title], with the title set large over
 * it, the way the reference's "bencmark playlist" card is.
 */
@Composable
fun GradientCover(
    title: String,
    modifier: Modifier = Modifier,
    seed: String = title,
    showTitle: Boolean = true,
) {
    val art = remember(seed) { prismArtFor(seed) }
    BoxWithConstraints(modifier.prismArt(art)) {
        if (showTitle) {
            val big = maxWidth > 220.dp
            Text(
                text = title,
                color = art.ink,
                fontWeight = FontWeight.Black,
                fontSize = if (big) 44.sp else 16.sp,
                lineHeight = if (big) 42.sp else 16.sp,
                letterSpacing = if (big) (-1.5).sp else (-0.3).sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(if (big) 22.dp else 10.dp)
                    .background(art.field)
                    .padding(end = 4.dp),
            )
        }
    }
}
