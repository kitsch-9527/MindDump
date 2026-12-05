package com.minddump.service.overlay.sidebar

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.hardware.HardwareBuffer
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * 截图网关（27 号 §4.1 / Q17）：包装 `AccessibilityService.takeScreenshot()`（API 30+）。
 * 调用约定：调用方已先经 [ScreenshotConcealMachine] 隐藏面板+把手，本网关只管截屏与产物落盘。
 *
 * Outcome 映射（收窄为四态，调用方 toast）：
 * - [Outcome.Captured]：PNG 已写 cacheDir 临时文件（stage 成功后由 AttachmentStore 接管，
 *   失败/取消路径由调用方统一清理临时文件）；
 * - [Outcome.UnsupportedVersion]：Android < 11；
 * - [Outcome.NoService]：service 引用不可用（无障碍未连接）；
 * - [Outcome.Failed]：takeScreenshot 抛错/onFailure 回调/HardwareBuffer→PNG 转换失败
 *   （FLAG_SECURE 银行类画面在同一错误通道，Q17「当前画面不可截取」）。
 *
 * 诊断：每一步带 [TAG] 日志（真机排障用，27 号 P1 验收项）。
 */
class ScreenshotCaptureGateway(
    private val service: AccessibilityService?,
    private val outputDir: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val fileNameProvider: () -> String = {
        "sidebar-shot-${System.currentTimeMillis()}.png"
    },
) {
    sealed interface Outcome {
        data class Captured(
            val file: File,
            val width: Int,
            val height: Int,
            val sizeBytes: Long,
        ) : Outcome

        data object UnsupportedVersion : Outcome
        data object NoService : Outcome
        data object Failed : Outcome
    }

    suspend fun capture(): Outcome = withContext(ioDispatcher) {
        if (service == null) {
            Log.w(TAG, "capture: service==null (accessibility not connected)")
            return@withContext Outcome.NoService
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Log.w(TAG, "capture: sdk=${Build.VERSION.SDK_INT} < R")
            return@withContext Outcome.UnsupportedVersion
        }
        val svc = service

        // 回调只 settle 数据，PNG 转换留在 IO 线程（1080p 压缩不应占主线程）。
        data class Shot(val buffer: HardwareBuffer, val colorSpace: ColorSpace?)
        val shot = suspendCancellableCoroutine { cont ->
            val settled = AtomicBoolean(false)
            fun settle(value: Shot?) {
                if (settled.compareAndSet(false, true)) cont.resume(value)
            }
            try {
                svc.takeScreenshot(
                    android.view.Display.DEFAULT_DISPLAY,
                    svc.mainExecutor,
                    object : AccessibilityService.TakeScreenshotCallback {
                        override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                            val buffer = screenshot.hardwareBuffer
                            if (buffer == null) {
                                Log.w(TAG, "takeScreenshot onSuccess with null buffer")
                                settle(null)
                            } else {
                                settle(Shot(buffer, screenshot.colorSpace))
                            }
                        }

                        override fun onFailure(errorCode: Int) {
                            Log.w(TAG, "takeScreenshot onFailure errorCode=$errorCode")
                            settle(null)
                        }
                    },
                )
                Log.i(TAG, "takeScreenshot requested")
            } catch (t: Throwable) {
                Log.e(TAG, "takeScreenshot threw", t)
                settle(null)
            }
        }

        val buffer = shot?.buffer ?: return@withContext Outcome.Failed
        val outcome = toPngOutcome(buffer, shot.colorSpace)
        Log.i(TAG, "capture outcome=$outcome")
        outcome
    }

    /** HardwareBuffer → PNG 落盘。wrapHardwareBuffer 得到的是**硬件位图**——软件 Canvas 画它
     *  会抛 "Software rendering doesn't support hardware bitmaps"（真机 27 号 P1 实测），
     *  必须经 Bitmap.copy 落成软件位图再压缩。 */
    private fun toPngOutcome(buffer: HardwareBuffer, colorSpace: ColorSpace?): Outcome {
        var software: Bitmap? = null
        try {
            val hardware = Bitmap.wrapHardwareBuffer(buffer, colorSpace)
            if (hardware == null) {
                Log.w(TAG, "wrapHardwareBuffer null w=${buffer.width} h=${buffer.height} fmt=${buffer.format}")
                return Outcome.Failed
            }
            software = hardware.copy(Bitmap.Config.ARGB_8888, false)
            if (software == null) {
                Log.w(TAG, "hardware bitmap copy failed w=${buffer.width} h=${buffer.height}")
                return Outcome.Failed
            }
            val file = File(outputDir, fileNameProvider())
            val compressed = file.outputStream().use { out ->
                software.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            if (!compressed) {
                Log.w(TAG, "png compress failed file=${file.name}")
                file.delete()
                return Outcome.Failed
            }
            return Outcome.Captured(file, software.width, software.height, file.length())
        } catch (t: Throwable) {
            Log.e(TAG, "png convert threw", t)
            return Outcome.Failed
        } finally {
            software?.recycle()
            buffer.close()
        }
    }

    private companion object {
        const val TAG = "MindDumpShot"
    }
}
