package com.mohsinmomin440.auraauth.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.mohsinmomin440.auraauth.security.SecurityManager
import com.mohsinmomin440.auraauth.ui.glass.GlassAlertDialog
import com.mohsinmomin440.auraauth.ui.glass.GlassColors
import com.mohsinmomin440.auraauth.ui.glass.GlassIconButton
import com.mohsinmomin440.auraauth.ui.theme.LocalGlassPalette
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

/**
 * Full-screen QR scanner: CameraX preview + on-device ML Kit barcode detection
 * (bundled model — works with zero network). Apple-style framing: dark scrim with a
 * cutout, corner brackets and an animated laser line.
 *
 * SECURITY: only `otpauth://totp/...` payloads are forwarded; anything else is ignored.
 */
@Composable
fun ScannerScreen(
    onClose: () -> Unit,
    onScanned: (String) -> Unit,
) {
    val context = LocalContext.current
    val palette = LocalGlassPalette.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }
    var showPermissionDialog by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var handled by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (!granted) permissionDeniedOnce = true
        showPermissionDialog = !granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF05060B))) {
        if (hasPermission) {
            CameraPreviewWithAnalysis(
                lifecycleOwner = lifecycleOwner,
                torchOn = torchOn,
                onOtpAuthUri = { uri ->
                    if (!handled) {
                        handled = true
                        SecurityManager.haptic(context)
                        onScanned(uri)
                    }
                },
            )
        }

        // ---- Overlay: scrim with cutout, brackets, laser ----
        ScannerOverlay(modifier = Modifier.fillMaxSize())

        // ---- Top bar ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.weight(1f))
            if (hasPermission) {
                GlassIconButton(onClick = { torchOn = !torchOn }) {
                    Icon(
                        imageVector = if (torchOn) Icons.Filled.FlashOff else Icons.Filled.FlashOn,
                        contentDescription = "Torch",
                        tint = if (torchOn) palette.accentSoft else Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        // ---- Caption ----
        Text(
            text = "Align the QR code within the frame",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 84.dp),
        )

        if (!hasPermission) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Filled.PhotoCamera,
                    contentDescription = null,
                    tint = palette.accentSoft,
                    modifier = Modifier.size(56.dp),
                )
                Spacer(Modifier.height(18.dp))
                Text("Camera Access Needed", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Opra scans setup QR codes with the camera. No photos are stored and nothing leaves the device.",
                    color = GlassColors.secondaryText,
                    fontSize = 14.sp,
                )
            }
        }
    }

    if (showPermissionDialog && permissionDeniedOnce) {
        GlassAlertDialog(
            title = "Camera Permission",
            message = "Scanning QR codes requires the camera. You can also enter the setup key manually.",
            confirmLabel = "Open Settings",
            dismissLabel = "Enter Manually",
            onConfirm = {
                showPermissionDialog = false
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                )
                context.startActivity(intent)
                onClose()
            },
            onDismiss = {
                showPermissionDialog = false
                onClose()
            },
        )
    }
}

// ---------------------------------------------------------------------------
// Camera + analysis
// ---------------------------------------------------------------------------

@Composable
private fun CameraPreviewWithAnalysis(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    torchOn: Boolean,
    onOtpAuthUri: (String) -> Unit,
) {
    val context = LocalContext.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    var cameraControl by remember { mutableStateOf<CameraControl?>(null) }
    var boundProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    // Bind once per composition lifetime; unbind on dispose.
    DisposableEffect(Unit) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                provider.unbindAll()

                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                val scanner = BarcodeScanning.getClient(
                    BarcodeScannerOptions.Builder()
                        .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                        .build()
                )

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                analysis.setAnalyzer(executor) { proxy: ImageProxy ->
                    val mediaImage = proxy.image
                    if (mediaImage == null) {
                        proxy.close()
                        return@setAnalyzer
                    }
                    val input = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
                    scanner.process(input)
                        .addOnSuccessListener { barcodes ->
                            val uri = barcodes.firstOrNull { it.rawValue != null }?.rawValue
                            if (uri != null && uri.startsWith("otpauth://totp", ignoreCase = true)) {
                                onOtpAuthUri(uri)
                            }
                        }
                        .addOnCompleteListener { proxy.close() }
                }

                val camera = provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                )
                cameraControl = camera.cameraControl
                boundProvider = provider
            } catch (t: Throwable) {
                // Camera can fail if another app holds it; the UI stays usable.
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            try {
                boundProvider?.unbindAll()
            } catch (t: Throwable) {
                // ignore
            }
            executor.shutdown()
        }
    }

    LaunchedEffect(torchOn, cameraControl) {
        cameraControl?.enableTorch(torchOn)
    }

    AndroidView(
        factory = { previewView },
        modifier = Modifier.fillMaxSize(),
    )
}

// ---------------------------------------------------------------------------
// Overlay: dark scrim with rounded cutout + brackets + laser line
// ---------------------------------------------------------------------------

@Composable
private fun ScannerOverlay(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "laser")
    val laserProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "laserProgress",
    )

    Box(modifier = modifier.drawBehind {
        // Cutout: centered square, 66% of the smaller dimension.
        val side = minOf(size.width, size.height) * 0.66f
        val left = (size.width - side) / 2f
        val top = (size.height - side) / 2f - size.height * 0.06f
        val radius = side * 0.085f

        val cutout = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(left, top, left + side, top + side),
                    cornerRadius = CornerRadius(radius, radius),
                )
            )
        }
        val full = Path().apply { addRect(Rect(0f, 0f, size.width, size.height)) }
        val scrim = Path().apply { op(full, cutout, PathOperation.Difference) }

        drawPath(path = scrim, color = Color.Black.copy(alpha = 0.62f))

        // Corner brackets.
        clipPath(cutout) {
            val bracket = side * 0.11f
            val stroke = 5.dp.toPx()
            val bracketBrush = Brush.linearGradient(listOf(Color.White, Color.White.copy(alpha = 0.85f)))
            // Top-left
            drawPath(
                path = Path().apply {
                    moveTo(left, top + bracket)
                    lineTo(left, top + radius)
                    quadraticBezierTo(left, top, left + radius, top)
                    lineTo(left + bracket, top)
                },
                brush = bracketBrush,
                style = Stroke(stroke),
            )
            // Top-right
            drawPath(
                path = Path().apply {
                    moveTo(left + side - bracket, top)
                    lineTo(left + side - radius, top)
                    quadraticBezierTo(left + side, top, left + side, top + radius)
                    lineTo(left + side, top + bracket)
                },
                brush = bracketBrush,
                style = Stroke(stroke),
            )
            // Bottom-left
            drawPath(
                path = Path().apply {
                    moveTo(left, top + side - bracket)
                    lineTo(left, top + side - radius)
                    quadraticBezierTo(left, top + side, left + radius, top + side)
                    lineTo(left + bracket, top + side)
                },
                brush = bracketBrush,
                style = Stroke(stroke),
            )
            // Bottom-right
            drawPath(
                path = Path().apply {
                    moveTo(left + side - bracket, top + side)
                    lineTo(left + side - radius, top + side)
                    quadraticBezierTo(left + side, top + side, left + side, top + side - radius)
                    lineTo(left + side, top + side - bracket)
                },
                brush = bracketBrush,
                style = Stroke(stroke),
            )
        }

        // Laser line sweeping inside the cutout.
        val laserY = top + side * (0.10f + 0.80f * laserProgress)
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0xFF64D2FF).copy(alpha = 0.9f),
                    Color(0xFF7C5CFF).copy(alpha = 0.9f),
                    Color.Transparent,
                ),
                startX = left,
                endX = left + side,
            ),
            topLeft = Offset(left + side * 0.08f, laserY),
            size = Size(side * 0.84f, 2.5.dp.toPx()),
        )
    })
}
