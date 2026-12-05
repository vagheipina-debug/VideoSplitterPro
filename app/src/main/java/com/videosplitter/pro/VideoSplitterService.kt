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
import com.videosplitter.pro.splitter.ExportedClip
import com.videosplitter.pro.splitter.SplitProgress
import com.videosplitter.pro.splitter.SplitRequest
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

        const val BROADCAST_PROGRESS = "com.videosplitter.pro.SPLIT_PROGRESS"
        const val BROADCAST_FINISHED = "com.videosplitter.pro.SPLIT_FINISHED"

        const val EXTRA_INPUT_URI = "input_uri"
        const val EXTRA_OUTPUT_DIR_URI = "output_dir_uri"
        const val EXTRA_SPLIT_REQUEST = "split_request"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    @Volatile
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
                val inputUri = intent.parcelableExtra<Uri>(EXTRA_INPUT_URI) ?: run {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val outputDirUri = intent.parcelableExtra<Uri>(EXTRA_OUTPUT_DIR_URI)
                val request = intent.serializableExtra<SplitRequest>(EXTRA_SPLIT_REQUEST) ?: SplitRequest()

                startForeground(NOTIFICATION_ID, buildNotification("Starting lossless export...", 0, 0, 0))
                startSplitting(inputUri, outputDirUri, request)
            }
            ACTION_CANCEL -> {
                isCancelled = true
                job?.cancel()
                // Notify UI immediately if cancellation originated from notification bar
                sendBroadcast(Intent(BROADCAST_FINISHED).apply {
                    setPackage(packageName)
                    putExtra("success", false)
                    putExtra("wasCancelled", true)
                    putExtra("clipsCreated", 0)
                    putExtra("error", "Export cancelled")
                    putExtra("timeMs", 0L)
                    putExtra("outputFolderDisplay", "")
                })
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startSplitting(
        inputUri: Uri,
        outputDirUri: Uri?,
        request: SplitRequest
    ) {
        job?.cancel()
        job = serviceScope.launch {
            val engine = VideoSplitterEngine(this@VideoSplitterService)

            val result = engine.splitVideo(
                inputUri = inputUri,
                outputDirUri = outputDirUri,
                request = request,
                onProgress = { progress ->
                    if (!isCancelled) {
                        updateNotification(progress)
                        sendBroadcast(Intent(BROADCAST_PROGRESS).apply {
                            setPackage(packageName)
                            putExtra("percent", progress.percent)
                            putExtra("currentClip", progress.currentClip)
                            putExtra("totalClips", progress.totalClips)
                            putExtra("status", progress.status)
                            putExtra("fileName", progress.currentFileName)
                            putExtra("etaMs", progress.estimatedRemainingMs)
                        })
                    }
                },
                isCancelled = { isCancelled || !isActive }
            )

            sendBroadcast(Intent(BROADCAST_FINISHED).apply {
                setPackage(packageName)
                putExtra("success", result.success)
                putExtra("wasCancelled", result.wasCancelled)
                putExtra("clipsCreated", result.clipsCreated)
                putExtra("error", result.errorMessage)
                putExtra("timeMs", result.totalTimeMs)
                putExtra("outputFolderDisplay", result.outputFolderDisplay)
                putParcelableArrayListExtra("outputUris", ArrayList(result.outputUris))
                putExtra("exportedClips", ArrayList<ExportedClip>(result.exportedClips))
            })

            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun updateNotification(progress: SplitProgress) {
        val notification = buildNotification(
            status = progress.status,
            percent = progress.percent,
            current = progress.currentClip,
            total = progress.totalClips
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
            101,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            102,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (total > 0) {
            "Clip $current/$total • $percent%"
        } else {
            status
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Video Splitter Pro")
            .setContentText(contentText)
            .setSubText(status)
            .setSmallIcon(android.R.drawable.ic_menu_crop)
            .setContentIntent(contentPending)
            .setProgress(100, percent.coerceIn(0, 100), total == 0)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelPending)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Video Splitting",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows live progress while splitting videos"
        }
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        super.onDestroy()
        isCancelled = true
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
