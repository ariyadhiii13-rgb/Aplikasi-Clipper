package com.clipviral.app.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.clipviral.app.data.BatchExportState
import com.clipviral.app.data.ClipDurationPreset
import com.clipviral.app.data.ClipExportStatus
import com.clipviral.app.data.DetectionConfig
import com.clipviral.app.data.ExportAspectRatio
import com.clipviral.app.data.VideoMeta
import com.clipviral.app.data.ViralClip
import com.clipviral.app.engine.VideoExporter
import com.clipviral.app.engine.ViralDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MainUiState(
    val video: VideoMeta? = null,
    val config: DetectionConfig = DetectionConfig(),
    val isScanning: Boolean = false,
    val scanMessage: String = "",
    val scanProgress: Float = 0f,
    val hasScanned: Boolean = false,
    val hasAudioTrack: Boolean = true,
    val scanDurationMs: Long = 0L,
    val energyCurve: List<Float> = emptyList(),
    val clips: List<ViralClip> = emptyList(),
    val previewClip: ViralClip? = null,
    val exportState: BatchExportState = BatchExportState(),
    val toastMessage: String? = null
) {
    val selectedClips: List<ViralClip>
        get() = clips.filter { it.isSelected }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null
    private var exportJob: Job? = null

    fun onVideoSelected(uri: Uri) {
        scanJob?.cancel()
        exportJob?.cancel()

        viewModelScope.launch {
            val meta = withContext(Dispatchers.IO) { readVideoMeta(uri) }
            if (meta == null) {
                showToast("Gagal membaca file video. Pastikan format MP4/MKV/MOV didukung.")
                return@launch
            }
            // Recycle previous thumbnails before replacing state
            _uiState.value.clips.forEach { it.thumbnail?.recycle() }

            _uiState.update {
                it.copy(
                    video = meta,
                    hasScanned = false,
                    clips = emptyList(),
                    energyCurve = emptyList(),
                    previewClip = null,
                    exportState = BatchExportState()
                )
            }

            // Immediately start auto-scanning so user truly gets zero-edit one-tap clipping!
            startAutoScan()
        }
    }

    fun setDurationPreset(preset: ClipDurationPreset) {
        _uiState.update { it.copy(config = it.config.copy(durationPreset = preset)) }
    }

    fun setMaxClips(count: Int) {
        _uiState.update { it.copy(config = it.config.copy(maxClips = count)) }
    }

    fun setAspectRatio(ratio: ExportAspectRatio) {
        _uiState.update { it.copy(config = it.config.copy(aspectRatio = ratio)) }
    }

    fun startAutoScan() {
        val video = _uiState.value.video ?: return
        val config = _uiState.value.config
        scanJob?.cancel()

        scanJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    scanMessage = "Menyiapkan pemindai video...",
                    scanProgress = 0.02f,
                    exportState = BatchExportState()
                )
            }

            try {
                val result = ViralDetector.detect(
                    context = getApplication(),
                    uri = video.uri,
                    durationMs = video.durationMs,
                    config = config
                ) { msg, progress ->
                    _uiState.update {
                        it.copy(scanMessage = msg, scanProgress = progress)
                    }
                }

                // Recycle old bitmaps safely
                _uiState.value.clips.forEach { it.thumbnail?.recycle() }

                _uiState.update {
                    it.copy(
                        isScanning = false,
                        hasScanned = true,
                        hasAudioTrack = result.hasAudioTrack,
                        scanDurationMs = result.scanDurationMs,
                        energyCurve = result.energyCurve,
                        clips = result.clips,
                        scanProgress = 1f,
                        scanMessage = "Selesai!"
                    )
                }

                if (!result.hasAudioTrack) {
                    showToast("Video tanpa suara: deteksi beralih ke analisis gerakan & adegan.")
                } else {
                    showToast("Ditemukan ${result.clips.size} klip viral otomatis!")
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
                _uiState.update { it.copy(isScanning = false) }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        toastMessage = "Gagal memindai video: ${t.localizedMessage ?: "error"}"
                    )
                }
            }
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
        _uiState.update { it.copy(isScanning = false) }
    }

    fun toggleClipSelected(clipId: String) {
        _uiState.update { state ->
            state.copy(
                clips = state.clips.map { clip ->
                    if (clip.id == clipId) clip.copy(isSelected = !clip.isSelected) else clip
                }
            )
        }
    }

    fun selectAllClips(selected: Boolean) {
        _uiState.update { state ->
            state.copy(clips = state.clips.map { it.copy(isSelected = selected) })
        }
    }

    fun openPreview(clip: ViralClip) {
        _uiState.update { it.copy(previewClip = clip) }
    }

    fun closePreview() {
        _uiState.update { it.copy(previewClip = null) }
    }

    fun copyCaption(clip: ViralClip) {
        val clipboard = getApplication<Application>()
            .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("ClipViral Caption", clip.fullCaptionWithTags))
        showToast("Caption & hashtag disalin!")
    }

    fun shareClip(clip: ViralClip) {
        val uri = clip.exportedUri ?: return
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, clip.fullCaptionWithTags)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(shareIntent, "Bagikan klip viral").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        getApplication<Application>().startActivity(chooser)
    }

    fun exportSelectedClips() {
        val toExport = _uiState.value.selectedClips
        if (toExport.isEmpty()) {
            showToast("Pilih minimal 1 klip untuk di-export.")
            return
        }
        exportClipsQueue(toExport)
    }

    fun exportSingleClip(clip: ViralClip) {
        exportClipsQueue(listOf(clip))
    }

    private fun exportClipsQueue(queue: List<ViralClip>) {
        val video = _uiState.value.video ?: return
        val aspectRatio = _uiState.value.config.aspectRatio
        if (_uiState.value.exportState.isExporting) return

        exportJob = viewModelScope.launch {
            var completed = 0
            var failed = 0
            var lastError: String? = null

            _uiState.update {
                it.copy(
                    exportState = BatchExportState(
                        isExporting = true,
                        currentIndex = 0,
                        totalCount = queue.size,
                        currentClipTitle = queue.first().title,
                        currentClipProgress = 0
                    )
                )
            }

            queue.forEachIndexed { idx, clip ->
                updateClipStatus(clip.id, ClipExportStatus.EXPORTING, clip.exportedUri)
                _uiState.update {
                    it.copy(
                        exportState = it.exportState.copy(
                            currentIndex = idx + 1,
                            currentClipTitle = "#${clip.rank} ${clip.title}",
                            currentClipProgress = 0
                        )
                    )
                }

                val result = VideoExporter.exportClip(
                    context = getApplication(),
                    sourceUri = video.uri,
                    sourceName = video.name,
                    clip = clip,
                    aspectRatio = aspectRatio
                ) { pct ->
                    _uiState.update {
                        it.copy(exportState = it.exportState.copy(currentClipProgress = pct))
                    }
                }

                if (result.isSuccess) {
                    completed++
                    updateClipStatus(clip.id, ClipExportStatus.DONE, result.getOrNull())
                } else {
                    failed++
                    lastError = result.exceptionOrNull()?.localizedMessage
                    updateClipStatus(clip.id, ClipExportStatus.FAILED, null)
                }
            }

            _uiState.update {
                it.copy(
                    exportState = BatchExportState(
                        isExporting = false,
                        currentIndex = queue.size,
                        totalCount = queue.size,
                        completedCount = completed,
                        failedCount = failed,
                        lastError = lastError
                    ),
                    toastMessage = when {
                        failed == 0 -> "$completed klip berhasil disimpan ke Galeri (Movies/ClipViral)!"
                        completed > 0 -> "$completed berhasil, $failed gagal. ${lastError ?: ""}"
                        else -> "Export gagal: ${lastError ?: "periksa format video"}"
                    }
                )
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        _uiState.update { state ->
            state.copy(
                exportState = BatchExportState(),
                clips = state.clips.map { clip ->
                    if (clip.exportStatus == ClipExportStatus.EXPORTING) {
                        clip.copy(exportStatus = ClipExportStatus.IDLE)
                    } else {
                        clip
                    }
                },
                toastMessage = "Export dibatalkan."
            )
        }
    }

    fun consumeToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    private fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    private fun updateClipStatus(clipId: String, status: ClipExportStatus, uri: Uri?) {
        _uiState.update { state ->
            state.copy(
                clips = state.clips.map { c ->
                    if (c.id == clipId) c.copy(exportStatus = status, exportedUri = uri) else c
                }
            )
        }
    }

    private fun readVideoMeta(uri: Uri): VideoMeta? {
        val ctx = getApplication<Application>()
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(ctx, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0

            var name = "video.mp4"
            var sizeBytes = 0L
            ctx.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) cursor.getString(nameIdx)?.let { name = it }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }

            if (durationMs <= 0L) null else VideoMeta(
                uri = uri,
                name = name,
                durationMs = durationMs,
                width = width,
                height = height,
                sizeBytes = sizeBytes,
                rotationDegrees = rotation
            )
        } catch (_: Throwable) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Throwable) {
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        _uiState.value.clips.forEach { it.thumbnail?.recycle() }
    }
}
