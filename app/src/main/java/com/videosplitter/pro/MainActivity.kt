package com.videosplitter.pro

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.videosplitter.pro.splitter.ExportedClip
import com.videosplitter.pro.ui.VideoSplitterApp
import com.videosplitter.pro.ui.theme.VideoSplitterProTheme

class MainActivity : ComponentActivity() {

    private val viewModel: SplitterViewModel by viewModels()

    // Google Play Policy compliant zero-permission Android Photo Picker for videos
    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            try {
                contentResolver.takePersistableUriPermission(
                    it, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}
            viewModel.onVideoSelected(it, this)
        }
    }

    private val folderPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            try {
                contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {}
            viewModel.onOutputFolderSelected(it)
        }
    }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* handled gracefully */ }

    private val progressReceiver = object : BroadcastReceiver() {
        @Suppress("DEPRECATION", "UNCHECKED_CAST")
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                VideoSplitterService.BROADCAST_PROGRESS -> {
                    viewModel.updateProgress(
                        percent = intent.getIntExtra("percent", 0),
                        currentClip = intent.getIntExtra("currentClip", 0),
                        totalClips = intent.getIntExtra("totalClips", 0),
                        status = intent.getStringExtra("status") ?: "",
                        fileName = intent.getStringExtra("fileName") ?: "",
                        etaMs = intent.getLongExtra("etaMs", 0L)
                    )
                }
                VideoSplitterService.BROADCAST_FINISHED -> {
                    val uris: List<Uri> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableArrayListExtra("outputUris", Uri::class.java) ?: emptyList()
                    } else {
                        intent.getParcelableArrayListExtra<Uri>("outputUris") ?: emptyList()
                    }
                    val exportedClips: List<ExportedClip> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        (intent.getSerializableExtra("exportedClips", ArrayList::class.java) as? List<ExportedClip>)
                            ?: emptyList()
                    } else {
                        (intent.getSerializableExtra("exportedClips") as? List<ExportedClip>) ?: emptyList()
                    }
                    viewModel.onSplitFinished(
                        success = intent.getBooleanExtra("success", false),
                        wasCancelled = intent.getBooleanExtra("wasCancelled", false),
                        clipsCreated = intent.getIntExtra("clipsCreated", 0),
                        outputUris = uris,
                        exportedClips = exportedClips,
                        outputFolderDisplay = intent.getStringExtra("outputFolderDisplay") ?: "",
                        error = intent.getStringExtra("error"),
                        timeMs = intent.getLongExtra("timeMs", 0L)
                    )
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val filter = IntentFilter().apply {
            addAction(VideoSplitterService.BROADCAST_PROGRESS)
            addAction(VideoSplitterService.BROADCAST_FINISHED)
        }
        ContextCompat.registerReceiver(
            this, progressReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            VideoSplitterProTheme(appTheme = uiState.appTheme) {
                VideoSplitterApp(
                    viewModel = viewModel,
                    onSelectVideo = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    onSelectFolder = {
                        folderPicker.launch(null)
                    },
                    onStartSplitting = { startSplitterService() },
                    onCancel = { cancelSplitterService() }
                )
            }
        }
    }

    private fun startSplitterService() {
        val state = viewModel.uiState.value
        val request = viewModel.buildSplitRequest(this)
        if (request == null || state.selectedVideoUri == null) {
            val warning = viewModel.uiState.value.storageWarning ?: "Select a video before splitting"
            Toast.makeText(this, warning, Toast.LENGTH_LONG).show()
            return
        }

        val intent = Intent(this, VideoSplitterService::class.java).apply {
            action = VideoSplitterService.ACTION_START
            putExtra(VideoSplitterService.EXTRA_INPUT_URI, state.selectedVideoUri)
            state.outputFolderUri?.let {
                putExtra(VideoSplitterService.EXTRA_OUTPUT_DIR_URI, it)
            }
            putExtra(VideoSplitterService.EXTRA_SPLIT_REQUEST, request)
        }
        ContextCompat.startForegroundService(this, intent)
        viewModel.setProcessing(true)
    }

    private fun cancelSplitterService() {
        val intent = Intent(this, VideoSplitterService::class.java).apply {
            action = VideoSplitterService.ACTION_CANCEL
        }
        startService(intent)
        viewModel.setProcessing(false)
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(progressReceiver)
        } catch (_: Exception) {}
    }
}
