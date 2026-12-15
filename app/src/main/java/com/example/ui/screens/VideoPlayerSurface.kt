package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.DeepForestGlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun AlarmVideoTextureView(
    videoPath: String,
    muted: Boolean,
    volumePercent: Int = 85,
    syncPositionProvider: (() -> Int)? = null,
    modifier: Modifier = Modifier
) {
    val currentMuted by rememberUpdatedState(muted)
    val currentVolumePercent by rememberUpdatedState(volumePercent)
    val currentSyncProvider by rememberUpdatedState(syncPositionProvider)
    val mediaPlayerHolder = remember { arrayOfNulls<MediaPlayer>(1) }

    // Update volume dynamically when slider changes in preview mode
    DisposableEffect(muted, volumePercent) {
        val vol = if (muted) 0f else (volumePercent.coerceIn(10, 100) / 100f)
        runCatching { mediaPlayerHolder[0]?.setVolume(vol, vol) }
        onDispose {}
    }

    DisposableEffect(videoPath) {
        onDispose {
            mediaPlayerHolder[0]?.let { player ->
                runCatching {
                    if (player.isPlaying) player.stop()
                    player.release()
                }
            }
            mediaPlayerHolder[0] = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            TextureView(context).apply {
                isOpaque = false
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    private var activeSurface: Surface? = null

                    override fun onSurfaceTextureAvailable(
                        surfaceTexture: SurfaceTexture,
                        width: Int,
                        height: Int
                    ) {
                        val surface = Surface(surfaceTexture)
                        activeSurface = surface
                        startPlayer(this@apply, surface, width, height)
                    }

                    override fun onSurfaceTextureSizeChanged(
                        surfaceTexture: SurfaceTexture,
                        width: Int,
                        height: Int
                    ) {
                        val mp = mediaPlayerHolder[0] ?: return
                        runCatching {
                            applyCenterCropTransform(this@apply, width, height, mp.videoWidth, mp.videoHeight)
                        }
                    }

                    override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
                        mediaPlayerHolder[0]?.let { player ->
                            runCatching {
                                if (player.isPlaying) player.stop()
                                player.release()
                            }
                        }
                        mediaPlayerHolder[0] = null
                        activeSurface?.release()
                        activeSurface = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit

                    private fun startPlayer(
                        textureView: TextureView,
                        surface: Surface,
                        viewWidth: Int,
                        viewHeight: Int
                    ) {
                        if (!File(videoPath).exists()) return
                        val player = MediaPlayer()
                        mediaPlayerHolder[0] = player
                        try {
                            player.setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_ALARM)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                    .build()
                            )
                            player.setDataSource(videoPath)
                            player.setSurface(surface)
                            player.isLooping = true
                            val vol = if (currentMuted) 0f else (currentVolumePercent.coerceIn(10, 100) / 100f)
                            player.setVolume(vol, vol)
                            player.setOnVideoSizeChangedListener { _, videoW, videoH ->
                                applyCenterCropTransform(textureView, viewWidth, viewHeight, videoW, videoH)
                            }
                            player.setOnPreparedListener { prepared ->
                                applyCenterCropTransform(
                                    textureView,
                                    textureView.width.coerceAtLeast(viewWidth),
                                    textureView.height.coerceAtLeast(viewHeight),
                                    prepared.videoWidth,
                                    prepared.videoHeight
                                )
                                val syncMs = currentSyncProvider?.invoke() ?: 0
                                if (syncMs > 0 && prepared.duration > 0) {
                                    runCatching { prepared.seekTo(syncMs % prepared.duration) }
                                }
                                prepared.start()
                            }
                            player.prepareAsync()
                        } catch (_: Exception) {
                            runCatching { player.release() }
                            mediaPlayerHolder[0] = null
                        }
                    }
                }
            }
        }
    )
}

private fun applyCenterCropTransform(
    textureView: TextureView,
    viewWidth: Int,
    viewHeight: Int,
    videoWidth: Int,
    videoHeight: Int
) {
    if (viewWidth <= 0 || viewHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) return
    val viewRatio = viewWidth.toFloat() / viewHeight.toFloat()
    val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()

    val scaleX: Float
    val scaleY: Float
    if (videoRatio > viewRatio) {
        scaleX = videoRatio / viewRatio
        scaleY = 1f
    } else {
        scaleX = 1f
        scaleY = viewRatio / videoRatio
    }

    val matrix = Matrix()
    matrix.setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f)
    textureView.setTransform(matrix)
}

@Composable
fun LocalVideoThumbnail(
    thumbnailPath: String?,
    modifier: Modifier = Modifier
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = thumbnailPath) {
        value = if (!thumbnailPath.isNullOrBlank() && File(thumbnailPath).exists()) {
            withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(thumbnailPath) }.getOrNull()
            }
        } else {
            null
        }
    }

    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                colors = listOf(DeepForestGlow, MaterialTheme.colorScheme.primaryContainer)
            )
        ),
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = "Miniatura de video",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Default.Videocam,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}
