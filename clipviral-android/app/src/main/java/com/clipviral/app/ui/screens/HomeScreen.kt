package com.clipviral.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropPortrait
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clipviral.app.data.ClipDurationPreset
import com.clipviral.app.data.DetectionConfig
import com.clipviral.app.data.ExportAspectRatio
import com.clipviral.app.data.VideoMeta
import com.clipviral.app.data.ViralClip
import com.clipviral.app.data.formatFileSize
import com.clipviral.app.data.formatTimeMs
import com.clipviral.app.ui.MainUiState
import com.clipviral.app.ui.components.ClipCard
import com.clipviral.app.ui.components.EnergyWaveform
import com.clipviral.app.ui.components.VideoPreviewDialog
import com.clipviral.app.ui.theme.AccentCyan
import com.clipviral.app.ui.theme.AccentPink
import com.clipviral.app.ui.theme.AccentViolet
import com.clipviral.app.ui.theme.BgDark
import com.clipviral.app.ui.theme.ScoreEmerald
import com.clipviral.app.ui.theme.SurfaceCard
import com.clipviral.app.ui.theme.SurfaceCardElevated
import com.clipviral.app.ui.theme.SurfaceStroke
import com.clipviral.app.ui.theme.TextMuted
import com.clipviral.app.ui.theme.TextPrimary
import com.clipviral.app.ui.theme.TextSecondary

@Composable
fun HomeScreen(
    state: MainUiState,
    onPickVideo: () -> Unit,
    onDurationPresetChange: (ClipDurationPreset) -> Unit,
    onMaxClipsChange: (Int) -> Unit,
    onAspectRatioChange: (ExportAspectRatio) -> Unit,
    onStartScan: () -> Unit,
    onCancelScan: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onPreviewClip: (ViralClip) -> Unit,
    onDismissPreview: () -> Unit,
    onCopyCaption: (ViralClip) -> Unit,
    onExportSingle: (ViralClip) -> Unit,
    onExportSelected: () -> Unit,
    onCancelExport: () -> Unit,
    onShareClip: (ViralClip) -> Unit,
    onConsumeToast: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onConsumeToast()
        }
    }

    Scaffold(
        containerColor = BgDark,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = SurfaceCardElevated,
                    contentColor = TextPrimary,
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        bottomBar = {
            AnimatedVisibility(visible = state.clips.isNotEmpty() || state.exportState.isExporting) {
                BatchExportBar(
                    selectedCount = state.selectedClips.size,
                    aspectRatio = state.config.aspectRatio,
                    exportState = state.exportState,
                    onExportSelected = onExportSelected,
                    onCancelExport = onCancelExport
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = if (state.clips.isNotEmpty()) 110.dp else 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item {
                BrandHeader()
            }

            // Pick video hero or loaded video summary card
            item {
                if (state.video == null) {
                    UploadHeroCard(onPickVideo = onPickVideo)
                } else {
                    LoadedVideoCard(
                        video = state.video,
                        isScanning = state.isScanning,
                        onPickVideo = onPickVideo,
                        onRescan = onStartScan
                    )
                }
            }

            // Settings card (Duration, Count, Aspect Ratio)
            item {
                DetectionSettingsCard(
                    config = state.config,
                    hasVideo = state.video != null,
                    isScanning = state.isScanning,
                    onDurationPresetChange = onDurationPresetChange,
                    onMaxClipsChange = onMaxClipsChange,
                    onAspectRatioChange = onAspectRatioChange,
                    onRescan = onStartScan
                )
            }

            // Scanning progress card
            if (state.isScanning) {
                item {
                    ScanningProgressCard(
                        message = state.scanMessage,
                        progress = state.scanProgress,
                        onCancel = onCancelScan
                    )
                }
            }

            // Energy waveform visualization
            if (state.hasScanned && state.energyCurve.isNotEmpty() && state.video != null) {
                item {
                    EnergyWaveform(
                        energyCurve = state.energyCurve,
                        clips = state.clips,
                        durationMs = state.video.durationMs
                    )
                }
            }

            // Results section header
            if (state.clips.isNotEmpty()) {
                item {
                    val allSelected = state.clips.all { it.isSelected }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Klip Viral Otomatis (${state.clips.size})",
                                color = TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Siap upload tanpa edit • Diurutkan dari skor tertinggi",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        TextButton(onClick = { onSelectAll(!allSelected) }) {
                            Text(
                                text = if (allSelected) "Batal Semua" else "Pilih Semua",
                                color = AccentPink,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                items(state.clips, key = { it.id }) { clip ->
                    ClipCard(
                        clip = clip,
                        aspectRatio = state.config.aspectRatio,
                        isBusyExporting = state.exportState.isExporting,
                        onToggleSelect = { onToggleSelect(clip.id) },
                        onPreview = { onPreviewClip(clip) },
                        onCopyCaption = { onCopyCaption(clip) },
                        onExportSingle = { onExportSingle(clip) },
                        onShare = { onShareClip(clip) }
                    )
                }
            } else if (state.video == null) {
                item {
                    FeatureHighlightsRow()
                }
            }
        }
    }

    // Full-screen clip preview modal with ExoPlayer
    val preview = state.previewClip
    val video = state.video
    if (preview != null && video != null) {
        VideoPreviewDialog(
            videoUri = video.uri,
            clip = preview,
            aspectRatio = state.config.aspectRatio,
            onDismiss = onDismissPreview,
            onCopyCaption = { onCopyCaption(preview) },
            onExport = { onExportSingle(preview) }
        )
    }
}

@Composable
private fun BrandHeader() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        Brush.linearGradient(listOf(AccentViolet, AccentPink)),
                        RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "ClipViral",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp
                )
                Text(
                    text = "Auto Clipper Tanpa Edit",
                    color = TextSecondary,
                    fontSize = 11.5.sp
                )
            }
        }

        Box(
            modifier = Modifier
                .background(ScoreEmerald.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                .border(1.dp, ScoreEmerald.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Text(
                text = "100% Offline",
                color = ScoreEmerald,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun UploadHeroCard(onPickVideo: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF1A1432), SurfaceCard)),
                RoundedCornerShape(22.dp)
            )
            .border(
                1.2.dp,
                Brush.linearGradient(listOf(AccentViolet.copy(alpha = 0.8f), AccentPink.copy(alpha = 0.6f))),
                RoundedCornerShape(22.dp)
            )
            .clickable { onPickVideo() }
            .padding(horizontal = 22.dp, vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .background(
                    Brush.linearGradient(listOf(AccentViolet.copy(alpha = 0.28f), AccentPink.copy(alpha = 0.28f))),
                    CircleShape
                )
                .border(1.dp, AccentPink.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.UploadFile,
                contentDescription = "Pilih Video",
                tint = Color.White,
                modifier = Modifier.size(34.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Pilih Video dari Galeri",
            color = TextPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Otomatis deteksi momen paling pecah dari lonjakan audio, perubahan adegan & energi visual. Langsung jadi klip siap upload!",
            color = TextSecondary,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(18.dp))

        Button(
            onClick = onPickVideo,
            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
            contentPadding = PaddingValues(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(
                    Brush.horizontalGradient(listOf(AccentViolet, AccentPink)),
                    RoundedCornerShape(14.dp)
                )
        ) {
            Icon(Icons.Rounded.VideoFile, contentDescription = null, tint = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Pilih Video & Auto Clip",
                color = Color.White,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Mendukung MP4, MOV, MKV, WebM • Tanpa API Key & Gratis",
            color = TextMuted,
            fontSize = 10.5.sp
        )
    }
}

@Composable
private fun LoadedVideoCard(
    video: VideoMeta,
    isScanning: Boolean,
    onPickVideo: () -> Unit,
    onRescan: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceCard, RoundedCornerShape(16.dp))
            .border(1.dp, SurfaceStroke, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .background(AccentViolet.copy(alpha = 0.2f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Movie, contentDescription = null, tint = AccentPink, modifier = Modifier.size(26.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.name,
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${formatTimeMs(video.durationMs)} • ${video.aspectLabel} • ${formatFileSize(video.sizeBytes)}",
                color = AccentCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        OutlinedButton(
            onClick = onPickVideo,
            enabled = !isScanning,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.height(34.dp)
        ) {
            Text("Ganti", fontSize = 11.5.sp)
        }
        if (!isScanning) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(SurfaceCardElevated, RoundedCornerShape(10.dp))
                    .border(1.dp, SurfaceStroke, RoundedCornerShape(10.dp))
                    .clickable { onRescan() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Scan ulang", tint = TextPrimary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun DetectionSettingsCard(
    config: DetectionConfig,
    hasVideo: Boolean,
    isScanning: Boolean,
    onDurationPresetChange: (ClipDurationPreset) -> Unit,
    onMaxClipsChange: (Int) -> Unit,
    onAspectRatioChange: (ExportAspectRatio) -> Unit,
    onRescan: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceCard, RoundedCornerShape(16.dp))
            .border(1.dp, SurfaceStroke, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Pengaturan Auto-Clip",
            color = TextPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
        )

        // Duration chips
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Durasi Klip", color = TextSecondary, fontSize = 11.sp)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                ClipDurationPreset.entries.forEach { preset ->
                    OptionChip(
                        label = preset.label,
                        selected = config.durationPreset == preset,
                        onClick = { onDurationPresetChange(preset) }
                    )
                }
            }
        }

        // Max clips count chips
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Jumlah Klip Maksimal", color = TextSecondary, fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(3, 5, 8, 10).forEach { count ->
                    OptionChip(
                        label = "$count klip",
                        selected = config.maxClips == count,
                        onClick = { onMaxClipsChange(count) }
                    )
                }
            }
        }

        // Aspect ratio toggle
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Rasio Output", color = TextSecondary, fontSize = 11.sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExportAspectRatio.entries.forEach { ratio ->
                    val selected = config.aspectRatio == ratio
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                if (selected) AccentViolet.copy(alpha = 0.24f) else SurfaceCardElevated,
                                RoundedCornerShape(10.dp)
                            )
                            .border(
                                1.dp,
                                if (selected) AccentViolet else SurfaceStroke,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onAspectRatioChange(ratio) }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (ratio == ExportAspectRatio.VERTICAL_9_16) {
                                Icons.Rounded.Smartphone
                            } else {
                                Icons.Rounded.CropPortrait
                            },
                            contentDescription = null,
                            tint = if (selected) Color.White else TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (ratio == ExportAspectRatio.VERTICAL_9_16) "9:16 Vertikal" else "Rasio Asli",
                            color = if (selected) Color.White else TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        if (hasVideo && !isScanning) {
            Button(
                onClick = onRescan,
                colors = ButtonDefaults.buttonColors(containerColor = SurfaceCardElevated),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .border(1.dp, AccentViolet.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AccentPink, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Scan Ulang dengan Pengaturan Ini", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun OptionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .background(
                if (selected) Brush.horizontalGradient(listOf(AccentViolet, AccentPink)) else Brush.horizontalGradient(
                    listOf(SurfaceCardElevated, SurfaceCardElevated)
                ),
                RoundedCornerShape(10.dp)
            )
            .border(
                1.dp,
                if (selected) Color.Transparent else SurfaceStroke,
                RoundedCornerShape(10.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun ScanningProgressCard(
    message: String,
    progress: Float,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF17132B), RoundedCornerShape(16.dp))
            .border(1.dp, AccentViolet.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AccentPink, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "AI Lokal Sedang Bekerja...",
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "${(progress * 100).toInt()}%",
                color = AccentCyan,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = message, color = TextSecondary, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = AccentPink,
            trackColor = SurfaceCardElevated,
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCancel) {
                Text("Batal Scan", color = TextSecondary, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun FeatureHighlightsRow() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Yang Dilakukan Otomatis:",
            color = TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 2.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniFeatureCard("Auto Deteksi", "Audio + Visual + Hook", AccentPink, Modifier.weight(1f))
            MiniFeatureCard("Crop 9:16", "Atau Rasio Asli", AccentCyan, Modifier.weight(1f))
            MiniFeatureCard("Batch Export", "Banyak klip sekaligus", ScoreEmerald, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MiniFeatureCard(title: String, subtitle: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(SurfaceCard, RoundedCornerShape(14.dp))
            .border(1.dp, SurfaceStroke, RoundedCornerShape(14.dp))
            .padding(11.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(title, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(2.dp))
        Text(subtitle, color = TextSecondary, fontSize = 10.sp, lineHeight = 13.sp)
    }
}

@Composable
private fun BatchExportBar(
    selectedCount: Int,
    aspectRatio: ExportAspectRatio,
    exportState: com.clipviral.app.data.BatchExportState,
    onExportSelected: () -> Unit,
    onCancelExport: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xF0121220))
            .border(1.dp, SurfaceStroke)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        if (exportState.isExporting) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Export ${exportState.currentIndex}/${exportState.totalCount}: ${exportState.currentClipTitle}",
                        color = TextPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Menyimpan ke Movies/ClipViral (${exportState.currentClipProgress}%)",
                        color = AccentCyan,
                        fontSize = 11.sp
                    )
                }
                TextButton(onClick = onCancelExport) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Batal", color = TextSecondary, fontSize = 12.sp)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { (exportState.currentClipProgress / 100f).coerceIn(0f, 1f) },
                color = AccentPink,
                trackColor = SurfaceCardElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
        } else {
            Button(
                onClick = onExportSelected,
                enabled = selectedCount > 0,
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                contentPadding = PaddingValues(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .background(
                        if (selectedCount > 0) {
                            Brush.horizontalGradient(listOf(AccentViolet, AccentPink))
                        } else {
                            Brush.horizontalGradient(listOf(SurfaceCardElevated, SurfaceCardElevated))
                        },
                        RoundedCornerShape(14.dp)
                    )
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (selectedCount > 0) {
                        "Export $selectedCount Klip (${aspectRatio.shortLabel}) ke Galeri"
                    } else {
                        "Pilih Minimal 1 Klip untuk Export"
                    },
                    color = if (selectedCount > 0) Color.White else TextMuted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
