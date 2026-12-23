package com.clipviral.app.data

import android.graphics.Bitmap
import android.net.Uri

/**
 * Target export aspect ratio for clipped videos.
 */
enum class ExportAspectRatio(
    val label: String,
    val shortLabel: String,
    val aspectFloat: Float?
) {
    VERTICAL_9_16("9:16 Vertikal (TikTok/Reels)", "9:16", 9f / 16f),
    ORIGINAL("Rasio Asli Video", "Asli", null)
}

/**
 * Desired clip duration preset.
 */
enum class ClipDurationPreset(
    val label: String,
    val minSec: Int,
    val maxSec: Int,
    val targetSec: Int
) {
    SHORT_15("15 dtk", 12, 18, 15),
    MEDIUM_30("30 dtk", 24, 36, 30),
    LONG_45("45 dtk", 36, 52, 45),
    FULL_60("60 dtk", 48, 65, 60),
    AUTO("Auto", 18, 45, 30)
}

/**
 * Settings chosen before automatic viral scanning.
 */
data class DetectionConfig(
    val durationPreset: ClipDurationPreset = ClipDurationPreset.MEDIUM_30,
    val maxClips: Int = 5,
    val aspectRatio: ExportAspectRatio = ExportAspectRatio.VERTICAL_9_16
)

/**
 * Basic metadata of the selected source video.
 */
data class VideoMeta(
    val uri: Uri,
    val name: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val rotationDegrees: Int = 0
) {
    val displayWidth: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) height else width

    val displayHeight: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) width else height

    val isVertical: Boolean
        get() = displayHeight > displayWidth

    val aspectLabel: String
        get() = "${displayWidth}×${displayHeight}"
}

/**
 * Dominant signal profile driving why a clip was flagged as viral.
 */
enum class ViralCategory {
    CLIMAX_PEAK,
    HIGH_ENERGY_ACTION,
    FAST_CUTS,
    STRONG_HOOK,
    ENGAGING_TALK
}

/**
 * A single auto-detected viral clip segment.
 */
data class ViralClip(
    val id: String,
    val rank: Int,
    val startMs: Long,
    val endMs: Long,
    val viralScore: Int,
    val audioPeakScore: Int,
    val motionScore: Int,
    val speechScore: Int,
    val hookScore: Int,
    val sceneCutCount: Int,
    val category: ViralCategory,
    val title: String,
    val reason: String,
    val caption: String,
    val hashtags: List<String>,
    val thumbnail: Bitmap? = null,
    val isSelected: Boolean = true,
    val exportedUri: Uri? = null,
    val exportStatus: ClipExportStatus = ClipExportStatus.IDLE
) {
    val durationMs: Long
        get() = (endMs - startMs).coerceAtLeast(1000L)

    val durationSec: Int
        get() = (durationMs / 1000L).toInt()

    val fullCaptionWithTags: String
        get() = buildString {
            append(caption)
            append("\n\n")
            append(hashtags.joinToString(" "))
        }
}

enum class ClipExportStatus {
    IDLE,
    EXPORTING,
    DONE,
    FAILED
}

/**
 * Full result of automatic viral scanning.
 */
data class ScanResult(
    val clips: List<ViralClip>,
    val energyCurve: List<Float>,
    val hasAudioTrack: Boolean,
    val scanDurationMs: Long
)

/**
 * Overall batch export UI state.
 */
data class BatchExportState(
    val isExporting: Boolean = false,
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentClipTitle: String = "",
    val currentClipProgress: Int = 0,
    val completedCount: Int = 0,
    val failedCount: Int = 0,
    val lastError: String? = null
)

fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0L) {
        String.format("%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format("%02d:%02d", mins, secs)
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "-"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format("%.2f GB", gb)
        mb >= 1.0 -> String.format("%.1f MB", mb)
        else -> String.format("%.0f KB", kb)
    }
}
