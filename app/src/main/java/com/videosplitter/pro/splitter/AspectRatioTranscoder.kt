package com.videosplitter.pro.splitter

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@OptIn(UnstableApi::class)
object AspectRatioTranscoder {

    /**
     * Hardware-accelerated segment trim + aspect-ratio conversion (e.g. 9:16 Fill / 9:16 Fit)
     * powered by Jetpack Media3 Transformer.
     */
    suspend fun exportSegmentToTempFile(
        context: Context,
        inputUri: Uri,
        startMs: Long,
        endMs: Long,
        aspectRatio: VideoAspectRatio,
        tempOutputFile: File,
        onSegmentProgress: (Int) -> Unit,
        isCancelled: () -> Boolean
    ): File = withContext(Dispatchers.Main) {
        if (tempOutputFile.exists()) {
            tempOutputFile.delete()
        }

        val clippingConfig = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(startMs.coerceAtLeast(0L))
            .setEndPositionMs(endMs.coerceAtLeast(startMs + 250L))
            .build()

        val mediaItem = MediaItem.Builder()
            .setUri(inputUri)
            .setClippingConfiguration(clippingConfig)
            .build()

        val videoEffects = mutableListOf<Effect>()
        aspectRatio.aspectRatio?.let { ratio ->
            val layout = if (aspectRatio.cropToFill) {
                Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            } else {
                Presentation.LAYOUT_SCALE_TO_FIT
            }
            videoEffects.add(Presentation.createForAspectRatio(ratio, layout))
        }

        val editedMediaItem = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        var pollingJob: Job? = null

        try {
            suspendCancellableCoroutine<Unit> { continuation ->
                val transformer = Transformer.Builder(context)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            pollingJob?.cancel()
                            onSegmentProgress(100)
                            if (continuation.isActive) {
                                continuation.resume(Unit)
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            pollingJob?.cancel()
                            if (continuation.isActive) {
                                continuation.resumeWithException(exportException)
                            }
                        }
                    })
                    .build()

                continuation.invokeOnCancellation {
                    pollingJob?.cancel()
                    try {
                        transformer.cancel()
                    } catch (_: Exception) {}
                }

                transformer.start(editedMediaItem, tempOutputFile.absolutePath)

                val progressHolder = ProgressHolder()
                pollingJob = launch(Dispatchers.Main) {
                    while (isActive && continuation.isActive) {
                        if (isCancelled()) {
                            try {
                                transformer.cancel()
                            } catch (_: Exception) {}
                            if (continuation.isActive) {
                                continuation.resumeWithException(CancellationException("Cancelled by user"))
                            }
                            break
                        }
                        val state = transformer.getProgress(progressHolder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onSegmentProgress(progressHolder.progress.coerceIn(0, 99))
                        }
                        delay(200L)
                    }
                }
            }
        } catch (e: Exception) {
            pollingJob?.cancel()
            if (tempOutputFile.exists()) {
                tempOutputFile.delete()
            }
            throw e
        }

        tempOutputFile
    }
}
