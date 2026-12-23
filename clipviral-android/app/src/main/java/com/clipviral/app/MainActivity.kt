package com.clipviral.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.clipviral.app.ui.MainViewModel
import com.clipviral.app.ui.screens.HomeScreen
import com.clipviral.app.ui.theme.ClipViralTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        setContent {
            ClipViralTheme {
                val state by viewModel.uiState.collectAsState()

                val videoPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        viewModel.onVideoSelected(uri)
                    }
                }

                val fallbackGetContentLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent()
                ) { uri ->
                    if (uri != null) {
                        viewModel.onVideoSelected(uri)
                    }
                }

                val launchPicker = {
                    if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(this)) {
                        videoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    } else {
                        fallbackGetContentLauncher.launch("video/*")
                    }
                }

                HomeScreen(
                    state = state,
                    onPickVideo = launchPicker,
                    onDurationPresetChange = viewModel::setDurationPreset,
                    onMaxClipsChange = viewModel::setMaxClips,
                    onAspectRatioChange = viewModel::setAspectRatio,
                    onStartScan = viewModel::startAutoScan,
                    onCancelScan = viewModel::cancelScan,
                    onToggleSelect = viewModel::toggleClipSelected,
                    onSelectAll = viewModel::selectAllClips,
                    onPreviewClip = viewModel::openPreview,
                    onDismissPreview = viewModel::closePreview,
                    onCopyCaption = viewModel::copyCaption,
                    onExportSingle = viewModel::exportSingleClip,
                    onExportSelected = viewModel::exportSelectedClips,
                    onCancelExport = viewModel::cancelExport,
                    onShareClip = viewModel::shareClip,
                    onConsumeToast = viewModel::consumeToast
                )
            }
        }
    }
}
