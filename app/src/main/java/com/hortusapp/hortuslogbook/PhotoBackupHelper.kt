package com.hortusapp.hortuslogbook

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class PhotoBackupHelper(private val context: Context) {

    companion object {
        const val PHOTOS_DIR = "photos"
        const val BACKUP_JSON = "backup.json"
        const val MAX_DIMENSION = 1920
        const val JPEG_QUALITY = 80
        private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
        private const val TAG = "PhotoBackupHelper"
    }

    fun isZipFile(uri: Uri): Boolean {
        return try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val header = ByteArray(4)
                val bytesRead = inputStream.read(header)
                bytesRead == 4 && header.contentEquals(ZIP_MAGIC)
            } ?: false
        } catch (e: Exception) {
            Log.e(TAG, "Error checking ZIP format", e)
            false
        }
    }

    fun compressPhoto(photoPath: String): ByteArray? {
        return try {
            val file = File(photoPath)
            if (!file.exists()) {
                Log.w(TAG, "Photo file not found: $photoPath")
                return null
            }

            // Decode bounds first
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(photoPath, options)

            // Calculate sample size for efficient loading
            val maxDim = maxOf(options.outWidth, options.outHeight)
            var sampleSize = 1
            while (maxDim / sampleSize > MAX_DIMENSION * 2) {
                sampleSize *= 2
            }

            // Decode with sample size
            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeFile(photoPath, decodeOptions) ?: return null

            // Scale down if still too large
            val scaledBitmap = if (bitmap.width > MAX_DIMENSION || bitmap.height > MAX_DIMENSION) {
                val scale = MAX_DIMENSION.toFloat() / maxOf(bitmap.width, bitmap.height)
                val newWidth = (bitmap.width * scale).toInt()
                val newHeight = (bitmap.height * scale).toInt()
                val scaled = Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
                if (scaled !== bitmap) bitmap.recycle()
                scaled
            } else {
                bitmap
            }

            // Compress to JPEG
            val outputStream = ByteArrayOutputStream()
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, outputStream)
            scaledBitmap.recycle()

            outputStream.toByteArray()
        } catch (e: Exception) {
            Log.e(TAG, "Error compressing photo: $photoPath", e)
            null
        }
    }

    fun createZipBackup(uri: Uri, jsonContent: String, photoPaths: List<String>): Boolean {
        return try {
            context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                writeZip(outputStream, jsonContent, photoPaths)
            } ?: run {
                Log.e(TAG, "Cannot open output stream for ZIP")
                return false
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error creating ZIP backup", e)
            false
        }
    }

    fun createZipBackupToFile(file: File, jsonContent: String, photoPaths: List<String>): Boolean {
        return try {
            file.outputStream().use { outputStream ->
                writeZip(outputStream, jsonContent, photoPaths)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error creating ZIP backup to file", e)
            false
        }
    }

    private fun writeZip(outputStream: java.io.OutputStream, jsonContent: String, photoPaths: List<String>) {
        ZipOutputStream(outputStream).use { zipOut ->
            // Add backup.json
            zipOut.putNextEntry(ZipEntry(BACKUP_JSON))
            zipOut.write(jsonContent.toByteArray(Charsets.UTF_8))
            zipOut.closeEntry()

            // Add each photo
            for (photoPath in photoPaths) {
                val file = File(photoPath)
                if (!file.exists()) continue

                val compressedData = compressPhoto(photoPath) ?: continue
                val entryName = "$PHOTOS_DIR/${file.name}"

                zipOut.putNextEntry(ZipEntry(entryName))
                zipOut.write(compressedData)
                zipOut.closeEntry()
            }
        }
    }

    fun extractZipBackup(uri: Uri): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                extractZipFromStream(inputStream)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error extracting ZIP backup", e)
            null
        }
    }

    fun extractZipBackupFromFile(file: File): String? {
        return try {
            file.inputStream().use { inputStream ->
                extractZipFromStream(inputStream)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error extracting ZIP backup from file", e)
            null
        }
    }

    private fun extractZipFromStream(inputStream: java.io.InputStream): String? {
        val picturesDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
            ?: return null

        var jsonContent: String? = null
        val extractedPhotos = mutableMapOf<String, String>()

        ZipInputStream(inputStream).use { zipIn ->
            var entry = zipIn.nextEntry
            while (entry != null) {
                when {
                    entry.name == BACKUP_JSON -> {
                        jsonContent = zipIn.readBytes().toString(Charsets.UTF_8)
                    }
                    entry.name.startsWith("$PHOTOS_DIR/") && !entry.isDirectory -> {
                        val fileName = entry.name.substringAfterLast("/")
                        val destFile = File(picturesDir, fileName)

                        val finalFile = getUniqueFile(destFile)

                        finalFile.outputStream().use { fileOut ->
                            zipIn.copyTo(fileOut)
                        }

                        extractedPhotos["$PHOTOS_DIR/$fileName"] = finalFile.absolutePath
                    }
                }
                zipIn.closeEntry()
                entry = zipIn.nextEntry
            }
        }

        var result = jsonContent ?: return null
        for ((relativePath, absolutePath) in extractedPhotos) {
            result = result.replace(
                "\"$relativePath\"",
                "\"${absolutePath.replace("\\", "\\\\").replace("\"", "\\\"")}\""
            )
        }

        return result
    }

    private fun getUniqueFile(file: File): File {
        if (!file.exists()) return file

        val baseName = file.nameWithoutExtension
        val extension = file.extension
        var counter = 1
        var candidate = file
        while (candidate.exists()) {
            candidate = File(file.parent, "${baseName}_$counter.$extension")
            counter++
        }
        return candidate
    }

    fun collectPhotoPaths(backup: BackupManager.BackupData): List<String> {
        val paths = mutableListOf<String>()
        backup.seeds.forEach { it.photoPath?.let { path -> paths.add(path) } }
        backup.perennials.forEach { it.photoPath?.let { path -> paths.add(path) } }
        backup.notes.forEach { it.photoPath?.let { path -> paths.add(path) } }
        return paths.distinct()
    }

    fun replaceAbsolutePathsWithRelative(jsonContent: String, photoPaths: List<String>): String {
        var result = jsonContent
        for (path in photoPaths) {
            val fileName = File(path).name
            val relativePath = "$PHOTOS_DIR/$fileName"
            val escapedAbsolute = path.replace("\\", "\\\\").replace("\"", "\\\"")
            result = result.replace("\"$escapedAbsolute\"", "\"$relativePath\"")
        }
        return result
    }
}
