package com.example.qr

import android.graphics.Bitmap
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer

/**
 * Offline ZXing-based QR decoder for CameraX YUV frames and test Bitmaps.
 * Zero network or Google Play Services dependencies.
 */
object QrBitmapDecoder {

    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true,
            )
        )
    }

    fun decodeImageProxy(image: ImageProxy): String? {
        val plane = image.planes.firstOrNull() ?: return null
        val yBuffer = plane.buffer
        val data = ByteArray(yBuffer.remaining())
        yBuffer.get(data)
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride

        // Normalize Y plane to tightly-packed width * height bytes if rowStride has padding.
        val packed = if (rowStride == image.width && pixelStride == 1) {
            data
        } else {
            val out = ByteArray(image.width * image.height)
            for (y in 0 until image.height) {
                val srcRow = y * rowStride
                for (x in 0 until image.width) {
                    val idx = srcRow + x * pixelStride
                    if (idx < data.size) out[y * image.width + x] = data[idx]
                }
            }
            out
        }

        val source = PlanarYUVLuminanceSource(
            packed,
            image.width,
            image.height,
            0,
            0,
            image.width,
            image.height,
            false,
        )
        return runCatching {
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        }.getOrNull()
    }

    fun decodeBitmap(bitmap: Bitmap): String? {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        return runCatching {
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        }.getOrNull()
    }
}
