package com.clipviral.app.engine

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.clipviral.app.data.ExportAspectRatio
import com.clipviral.app.data.ViralClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.coroutines.resume

/**
 * Hardware-accelerated video clipper & 9:16 auto-cropper built on AndroidX Media3 Transformer.
 * Saves exported MP4 clips straight into the device Gallery (Movies/ClipViral/).
 */
@OptIn(UnstableApi::class)
object VideoExporter {

    private val mainHandler = Handler(Looper.getMainLooper())

    suspend fun exportClip(
        context: Context,
        sourceUri: Uri,
        sourceName: String,
        clip: ViralClip,
        aspectRatio: ExportAspectRatio,
        onProgress: (Int) -> Unit
    ): Result<Uri> {
        val tempDir = File(context.cacheDir, "clipviral_exports").apply { mkdirs() }
        val safeBase = sourceName
            .substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(28)
            .ifBlank { "video" }
        val ratioTag = if (aspectRatio == ExportAspectRatio.VERTICAL_9_16) "9x16" else "asli"
        val fileName = "${safeBase}_clip${clip.rank}_${ratioTag}_${clip.viralScore}.mp4"
        val tempFile = File(tempDir, fileName)
        if (tempFile.exists()) tempFile.delete()

        val transformResult = runTransformer(
            context = context,
            sourceUri = sourceUri,
            startMs = clip.startMs,
            endMs = clip.endMs,
            aspectRatio = aspectRatio,
            outputPath = tempFile.absolutePath,
            onProgress = onProgress
        )

        return if (transformResult.isSuccess) {
            val savedUri = withContext(Dispatchers.IO) {
                saveToGallery(context, tempFile, fileName)
            }
            // Remove temp file after copying to Gallery to free cache space.
            withContext(Dispatchers.IO) {
                try {
                    tempFile.delete()
                } catch (_: Throwable) {
                }
            }
            if (savedUri != null) {
                onProgress(100)
                Result.success(savedUri)
            } else {
                Result.failure(IllegalStateException("Gagal menyimpan klip ke Galeri (Movies/ClipViral)."))
            }
        } else {
            withContext(Dispatchers.IO) {
                try {
                    tempFile.delete()
                } catch (_: Throwable) {
                }
            }
            Result.failure(
                transformResult.exceptionOrNull()
                    ?: IllegalStateException("Gagal memproses klip video.")
            )
        }
    }

    private suspend fun runTransformer(
        context: Context,
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        aspectRatio: ExportAspectRatio,
        outputPath: String,
        onProgress: (Int) -> Unit
    ): Result<Unit> = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { continuation ->
            val clippingConfig = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(startMs.coerceAtLeast(0L))
                .setEndPositionMs(endMs.coerceAtLeast(startMs + 500L))
                .build()

            val mediaItem = MediaItem.Builder()
                .setUri(sourceUri)
                .setClippingConfiguration(clippingConfig)
                .build()

            val videoEffects: List<Effect> = when (aspectRatio) {
                ExportAspectRatio.VERTICAL_9_16 -> listOf(
                    Presentation.createForAspectRatio(
                        9f / 16f,
                        Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                    )
                )
                ExportAspectRatio.ORIGINAL -> emptyList()
            }

            val editedMediaItem = EditedMediaItem.Builder(mediaItem)
                .setEffects(Effects(emptyList(), videoEffects))
                .build()

            val progressHolder = ProgressHolder()
            var pollRunnable: Runnable? = null

            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        pollRunnable?.let { mainHandler.removeCallbacks(it) }
                        if (continuation.isActive) {
                            onProgress(98)
                            continuation.resume(Result.success(Unit))
                        }
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        pollRunnable?.let { mainHandler.removeCallbacks(it) }
                        if (continuation.isActive) {
                            continuation.resume(
                                Result.failure(
                                    Exception(
                                        "Export gagal (${exportException.errorCodeName}): ${exportException.localizedMessage ?: "codec tidak didukung"}"
                                    )
                                )
                            )
                        }
                    }
                })
                .build()

            pollRunnable = object : Runnable {
                override fun run() {
                    if (!continuation.isActive) return
                    val state = transformer.getProgress(progressHolder)
                    when (state) {
                        Transformer.PROGRESS_STATE_AVAILABLE -> {
                            onProgress(progressHolder.progress.coerceIn(0, 97))
                            mainHandler.postDelayed(this, 120L)
                        }
                        Transformer.PROGRESS_STATE_WAITING_FOR_AVAILABILITY -> {
                            mainHandler.postDelayed(this, 150L)
                        }
                        else -> Unit
                    }
                }
            }

            continuation.invokeOnCancellation {
                mainHandler.post {
                    pollRunnable?.let { mainHandler.removeCallbacks(it) }
                    try {
                        transformer.cancel()
                    } catch (_: Throwable) {
                    }
                }
            }

            try {
                transformer.start(editedMediaItem, outputPath)
                pollRunnable?.let { mainHandler.post(it) }
            } catch (t: Throwable) {
                pollRunnable?.let { mainHandler.removeCallbacks(it) }
                if (continuation.isActive) {
                    continuation.resume(Result.failure(t))
                }
            }
        }
    }

    private fun saveToGallery(context: Context, sourceFile: File, displayName: String): Uri? {
        if (!sourceFile.exists() || sourceFile.length() == 0L) return null

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ClipViral")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                } ?: return null

                val finishValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(uri, finishValues, null, null)
                uri
            } catch (_: Throwable) {
                try {
                    resolver.delete(uri, null, null)
                } catch (_: Throwable) {
                }
                null
            }
        } else {
            val moviesDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                "ClipViral"
            ).apply { mkdirs() }
            val destFile = File(moviesDir, displayName)
            try {
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(destFile).use { out ->
                        input.copyTo(out)
                    }
                }
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(destFile.absolutePath),
                    arrayOf("video/mp4"),
                    null
                )
                Uri.fromFile(destFile)
            } catch (_: Throwable) {
                null
            }
        }
    }
}
