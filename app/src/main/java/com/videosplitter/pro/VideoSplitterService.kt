package com.videosplitter.pro

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.videosplitter.pro.splitter.NamingConfig
import com.videosplitter.pro.splitter.SplitProgress
import com.videosplitter.pro.splitter.VideoSplitterEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class VideoSplitterService : Service() {

    companion object {
        const val CHANNEL_ID = "video_splitter_channel"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "ACTION_START"
        const val ACTION_CANCEL = "ACTION_CANCEL"

        const val EXTRA_INPUT_URI = "input_uri"
        const val EXTRA_OUTPUT_DIR_URI = "output_dir_uri"
        const val EXTRA_CLIP_DURATION = "clip_duration"
        const val EXTRA_NAMING_CONFIG = "naming_config"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var isCancelled = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                isCancelled = false
                val inputUri = intent.parcelableExtra<Uri>(EXTRA_INPUT_URI) ?: return START_NOT_STICKY
                val outputDirUri = intent.parcelableExtra<Uri>(EXTRA_OUTPUT_DIR_URI) ?: return START_NOT_STICKY
                val clipDuration = intent.getLongExtra(EXTRA_CLIP_DURATION, 60L)
                val namingConfig = intent.serializableExtra<NamingConfig>(EXTRA_NAMING_CONFIG) ?: NamingConfig()

                startForeground(NOTIFICATION_ID, buildNotification("Starting...", 0, 0, 0))
                startSplitting(inputUri, outputDirUri, clipDuration, namingConfig)
            }
            ACTION_CANCEL -> {
                isCancelled = true
                job?.cancel()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startSplitting(
        inputUri: Uri,
        outputDirUri: Uri,
        clipDurationSec: Long,
        namingConfig: NamingConfig
    ) {
        job = serviceScope.launch {
            val engine = VideoSplitterEngine(this@VideoSplitterService)

            val result = engine.splitVideo(
                inputUri = inputUri,
                outputDirUri = outputDirUri,
                clipDurationSec = clipDurationSec,
                namingConfig = namingConfig,
                onProgress = { progress ->
                    updateNotification(progress)
                    sendBroadcast(Intent("SPLIT_PROGRESS").apply {
                        setPackage(packageName)
                        putExtra("percent", progress.percent)
                        putExtra("currentClip", progress.currentClip)
                        putExtra("totalClips", progress.totalClips)
                        putExtra("status", progress.status)
                        putExtra("fileName", progress.currentFileName)
                        putExtra("etaMs", progress.estimatedRemainingMs)
                    })
                },
                isCancelled = { isCancelled || !isActive }
            )

            sendBroadcast(Intent("SPLIT_FINISHED").apply {
                setPackage(packageName)
                putExtra("success", result.success)
                putExtra("clipsCreated", result.clipsCreated)
                putExtra("error", result.errorMessage)
                putExtra("timeMs", result.totalTimeMs)
                putParcelableArrayListExtra("outputUris", ArrayList(result.outputUris))
            })

            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun updateNotification(progress: SplitProgress) {
        val notification = buildNotification(
            progress.status,
            progress.percent,
            progress.currentClip,
            progress.totalClips
        )
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification)
    }

    private fun buildNotification(
        status: String,
        percent: Int,
        current: Int,
        total: Int
    ): Notification {
        val cancelIntent = Intent(this, VideoSplitterService::class.java).apply {
            action = ACTION_CANCEL
        }
        val cancelPending = PendingIntent.getService(
            this,
            0,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Video Splitter Pro")
            .setContentText(if (total > 0) "$status ($current/$total)" else status)
            .setSmallIcon(android.R.drawable.ic_menu_crop)
            .setProgress(100, percent, false)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_delete, "Cancel", cancelPending)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Video Splitting",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows progress while splitting videos"
        }
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        super.onDestroy()
        job?.cancel()
        serviceScope.cancel()
    }

    @Suppress("DEPRECATION")
    private inline fun <reified T> Intent.parcelableExtra(key: String): T? = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> getParcelableExtra(key, T::class.java)
        else -> getParcelableExtra(key) as? T
    }

    @Suppress("DEPRECATION")
    private inline fun <reified T : java.io.Serializable> Intent.serializableExtra(key: String): T? = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> getSerializableExtra(key, T::class.java)
        else -> getSerializableExtra(key) as? T
    }
}
