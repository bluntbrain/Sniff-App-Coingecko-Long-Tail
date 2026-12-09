package app.sniff.seeker.ui

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.sniff.seeker.feel.MascotAssets
import app.sniff.seeker.feel.MascotShow
import app.sniff.seeker.feel.MascotState
import app.sniff.seeker.feel.bounceIn
import app.sniff.seeker.feel.breathing
import app.sniff.seeker.feel.motionAllowed
import app.sniff.seeker.ui.theme.Biscuit

/**
 * The mascot for a mood: a short silent looping video in a rounded card, with a still
 * poster under it while it loads. If the mood has no video yet, or the phone has
 * animations removed, the poster is shown. If it has no poster either, [fallback]
 * (the older still picture) is shown, breathing gently.
 */
@Composable
fun MascotLoop(
    state: MascotState,
    @DrawableRes fallback: Int,
    modifier: Modifier = Modifier,
    height: Dp = 232.dp,
) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val loopId = remember(state, dark) { find(context, MascotAssets.loopNames(state, dark), "raw") }
    val posterId = remember(state, dark) { find(context, MascotAssets.posterNames(state, dark), "drawable") }
    val show = MascotAssets.show(hasLoop = loopId != 0, hasPoster = posterId != 0, motionAllowed = motionAllowed())

    if (show == MascotShow.FALLBACK) {
        Image(
            painter = painterResource(fallback),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier
                .height(height - 42.dp)
                .bounceIn()
                .breathing(),
        )
        return
    }

    val colors = Biscuit.colors
    val shape = RoundedCornerShape(28.dp)
    // The art is 9:16 with empty space above and below. A 3:4 window keeps the whole puppy.
    Box(
        modifier
            .height(height)
            .aspectRatio(3f / 4f)
            .clip(shape)
            .background(colors.surface)
            .border(2.dp, colors.outline, shape),
    ) {
        if (posterId != 0) {
            Image(
                painter = painterResource(posterId),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (show == MascotShow.VIDEO) {
            key(loopId) { LoopVideo(loopId, Modifier.fillMaxSize()) }
        }
    }
}

/** The first name that exists as a resource, or 0. */
private fun find(context: Context, names: List<String>, type: String): Int =
    names.firstNotNullOfOrNull { name ->
        context.resources.getIdentifier(name, type, context.packageName).takeIf { it != 0 }
    } ?: 0

/** Plays a raw video on a loop: muted, no controls, centre-cropped. Hides itself if it cannot play. */
@Composable
private fun LoopVideo(rawId: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    var failed by remember { mutableStateOf(false) }
    if (failed) return
    val player = remember { LoopPlayer(context, rawId, onFail = { failed = true }) }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    LifecycleResumeEffect(player) {
        player.setPlaying(true)
        onPauseOrDispose { player.setPlaying(false) }
    }
    AndroidView(
        factory = { viewContext ->
            TextureView(viewContext).apply {
                // Invisible until the first frame is drawn, so the poster shows through.
                alpha = 0f
                surfaceTextureListener = player.listenerFor(this)
            }
        },
        modifier = modifier,
    )
}

private class LoopPlayer(
    private val context: Context,
    private val rawId: Int,
    private val onFail: () -> Unit,
) {
    private var media: MediaPlayer? = null
    private var surface: Surface? = null
    private var prepared = false
    private var playing = true

    fun listenerFor(view: TextureView) = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) = open(view, texture)

        override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = crop(view)

        override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
            release()
            return true
        }

        override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
    }

    private fun open(view: TextureView, texture: SurfaceTexture) {
        try {
            val player = MediaPlayer()
            media = player
            context.resources.openRawResourceFd(rawId).use { file ->
                player.setDataSource(file.fileDescriptor, file.startOffset, file.length)
            }
            surface = Surface(texture).also(player::setSurface)
            player.isLooping = true
            player.setVolume(0f, 0f)
            player.setOnPreparedListener {
                prepared = true
                crop(view)
                if (playing) it.start()
            }
            player.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) view.alpha = 1f
                false
            }
            player.setOnErrorListener { _, _, _ ->
                fail()
                true
            }
            player.prepareAsync()
        } catch (e: Exception) {
            fail()
        }
    }

    /** Scales the picture so it fills the view and the overflow is cut off evenly. */
    private fun crop(view: TextureView) {
        val player = media ?: return
        if (!prepared) return
        val videoW = player.videoWidth.toFloat()
        val videoH = player.videoHeight.toFloat()
        val viewW = view.width.toFloat()
        val viewH = view.height.toFloat()
        if (videoW <= 0 || videoH <= 0 || viewW <= 0 || viewH <= 0) return
        val scale = maxOf(viewW / videoW, viewH / videoH)
        view.setTransform(
            Matrix().apply { setScale(videoW * scale / viewW, videoH * scale / viewH, viewW / 2, viewH / 2) },
        )
    }

    fun setPlaying(on: Boolean) {
        playing = on
        val player = media ?: return
        if (!prepared) return
        try {
            if (on && !player.isPlaying) player.start()
            if (!on && player.isPlaying) player.pause()
        } catch (e: IllegalStateException) {
            fail()
        }
    }

    private fun fail() {
        release()
        onFail()
    }

    fun release() {
        prepared = false
        try {
            media?.release()
        } catch (e: Exception) {
            // Already gone.
        }
        media = null
        surface?.release()
        surface = null
    }
}
