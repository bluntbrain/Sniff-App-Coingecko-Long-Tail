package app.sniff.seeker.ui

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import app.sniff.seeker.feel.Motion
import app.sniff.seeker.feel.bounceIn
import app.sniff.seeker.feel.breathing
import app.sniff.seeker.feel.motionAllowed
import app.sniff.seeker.ui.theme.Biscuit
import kotlinx.coroutines.delay

/**
 * The mascot for a mood: a silent loop or a single reaction, with a still poster under it
 * while it loads. The art has the app's background colour painted into it, so it is
 * drawn straight onto the screen with no card, border or backing colour, and its edges
 * are faded into the background so no rectangle shows. If the phone has animations
 * removed, the poster is shown. If a mood has no poster either, [fallback] (the older
 * still picture) is shown, breathing gently.
 */
@Composable
fun MascotLoop(
    state: MascotState,
    @DrawableRes fallback: Int,
    modifier: Modifier = Modifier,
    height: Dp = 232.dp,
    onStarted: () -> Unit = {},
    onFinished: () -> Unit = {},
) {
    val context = LocalContext.current
    val dark = Biscuit.colors.isDark
    var finished by remember(state) { mutableStateOf(false) }
    val loopId = remember(state, dark) { find(context, MascotAssets.loopNames(state, dark), "raw") }
    val canPlay = motionAllowed() && loopId != 0
    val animate = canPlay && !finished
    // Hold the opening pose during decoder startup. The settled verdict would give away the reaction.
    val pose = when {
        // The tap posters show the peak gesture for reduced motion. Videos start and end seated.
        state.tapDescription != null && canPlay -> MascotState.IDLE
        !animate || !state.playOnce -> state
        state == MascotState.SIGNED -> MascotState.CONNECTED
        else -> MascotState.IDLE
    }
    val posterId = remember(pose, dark) { find(context, MascotAssets.posterNames(pose, dark), "drawable") }
    val show = MascotAssets.show(hasLoop = loopId != 0, hasPoster = posterId != 0, motionAllowed = animate)
    if (state.playOnce && !animate) {
        LaunchedEffect(state) {
            if (state.tapDescription != null && !canPlay) delay(1_000L)
            onFinished()
        }
    }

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

    val bg = Biscuit.colors.bg
    // The 3:4 reactions fill the window. Older 9:16 loops have empty space above and below.
    Box(
        modifier
            .height(height)
            .aspectRatio(MascotAssets.WINDOW_ASPECT)
            // The TextureView's center-crop transform can draw past its measured bounds.
            // Clip the whole window so the video cannot cover controls above or below it.
            .clipToBounds()
            .drawWithContent {
                drawContent()
                // Melt the four edges into the screen, in case a phone shows the video's
                // background a shade off the real colour.
                val fade = EDGE_FADE.toPx()
                val clear = bg.copy(alpha = 0f)
                drawRect(Brush.horizontalGradient(listOf(bg, clear), startX = 0f, endX = fade), size = Size(fade, size.height))
                drawRect(
                    Brush.horizontalGradient(listOf(clear, bg), startX = size.width - fade, endX = size.width),
                    topLeft = Offset(size.width - fade, 0f),
                    size = Size(fade, size.height),
                )
                drawRect(Brush.verticalGradient(listOf(bg, clear), startY = 0f, endY = fade), size = Size(size.width, fade))
                drawRect(
                    Brush.verticalGradient(listOf(clear, bg), startY = size.height - fade, endY = size.height),
                    topLeft = Offset(0f, size.height - fade),
                    size = Size(size.width, fade),
                )
            },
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
            key(loopId) {
                LoopVideo(
                    rawId = loopId,
                    looping = !state.playOnce,
                    onStarted = onStarted,
                    onFinished = { finished = true },
                )
            }
        }
    }
}

private val EDGE_FADE = 14.dp

/** The first name that exists as a resource, or 0. */
private fun find(context: Context, names: List<String>, type: String): Int =
    names.firstNotNullOfOrNull { name ->
        context.resources.getIdentifier(name, type, context.packageName).takeIf { it != 0 }
    } ?: 0

/** Muted, no controls, centre-cropped. Returns to the poster on completion or decoder failure. */
@Composable
private fun LoopVideo(rawId: Int, looping: Boolean, onStarted: () -> Unit, onFinished: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val started by rememberUpdatedState(onStarted)
    val finished by rememberUpdatedState(onFinished)
    val player = remember { LoopPlayer(context, rawId, looping, { started() }, { finished() }) }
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
        modifier = Modifier.fillMaxSize(),
    )
}

private class LoopPlayer(
    private val context: Context,
    private val rawId: Int,
    private val looping: Boolean,
    private val onStarted: () -> Unit,
    private val onFinished: () -> Unit,
) {
    private var media: MediaPlayer? = null
    private var surface: Surface? = null
    private var prepared = false
    private var playing = true

    fun listenerFor(view: TextureView) = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) = open(view, texture)

        override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = crop(view)

        override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
            view.animate().cancel()
            view.alpha = 0f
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
            player.isLooping = looping
            player.setVolume(0f, 0f)
            player.setOnPreparedListener {
                prepared = true
                crop(view)
                if (playing) it.start()
            }
            player.setOnInfoListener { source, what, _ ->
                if (source === media && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    view.animate().alpha(1f).setDuration(Motion.LOOP_FADE_MS).start()
                    onStarted()
                }
                false
            }
            player.setOnCompletionListener {
                if (it === media && !looping) {
                    prepared = false
                    onFinished()
                }
            }
            player.setOnErrorListener { source, _, _ ->
                if (source === media) fail()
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
        onFinished()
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
