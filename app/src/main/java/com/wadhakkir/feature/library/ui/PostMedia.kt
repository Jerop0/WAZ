package com.wadhakkir.feature.library.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.theme.FieldShape
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.content.data.ContentAttachmentEntity
import com.wadhakkir.feature.content.data.ContentMediaEntity
import com.wadhakkir.feature.content.data.MediaState
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** A cached attachment file, or null when it is not on the device (yet). */
fun localFileOf(media: ContentMediaEntity?): String? =
    media?.takeIf { it.state == MediaState.DOWNLOADED }?.localPath?.takeIf { File(it).isFile }

/** "3:07" style duration, Arabic digits. */
fun formatDuration(totalSec: Long): String {
    val s = totalSec.coerceAtLeast(0)
    return WaDates.formatNumber(s / 60) + ":" + WaDates.formatNumber(s % 60).padStart(2, '٠')
}

/**
 * An app-private image file, decoded off the main thread and down-sampled to [maxPx] (the feed never
 * holds full-resolution originals). Shows an honest placeholder when the file is not cached.
 */
@Composable
fun LocalImage(
    path: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    maxPx: Int = 1080,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val bitmap by produceState<ImageBitmap?>(null, path, maxPx) {
        value = if (path == null) null else withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= maxPx || bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }.getOrNull()
        }
    }
    val b = bitmap
    if (b != null) {
        Image(b, contentDescription = contentDescription, contentScale = contentScale, modifier = modifier)
    } else {
        Box(modifier.background(WaTheme.colors.soft), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Image, contentDescription = contentDescription, tint = WaTheme.colors.textSecondary)
        }
    }
}

/** Every attachment of a post, in its order: images (tap for a full view) and audio players. */
@Composable
fun PostAttachments(
    attachments: List<Pair<ContentAttachmentEntity, ContentMediaEntity?>>,
    onDownload: (String) -> Unit,
) {
    var viewer by remember { mutableStateOf<Pair<String, String?>?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards)) {
        attachments.forEach { (a, media) ->
            val file = localFileOf(media)
            when (a.kind) {
                "IMAGE" -> Column {
                    if (file != null) {
                        LocalImage(
                            file, a.altText,
                            Modifier.fillMaxWidth().heightIn(max = 360.dp).clip(FieldShape)
                                .clickable { viewer = file to a.altText },
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        MissingMedia("الصورة غير محفوظة على الجهاز بعد.", media, onDownload)
                    }
                    a.caption?.let { Text(WaDates.textDigits(it), style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary) }
                }
                "AUDIO" -> AudioAttachment(a, media, file, onDownload)
            }
        }
    }
    viewer?.let { (path, alt) ->
        Dialog(onDismissRequest = { viewer = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim)) {
                LocalImage(path, alt, Modifier.fillMaxSize(), maxPx = 2400, contentScale = ContentScale.Fit)
                IconButton(onClick = { viewer = null }, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = "إغلاق", tint = WaTheme.colors.onScrim)
                }
            }
        }
    }
}

@Composable
private fun MissingMedia(message: String, media: ContentMediaEntity?, onDownload: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
        Text(
            when (media?.state) {
                MediaState.DOWNLOADING -> "جارٍ التنزيل…"
                MediaState.FAILED -> "تعذّر التنزيل. تحقّق من الاتصال وحاول مرة أخرى."
                else -> "$message يتطلب اتصالًا بالإنترنت."
            },
            style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
        )
        if (media != null && media.state != MediaState.DOWNLOADING) {
            WaPrimaryButton(text = "تنزيل الآن", onClick = { onDownload(media.mediaId) })
        }
    }
}

/** Only one attachment plays at a time; starting one pauses the previous. */
private object ActiveAudio {
    var player: Player? = null
}

/**
 * Audio attachment. Plays only the verified local file (like the video player, never a remote URL),
 * never autoplays, takes audio focus (pauses on calls and when headphones are unplugged), and is
 * released when it leaves the screen. The transcript keeps the content readable without sound.
 */
@Composable
private fun AudioAttachment(a: ContentAttachmentEntity, media: ContentMediaEntity?, file: String?, onDownload: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Headphones, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                "  " + (a.caption ?: "مقطع صوتي") + (a.durationSec?.let { " · " + formatDuration(it.toLong()) } ?: ""),
                style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary,
            )
        }
        if (file != null) AudioControls(file) else MissingMedia("المقطع الصوتي غير محفوظ على الجهاز بعد.", media, onDownload)
        a.transcript?.let { t ->
            var open by remember { mutableStateOf(false) }
            TextButton(onClick = { open = !open }) { Text(if (open) "إخفاء النص المكتوب" else "عرض النص المكتوب") }
            if (open) Text(t, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary)
        }
    }
}

@Composable
private fun AudioControls(file: String) {
    val context = LocalContext.current
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    val player = remember(file) {
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
                /* handleAudioFocus = */ true,
            )
            setHandleAudioBecomingNoisy(true)
            setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(File(file))))
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_READY) duration = this@apply.duration.coerceAtLeast(0)
                    if (state == Player.STATE_ENDED) { pause(); seekTo(0) }
                }
            })
            prepare()
        }
    }
    DisposableEffect(player) {
        onDispose {
            if (ActiveAudio.player === player) ActiveAudio.player = null
            player.release()
        }
    }
    LaunchedEffect(player, playing) {
        while (playing) {
            position = player.currentPosition
            delay(500)
        }
        position = player.currentPosition
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {
            if (player.isPlaying) player.pause() else {
                ActiveAudio.player?.takeIf { it !== player }?.pause()
                ActiveAudio.player = player
                player.play()
            }
        }) {
            Icon(if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, contentDescription = if (playing) "إيقاف مؤقت" else "تشغيل")
        }
        val total = duration.coerceAtLeast(1L)
        Slider(
            value = dragging ?: (position.toFloat() / total).coerceIn(0f, 1f),
            onValueChange = { dragging = it },
            onValueChangeFinished = { dragging?.let { player.seekTo((it * total).toLong()) }; dragging = null },
            modifier = Modifier.weight(1f),
        )
    }
    Text(
        formatDuration(position / 1000) + " / " + formatDuration(duration / 1000),
        style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
    )
}
