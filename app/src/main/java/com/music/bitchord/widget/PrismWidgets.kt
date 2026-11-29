package com.music.bitchord.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.widget.RemoteViews
import androidx.palette.graphics.Palette
import com.music.bitchord.BuildConfig
import com.music.bitchord.MainActivity
import com.music.bitchord.R
import com.music.bitchord.playback.PlayerDeepLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Prism's home-screen widgets, in the app's print language: off-white paper,
 * black ink, the cover printed as a duotone in one spot colour taken from it,
 * halftone and grain. Each picture is one bitmap; the transport sits over it
 * as real buttons, solid ink circles.
 *
 *  - [PrismNowPlayingWidget]: the cover, the title set heavy, the transport.
 *  - [PrismRecordWidget]: the record seen from above, the cover as its label,
 *    the tone arm down while it plays and lifted while it doesn't.
 *  - [PrismTapeWidget]: a cassette's label, a strip across the home screen.
 *
 * Registered by the prism flavor's manifest only; redrawn from
 * [MediaWidget.refresh], which the playback service calls on every change.
 */
abstract class PrismWidget : AppWidgetProvider() {

    internal abstract val kind: Kind

    enum class Kind(val fallbackWidthDp: Int, val fallbackHeightDp: Int) {
        NOW(250, 110),
        RECORD(110, 110),
        TAPE(250, 40),
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = renderAsync(context, ids)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) =
        renderAsync(context, intArrayOf(id))

    private fun renderAsync(context: Context, ids: IntArray) {
        val pending = goAsync()
        val app = context.applicationContext
        val kind = kind
        scope.launch {
            try {
                renderAll(app, kind, ids)
            } finally {
                runCatching { pending.finish() }
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        private val PROVIDERS = listOf(
            PrismNowPlayingWidget::class.java to Kind.NOW,
            PrismRecordWidget::class.java to Kind.RECORD,
            PrismTapeWidget::class.java to Kind.TAPE,
        )

        /** Redraws every placed Prism widget. A no-op outside the Prism build. */
        fun refresh(context: Context) {
            if (!BuildConfig.PRISM) return
            val app = context.applicationContext
            scope.launch {
                val manager = runCatching { AppWidgetManager.getInstance(app) }.getOrNull() ?: return@launch
                for ((provider, kind) in PROVIDERS) {
                    val ids = runCatching { manager.getAppWidgetIds(ComponentName(app, provider)) }.getOrNull()
                    if (ids == null || ids.isEmpty()) continue
                    renderAll(app, kind, ids)
                }
            }
        }

        private suspend fun renderAll(context: Context, kind: Kind, ids: IntArray) {
            val manager = runCatching { AppWidgetManager.getInstance(context) }.getOrNull() ?: return
            val snapshot = MediaWidgetSnapshot.load(context)
            for (id in ids) {
                withTimeoutOrNull(8_000L) {
                    val (w, h) = measure(context, manager, id, kind)
                    val cover = MediaWidgetArt.loadArtwork(context, snapshot.artworkUrl, maxOf(w, h))
                    val bitmap = PrismWidgetArt.draw(context, kind, snapshot, cover, w, h)
                    runCatching { manager.updateAppWidget(id, views(context, kind, snapshot, bitmap, w, h)) }
                }
            }
        }

        private fun views(
            context: Context,
            kind: Kind,
            snapshot: MediaWidgetSnapshot,
            art: Bitmap,
            w: Int,
            h: Int,
        ): RemoteViews {
            val density = context.resources.displayMetrics.density
            val layout = when (kind) {
                Kind.NOW -> if (w / density >= MediaWidget.WIDE_LAYOUT_MIN_DP) {
                    R.layout.prism_widget_now_wide
                } else {
                    R.layout.prism_widget_now_compact
                }
                Kind.RECORD -> R.layout.prism_widget_record
                Kind.TAPE -> R.layout.prism_widget_tape
            }
            val views = RemoteViews(context.packageName, layout)
            views.setImageViewBitmap(R.id.widget_art, art)
            views.setImageViewResource(
                R.id.widget_toggle,
                if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
            )
            views.setContentDescription(
                R.id.widget_toggle,
                context.getString(if (snapshot.isPlaying) R.string.widget_pause else R.string.widget_play),
            )
            val open = openPlayer(context)
            if (!snapshot.hasTrack) {
                views.setOnClickPendingIntent(R.id.widget_root, open)
                views.setOnClickPendingIntent(R.id.widget_toggle, open)
                return views
            }
            val toggle = MediaWidgetActions.pendingIntent(context, MediaWidgetActions.ACTION_TOGGLE)
            // The record is all one control: tapping it plays or pauses.
            views.setOnClickPendingIntent(R.id.widget_root, if (kind == Kind.RECORD) toggle else open)
            views.setOnClickPendingIntent(R.id.widget_toggle, toggle)
            if (kind != Kind.RECORD) {
                views.setOnClickPendingIntent(
                    R.id.widget_next,
                    MediaWidgetActions.pendingIntent(context, MediaWidgetActions.ACTION_NEXT),
                )
                if (layout != R.layout.prism_widget_now_compact) {
                    views.setOnClickPendingIntent(
                        R.id.widget_previous,
                        MediaWidgetActions.pendingIntent(context, MediaWidgetActions.ACTION_PREVIOUS),
                    )
                }
            }
            return views
        }

        private fun openPlayer(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(PlayerDeepLink.EXTRA_OPEN_PLAYER, true)
            return PendingIntent.getActivity(
                context,
                REQUEST_OPEN,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun measure(context: Context, manager: AppWidgetManager, id: Int, kind: Kind): Pair<Int, Int> {
            val options = runCatching { manager.getAppWidgetOptions(id) }.getOrNull()
            val wDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)?.takeIf { it > 0 } ?: kind.fallbackWidthDp
            val hDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)?.takeIf { it > 0 } ?: kind.fallbackHeightDp
            val density = context.resources.displayMetrics.density
            val longest = maxOf(wDp, hDp) * density
            val scale = if (longest > 1100f) 1100f / longest else 1f
            return (wDp * density * scale).roundToInt().coerceAtLeast(1) to
                (hDp * density * scale).roundToInt().coerceAtLeast(1)
        }

        private const val REQUEST_OPEN = 41
    }
}

class PrismNowPlayingWidget : PrismWidget() { override val kind = Kind.NOW }
class PrismRecordWidget : PrismWidget() { override val kind = Kind.RECORD }
class PrismTapeWidget : PrismWidget() { override val kind = Kind.TAPE }

/** The pictures behind Prism's widgets, drawn straight onto a bitmap. */
internal object PrismWidgetArt {
    private const val PAPER = 0xFFF2EEE6.toInt()
    private const val INK = 0xFF151515.toInt()
    private const val FALLBACK_SPOT = 0xFFFF5A36.toInt()

    fun draw(
        context: Context,
        kind: PrismWidget.Kind,
        snapshot: MediaWidgetSnapshot,
        cover: Bitmap?,
        w: Int,
        h: Int,
    ): Bitmap {
        val d = context.resources.displayMetrics.density.coerceAtMost(w / 60f)
        val spot = cover?.let { spotOf(it) } ?: FALLBACK_SPOT
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = when (kind) {
            PrismWidget.Kind.RECORD -> minOf(w, h) / 2f
            PrismWidget.Kind.TAPE -> h / 2.6f
            PrismWidget.Kind.NOW -> 22f * d
        }
        val clip = Path().apply { addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, Path.Direction.CW) }
        canvas.clipPath(clip)
        when (kind) {
            PrismWidget.Kind.NOW -> drawNow(context, canvas, snapshot, cover, spot, w, h, d)
            PrismWidget.Kind.RECORD -> drawRecord(canvas, snapshot, cover, spot, w, h, d)
            PrismWidget.Kind.TAPE -> drawTape(context, canvas, snapshot, spot, w, h, d)
        }
        grain(canvas, w, h, d)
        return bitmap
    }

    // ---- Now playing ----

    private fun drawNow(
        context: Context,
        canvas: Canvas,
        snapshot: MediaWidgetSnapshot,
        cover: Bitmap?,
        spot: Int,
        w: Int,
        h: Int,
        d: Float,
    ) {
        canvas.drawColor(PAPER)
        halftone(canvas, spot, w, h, d, fromX = w.toFloat(), fromY = 0f, reach = w * 0.55f)
        val pad = 14f * d
        val wide = w / d >= MediaWidget.WIDE_LAYOUT_MIN_DP
        val title = if (snapshot.hasTrack) snapshot.title else context.getString(R.string.widget_nothing_played)
        if (wide) {
            val size = h - pad * 2
            drawDuotone(canvas, cover, spot, RectF(pad, pad, pad + size, pad + size), 6f * d, -0f)
            val left = pad * 2 + size
            val textWidth = (w - left - pad).toInt()
            val titleLayout = heavy(title, 21f * d, INK, textWidth, maxLines = 2)
            canvas.save(); canvas.translate(left, pad); titleLayout.draw(canvas); canvas.restore()
            val stripeY = pad + titleLayout.height + 6f * d
            canvas.drawRect(left, stripeY, left + 28f * d, stripeY + 3f * d, paint(spot))
            if (snapshot.artist.isNotBlank()) {
                val artist = mono(snapshot.artist.uppercase(), 10f * d, INK, textWidth)
                canvas.save(); canvas.translate(left, stripeY + 9f * d); artist.draw(canvas); canvas.restore()
            }
        } else {
            val size = w * 0.56f
            canvas.save()
            canvas.rotate(-4f, pad + size / 2, pad + size / 2)
            drawDuotone(canvas, cover, spot, RectF(pad, pad, pad + size, pad + size), 4f * d, 0f)
            // A strip of tape across its top edge.
            canvas.rotate(10f, pad + size / 2, pad)
            canvas.drawRect(pad + size * 0.3f, pad - 7f * d, pad + size * 0.7f, pad + 6f * d, paint(0xB8F2EEE6.toInt()))
            canvas.restore()
            val textWidth = (w - pad * 2 - 44f * d).toInt()
            val titleLayout = heavy(title, 15f * d, INK, textWidth, maxLines = 2)
            canvas.save(); canvas.translate(pad, h - pad - titleLayout.height); titleLayout.draw(canvas); canvas.restore()
        }
    }

    // ---- Record ----

    private fun drawRecord(
        canvas: Canvas,
        snapshot: MediaWidgetSnapshot,
        cover: Bitmap?,
        spot: Int,
        w: Int,
        h: Int,
        d: Float,
    ) {
        canvas.drawColor(PAPER)
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) / 2f * 0.94f
        canvas.drawCircle(cx, cy, r, paint(0xFF0E0E0E.toInt()))
        val groove = paint(0x14FFFFFF).apply { style = Paint.Style.STROKE; strokeWidth = 1f }
        var g = r * 0.95f
        while (g > r * 0.42f) {
            canvas.drawCircle(cx, cy, g, groove)
            g -= r * 0.035f
        }
        // A highlight sweeping across the grooves, as light catches vinyl.
        val sheen = paint(0x22FFFFFF).apply { style = Paint.Style.STROKE; strokeWidth = r * 0.5f }
        canvas.drawArc(RectF(cx - r * 0.7f, cy - r * 0.7f, cx + r * 0.7f, cy + r * 0.7f), 200f, 40f, false, sheen)
        // The label: the cover, round, printed in two colours.
        val labelR = r * 0.38f
        canvas.save()
        canvas.clipPath(Path().apply { addCircle(cx, cy, labelR, Path.Direction.CW) })
        drawDuotone(canvas, cover, spot, RectF(cx - labelR, cy - labelR, cx + labelR, cy + labelR), 0f, 0f)
        canvas.restore()
        canvas.drawCircle(cx, cy, labelR, paint(spot).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f * d })
        canvas.drawCircle(cx, cy, 3f * d, paint(PAPER))
        // The tone arm: down on the record while it plays, lifted off while it doesn't.
        val pivotX = w - 10f * d
        val pivotY = 12f * d
        val angle = Math.toRadians(if (snapshot.isPlaying) 128.0 else 100.0)
        val len = r * 1.02f
        val endX = pivotX + (len * cos(angle)).toFloat()
        val endY = pivotY + (len * sin(angle)).toFloat()
        val arm = paint(PAPER).apply { strokeWidth = 3.5f * d; strokeCap = Paint.Cap.ROUND }
        canvas.drawLine(pivotX, pivotY, endX, endY, paint(INK).apply { strokeWidth = 6f * d; strokeCap = Paint.Cap.ROUND })
        canvas.drawLine(pivotX, pivotY, endX, endY, arm)
        canvas.drawCircle(pivotX, pivotY, 6f * d, paint(spot))
    }

    // ---- Tape ----

    private fun drawTape(
        context: Context,
        canvas: Canvas,
        snapshot: MediaWidgetSnapshot,
        spot: Int,
        w: Int,
        h: Int,
        d: Float,
    ) {
        canvas.drawColor(PAPER)
        // The spot-colour band across the label's top, as a cassette's stripe.
        canvas.drawRect(0f, 0f, w.toFloat(), h * 0.2f, paint(spot))
        // Two reels in the cassette window.
        val reelR = h * 0.26f
        val reelY = h * 0.58f
        val window = RectF(h * 0.35f, reelY - reelR * 1.3f, h * 0.35f + reelR * 5.4f, reelY + reelR * 1.3f)
        canvas.drawRoundRect(window, reelR * 1.3f, reelR * 1.3f, paint(INK))
        for (x in listOf(window.left + reelR * 1.35f, window.right - reelR * 1.35f)) {
            canvas.drawCircle(x, reelY, reelR, paint(PAPER))
            canvas.drawCircle(x, reelY, reelR * 0.45f, paint(INK))
            for (k in 0 until 6) {
                val a = Math.toRadians(k * 60.0)
                canvas.drawCircle(
                    x + (reelR * 0.72f * cos(a)).toFloat(),
                    reelY + (reelR * 0.72f * sin(a)).toFloat(),
                    reelR * 0.1f,
                    paint(INK),
                )
            }
        }
        val title = if (snapshot.hasTrack) snapshot.title else context.getString(R.string.widget_nothing_played)
        val left = window.right + 12f * d
        val textWidth = (w - left - 128f * d).toInt().coerceAtLeast(40)
        val titleLayout = heavy(title, 15f * d, INK, textWidth, maxLines = 1)
        val top = h * 0.2f + (h * 0.8f - titleLayout.height - 12f * d) / 2f
        canvas.save(); canvas.translate(left, top); titleLayout.draw(canvas); canvas.restore()
        if (snapshot.artist.isNotBlank()) {
            val artist = mono(snapshot.artist.uppercase(), 8.5f * d, INK, textWidth)
            canvas.save(); canvas.translate(left, top + titleLayout.height + 1f * d); artist.draw(canvas); canvas.restore()
        }
    }

    // ---- Print pieces ----

    private fun drawDuotone(canvas: Canvas, cover: Bitmap?, spot: Int, rect: RectF, corner: Float, unused: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (cover == null) {
            canvas.drawRoundRect(rect, corner, corner, paint(spot))
            return
        }
        // Centre-crop the cover into the rect.
        val scale = maxOf(rect.width() / cover.width, rect.height() / cover.height)
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(
                rect.left + (rect.width() - cover.width * scale) / 2f,
                rect.top + (rect.height() - cover.height * scale) / 2f,
            )
        }
        p.shader = BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
        p.colorFilter = ColorMatrixColorFilter(duotone(INK, lighten(spot)))
        canvas.drawRoundRect(rect, corner, corner, p)
    }

    private fun duotone(dark: Int, light: Int): ColorMatrix {
        fun ch(c: Int, shift: Int) = ((c shr shift) and 0xFF) / 255f
        val dr = ch(dark, 16); val dg = ch(dark, 8); val db = ch(dark, 0)
        val lr = ch(light, 16); val lg = ch(light, 8); val lb = ch(light, 0)
        fun row(dc: Float, lc: Float) = floatArrayOf(0.299f * (lc - dc), 0.587f * (lc - dc), 0.114f * (lc - dc), 0f, dc * 255f)
        return ColorMatrix(row(dr, lr) + row(dg, lg) + row(db, lb) + floatArrayOf(0f, 0f, 0f, 1f, 0f))
    }

    private fun lighten(c: Int): Int {
        fun mix(a: Int, b: Int) = (a + (b - a) * 0.35f).roundToInt()
        return Color.rgb(mix(Color.red(c), 0xF2), mix(Color.green(c), 0xEE), mix(Color.blue(c), 0xE6))
    }

    private fun spotOf(cover: Bitmap): Int {
        val palette = runCatching { Palette.from(cover).maximumColorCount(12).generate() }.getOrNull()
        return palette?.vibrantSwatch?.rgb
            ?: palette?.lightVibrantSwatch?.rgb
            ?: palette?.dominantSwatch?.rgb
            ?: FALLBACK_SPOT
    }

    private fun halftone(canvas: Canvas, color: Int, w: Int, h: Int, d: Float, fromX: Float, fromY: Float, reach: Float) {
        val step = 7f * d
        val p = paint(Color.argb(90, Color.red(color), Color.green(color), Color.blue(color)))
        var y = step / 2
        var row = 0
        while (y < h) {
            var x = step / 2 + if (row % 2 == 1) step / 2 else 0f
            while (x < w) {
                val dist = kotlin.math.hypot(x - fromX, y - fromY)
                val t = 1f - (dist / reach).coerceIn(0f, 1f)
                if (t > 0.03f) canvas.drawCircle(x, y, step * 0.46f * t, p)
                x += step
            }
            y += step
            row++
        }
    }

    private fun grain(canvas: Canvas, w: Int, h: Int, d: Float) {
        val random = Random(11)
        val dark = paint(0x14000000)
        val light = paint(0x12FFFFFF)
        val dots = (w * h / (5f * d * 5f * d)).toInt().coerceAtMost(40_000)
        repeat(dots) {
            val x = random.nextFloat() * w
            val y = random.nextFloat() * h
            canvas.drawRect(x, y, x + d * 0.8f, y + d * 0.8f, if (random.nextBoolean()) dark else light)
        }
    }

    private fun heavy(text: String, size: Float, color: Int, width: Int, maxLines: Int): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.DEFAULT, 900, false) else Typeface.DEFAULT_BOLD
            letterSpacing = -0.03f
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(0f, 0.92f)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
    }

    private fun mono(text: String, size: Float, color: Int, width: Int): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            alpha = 190
            textSize = size
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.12f
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
            .setMaxLines(1)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    }

    private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    @Suppress("unused")
    private fun clampMin(a: Int, b: Int) = min(a, b)
}
