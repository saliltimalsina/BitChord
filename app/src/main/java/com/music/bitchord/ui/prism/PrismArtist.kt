/*
 * Prism's artist page pieces: the Music | Library switch with the star beside
 * it, Shuffle and the big Play on the right, and what "Library" means for an
 * artist — the songs of theirs you have liked or downloaded.
 */
package com.music.bitchord.ui.prism

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.download.Downloads
import com.music.bitchord.ui.components.liquidGlassRim
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.theme.ArtworkPalette

private val SEGMENT_WIDTH = 74.dp
private val ROW_HEIGHT = 46.dp
private val PLAY_SIZE = 62.dp

/**
 * The artist page's controls, as the reference lays them out: the source
 * switch and the star on the left, Shuffle and a large Play on the right, a
 * hairline under the lot.
 */
@Composable
fun PrismArtistActionRow(
    libraryMode: Boolean,
    onLibraryModeChange: (Boolean) -> Unit,
    subscribed: Boolean?,
    onToggleSubscription: (() -> Unit)?,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    palette: ArtworkPalette,
    playColor: Color?,
    musicLabel: String,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val fill = playColor ?: palette.accent
    val onFill = if (fill.luminance() > 0.5f) Color.Black else Color.White
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrismSegmented(
                options = listOf(musicLabel, stringResource(R.string.library)),
                selected = if (libraryMode) 1 else 0,
                onSelect = { onLibraryModeChange(it == 1) },
                palette = palette,
            )
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier
                    .size(ROW_HEIGHT)
                    .alpha(if (subscribed == null) 0.4f else 1f)
                    .prismPageGlass(CircleShape)
                    .clip(CircleShape)
                    .clickable(enabled = onToggleSubscription != null) {
                        haptics.play(if (subscribed == true) Haptic.ToggleOff else Haptic.ToggleOn)
                        onToggleSubscription?.invoke()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (subscribed == true) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = stringResource(if (subscribed == true) R.string.unsubscribe else R.string.subscribe),
                    tint = if (subscribed == true) palette.accent else palette.onBackground,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(ROW_HEIGHT)
                    .clip(CircleShape)
                    .clickable {
                        haptics.play(Haptic.Resume)
                        onShuffle()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    BitChordIcons.Shuffle,
                    contentDescription = stringResource(R.string.shuffle),
                    tint = palette.accent,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier
                    .size(PLAY_SIZE)
                    .clip(CircleShape)
                    .background(fill)
                    .liquidGlassRim(CircleShape)
                    .clickable {
                        haptics.play(Haptic.Resume)
                        onPlay()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.play),
                    tint = onFill,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(palette.onBackground.copy(alpha = 0.25f)),
        )
        Spacer(Modifier.height(16.dp))
    }
}

/** Two options in a glass capsule; the chosen one in a bright pill that slides. */
@Composable
private fun PrismSegmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    palette: ArtworkPalette,
) {
    val haptics = rememberHaptics()
    val x by animateDpAsState(
        targetValue = SEGMENT_WIDTH * selected,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
        label = "prismSegment",
    )
    val pill = palette.onBackground
    val onPill = if (pill.luminance() > 0.5f) Color.Black else Color.White
    Box(
        Modifier
            .height(ROW_HEIGHT)
            .prismPageGlass(RoundedCornerShape(percent = 50))
            .padding(3.dp),
    ) {
        Box(
            Modifier
                .offset(x = x)
                .width(SEGMENT_WIDTH)
                .height(ROW_HEIGHT - 6.dp)
                .clip(CircleShape)
                .background(pill),
        )
        Row(horizontalArrangement = Arrangement.Start) {
            options.forEachIndexed { index, label ->
                Box(
                    Modifier
                        .width(SEGMENT_WIDTH)
                        .height(ROW_HEIGHT - 6.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (index != selected) {
                                haptics.play(Haptic.Select)
                                onSelect(index)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (index == selected) onPill else palette.onBackgroundVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * This artist's songs that are yours: liked on YouTube Music, or among the
 * page's songs saved to the phone. Loaded only once [active] — the switch is
 * flipped to Library — and kept for the page after that.
 */
@Composable
fun rememberPrismArtistLibrary(
    artistId: String,
    artistName: String,
    pageSongs: List<Song>,
    active: Boolean,
): UiState<List<Song>> {
    var liked by remember(artistId) { mutableStateOf<List<Song>?>(null) }
    LaunchedEffect(artistId, active) {
        if (!active || liked != null) return@LaunchedEffect
        liked = YtMusicRepository.browseSongs(YtMusicRepository.LIKED_MUSIC).getOrNull()?.songs.orEmpty()
    }
    val saved by Downloads.saved.collectAsStateWithLifecycle()
    val likedSongs = liked ?: return UiState.Loading
    val name = artistName.trim().lowercase()
    fun Song.isBy(): Boolean =
        artistId == this.artistId || (name.isNotEmpty() && artist.lowercase().contains(name))
    val mine = (likedSongs.filter { it.isBy() } + pageSongs.filter { it.videoId in saved })
        .distinctBy { it.videoId }
    return UiState.Success(mine)
}

/**
 * Prism's release header under the sleeve, as the reference lays it out: the
 * title large and bold in the cover's own colour, the credit and the details
 * line under it, all left-aligned; then save on the left and Shuffle and a
 * large Play on the right, a hairline under the lot.
 */
@Composable
fun PrismReleaseInfo(
    title: String,
    credit: String,
    meta: String,
    palette: ArtworkPalette,
    onCreditClick: (() -> Unit)?,
    saved: Boolean?,
    onToggleSaved: (() -> Unit)?,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    hasSongs: Boolean,
    /** A device folder's "save every track to Downloads". Null hides it. */
    onDownloadAll: (() -> Unit)? = null,
) {
    val haptics = rememberHaptics()
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp)
            .padding(top = 22.dp),
    ) {
        // The name and Play on one line: the words on the left, the controls
        // on the right, their foot on the same baseline.
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                if (credit.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = credit,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.onBackground,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = if (onCreditClick != null) {
                            Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onCreditClick)
                        } else {
                            Modifier
                        },
                    )
                }
                if (meta.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent.copy(alpha = 0.8f),
                        maxLines = 1,
                    )
                }
            }
            if (hasSongs) {
                Spacer(Modifier.width(12.dp))
                if (onDownloadAll != null) {
                    Box(
                        Modifier
                            .size(ROW_HEIGHT)
                            .prismPageGlass(CircleShape)
                            .clip(CircleShape)
                            .clickable {
                                haptics.play(Haptic.Tap)
                                onDownloadAll()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Download,
                            contentDescription = stringResource(R.string.download_all),
                            tint = palette.onBackground,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                if (saved != null) {
                    Box(
                        Modifier
                            .size(ROW_HEIGHT)
                            .prismPageGlass(CircleShape)
                            .clip(CircleShape)
                            .clickable {
                                haptics.play(if (saved) Haptic.ToggleOff else Haptic.ToggleOn)
                                onToggleSaved?.invoke()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (saved) BitChordIcons.Check else BitChordIcons.Plus,
                            contentDescription = stringResource(
                                if (saved) R.string.remove_from_library else R.string.add_to_library,
                            ),
                            tint = if (saved) palette.accent else palette.onBackground,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Box(
                    Modifier
                        .size(ROW_HEIGHT)
                        .clip(CircleShape)
                        .clickable {
                            haptics.play(Haptic.Resume)
                            onShuffle()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        BitChordIcons.Shuffle,
                        contentDescription = stringResource(R.string.shuffle),
                        tint = palette.accent,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                val onFill = if (palette.accent.luminance() > 0.5f) Color.Black else Color.White
                Box(
                    Modifier
                        .size(PLAY_SIZE)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .liquidGlassRim(CircleShape)
                        .clickable {
                            haptics.play(Haptic.Resume)
                            onPlay()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.play),
                        tint = onFill,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(palette.accent.copy(alpha = 0.35f)),
        )
    }
}
