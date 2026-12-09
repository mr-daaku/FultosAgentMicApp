package com.example.ui.qr

import android.content.Context
import android.view.ViewGroup
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.qr.QrBitmapDecoder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun CameraQrPreviewSurface(
    hasCameraPermission: Boolean,
    isConnecting: Boolean,
    torchEnabled: Boolean,
    onTorchSupported: (Boolean) -> Unit,
    onCameraBound: (Camera?) -> Unit,
    onDecodedUri: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context: Context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isPreview = LocalInspectionMode.current

    val scanConsumed = remember { AtomicBoolean(false) }
    if (!isConnecting) scanConsumed.set(false)

    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember(context, isPreview) {
        if (isPreview) null else PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(hasCameraPermission, lifecycleOwner, isPreview) {
        if (!hasCameraPermission || isPreview || previewView == null) {
            onDispose { analyzerExecutor.shutdown() }
        } else {
            val providerFuture = ProcessCameraProvider.getInstance(context)
            val mainExec = ContextCompat.getMainExecutor(context)
            providerFuture.addListener({
                runCatching {
                    val provider = providerFuture.get()
                    val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { ia ->
                            ia.setAnalyzer(analyzerExecutor) { proxy ->
                                try {
                                    if (!isConnecting && !scanConsumed.get()) {
                                        val decoded = QrBitmapDecoder.decodeImageProxy(proxy)
                                        if (!decoded.isNullOrBlank() && scanConsumed.compareAndSet(false, true)) {
                                            mainExec.execute { onDecodedUri(decoded) }
                                        }
                                    }
                                } finally {
                                    proxy.close()
                                }
                            }
                        }
                    provider.unbindAll()
                    val cam = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                    onCameraBound(cam)
                    val flash = cam.cameraInfo.hasFlashUnit()
                    onTorchSupported(flash)
                    if (flash) cam.cameraControl.enableTorch(torchEnabled)
                }
            }, mainExec)

            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) {
                    onCameraBound(null)
                    runCatching { providerFuture.get().unbindAll() }
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                onCameraBound(null)
                runCatching { providerFuture.get().unbindAll() }
                analyzerExecutor.shutdown()
            }
        }
    }

    if (hasCameraPermission && !isPreview && previewView != null) {
        AndroidView(factory = { previewView }, modifier = modifier)
    }
}
