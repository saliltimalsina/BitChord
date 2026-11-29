package com.music.bitchord.ui.prism

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Prism's poster kit: flat, loud colour and op-art pattern in place of soft
 * gradients — the language of a year-in-music recap rather than a wallpaper.
 *
 * A [PrismArtStyle] is a field colour, an ink for type on it, a "pop" colour
 * for the pattern, and which pattern. [prismArtFor] picks one from a seed, so
 * the same thing always wears the same poster.
 */
@Immutable
data class PrismArtStyle(
    val field: Color,
    val ink: Color,
    val pop: Color,
    val pattern: PrismPattern,
)

enum class PrismPattern { CHECKER, STRIPES, RINGS, BURST, WAVES }

private val Lime = Color(0xFFC6F432)
private val Pink = Color(0xFFFF5FA2)
private val Violet = Color(0xFF7B61FF)
private val Ember = Color(0xFFFF4F2E)
private val Sky = Color(0xFF3CC8FF)
private val Ink = Color(0xFF111111)
private val Paper = Color(0xFFF5F1E8)

/** Field, pop pairs that hold up against each other at full volume. */
private val Pairs = listOf(
    Lime to Ink,
    Pink to Lime,
    Violet to Pink,
    Ember to Ink,
    Sky to Pink,
    Ink to Lime,
    Paper to Ember,
    Pink to Ink,
    Violet to Lime,
    Lime to Violet,
)

fun prismArtFor(seed: String): PrismArtStyle {
    val hash = abs(seed.lowercase().hashCode())
    val (field, pop) = Pairs[hash % Pairs.size]
    val ink = if (field == Ink || field == Violet || field == Ember) Color.White else Ink
    val pattern = PrismPattern.entries[(hash / Pairs.size) % PrismPattern.entries.size]
    return PrismArtStyle(field, ink, pop, pattern)
}

/** Fills the surface with [style]'s field and draws its pattern over it. */
fun Modifier.prismArt(style: PrismArtStyle, intensity: Float = 1f): Modifier = drawBehind {
    drawRect(style.field)
    clipRect { drawPattern(style.pattern, style.pop.copy(alpha = intensity), size) }
}

private fun DrawScope.drawPattern(pattern: PrismPattern, color: Color, size: Size) {
    val unit = size.minDimension
    when (pattern) {
        // A checkerboard pulled into perspective along the right-hand third.
        PrismPattern.CHECKER -> {
            val cell = unit / 7f
            val startX = size.width * 0.55f
            var row = 0
            var y = 0f
            while (y < size.height) {
                var col = 0
                var x = startX
                val grow = 1f + (x - startX) / size.width
                while (x < size.width) {
                    val w = cell * (1f + col * 0.18f) * grow
                    if ((row + col) % 2 == 0) drawRect(color, Offset(x, y), Size(w, cell))
                    x += w
                    col++
                }
                y += cell
                row++
            }
        }
        // Heavy diagonal bars.
        PrismPattern.STRIPES -> rotate(-28f) {
            val bar = unit / 9f
            var x = -size.width
            while (x < size.width * 2) {
                drawRect(color, Offset(x, -size.height), Size(bar, size.height * 3))
                x += bar * 2.2f
            }
        }
        // Concentric rings from a corner, like a record's grooves.
        PrismPattern.RINGS -> {
            val center = Offset(size.width * 0.92f, size.height * 0.1f)
            val max = hypot(size.width, size.height)
            val step = unit / 7f
            var r = step
            while (r < max) {
                drawCircle(color, r, center, style = Stroke(step * 0.42f))
                r += step
            }
        }
        // A starburst sticker off the right edge.
        PrismPattern.BURST -> {
            val center = Offset(size.width * 0.86f, size.height * 0.5f)
            val outer = unit * 0.62f
            val inner = outer * 0.74f
            val points = 22
            val path = Path()
            for (i in 0 until points * 2) {
                val angle = PI * i / points
                val radius = if (i % 2 == 0) outer else inner
                val p = Offset(center.x + (radius * cos(angle)).toFloat(), center.y + (radius * sin(angle)).toFloat())
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            path.close()
            drawPath(path, color)
        }
        // Thick sine lines, warped like a speaker cone's ripple.
        PrismPattern.WAVES -> {
            val gap = unit / 6f
            var line = -1
            while (line * gap < size.height + gap) {
                val path = Path()
                val base = line * gap
                var x = 0f
                path.moveTo(0f, base)
                while (x <= size.width) {
                    val y = base + (sin(x / unit * 2.4 * PI + line * 0.6) * gap * 0.35).toFloat()
                    path.lineTo(x, y)
                    x += 6f
                }
                drawPath(path, color, style = Stroke(gap * 0.32f, cap = StrokeCap.Round))
                line++
            }
        }
    }
}
