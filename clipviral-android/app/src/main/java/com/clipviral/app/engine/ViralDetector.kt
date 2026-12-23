package com.clipviral.app.engine

import android.content.Context
import android.net.Uri
import com.clipviral.app.data.ClipDurationPreset
import com.clipviral.app.data.DetectionConfig
import com.clipviral.app.data.ScanResult
import com.clipviral.app.data.ViralCategory
import com.clipviral.app.data.ViralClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/**
 * Orchestrates offline viral moment detection:
 * 1) Audio energy, peaks, speech cadence & silence detection
 * 2) Visual motion & scene-cut scoring
 * 3) Weighted sliding-window scoring with hook boost
 * 4) Smart boundary snapping to low-energy dips (avoids mid-sentence cuts)
 * 5) Non-overlapping top-K ranking + auto Indonesian title/caption/hashtag generation
 */
object ViralDetector {

    private data class Candidate(
        val startMs: Long,
        val endMs: Long,
        val rawScore: Float,
        val audioScore: Float,
        val motionScore: Float,
        val speechScore: Float,
        val hookScore: Float,
        val sceneCuts: Int
    )

    suspend fun detect(
        context: Context,
        uri: Uri,
        durationMs: Long,
        config: DetectionConfig,
        onStatus: (String, Float) -> Unit
    ): ScanResult = withContext(Dispatchers.Default) {
        val scanStart = System.currentTimeMillis()

        // Step 1: Analyze audio track
        onStatus("Menganalisis lonjakan audio & jeda hening...", 0.05f)
        val audioResult = AudioAnalyzer.analyze(context, uri, durationMs) { p ->
            onStatus("Menganalisis lonjakan audio & jeda hening...", 0.05f + p * 0.48f)
        }

        coroutineContext.ensureActive()

        // Step 2: Analyze visual motion & scene cuts
        onStatus("Mendeteksi perubahan adegan & aksi visual...", 0.55f)
        val visualResult = SceneAnalyzer.analyze(context, uri, durationMs) { p ->
            onStatus("Mendeteksi perubahan adegan & aksi visual...", 0.55f + p * 0.30f)
        }

        coroutineContext.ensureActive()

        // Step 3: Build unified 0.5s combined energy curve
        onStatus("Menghitung skor viral & memilih klip terbaik...", 0.87f)
        val bucketMs = 500L
        val totalBuckets = ((durationMs + bucketMs - 1) / bucketMs).toInt().coerceAtLeast(1)

        val audioRms = FloatArray(totalBuckets)
        val audioPeak = FloatArray(totalBuckets)
        val speech = FloatArray(totalBuckets)
        val isSilent = BooleanArray(totalBuckets)

        if (audioResult.hasAudioTrack && audioResult.buckets.isNotEmpty()) {
            for (i in 0 until totalBuckets) {
                val b = audioResult.buckets.getOrNull(i)
                if (b != null) {
                    audioRms[i] = b.rmsEnergy
                    audioPeak[i] = b.peakEnergy
                    speech[i] = b.speechActivity
                    isSilent[i] = b.isSilent
                }
            }
        }

        val motion = FloatArray(totalBuckets)
        val sceneCutAt = BooleanArray(totalBuckets)
        if (visualResult.samples.isNotEmpty()) {
            val halfStep = visualResult.stepMs / 2L
            for (sample in visualResult.samples) {
                val startB = (((sample.timeMs - halfStep).coerceAtLeast(0L)) / bucketMs).toInt()
                    .coerceIn(0, totalBuckets - 1)
                val endB = ((sample.timeMs + halfStep) / bucketMs).toInt()
                    .coerceIn(0, totalBuckets - 1)
                for (b in startB..endB) {
                    if (sample.motionScore > motion[b]) motion[b] = sample.motionScore
                }
                if (sample.isSceneCut) {
                    val centerB = (sample.timeMs / bucketMs).toInt().coerceIn(0, totalBuckets - 1)
                    sceneCutAt[centerB] = true
                }
            }
        }

        val combinedCurve = FloatArray(totalBuckets) { i ->
            if (audioResult.hasAudioTrack) {
                (audioRms[i] * 0.36f + audioPeak[i] * 0.18f + motion[i] * 0.28f + speech[i] * 0.18f)
                    .coerceIn(0f, 1f)
            } else {
                (motion[i] * 0.85f + if (sceneCutAt[i]) 0.15f else 0f).coerceIn(0f, 1f)
            }
        }

        // Handle short videos where duration <= target clip duration
        val targetMs = (config.durationPreset.targetSec * 1000L)
        if (durationMs <= (targetMs + 3000L).coerceAtLeast(16_000L)) {
            val clip = buildSingleClip(
                context = context,
                uri = uri,
                rank = 1,
                startMs = 0L,
                endMs = durationMs,
                audioScore = averageRange(audioPeak, 0, totalBuckets - 1),
                motionScore = averageRange(motion, 0, totalBuckets - 1),
                speechScore = averageRange(speech, 0, totalBuckets - 1),
                hookScore = averageRange(combinedCurve, 0, (6).coerceAtMost(totalBuckets - 1)),
                sceneCuts = countTrue(sceneCutAt, 0, totalBuckets - 1),
                rawScore = averageRange(combinedCurve, 0, totalBuckets - 1).coerceAtLeast(0.65f)
            )
            onStatus("Selesai!", 1f)
            return@withContext ScanResult(
                clips = listOf(clip),
                energyCurve = downsampleCurve(combinedCurve, 90),
                hasAudioTrack = audioResult.hasAudioTrack,
                scanDurationMs = System.currentTimeMillis() - scanStart
            )
        }

        // Step 4: Slide candidate windows
        val windowDurationsMs = if (config.durationPreset == ClipDurationPreset.AUTO) {
            listOf(22_000L, 30_000L, 40_000L)
        } else {
            listOf(targetMs)
        }

        val candidates = mutableListOf<Candidate>()
        val slideStepBuckets = 4 // every 2 seconds

        for (winMs in windowDurationsMs) {
            val winBuckets = (winMs / bucketMs).toInt().coerceIn(10, totalBuckets)
            val hookBuckets = 6 // first 3 seconds

            var startB = 0
            while (startB + winBuckets <= totalBuckets) {
                val endB = startB + winBuckets - 1

                val avgRms = averageRange(audioRms, startB, endB)
                val topPeak = topFractionAverage(audioPeak, startB, endB, 0.25f)
                val avgMotion = averageRange(motion, startB, endB)
                val avgSpeech = averageRange(speech, startB, endB)
                val silentRatio = countTrue(isSilent, startB, endB).toFloat() / winBuckets
                val hookEnd = (startB + hookBuckets).coerceAtMost(endB)
                val hookEnergy = averageRange(combinedCurve, startB, hookEnd)
                val cutCount = countTrue(sceneCutAt, startB, endB)
                val cutScore = (cutCount / 6f).coerceIn(0f, 1f)

                val audioScore = if (audioResult.hasAudioTrack) {
                    (avgRms * 0.50f + topPeak * 0.50f).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val visualScore = (avgMotion * 0.72f + cutScore * 0.28f).coerceIn(0f, 1f)
                val speechFinal = if (audioResult.hasAudioTrack) {
                    (avgSpeech * 0.65f + (1f - silentRatio) * 0.35f).coerceIn(0f, 1f)
                } else {
                    0f
                }

                val weightedScore = if (audioResult.hasAudioTrack) {
                    audioScore * 0.40f +
                        visualScore * 0.30f +
                        speechFinal * 0.20f +
                        hookEnergy * 0.10f
                } else {
                    visualScore * 0.80f + hookEnergy * 0.20f
                }

                // Avoid picking mostly-dead-air clips when audio exists.
                val penalty = if (audioResult.hasAudioTrack && silentRatio > 0.65f) 0.72f else 1f

                // Snap start & end gently toward nearby quiet dip so cuts sound natural.
                val rawStartMs = startB * bucketMs
                val rawEndMs = (endB + 1) * bucketMs
                val snappedStartMs = snapToLowEnergy(rawStartMs, combinedCurve, isSilent, bucketMs, 2500L, durationMs)
                val snappedEndMs = snapToLowEnergy(rawEndMs, combinedCurve, isSilent, bucketMs, 2500L, durationMs)

                val finalStart = snappedStartMs.coerceIn(0L, durationMs - 8000L)
                val finalEnd = snappedEndMs.coerceIn(finalStart + 8000L, durationMs)

                candidates.add(
                    Candidate(
                        startMs = finalStart,
                        endMs = finalEnd,
                        rawScore = weightedScore * penalty,
                        audioScore = audioScore,
                        motionScore = visualScore,
                        speechScore = speechFinal,
                        hookScore = hookEnergy,
                        sceneCuts = cutCount
                    )
                )

                startB += slideStepBuckets
            }
        }

        // Step 5: Pick top-K non-overlapping clips
        val sortedCandidates = candidates.sortedByDescending { it.rawScore }
        val selected = mutableListOf<Candidate>()
        for (c in sortedCandidates) {
            if (selected.size >= config.maxClips) break
            val overlaps = selected.any { existing ->
                val overlapStart = maxOf(existing.startMs, c.startMs)
                val overlapEnd = minOf(existing.endMs, c.endMs)
                val overlapMs = (overlapEnd - overlapStart).coerceAtLeast(0L)
                overlapMs > 2000L // allow at most tiny touch
            }
            if (!overlaps) {
                selected.add(c)
            }
        }

        // Extract thumbnails for selected clips (small & fast)
        onStatus("Membuat preview thumbnail klip...", 0.94f)
        val bestRaw = selected.maxOfOrNull { it.rawScore }?.coerceAtLeast(0.01f) ?: 1f

        val clips = selected.mapIndexed { idx, c ->
            coroutineContext.ensureActive()
            val relativeNormalized = (c.rawScore / bestRaw).coerceIn(0f, 1f)
            // Keep realistic score spread (58..98) reflecting both absolute & relative strength
            val displayRaw = (c.rawScore * 0.55f + relativeNormalized * 0.45f).coerceIn(0f, 1f)
            buildSingleClip(
                context = context,
                uri = uri,
                rank = idx + 1,
                startMs = c.startMs,
                endMs = c.endMs,
                audioScore = c.audioScore,
                motionScore = c.motionScore,
                speechScore = c.speechScore,
                hookScore = c.hookScore,
                sceneCuts = c.sceneCuts,
                rawScore = displayRaw
            )
        }

        onStatus("Selesai! Ditemukan ${clips.size} klip viral.", 1f)

        ScanResult(
            clips = clips,
            energyCurve = downsampleCurve(combinedCurve, 90),
            hasAudioTrack = audioResult.hasAudioTrack,
            scanDurationMs = System.currentTimeMillis() - scanStart
        )
    }

    private fun buildSingleClip(
        context: Context,
        uri: Uri,
        rank: Int,
        startMs: Long,
        endMs: Long,
        audioScore: Float,
        motionScore: Float,
        speechScore: Float,
        hookScore: Float,
        sceneCuts: Int,
        rawScore: Float
    ): ViralClip {
        val viralPct = (55 + (rawScore * 43f)).roundToInt().coerceIn(50, 99)
        val audioPct = (audioScore * 100f).roundToInt().coerceIn(0, 100)
        val motionPct = (motionScore * 100f).roundToInt().coerceIn(0, 100)
        val speechPct = (speechScore * 100f).roundToInt().coerceIn(0, 100)
        val hookPct = (hookScore * 100f).roundToInt().coerceIn(0, 100)

        val category = when {
            audioPct >= 70 && motionPct >= 55 -> ViralCategory.CLIMAX_PEAK
            sceneCuts >= 4 -> ViralCategory.FAST_CUTS
            motionPct >= 65 -> ViralCategory.HIGH_ENERGY_ACTION
            hookPct >= 72 -> ViralCategory.STRONG_HOOK
            else -> ViralCategory.ENGAGING_TALK
        }

        val meta = CaptionGenerator.generate(
            rank = rank,
            category = category,
            audioPeakScore = audioPct,
            motionScore = motionPct,
            hookScore = hookPct,
            sceneCutCount = sceneCuts,
            speechScore = speechPct
        )

        val thumbTimeMs = startMs + ((endMs - startMs) * 0.25f).toLong()
        val thumb = SceneAnalyzer.extractClipThumbnail(context, uri, thumbTimeMs)

        return ViralClip(
            id = UUID.randomUUID().toString(),
            rank = rank,
            startMs = startMs,
            endMs = endMs,
            viralScore = viralPct,
            audioPeakScore = audioPct,
            motionScore = motionPct,
            speechScore = speechPct,
            hookScore = hookPct,
            sceneCutCount = sceneCuts,
            category = category,
            title = meta.title,
            reason = meta.reason,
            caption = meta.caption,
            hashtags = meta.hashtags,
            thumbnail = thumb,
            isSelected = true
        )
    }

    private fun snapToLowEnergy(
        targetMs: Long,
        energy: FloatArray,
        isSilent: BooleanArray,
        bucketMs: Long,
        radiusMs: Long,
        durationMs: Long
    ): Long {
        val center = (targetMs / bucketMs).toInt().coerceIn(0, energy.lastIndex)
        val radius = (radiusMs / bucketMs).toInt()
        val lo = (center - radius).coerceAtLeast(0)
        val hi = (center + radius).coerceAtMost(energy.lastIndex)

        var bestIdx = center
        var bestVal = Float.MAX_VALUE
        for (i in lo..hi) {
            val score = if (isSilent.getOrElse(i) { false }) energy[i] * 0.5f else energy[i]
            if (score < bestVal) {
                bestVal = score
                bestIdx = i
            }
        }
        return (bestIdx * bucketMs).coerceIn(0L, durationMs)
    }

    private fun averageRange(arr: FloatArray, start: Int, end: Int): Float {
        if (arr.isEmpty() || end < start) return 0f
        var sum = 0f
        var count = 0
        for (i in start.coerceAtLeast(0)..end.coerceAtMost(arr.lastIndex)) {
            sum += arr[i]
            count++
        }
        return if (count > 0) sum / count else 0f
    }

    private fun topFractionAverage(arr: FloatArray, start: Int, end: Int, fraction: Float): Float {
        if (arr.isEmpty() || end < start) return 0f
        val slice = mutableListOf<Float>()
        for (i in start.coerceAtLeast(0)..end.coerceAtMost(arr.lastIndex)) {
            slice.add(arr[i])
        }
        if (slice.isEmpty()) return 0f
        slice.sortDescending()
        val takeCount = (slice.size * fraction).toInt().coerceIn(1, slice.size)
        return slice.take(takeCount).average().toFloat()
    }

    private fun countTrue(arr: BooleanArray, start: Int, end: Int): Int {
        if (arr.isEmpty() || end < start) return 0
        var c = 0
        for (i in start.coerceAtLeast(0)..end.coerceAtMost(arr.lastIndex)) {
            if (arr[i]) c++
        }
        return c
    }

    private fun downsampleCurve(arr: FloatArray, targetPoints: Int): List<Float> {
        if (arr.isEmpty()) return emptyList()
        if (arr.size <= targetPoints) return arr.toList()
        val chunk = arr.size.toFloat() / targetPoints
        return List(targetPoints) { i ->
            val from = (i * chunk).toInt().coerceIn(0, arr.lastIndex)
            val to = ((i + 1) * chunk).toInt().coerceIn(from + 1, arr.size)
            var maxVal = 0f
            for (j in from until to) {
                if (arr[j] > maxVal) maxVal = arr[j]
            }
            maxVal
        }
    }
}
