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
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.videosplitter.pro.ui.VideoSplitterApp
import com.videosplitter.pro.ui.theme.VideoSplitterProTheme

class MainActivity : ComponentActivity() {

    private val viewModel: SplitterViewModel by viewModels()

    private val videoPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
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
    ) { /* handled */ }

    private val progressReceiver = object : BroadcastReceiver() {
        @Suppress("DEPRECATION")
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "SPLIT_PROGRESS" -> {
                    viewModel.updateProgress(
                        percent = intent.getIntExtra("percent", 0),
                        currentClip = intent.getIntExtra("currentClip", 0),
                        totalClips = intent.getIntExtra("totalClips", 0),
                        status = intent.getStringExtra("status") ?: "",
                        fileName = intent.getStringExtra("fileName") ?: "",
                        etaMs = intent.getLongExtra("etaMs", 0L)
                    )
                }
                "SPLIT_FINISHED" -> {
                    val uris: List<Uri> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableArrayListExtra("outputUris", Uri::class.java) ?: emptyList()
                    } else {
                        intent.getParcelableArrayListExtra<Uri>("outputUris") ?: emptyList()
                    }
                    viewModel.onSplitFinished(
                        success = intent.getBooleanExtra("success", false),
                        clipsCreated = intent.getIntExtra("clipsCreated", 0),
                        outputUris = uris,
                        error = intent.getStringExtra("error"),
                        timeMs = intent.getLongExtra("timeMs", 0L)
                    )
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val filter = IntentFilter().apply {
            addAction("SPLIT_PROGRESS")
            addAction("SPLIT_FINISHED")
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
            val uiState by viewModel.uiState.collectAsState()
            VideoSplitterProTheme(appTheme = uiState.appTheme) {
                VideoSplitterApp(
                    viewModel = viewModel,
                    onSelectVideo = {
                        videoPicker.launch(arrayOf("video/*"))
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
        val intent = Intent(this, VideoSplitterService::class.java).apply {
            action = VideoSplitterService.ACTION_START
            putExtra(VideoSplitterService.EXTRA_INPUT_URI, state.selectedVideoUri)
            putExtra(VideoSplitterService.EXTRA_OUTPUT_DIR_URI, state.outputFolderUri)
            putExtra(VideoSplitterService.EXTRA_CLIP_DURATION, state.clipDurationSec)
            putExtra(VideoSplitterService.EXTRA_NAMING_CONFIG, state.namingConfig)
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
        unregisterReceiver(progressReceiver)
    }
}
