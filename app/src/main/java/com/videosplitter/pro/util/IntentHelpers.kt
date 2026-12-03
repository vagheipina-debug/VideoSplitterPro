package com.videosplitter.pro.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

object IntentHelpers {

    fun openOutputFolder(context: Context, folderUri: Uri?) {
        if (folderUri == null) {
            Toast.makeText(context, "No output folder selected", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(folderUri, "vnd.android.document/directory")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Open folder with"))
        } catch (e: Exception) {
            try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    data = folderUri
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e2: Exception) {
                Toast.makeText(
                    context,
                    "No file manager found that can open this folder",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun shareClips(context: Context, clipUris: List<Uri>) {
        if (clipUris.isEmpty()) {
            Toast.makeText(context, "No clips to share", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val shareIntent = Intent().apply {
                action = Intent.ACTION_SEND_MULTIPLE
                type = "video/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(clipUris))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(shareIntent, "Share video clips")
            )
        } catch (e: Exception) {
            Toast.makeText(context, "Unable to share clips", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareFromFolder(context: Context, folderUri: Uri?) {
        openOutputFolder(context, folderUri)
    }
}
