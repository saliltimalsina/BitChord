package com.music.bitchord.ui.prism

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/*
 * Prism's print kit. The direction is a printed page rather than a screen:
 * paper and ink, one colour taken from the record (or the mood), a duotone
 * for photographs, halftone and grain for texture, and the colour plate laid
 * a hair off the black, as a risograph prints it.
 */

/** Off-white stock. */
val PrintPaper = Color(0xFFF2EEE6)

/** Not quite black, as printed black never is. */
val PrintInk = Color(0xFF151515)

/**
 * A photograph printed in two colours: its shadows in [dark], its highlights in
 * [light], every tone between on the line joining them.
 */
fun duotone(dark: Color, light: Color): ColorFilter {
    val lr = 0.299f; val lg = 0.587f; val lb = 0.114f
    fun row(d: Float, l: Float): FloatArray {
        val span = l - d
        return floatArrayOf(lr * span, lg * span, lb * span, 0f, d * 255f)
    }
    val r = row(dark.red, light.red)
    val g = row(dark.green, light.green)
    val b = row(dark.blue, light.blue)
    return ColorFilter.colorMatrix(ColorMatrix(r + g + b + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
}

/** The highlight colour for a duotone of [accent] on [paper]: lighter, not white. */
fun duotoneLight(accent: Color, paper: Color = PrintPaper): Color = lerp(accent, paper, 0.35f)

/** The most saturated of [colors], the one a print would choose as its spot colour. */
fun spotColor(colors: List<Color>, fallback: Color = Color(0xFFFF5A36)): Color =
    colors.maxByOrNull { c ->
        val max = maxOf(c.red, c.green, c.blue)
        val min = minOf(c.red, c.green, c.blue)
        val sat = if (max == 0f) 0f else (max - min) / max
        // Prefer colours that would show on paper: saturated and not near-black.
        sat * (0.35f + max)
    } ?: fallback

/**
 * Halftone dots in [color] across the surface, largest at [from] and fading to
 * nothing at the far side — the way a printed shadow is made of dots.
 */
fun Modifier.halftone(
    color: Color,
    cell: Float = 9f,
    from: Offset = Offset(1f, 1f),
    reach: Float = 0.75f,
): Modifier = drawBehind {
    val step = cell * density
    val origin = Offset(size.width * from.x, size.height * from.y)
    val maxDistance = size.maxDimension * reach
    var y = step / 2
    var row = 0
    while (y < size.height) {
        var x = step / 2 + if (row % 2 == 1) step / 2 else 0f
        while (x < size.width) {
            val t = 1f - ((Offset(x, y) - origin).getDistance() / maxDistance).coerceIn(0f, 1f)
            if (t > 0.02f) drawCircle(color, radius = step * 0.46f * t, center = Offset(x, y))
            x += step
        }
        y += step
        row++
    }
}

/** Grain laid over everything drawn under it, the paper's own tooth. */
fun Modifier.paperGrain(alpha: Float = 0.07f): Modifier = grain(alpha)

// ---- Mood covers --------------------------------------------------------------

enum class MoodShape { ZIGZAG, RIPPLES, RAIN, SUN, SQUARES, CRACK, BLOBS, CONFETTI, MOON }

@Immutable
data class MoodPrint(val field: Color, val pop: Color, val ink: Color, val shape: MoodShape)

private val Midnight = Color(0xFF14123A)
private val Lavender = Color(0xFFC7B8FF)

/** The art direction for a mood, by its enum name. Unknown names get a quiet default. */
fun moodPrint(name: String): MoodPrint = when (name) {
    "ENERGY", "MOTIVATION" -> MoodPrint(PrintInk, Color(0xFFFF6A1A), PrintPaper, MoodShape.ZIGZAG)
    "FITNESS", "SPORTS", "OUTDOORS" -> MoodPrint(Color(0xFFFF6A1A), PrintInk, PrintInk, MoodShape.ZIGZAG)
    "RELAX", "CHILL", "WELLBEING" -> MoodPrint(Color(0xFFE7E2D2), Color(0xFF7FA37A), PrintInk, MoodShape.RIPPLES)
    "HOME", "ALONE_TIME", "EATING_COOKING" -> MoodPrint(Color(0xFF7FA37A), Color(0xFFE7E2D2), PrintInk, MoodShape.RIPPLES)
    "FEELING_BLUE" -> MoodPrint(Color(0xFF0F1B3D), Color(0xFF9EC5FF), PrintPaper, MoodShape.RAIN)
    "FEEL_GOOD", "MORNING", "SUMMERTIME", "HOLIDAY" -> MoodPrint(Color(0xFFFF7A59), Color(0xFFFFD23F), PrintInk, MoodShape.SUN)
    "FOCUS", "WORK", "COMMUTING", "GAMING" -> MoodPrint(Color(0xFF2A2B2E), PrintPaper, PrintPaper, MoodShape.SQUARES)
    "HEARTBREAK" -> MoodPrint(Color(0xFF4A0E1F), Color(0xFFFF9AB0), PrintPaper, MoodShape.CRACK)
    "LOVE" -> MoodPrint(Color(0xFFF7C6CF), Color(0xFF8C1C3A), PrintInk, MoodShape.BLOBS)
    "PARTY", "SOCIAL", "WEEKEND" -> MoodPrint(Color(0xFFC6F432), Color(0xFFFF4F9A), PrintInk, MoodShape.CONFETTI)
    "SLEEP", "EVENING", "AFTER_HOURS" -> MoodPrint(Midnight, Lavender, PrintPaper, MoodShape.MOON)
    else -> MoodPrint(PrintPaper, Color(0xFFFF5A36), PrintInk, MoodShape.SUN)
}

/** Paints [print]'s field and its one shape. A second, offset pass of the shape is the misregistered plate. */
fun Modifier.moodArt(print: MoodPrint): Modifier = drawWithContent {
    drawRect(print.field)
    clipRect {
        drawMood(print.shape, print.pop, print.field, size, misregister = true)
        drawMood(print.shape, print.pop, print.field, size, misregister = false)
    }
    drawContent()
}

private fun DrawScope.drawMood(shape: MoodShape, pop: Color, field: Color, size: Size, misregister: Boolean) {
    // The ghost plate: the same marks, faint and a couple of dp down-right.
    val color = if (misregister) pop.copy(alpha = 0.28f) else pop
    val shift = if (misregister) 2.5f * density else 0f
    val w = size.width
    val h = size.height
    val u = size.minDimension
    translateBy(shift) {
        when (shape) {
            MoodShape.ZIGZAG -> {
                val stroke = Stroke(u * 0.07f, cap = StrokeCap.Square, join = StrokeJoin.Miter)
                for (k in 0 until 3) {
                    val path = Path()
                    val y0 = h * (0.12f + k * 0.2f)
                    path.moveTo(w * 0.28f, y0)
                    var i = 0
                    var x = w * 0.28f
                    while (x < w * 1.1f) {
                        x += u * 0.12f
                        path.lineTo(x, y0 + if (i % 2 == 0) u * 0.1f else 0f)
                        i++
                    }
                    drawPath(path, color, style = stroke)
                }
            }
            MoodShape.RIPPLES -> {
                val center = Offset(w * 0.78f, h * 0.3f)
                var r = u * 0.08f
                var gap = u * 0.06f
                while (r < u * 1.3f) {
                    drawCircle(color, r, center, style = Stroke(u * 0.018f))
                    r += gap
                    gap *= 1.18f
                }
            }
            MoodShape.RAIN -> {
                val random = Random(3)
                repeat(46) {
                    val x = random.nextFloat() * w * 1.1f
                    val y = random.nextFloat() * h * 0.7f
                    drawLine(color, Offset(x, y), Offset(x - u * 0.05f, y + u * 0.13f), u * 0.014f, StrokeCap.Round)
                }
                val wave = Path().apply {
                    moveTo(0f, h * 0.78f)
                    var x = 0f
                    while (x <= w) {
                        lineTo(x, h * 0.78f + (sin(x / w * 2 * PI) * u * 0.04f).toFloat())
                        x += 4f
                    }
                    lineTo(w, h); lineTo(0f, h); close()
                }
                drawPath(wave, color.copy(alpha = color.alpha * 0.55f))
            }
            MoodShape.SUN -> {
                val center = Offset(w * 0.82f, h * 0.18f)
                drawCircle(color, u * 0.16f, center)
                for (ray in 0 until 16) {
                    val angle = 2 * PI * ray / 16
                    for (step in 1..6) {
                        val d = u * (0.2f + step * 0.11f)
                        val p = Offset(center.x + (d * cos(angle)).toFloat(), center.y + (d * sin(angle)).toFloat())
                        drawCircle(color, u * (0.032f - step * 0.0035f), p)
                    }
                }
            }
            MoodShape.SQUARES -> {
                val corner = Offset(w * 0.95f, h * 0.05f)
                var s = u * 0.12f
                while (s < u * 1.6f) {
                    drawRect(
                        color,
                        topLeft = Offset(corner.x - s, corner.y),
                        size = Size(s, s),
                        style = Stroke(u * 0.016f),
                    )
                    s += u * 0.1f
                }
            }
            MoodShape.CRACK -> {
                val center = Offset(w * 0.62f, h * 0.36f)
                drawCircle(color, u * 0.34f, center)
                val crack = Path().apply {
                    moveTo(center.x - u * 0.05f, center.y - u * 0.4f)
                    lineTo(center.x + u * 0.04f, center.y - u * 0.15f)
                    lineTo(center.x - u * 0.06f, center.y)
                    lineTo(center.x + u * 0.05f, center.y + u * 0.16f)
                    lineTo(center.x - u * 0.02f, center.y + u * 0.4f)
                }
                if (!misregister) drawPath(crack, field, style = Stroke(u * 0.05f, join = StrokeJoin.Miter))
            }
            MoodShape.BLOBS -> {
                drawCircle(color, u * 0.3f, Offset(w * 0.62f, h * 0.3f))
                drawCircle(color.copy(alpha = color.alpha * 0.6f), u * 0.24f, Offset(w * 0.86f, h * 0.48f))
                drawCircle(color.copy(alpha = color.alpha * 0.35f), u * 0.18f, Offset(w * 0.4f, h * 0.12f))
            }
            MoodShape.CONFETTI -> {
                val random = Random(9)
                repeat(34) {
                    val x = random.nextFloat() * w
                    val y = random.nextFloat() * h * 0.72f
                    rotate(random.nextFloat() * 180f, Offset(x, y)) {
                        drawRect(color, Offset(x, y), Size(u * 0.08f, u * 0.035f))
                    }
                }
            }
            MoodShape.MOON -> {
                val center = Offset(w * 0.7f, h * 0.3f)
                drawCircle(color, u * 0.22f, center)
                if (!misregister) drawCircle(field, u * 0.19f, center + Offset(u * 0.09f, -u * 0.05f))
                val random = Random(5)
                repeat(22) {
                    val p = Offset(random.nextFloat() * w, random.nextFloat() * h * 0.68f)
                    drawCircle(color, u * (0.006f + random.nextFloat() * 0.01f), p)
                }
            }
        }
    }
}

private inline fun DrawScope.translateBy(by: Float, block: DrawScope.() -> Unit) {
    if (by == 0f) block() else drawContext.transform.let { t ->
        t.translate(by, by)
        block()
        t.translate(-by, -by)
    }
}


/**
 * A print for a place rather than a mood — Library's folders, Search's Radio and
 * Explore, a playlist with no art: paper or ink, one spot colour, one shape,
 * chosen from the name so the same place always looks the same.
 */
fun placePrint(name: String): MoodPrint {
    val options = listOf(
        MoodPrint(PrintInk, Color(0xFFFF6A1A), PrintPaper, MoodShape.RIPPLES),
        MoodPrint(PrintPaper, Color(0xFF3A6BFF), PrintInk, MoodShape.SQUARES),
        MoodPrint(PrintPaper, Color(0xFFE5484D), PrintInk, MoodShape.SUN),
        MoodPrint(PrintInk, Color(0xFFC6F432), PrintPaper, MoodShape.ZIGZAG),
        MoodPrint(Color(0xFF14123A), Color(0xFFC7B8FF), PrintPaper, MoodShape.MOON),
        MoodPrint(PrintPaper, Color(0xFF7FA37A), PrintInk, MoodShape.BLOBS),
    )
    return options[kotlin.math.abs(name.lowercase().hashCode()) % options.size]
}
