package app.sniff.seeker.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview as ComposePreview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.sniff.seeker.R
import app.sniff.seeker.check.AddressFinder
import app.sniff.seeker.check.QrDecoder
import app.sniff.seeker.ui.theme.Biscuit
import app.sniff.seeker.ui.theme.SniffTheme
import java.util.concurrent.Executors

/**
 * Scans a QR code with the back camera and hands back the token address inside it.
 * Asks for the camera only when this screen opens, and explains itself if the answer is no.
 */
@Composable
fun ScanScreen(
    onFound: (String) -> Unit,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    fun hasCamera() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    var granted by remember { mutableStateOf(hasCamera()) }
    var asked by rememberSaveable { mutableStateOf(false) }
    var refused by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        refused = !ok
    }
    LaunchedEffect(Unit) {
        if (!granted && !asked) {
            asked = true
            launcher.launch(Manifest.permission.CAMERA)
        }
    }
    // The user may come back from the phone's settings having switched the camera on.
    LifecycleResumeEffect(Unit) {
        granted = hasCamera()
        onPauseOrDispose { }
    }

    ScanLayout(
        granted = granted,
        refused = refused,
        onFound = onFound,
        onBack = onBack,
        onAllow = { launcher.launch(Manifest.permission.CAMERA) },
        onOpenSettings = onOpenSettings,
        modifier = modifier,
    )
}

@Composable
private fun ScanLayout(
    granted: Boolean,
    refused: Boolean,
    onFound: (String) -> Unit,
    onBack: () -> Unit,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Biscuit.colors
    var hint by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PillButton("Back", onClick = onBack)
            }
            Text(
                "Scan a QR code",
                style = MaterialTheme.typography.displaySmall,
                color = colors.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )

            if (granted) {
                Text(
                    "Point the camera at a QR code with a Solana token address.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                )
                val shape = RoundedCornerShape(24.dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(shape)
                        .background(colors.surface2)
                        .border(2.dp, colors.outline, shape),
                ) {
                    CameraPreview(
                        onText = { text ->
                            if (!done) {
                                val address = AddressFinder.find(text)
                                if (address != null) {
                                    done = true
                                    onFound(address)
                                } else {
                                    hint = "That QR code has no token address in it. Try another one."
                                }
                            }
                        },
                        onError = { hint = "Sniff couldn't start the camera. Paste the address instead." },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                hint?.let {
                    StickerCard(fill = colors.carefulSoft) {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.text)
                    }
                }
                Text(
                    "The picture stays on your phone. Sniff only reads the code.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                )
            } else {
                Image(
                    painter = painterResource(R.drawable.sniff_tilt),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height(160.dp),
                )
                StickerCard {
                    Text(
                        "Sniff needs the camera to scan",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.text,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "The camera is only used to read QR codes while this screen is open. " +
                            "No picture is saved or sent anywhere.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.text,
                    )
                    if (refused) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "If nothing happens when you tap Allow camera, turn the camera on for Sniff in your phone's settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                }
                BiscuitButton("Allow camera", onClick = onAllow)
                if (refused) BiscuitButton("Open settings", onClick = onOpenSettings, primary = false)
                BiscuitButton("Paste an address instead", onClick = onBack, primary = false)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun CameraPreview(onText: (String) -> Unit, onError: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val currentOnText by rememberUpdatedState(onText)
    val currentOnError by rememberUpdatedState(onError)
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(owner) {
        val main = ContextCompat.getMainExecutor(context)
        val worker = Executors.newSingleThreadExecutor()
        val decoder = QrDecoder()
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            try {
                val camera = future.get()
                provider = camera
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(worker) { image ->
                    val text = image.use { readQr(it, decoder) }
                    if (text != null) main.execute { currentOnText(text) }
                }
                camera.unbindAll()
                camera.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            } catch (e: Exception) {
                currentOnError()
            }
        }, main)
        onDispose {
            provider?.unbindAll()
            worker.shutdown()
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}

/** Copies the frame's brightness plane into a tight array and looks for a QR code in it. */
private fun readQr(image: ImageProxy, decoder: QrDecoder): String? {
    val plane = image.planes.firstOrNull() ?: return null
    val width = image.width
    val height = image.height
    val buffer = plane.buffer
    val luma = ByteArray(width * height)
    val rowStride = plane.rowStride
    val pixelStride = plane.pixelStride
    if (pixelStride != 1) return null
    for (row in 0 until height) {
        val start = row * rowStride
        if (start + width > buffer.limit()) return null
        buffer.position(start)
        buffer.get(luma, row * width, width)
    }
    return decoder.decode(luma, width, height)
}

@ComposePreview(name = "Scan, camera refused")
@Composable
private fun ScanRefusedPreview() = SniffTheme(darkTheme = false) {
    ScanLayout(granted = false, refused = true, onFound = {}, onBack = {}, onAllow = {}, onOpenSettings = {})
}
