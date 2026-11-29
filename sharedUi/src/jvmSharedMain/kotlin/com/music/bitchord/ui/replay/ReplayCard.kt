package com.music.bitchord.ui.replay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.rotate
import com.music.bitchord.ui.prism.PrintInk
import com.music.bitchord.ui.prism.PrintPaper
import com.music.bitchord.ui.prism.duotone
import com.music.bitchord.ui.prism.duotoneLight
import com.music.bitchord.ui.prism.halftone
import com.music.bitchord.ui.prism.paperGrain
import com.music.bitchord.ui.prism.spotColor
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.music.bitchord.sharedui.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import com.music.bitchord.ui.player.MeshGradientBackground
import com.music.bitchord.ui.player.rememberArtworkColors
import java.util.Locale

/**
 * One headline number, as a card you could keep in a wallet.
 *
 * ## Why a card
 *
 * A Replay's four headline facts — minutes, artist, song, album — are four
 * unlike things, and a grid of tiles gives no clue that they are peers or that
 * any of them leads anywhere. A card is a thing people already know how to read:
 * it holds one fact, it has a *front* you look at rather than a list you scan,
 * and a row of them says "there are four of these" without a heading saying so.
 * Tapping one opens Replay at the chart it summarises, which is the other half
 * of why it is a card — a card is an object, and objects can be picked up.
 *
 * ## Why it is built like a real one
 *
 * Every part of the anatomy is doing the job its real counterpart does, which is
 * what stops this reading as a rounded rectangle with a chip sticker on it:
 *
 *  - the **proportions** are the real ones, 85.6 × 54mm, so 1.586:1 — this alone
 *    accounts for most of the recognition;
 *  - the **cardholder line and member-since date** are the part that makes it
 *    *yours*. A card with nobody's name on it is a graphic; with a name on it,
 *    it is an artefact of an account, which is exactly what a year of listening
 *    is. There is no chip: a contact plate is the one piece of card anatomy
 *    that exists to be *inserted into something*, and on a card that is only
 *    ever looked at it reads as a sticker;
 *  - the **embossing** — a monospaced face, wide tracking, a dark offset shadow
 *    under a pale gradient fill — is how a real card's raised type catches the
 *    light, and it is why those lines read as pressed into the card rather than
 *    printed on it;
 *  - the **logo sits top-right**, opposite what the card is for, so the two
 *    corners of the head each carry one fact and neither is a caption for the
 *    other.
 *
 * ## Why the background is the player's own mesh
 *
 * Sampled from the artwork this card is about, so no two people's cards look
 * alike and each one is lit by the record it is describing. It is drawn once
 * and held still — [MeshGradientBackground]'s `animated = false` — rather
 * than crossfading or drifting, since a row of these redrawing a blurred
 * layer every time a card is opened or swiped past is the expensive case the
 * class note there warns about, multiplied by however many cards are on
 * screen.
 */
@Composable
fun ReplayCreditCard(
    label: String,
    value: String,
    detail: String?,
    artworkUrl: String?,
    /** Whose card it is. Empty falls back to the localized listener label. */
    holder: String,
    /** `MM/YY`, or null when there is nothing to date it from. */
    memberSince: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Prism: which fact this card holds, for its own layout. */
    kind: PrintCardKind = PrintCardKind.OTHER,
    /** Prism: this card's place in the row, for its page number. */
    index: Int = 0,
    total: Int = 0,
) {
    if (com.music.bitchord.ui.prism.PrismMode.enabled) {
        PrismReplayPrint(label, value, detail, artworkUrl, holder, memberSince, onClick, modifier, kind, index, total)
        return
    }
    val palette = rememberArtworkColors(artworkUrl)
    Box(
        modifier = modifier
            .aspectRatio(CARD_RATIO)
            .shadow(16.dp, CardShape, clip = false)
            .clip(CardShape)
            .clickable(onClick = onClick),
    ) {
        MeshGradientBackground(
            palette = palette,
            trackKey = artworkUrl ?: label,
            blurRadius = 34.dp,
            animated = false,
        )
        // Deepened towards the foot, where the embossed lines are: the mesh is
        // built to be bright and those lines are pale, and without this the
        // cardholder name lands on whichever blob happened to drift under it.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.18f),
                        0.55f to Color.Black.copy(alpha = 0.30f),
                        1.0f to Color.Black.copy(alpha = 0.55f),
                    ),
                ),
        )

        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp)) {
            // The two things a card says about itself, at the two corners a card
            // says them from: what it is on the left, whose it is on the right.
            // The wordmark that used to sit here is gone — the logo says it, and
            // saying it twice on an object this small is the difference between
            // a card and an advert.
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = stringResource(Res.string.your_listening_experience).uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.W700,
                    letterSpacing = 1.4.sp,
                    lineHeight = 13.sp,
                    color = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                Icon(
                    painter = painterResource(Res.drawable.ic_logo),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(width = 34.dp, height = 22.dp),
                )
            }

            Spacer(Modifier.weight(1f))

            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 27.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.W800,
                    brush = PolishedInk,
                    shadow = EmbossShadow,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = label.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.W700,
                letterSpacing = 1.8.sp,
                color = Color.White.copy(alpha = 0.65f),
            )

            // Weighted either side rather than pinned to the foot, so the figure
            // sits where a card's number sits — across the middle — instead of
            // leaving the whole upper half of a full-width card empty.
            Spacer(Modifier.weight(0.85f))
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Embossed(
                        text = holder.ifBlank { stringResource(Res.string.default_replay_holder) }
                            .uppercase(Locale.getDefault()),
                        size = 13.sp,
                    )
                    if (detail != null) {
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (memberSince != null) {
                    Spacer(Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = stringResource(Res.string.member_since).uppercase(Locale.getDefault()),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 7.sp,
                            lineHeight = 8.sp,
                            letterSpacing = 0.8.sp,
                            color = Color.White.copy(alpha = 0.55f),
                            // Both lines to the right edge, not just the block.
                            // Column alignment places the text *box*; inside it
                            // the two lines still set from the left, which left
                            // "MEMBER / SINCE" hanging a few pixels off the date
                            // under it — the one misalignment on the card that
                            // catches the eye every time.
                            textAlign = TextAlign.End,
                        )
                        Embossed(text = memberSince, size = 12.sp)
                    }
                }
            }
        }
    }
}

/**
 * A line pressed into the card rather than printed on it.
 *
 * Monospaced and widely tracked because that is what a card embosser produces —
 * fixed-pitch dies on a fixed-pitch wheel — and it is more of the recognition
 * than the shadow is. The shadow supplies the rest: dark, offset down, under a
 * fill that is brightest at the top edge, which is a raised surface lit from
 * above.
 */
@Composable
private fun Embossed(text: String, size: TextUnit) {
    Text(
        text = text,
        style = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.W600,
            fontSize = size,
            letterSpacing = 1.6.sp,
            brush = PolishedInk,
            shadow = EmbossShadow,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * A rank badge. Number one is the accent; the rest are quiet, because a chart
 * where every position shouts has no first place.
 */
@Composable
fun RankBadge(rank: Int, accent: Color, modifier: Modifier = Modifier) {
    Text(
        text = rank.toString(),
        style = if (rank == 1) {
            MaterialTheme.typography.titleLarge
        } else {
            MaterialTheme.typography.titleMedium
        },
        fontWeight = FontWeight.W800,
        color = if (rank == 1) accent else Color.White.copy(alpha = 0.45f),
        modifier = modifier.width(28.dp),
    )
}

/**
 * A stand-in cover for a row that has no artwork — a genre, which is a word
 * rather than a release. Its initial on a colour derived from the word itself,
 * so the same genre is the same colour every time the page is opened.
 */
@Composable
fun InitialTile(text: String, size: Dp, shape: Shape) {
    val hue = (text.hashCode().toFloat() % 360f + 360f) % 360f
    val color = Color.hsl(hue, 0.55f, 0.45f)
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.55f)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text.take(1).uppercase(Locale.ROOT),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.W800,
            color = Color.White,
        )
    }
}

/** The fill on every raised line: bright along the top edge, cooler below. */
private val PolishedInk = Brush.verticalGradient(
    listOf(Color(0xFFFFFFFF), Color(0xFFF3F4F8), Color(0xFFC9CCD6)),
)

/** What makes the fill above read as raised rather than merely pale. */
private val EmbossShadow = Shadow(
    color = Color(0x99000000),
    offset = Offset(0f, 2.5f),
    blurRadius = 4f,
)

private val CardShape = RoundedCornerShape(20.dp)

/** Whose card it is when there is no signed-in account to name. */

/** 85.6mm × 54mm, which is what makes the shape read as a card. */
private const val CARD_RATIO = 1.586f


/** Which headline fact a Prism Replay card holds; each has its own layout. */
enum class PrintCardKind { MINUTES, SONG, ARTIST, ALBUM, OTHER }

/**
 * Prism's Replay card, as a printed page: paper and ink (alternating card to
 * card), the record's own colour as the one spot colour, its picture printed
 * as a duotone, halftone and grain for texture, and a layout of its own for
 * each fact — a ring of ticks for minutes, a taped-on sleeve for a song, a
 * round portrait for an artist, a record sliding out of its sleeve for an album.
 */
@Composable
private fun PrismReplayPrint(
    label: String,
    value: String,
    detail: String?,
    artworkUrl: String?,
    holder: String,
    memberSince: String?,
    onClick: () -> Unit,
    modifier: Modifier,
    kind: PrintCardKind,
    index: Int,
    total: Int,
) {
    val onPaper = index % 2 == 0
    val paper = if (onPaper) PrintPaper else PrintInk
    val ink = if (onPaper) PrintInk else PrintPaper
    val spot = spotColor(rememberArtworkColors(artworkUrl).colors)
    val tone = duotone(PrintInk, duotoneLight(spot))
    // Drops in once, the first time the card is drawn.
    val entrance = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        entrance.animateTo(1f, androidx.compose.animation.core.tween(700, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = modifier
            .aspectRatio(CARD_RATIO)
            .shadow(10.dp, PrintShape, clip = false)
            .clip(PrintShape)
            .background(paper)
            .halftone(spot.copy(alpha = if (onPaper) 0.35f else 0.45f), cell = 7f, from = Offset(1f, 1f), reach = 0.55f)
            .clickable(onClick = onClick),
    ) {
        val h = maxHeight
        val w = maxWidth
        // ---- The picture, by kind ----
        when (kind) {
            PrintCardKind.MINUTES -> TickRing(
                spot = spot,
                ink = ink,
                progress = entrance.value,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 14.dp)
                    .size(h * 0.78f),
            )
            PrintCardKind.ARTIST -> if (artworkUrl != null) Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = h * 0.12f)
                    .size(h * 0.92f)
                    .graphicsLayer { alpha = entrance.value }
                    .border(3.dp, spot, androidx.compose.foundation.shape.CircleShape)
                    .padding(6.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape),
            ) {
                coil3.compose.AsyncImage(
                    model = artworkUrl,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    colorFilter = tone,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            PrintCardKind.ALBUM -> if (artworkUrl != null) Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp)
                    .size(width = h * 0.95f, height = h * 0.66f),
            ) {
                // The record, sliding out of the sleeve as the card arrives.
                Vinyl(
                    label = spot,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(h * 0.6f)
                        .offset(x = -(h * 0.22f) * (1f - entrance.value)),
                )
                coil3.compose.AsyncImage(
                    model = artworkUrl,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    colorFilter = tone,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(h * 0.66f)
                        .shadow(6.dp, RoundedCornerShape(2.dp))
                        .clip(RoundedCornerShape(2.dp)),
                )
            }
            PrintCardKind.SONG, PrintCardKind.OTHER -> if (artworkUrl != null) Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 18.dp)
                    .size(h * 0.62f)
                    .offset(y = -(14.dp) * (1f - entrance.value))
                    .rotate(-4f),
            ) {
                coil3.compose.AsyncImage(
                    model = artworkUrl,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    colorFilter = tone,
                    modifier = Modifier
                        .fillMaxSize()
                        .shadow(5.dp, RoundedCornerShape(2.dp))
                        .clip(RoundedCornerShape(2.dp)),
                )
                // A strip of tape holding it on.
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-8).dp)
                        .size(width = h * 0.3f, height = 16.dp)
                        .rotate(6f)
                        .background(PrintPaper.copy(alpha = 0.72f)),
                )
            }
        }

        // ---- The words ----
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label.uppercase(Locale.ROOT),
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.W700,
                        letterSpacing = 1.6.sp,
                    ),
                    color = ink,
                )
                Spacer(Modifier.weight(1f))
                if (total > 0) Text(
                    text = "%02d / %02d".format(index + 1, total),
                    style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.sp),
                    color = ink.copy(alpha = 0.6f),
                )
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.width(w * 0.18f).height(2.dp).background(spot))
            Spacer(Modifier.weight(1f))
            val short = value.length <= 5
            val shown = if (kind == PrintCardKind.MINUTES) countUp(value, entrance.value) else value
            val big = TextStyle(
                fontSize = if (short) 64.sp else 26.sp,
                lineHeight = if (short) 60.sp else 27.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = if (short) (-3).sp else (-0.8).sp,
            )
            Box(Modifier.fillMaxWidth(if (artworkUrl != null || kind == PrintCardKind.MINUTES) 0.56f else 1f)) {
                // The colour plate, printed a hair off the black.
                Text(
                    text = shown,
                    style = big,
                    color = spot,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.offset(x = 2.dp, y = 2.dp),
                )
                Text(text = shown, style = big, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(0.75.dp).background(ink.copy(alpha = 0.3f)))
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = listOfNotNull(
                        holder.ifBlank { stringResource(Res.string.default_replay_holder) },
                        detail,
                    ).joinToString("  ·  ").uppercase(Locale.getDefault()),
                    style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 9.sp, letterSpacing = 0.8.sp),
                    color = ink.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (memberSince != null) Spacer(Modifier.width(10.dp))
                if (memberSince != null) Text(
                    text = "SINCE $memberSince",
                    style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 9.sp, letterSpacing = 0.8.sp),
                    color = ink.copy(alpha = 0.75f),
                )
            }
        }
        Box(Modifier.fillMaxSize().paperGrain(if (onPaper) 0.08f else 0.06f))
    }
}

/** [value]'s digits counted up from zero as [progress] runs to 1; anything else as it is. */
private fun countUp(value: String, progress: Float): String {
    val digits = value.filter { it.isDigit() }
    val target = digits.toLongOrNull() ?: return value
    if (digits.length != value.count { it.isDigit() || it == ',' || it == '.' }) return value
    val now = (target * progress).toLong()
    return if (value.contains(',')) "%,d".format(now) else now.toString()
}

/** Sixty ticks round a ring, the year's share of them in the spot colour. */
@Composable
private fun TickRing(spot: Color, ink: Color, progress: Float, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = center
        for (i in 0 until 60) {
            val angle = Math.toRadians(i * 6.0 - 90.0)
            val long = i % 5 == 0
            val inner = r * if (long) 0.78f else 0.86f
            val lit = i / 60f < progress * 0.82f
            drawLine(
                color = if (lit) spot else ink.copy(alpha = 0.35f),
                start = Offset(c.x + (inner * kotlin.math.cos(angle)).toFloat(), c.y + (inner * kotlin.math.sin(angle)).toFloat()),
                end = Offset(c.x + (r * kotlin.math.cos(angle)).toFloat(), c.y + (r * kotlin.math.sin(angle)).toFloat()),
                strokeWidth = if (long) 3.dp.toPx() else 1.5.dp.toPx(),
            )
        }
        drawCircle(spot, r * 0.12f, c)
    }
}

/** A record: grooves, and a label in [label]'s colour. */
@Composable
private fun Vinyl(label: Color, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val r = size.minDimension / 2f
        drawCircle(Color(0xFF0E0E0E), r)
        var g = r * 0.92f
        while (g > r * 0.4f) {
            drawCircle(Color.White.copy(alpha = 0.06f), g, style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
            g -= r * 0.05f
        }
        drawCircle(label, r * 0.32f)
        drawCircle(Color(0xFF0E0E0E), r * 0.04f)
    }
}

private val PrintShape = RoundedCornerShape(6.dp)

