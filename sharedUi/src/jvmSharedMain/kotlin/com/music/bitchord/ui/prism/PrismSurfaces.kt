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
    /** How much of the theme background is laid over the mesh. */
    dim: Float = 0.24f,
    paused: Boolean = false,
) {
    val palette = remember(colors) { MeshPalette(colors.ifEmpty { PrismDefaultColors }) }
    val floor = MaterialTheme.colorScheme.background
    Box(modifier) {
        // Held still: a full-screen mesh drifting re-blurs the page at the
        // display's refresh rate for seconds after every song change — the
        // lag while playing. The colours still crossfade.
        MeshGradientBackground(
            palette = palette,
            trackKey = key,
            modifier = Modifier.fillMaxSize(),
            paused = true,
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to floor.copy(alpha = dim * 0.6f),
                        0.55f to floor.copy(alpha = dim),
                        1f to floor.copy(alpha = (dim + 0.22f).coerceAtMost(0.9f)),
                    ),
                )
                .grain(),
        )
    }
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
    val colors = remember(seed) { prismColorsFor(seed) }
    val ink = if (colors.first().luminance() > 0.55f) Color(0xFF1A1A1A) else Color.White
    BoxWithConstraints(modifier) {
        MeshGradientBackground(
            palette = remember(colors) { MeshPalette(colors) },
            trackKey = seed,
            modifier = Modifier.fillMaxSize(),
            blurRadius = 24.dp,
            animated = false,
        )
        if (showTitle) {
            val big = maxWidth > 220.dp
            Text(
                text = title,
                color = ink,
                fontWeight = FontWeight.Bold,
                fontSize = if (big) 40.sp else 14.sp,
                lineHeight = if (big) 42.sp else 16.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(if (big) 24.dp else 10.dp),
            )
        }
    }
}
