package com.hortusapp.hortuslogbook

import android.content.Context
import android.os.Environment
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

object PhotoUtils {
    fun createImageFile(context: Context, prefix: String): File {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val storageDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
        return File.createTempFile(
            "${prefix}_${timeStamp}_",
            ".jpg",
            storageDir
        )
    }

    fun deletePhoto(photoPath: String) {
        try {
            File(photoPath).delete()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun cleanupOldPhoto(oldPath: String?, newPath: String?) {
        if (oldPath != null && oldPath != newPath) {
            deletePhoto(oldPath)
        }
    }
}