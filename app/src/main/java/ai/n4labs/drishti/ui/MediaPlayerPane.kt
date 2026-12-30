package ai.n4labs.drishti.ui

import android.media.MediaPlayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.n4labs.drishti.engine.MediaPreview
import ai.n4labs.drishti.ui.theme.DrishtiColors
import kotlinx.coroutines.delay

/**
 * Compact studio-dark native Android audio/video preview bar (MediaPlayer + MediaMetadataRetriever).
 * Renders video storyboard frames or embedded audio cover art alongside play/pause/seek controls,
 * sitting neatly above Blood's parsed container metadata, track tables, and waveforms.
 */
@Composable
fun MediaPlayerPane(
    media: MediaPreview,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mediaKey = media.playbackUri?.toString() ?: media.playbackFilePath ?: ""
    var player by remember(mediaKey) { mutableStateOf<MediaPlayer?>(null) }
    var isPrepared by remember(mediaKey) { mutableStateOf(false) }
    var isPlaying by remember(mediaKey) { mutableStateOf(false) }
    var durationMs by remember(mediaKey) { mutableIntStateOf(media.durationMs.toInt().coerceAtLeast(0)) }
    var positionMs by remember(mediaKey) { mutableIntStateOf(0) }
    var playbackError by remember(mediaKey) { mutableStateOf<String?>(null) }

    DisposableEffect(mediaKey) {
        if (mediaKey.isEmpty()) {
            playbackError = "Metadata only"
            onDispose { }
        } else {
            val mp = MediaPlayer()
            player = mp
            runCatching {
                when {
                    media.playbackUri != null -> mp.setDataSource(context, media.playbackUri)
                    media.playbackFilePath != null -> mp.setDataSource(media.playbackFilePath)
                }
                mp.setOnPreparedListener { ready ->
                    isPrepared = true
                    val d = ready.duration
                    if (d > 0) durationMs = d
                }
                mp.setOnCompletionListener {
                    isPlaying = false
                    positionMs = durationMs
                }
                mp.setOnErrorListener { _, _, _ ->
                    isPrepared = false
                    isPlaying = false
                    playbackError = "Metadata only (codec not playable on device)"
                    true
                }
                mp.prepareAsync()
            }.onFailure {
                isPrepared = false
                playbackError = "Metadata only (codec not playable on device)"
                runCatching { mp.release() }
                player = null
            }

            onDispose {
                runCatching {
                    if (mp.isPlaying) mp.stop()
                }
                runCatching { mp.release() }
                player = null
                isPlaying = false
                isPrepared = false
            }
        }
    }

    LaunchedEffect(isPlaying, player) {
        while (isPlaying && player != null) {
            runCatching {
                val p = player ?: return@runCatching
                if (p.isPlaying) {
                    positionMs = p.currentPosition.coerceAtLeast(0)
                }
            }
            delay(180L)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(DrishtiColors.Side)
    ) {
        // Video storyboard thumbnail strip
        if (media.isVideo && media.storyboard.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(media.storyboard) { idx, bmp ->
                    val imgBmp = remember(bmp) { bmp.asImageBitmap() }
                    val stampMs = if (durationMs > 0 && media.storyboard.size > 1) {
                        ((idx + 0.5) / media.storyboard.size * durationMs).toInt()
                    } else {
                        0
                    }
                    Box(
                        modifier = Modifier
                            .height(74.dp)
                            .width(128.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, DrishtiColors.Border, RoundedCornerShape(8.dp))
                            .clickable(enabled = isPrepared && durationMs > 0) {
                                runCatching {
                                    player?.seekTo(stampMs)
                                    positionMs = stampMs
                                }
                            }
                    ) {
                        Image(
                            bitmap = imgBmp,
                            contentDescription = "Video frame ${idx + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.Black.copy(alpha = 0.72f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = formatMediaClock(stampMs),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }

        // Playback controls bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            media.coverArt?.let { cover ->
                val coverBmp = remember(cover) { cover.asImageBitmap() }
                Image(
                    bitmap = coverBmp,
                    contentDescription = "Embedded cover art",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, DrishtiColors.Border, RoundedCornerShape(8.dp))
                )
                Spacer(Modifier.width(10.dp))
            }

            // Play / Pause circle button
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (isPrepared) DrishtiColors.Accent else DrishtiColors.Hover)
                    .clickable(enabled = isPrepared) {
                        val mp = player ?: return@clickable
                        runCatching {
                            if (isPlaying) {
                                mp.pause()
                                isPlaying = false
                            } else {
                                if (durationMs > 0 && positionMs >= durationMs - 100) {
                                    mp.seekTo(0)
                                    positionMs = 0
                                }
                                mp.start()
                                isPlaying = true
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isPlaying) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .height(13.dp)
                                .clip(RoundedCornerShape(1.dp))
                                .background(Color.White)
                        )
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .height(13.dp)
                                .clip(RoundedCornerShape(1.dp))
                                .background(Color.White)
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        tint = if (isPrepared) Color.White else DrishtiColors.Muted,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                if (playbackError != null) {
                    Text(
                        text = playbackError!!,
                        color = DrishtiColors.Muted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                } else {
                    val maxSlider = durationMs.coerceAtLeast(1).toFloat()
                    Slider(
                        value = positionMs.coerceIn(0, durationMs.coerceAtLeast(1)).toFloat(),
                        onValueChange = { next ->
                            positionMs = next.toInt()
                            runCatching { player?.seekTo(next.toInt()) }
                        },
                        valueRange = 0f..maxSlider,
                        enabled = isPrepared && durationMs > 0,
                        colors = SliderDefaults.colors(
                            thumbColor = DrishtiColors.Accent,
                            activeTrackColor = DrishtiColors.Accent,
                            inactiveTrackColor = DrishtiColors.Border
                        ),
                        modifier = Modifier.height(26.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatMediaClock(positionMs),
                            color = DrishtiColors.Text,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = if (media.isVideo) {
                                "Audio track · ${formatMediaClock(durationMs)}"
                            } else {
                                formatMediaClock(durationMs)
                            },
                            color = DrishtiColors.Muted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = DrishtiColors.Border)
    }
}

private fun formatMediaClock(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val mins = totalSec / 60
    val secs = totalSec % 60
    val secStr = if (secs < 10) "0$secs" else "$secs"
    return "$mins:$secStr"
}
