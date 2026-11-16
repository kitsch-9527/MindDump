package com.minddump.core.data.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import java.io.File

/**
 * HEIC/HEIF 入库前转 JPEG。
 *
 * 系统照片选择器可能返回 HEIC（三星/部分 Pixel 默认格式），而 Android WebView（Chromium）
 * 不能直接渲染 HEIC，SPA 内联 `![](/media/x.heic)` 会显示破图。统一在附件入库时转码为 JPEG：
 * - 最长边限制 [MAX_DIMENSION]（相册原图通常 12MP+，控制内存与体积）；
 * - 按 EXIF orientation 纠正方向；
 * - 质量 [JPEG_QUALITY]。
 *
 * 平台解码器不可用（API < 28 或设备无 HEIF 解码）时返回 false，由调用方报错，不落坏文件。
 */
internal object ImageNormalizer {
    private const val MAX_DIMENSION = 4096
    private const val JPEG_QUALITY = 90

    fun normalizeToJpeg(source: File, target: File): Boolean {
        // BitmapFactory 的 HEIF 解码从 Android 9（API 28）起可用
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

        var sampleSize = 1
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxDim / sampleSize > MAX_DIMENSION) sampleSize *= 2

        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        var bitmap = BitmapFactory.decodeFile(source.absolutePath, options) ?: return false
        bitmap = applyExifOrientation(bitmap, source)
        return try {
            target.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, file: File): Bitmap {
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }

        val rotated = runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrNull() ?: return bitmap
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }
}
