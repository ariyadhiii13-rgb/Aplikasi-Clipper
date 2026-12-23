package com.clipviral.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

data class VisualSample(
    val timeMs: Long,
    val motionScore: Float, // Normalized 0..1 visual change between consecutive samples
    val isSceneCut: Boolean // Sharp transition flag
)

data class VisualAnalysisResult(
    val samples: List<VisualSample>,
    val stepMs: Long
)

/**
 * Lightweight on-device visual motion & scene-cut detector using MediaMetadataRetriever.
 * Extracts tiny 64x36 frames, compares luminance diffs, and recycles every bitmap immediately.
 */
object SceneAnalyzer {

    private const val FRAME_W = 64
    private const val FRAME_H = 36
    private const val MAX_SAMPLES = 80

    suspend fun analyze(
        context: Context,
        uri: Uri,
        durationMs: Long,
        onProgress: (Float) -> Unit
    ): VisualAnalysisResult {
        if (durationMs <= 1000L) {
            return VisualAnalysisResult(emptyList(), stepMs = 1000L)
        }

        val stepMs = (durationMs / MAX_SAMPLES).coerceAtLeast(1000L)
        val totalSamples = (durationMs / stepMs).toInt().coerceIn(2, MAX_SAMPLES)

        val retriever = MediaMetadataRetriever()
        val rawDiffs = FloatArray(totalSamples)
        val timestamps = LongArray(totalSamples)

        try {
            retriever.setDataSource(context, uri)
            var prevLuma: ByteArray? = null

            for (i in 0 until totalSamples) {
                coroutineContext.ensureActive()

                val timeMs = (i * stepMs + stepMs / 3L).coerceAtMost((durationMs - 200L).coerceAtLeast(0L))
                timestamps[i] = timeMs

                val frame = extractScaledFrame(retriever, timeMs * 1000L, FRAME_W, FRAME_H)
                if (frame != null) {
                    val luma = toLumaArray(frame)
                    frame.recycle()

                    if (prevLuma != null && prevLuma.size == luma.size) {
                        var diffSum = 0L
                        for (px in luma.indices) {
                            diffSum += abs((luma[px].toInt() and 0xFF) - (prevLuma[px].toInt() and 0xFF))
                        }
                        rawDiffs[i] = (diffSum.toFloat() / (luma.size * 255f)).coerceIn(0f, 1f)
                    }
                    prevLuma = luma
                }

                onProgress((i + 1).toFloat() / totalSamples)
            }

            val sortedNonZero = rawDiffs.filter { it > 0.001f }.sorted()
            val p90 = if (sortedNonZero.isNotEmpty()) {
                sortedNonZero[((sortedNonZero.size - 1) * 0.90).toInt()].coerceAtLeast(0.06f)
            } else {
                0.15f
            }
            val median = if (sortedNonZero.isNotEmpty()) {
                sortedNonZero[sortedNonZero.size / 2]
            } else {
                0.04f
            }
            val cutThreshold = (median * 2.4f).coerceAtLeast(0.14f)

            val samples = List(totalSamples) { i ->
                val norm = (rawDiffs[i] / p90).coerceIn(0f, 1f)
                VisualSample(
                    timeMs = timestamps[i],
                    motionScore = norm,
                    isSceneCut = rawDiffs[i] >= cutThreshold
                )
            }

            return VisualAnalysisResult(samples, stepMs = stepMs)
        } catch (_: Throwable) {
            return VisualAnalysisResult(emptyList(), stepMs = stepMs)
        } finally {
            try {
                retriever.release()
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * Extract a sharp thumbnail for clip cards (max width 320px).
     */
    fun extractClipThumbnail(context: Context, uri: Uri, timeMs: Long): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            extractScaledFrame(retriever, timeMs * 1000L, 320, 180)
        } catch (_: Throwable) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun extractScaledFrame(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        targetW: Int,
        targetH: Int
    ): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetW,
                    targetH
                )
            } else {
                val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (raw != null) {
                    val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                    if (scaled !== raw) raw.recycle()
                    scaled
                } else {
                    null
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun toLumaArray(bitmap: Bitmap): ByteArray {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val luma = ByteArray(pixels.size)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            luma[i] = ((r * 77 + g * 150 + b * 29) shr 8).toByte()
        }
        return luma
    }
}
