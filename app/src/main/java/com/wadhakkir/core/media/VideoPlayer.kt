package com.wadhakkir.core.media

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.wadhakkir.core.designsystem.theme.WaTheme

/**
 * Reusable in-app video player (Media3/ExoPlayer). Plays a bundled asset by [assetPath]
 * (e.g. "videos/death_hereafter/death.mp4") — never an external site. Handles loading and
 * error states, pauses when it leaves composition, and releases the player on dispose so
 * only one video is ever active at a time.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(assetPath: String? = null, modifier: Modifier = Modifier, filePath: String? = null) {
    // A verified app-private file (downloaded post video) or a bundled asset. Never a remote URL.
    val source = filePath?.let { android.net.Uri.fromFile(java.io.File(it)).toString() } ?: "asset:///$assetPath"
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    val player = remember(source) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(source))
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    loading = state == Player.STATE_BUFFERING
                }
                override fun onPlayerError(e: PlaybackException) {
                    error = "تعذّر تشغيل الفيديو"
                    loading = false
                }
            })
            prepare()
        }
    }

    DisposableEffect(source) {
        onDispose { player.release() }
    }

    Box(modifier.fillMaxWidth().aspectRatio(16f / 9f), contentAlignment = Alignment.Center) {
        if (error == null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = true
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (loading) CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        } else {
            Text(error!!, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.error)
        }
    }
}
