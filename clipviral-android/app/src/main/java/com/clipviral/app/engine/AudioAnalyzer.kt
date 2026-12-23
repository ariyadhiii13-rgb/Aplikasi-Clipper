package com.clipviral.app.engine

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.ensureActive
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Per-bucket audio feature summary (each bucket = [bucketDurationMs], default 500ms).
 */
data class AudioBucket(
    val timeMs: Long,
    val rmsEnergy: Float,      // Normalized 0..1 relative to video 95th percentile
    val peakEnergy: Float,     // Normalized 0..1 spike intensity
    val speechActivity: Float, // Normalized 0..1 proxy from RMS + zero-crossing rate
    val isSilent: Boolean
)

data class AudioAnalysisResult(
    val buckets: List<AudioBucket>,
    val hasAudioTrack: Boolean,
    val bucketDurationMs: Long
)

/**
 * On-device PCM audio analyzer using native MediaExtractor + MediaCodec.
 * Streams samples directly into fixed time buckets without buffering raw PCM in RAM.
 */
object AudioAnalyzer {

    private const val BUCKET_MS = 500L
    private const val DECODE_TIMEOUT_US = 10_000L
    // For very long videos, cap decoding time budget so UI stays responsive on mid-range phones.
    private const val MAX_SAMPLE_WINDOWS_FOR_LONG_VIDEO = 120

    suspend fun analyze(
        context: Context,
        uri: Uri,
        durationMs: Long,
        onProgress: (Float) -> Unit
    ): AudioAnalysisResult {
        val totalBuckets = ((durationMs + BUCKET_MS - 1) / BUCKET_MS).toInt().coerceAtLeast(1)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null

        try {
            extractor.setDataSource(context, uri, null)
            val audioTrackIndex = findAudioTrack(extractor)
            if (audioTrackIndex < 0) {
                return AudioAnalysisResult(emptyList(), hasAudioTrack = false, bucketDurationMs = BUCKET_MS)
            }

            extractor.selectTrack(audioTrackIndex)
            val inputFormat = extractor.getTrackFormat(audioTrackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: return AudioAnalysisResult(emptyList(), hasAudioTrack = false, bucketDurationMs = BUCKET_MS)

            val defaultSampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            } else {
                44100
            }
            val defaultChannels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else {
                1
            }

            val sumSquares = DoubleArray(totalBuckets)
            val maxPeak = DoubleArray(totalBuckets)
            val zcrCount = LongArray(totalBuckets)
            val sampleCounts = LongArray(totalBuckets)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var isInputEos = false
            var isOutputEos = false
            var currentSampleRate = defaultSampleRate
            var currentChannels = defaultChannels
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            var lastReportedProgress = 0f

            // For extremely long videos (>25 min), jump evenly across segments to finish fast.
            val isVeryLong = durationMs > 25 * 60 * 1000L
            val windowLengthUs = 4_000_000L // 4s per sampled jump window
            val strideUs = if (isVeryLong) {
                ((durationMs * 1000L) / MAX_SAMPLE_WINDOWS_FOR_LONG_VIDEO).coerceAtLeast(windowLengthUs)
            } else {
                0L
            }
            var nextJumpUs = 0L
            var currentWindowEndUs = windowLengthUs

            while (!isOutputEos) {
                coroutineContext.ensureActive()

                if (!isInputEos) {
                    val inputIndex = codec.dequeueInputBuffer(DECODE_TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                        if (inputBuffer != null) {
                            val sampleTimeUs = extractor.sampleTime
                            if (isVeryLong && sampleTimeUs >= currentWindowEndUs) {
                                nextJumpUs += strideUs
                                if (nextJumpUs >= durationMs * 1000L) {
                                    codec.queueInputBuffer(
                                        inputIndex, 0, 0, 0,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    isInputEos = true
                                } else {
                                    extractor.seekTo(nextJumpUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                                    currentWindowEndUs = nextJumpUs + windowLengthUs
                                    val size = extractor.readSampleData(inputBuffer, 0)
                                    if (size < 0) {
                                        codec.queueInputBuffer(
                                            inputIndex, 0, 0, 0,
                                            MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                        )
                                        isInputEos = true
                                    } else {
                                        codec.queueInputBuffer(
                                            inputIndex, 0, size,
                                            extractor.sampleTime, extractor.sampleFlags
                                        )
                                        extractor.advance()
                                    }
                                }
                            } else {
                                val size = extractor.readSampleData(inputBuffer, 0)
                                if (size < 0) {
                                    codec.queueInputBuffer(
                                        inputIndex, 0, 0, 0,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    isInputEos = true
                                } else {
                                    codec.queueInputBuffer(
                                        inputIndex, 0, size,
                                        sampleTimeUs.coerceAtLeast(0L),
                                        extractor.sampleFlags
                                    )
                                    extractor.advance()
                                }
                            }
                        }
                    }
                }

                val outputIndex = codec.dequeueOutputBuffer(bufferInfo, DECODE_TIMEOUT_US)
                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            currentSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            currentChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                            outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)
                        ) {
                            pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }

                    outputIndex >= 0 -> {
                        val outputBuffer = codec.getOutputBuffer(outputIndex)
                        if (outputBuffer != null && bufferInfo.size > 0) {
                            val ptsMs = (bufferInfo.presentationTimeUs / 1000L).coerceAtLeast(0L)
                            accumulatePcmBuffer(
                                buffer = outputBuffer,
                                offset = bufferInfo.offset,
                                size = bufferInfo.size,
                                pcmEncoding = pcmEncoding,
                                sampleRate = currentSampleRate,
                                channels = currentChannels,
                                startTimeMs = ptsMs,
                                totalBuckets = totalBuckets,
                                sumSquares = sumSquares,
                                maxPeak = maxPeak,
                                zcrCount = zcrCount,
                                sampleCounts = sampleCounts
                            )

                            val progress = (ptsMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                            if (progress - lastReportedProgress >= 0.03f) {
                                lastReportedProgress = progress
                                onProgress(progress)
                            }
                        }

                        codec.releaseOutputBuffer(outputIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            isOutputEos = true
                        }
                    }
                }
            }

            // Fill any unsampled buckets for very long videos via linear interpolation.
            if (isVeryLong) {
                interpolateMissingBuckets(sumSquares, maxPeak, zcrCount, sampleCounts)
            }

            val rawRms = DoubleArray(totalBuckets) { i ->
                if (sampleCounts[i] > 0L) sqrt(sumSquares[i] / sampleCounts[i]) else 0.0
            }
            val rawZcr = DoubleArray(totalBuckets) { i ->
                if (sampleCounts[i] > 0L) zcrCount[i].toDouble() / sampleCounts[i] else 0.0
            }

            val rmsRef = percentile(rawRms, 0.95).coerceAtLeast(0.015)
            val peakRef = percentile(maxPeak, 0.96).coerceAtLeast(0.04)
            val medianRms = percentile(rawRms, 0.45)
            val silenceThreshold = (medianRms * 0.42).coerceIn(0.008, rmsRef * 0.28)

            val buckets = List(totalBuckets) { i ->
                val normRms = (rawRms[i] / rmsRef).toFloat().coerceIn(0f, 1f)
                val normPeak = (maxPeak[i] / peakRef).toFloat().coerceIn(0f, 1f)
                val isSilent = rawRms[i] < silenceThreshold
                // Speech tends to live in moderate ZCR band (0.04..0.28) with clear RMS energy.
                val vocalBand = when {
                    rawZcr[i] in 0.03..0.26 -> 1.0f
                    rawZcr[i] in 0.01..0.38 -> 0.65f
                    else -> 0.25f
                }
                val speech = if (isSilent) 0f else (normRms * 0.65f + vocalBand * 0.35f).coerceIn(0f, 1f)

                AudioBucket(
                    timeMs = i * BUCKET_MS,
                    rmsEnergy = normRms,
                    peakEnergy = normPeak,
                    speechActivity = speech,
                    isSilent = isSilent
                )
            }

            onProgress(1f)
            return AudioAnalysisResult(buckets, hasAudioTrack = true, bucketDurationMs = BUCKET_MS)
        } catch (_: Throwable) {
            return AudioAnalysisResult(emptyList(), hasAudioTrack = false, bucketDurationMs = BUCKET_MS)
        } finally {
            try {
                codec?.stop()
            } catch (_: Throwable) {
            }
            try {
                codec?.release()
            } catch (_: Throwable) {
            }
            try {
                extractor.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun accumulatePcmBuffer(
        buffer: ByteBuffer,
        offset: Int,
        size: Int,
        pcmEncoding: Int,
        sampleRate: Int,
        channels: Int,
        startTimeMs: Long,
        totalBuckets: Int,
        sumSquares: DoubleArray,
        maxPeak: DoubleArray,
        zcrCount: LongArray,
        sampleCounts: LongArray
    ) {
        val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        dup.position(offset)
        dup.limit((offset + size).coerceAtMost(dup.capacity()))

        val isFloat = pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT
        val bytesPerSample = if (isFloat) 4 else 2
        val frameSize = bytesPerSample * channels
        val totalFrames = dup.remaining() / frameSize
        if (totalFrames <= 0) return

        // Downsample very high frame rates by stride 2..4 to keep analysis super fast while accurate.
        val step = if (sampleRate >= 44100) 4 else 2
        var prevSample = 0.0
        var hasPrev = false

        var frame = 0
        while (frame < totalFrames) {
            val bytePos = offset + frame * frameSize
            if (bytePos + bytesPerSample > dup.limit()) break
            val sample = if (isFloat) {
                dup.getFloat(bytePos).toDouble().coerceIn(-1.0, 1.0)
            } else {
                dup.getShort(bytePos).toDouble() / 32768.0
            }

            val sampleTimeMs = startTimeMs + (frame * 1000L) / sampleRate
            val bucketIdx = (sampleTimeMs / BUCKET_MS).toInt()
            if (bucketIdx in 0 until totalBuckets) {
                val absVal = abs(sample)
                sumSquares[bucketIdx] += sample * sample
                if (absVal > maxPeak[bucketIdx]) maxPeak[bucketIdx] = absVal
                if (hasPrev && ((sample >= 0.0 && prevSample < 0.0) || (sample < 0.0 && prevSample >= 0.0))) {
                    zcrCount[bucketIdx]++
                }
                sampleCounts[bucketIdx]++
            }

            prevSample = sample
            hasPrev = true
            frame += step
        }
    }

    private fun interpolateMissingBuckets(
        sumSquares: DoubleArray,
        maxPeak: DoubleArray,
        zcrCount: LongArray,
        sampleCounts: LongArray
    ) {
        var lastValid = -1
        for (i in sampleCounts.indices) {
            if (sampleCounts[i] > 0L) {
                if (lastValid >= 0 && i - lastValid > 1) {
                    val leftRms = sumSquares[lastValid] / sampleCounts[lastValid]
                    val rightRms = sumSquares[i] / sampleCounts[i]
                    val leftPeak = maxPeak[lastValid]
                    val rightPeak = maxPeak[i]
                    val leftZcr = zcrCount[lastValid].toDouble() / sampleCounts[lastValid]
                    val rightZcr = zcrCount[i].toDouble() / sampleCounts[i]
                    val span = (i - lastValid).toDouble()
                    for (j in (lastValid + 1) until i) {
                        val t = (j - lastValid) / span
                        sumSquares[j] = leftRms * (1 - t) + rightRms * t
                        maxPeak[j] = leftPeak * (1 - t) + rightPeak * t
                        zcrCount[j] = ((leftZcr * (1 - t) + rightZcr * t) * 100).toLong()
                        sampleCounts[j] = 100L
                    }
                }
                lastValid = i
            }
        }
    }

    private fun findAudioTrack(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        return -1
    }

    private fun percentile(values: DoubleArray, p: Double): Double {
        val nonZero = values.filter { it > 0.0 }.sorted()
        if (nonZero.isEmpty()) return 0.0
        val idx = ((nonZero.size - 1) * p).toInt().coerceIn(0, nonZero.lastIndex)
        return nonZero[idx]
    }
}
