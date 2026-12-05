package com.videosplitter.pro.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast

object IntentHelpers {

    fun openOutputLocation(context: Context, folderUri: Uri?, isAudioOnly: Boolean = false) {
        if (folderUri != null) {
            openSafFolder(context, folderUri)
            return
        }
        try {
            val targetUri = if (isAudioOnly) {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
            val galleryIntent = Intent(Intent.ACTION_VIEW, targetUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(galleryIntent)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                if (isAudioOnly) "Saved in Music/VideoSplitterPro" else "Saved in Movies/VideoSplitterPro (Gallery)",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun openSafFolder(context: Context, folderUri: Uri) {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(folderUri, "vnd.android.document/directory")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Open folder with"))
        } catch (_: Exception) {
            try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    data = folderUri
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(
                    context,
                    "No file manager found that can open this folder",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun shareClipsInOrder(context: Context, clipUris: List<Uri>, isAudioOnly: Boolean = false) {
        if (clipUris.isEmpty()) {
            Toast.makeText(context, "No clips to share", Toast.LENGTH_SHORT).show()
            return
        }
        val mime = if (isAudioOnly) "audio/mp4" else "video/mp4"
        try {
            val shareIntent = if (clipUris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, clipUris.first())
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    clipData = ClipData.newUri(context.contentResolver, "Clip", clipUris.first())
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = mime
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(clipUris))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    // Attach ClipData in exact sequential playback order so receivers grant permissions to all URIs
                    val clip = ClipData.newUri(context.contentResolver, "Clip 1", clipUris.first())
                    for (i in 1 until clipUris.size) {
                        clip.addItem(ClipData.Item(clipUris[i]))
                    }
                    clipData = clip
                }
            }
            context.startActivity(
                Intent.createChooser(shareIntent, "Share ${clipUris.size} clips in order")
            )
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to share clips", Toast.LENGTH_SHORT).show()
        }
    }

    fun openClipExternally(context: Context, clipUri: Uri, isAudioOnly: Boolean = false) {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(clipUri, if (isAudioOnly) "audio/mp4" else "video/mp4")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Open clip with"))
        } catch (_: Exception) {
            Toast.makeText(context, "No media player available", Toast.LENGTH_SHORT).show()
        }
    }
}
