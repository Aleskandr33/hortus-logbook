package com.hortusapp.hortuslogbook

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import android.util.Log
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.viewbinding.ViewBinding
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileOutputStream


class PhotoManager(
    private val context: Context,
    parentBinding: ViewBinding,
    private val lifecycleScope: CoroutineScope,
    private val onPhotoTaken: (String) -> Unit,
    private val onPhotoDeleted: (() -> Unit)? = null
) {
    private val photoImageView: ImageView = (parentBinding.root).findViewById(R.id.photoImageView)
    private val photoPlaceholder: ImageView = (parentBinding.root).findViewById(R.id.photoPlaceholder)
    private val photoLoadingIndicator: ProgressBar = (parentBinding.root).findViewById(R.id.photoLoadingIndicator)
    private val addPhotoButton: MaterialButton = (parentBinding.root).findViewById(R.id.addPhotoButton)
    private val photoCardView: MaterialCardView = (parentBinding.root).findViewById(R.id.photoCardView)
    private val deletePhotoButton: MaterialButton? = (parentBinding.root).findViewById(R.id.deletePhotoButton)

    init {
        photoCardView.visibility = View.GONE
        deletePhotoButton?.setOnClickListener {
            MaterialAlertDialogBuilder(context)
                .setTitle(R.string.delete_photo)
                .setMessage(R.string.delete_photo_confirm)
                .setPositiveButton(R.string.delete_photo_yes) { _, _ ->
                    clearPhoto()
                    onPhotoDeleted?.invoke()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    fun clearPhoto() {
        photoImageView.setImageBitmap(null)
        hidePhotoContainer()
    }

    private var pendingCameraPhotoPath: String? = null

    fun handleCameraPhoto(prefix: String): Uri {
        val photoFile = PhotoUtils.createImageFile(context, prefix)
        pendingCameraPhotoPath = photoFile.absolutePath
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            photoFile
        )
    }

    private fun fixImageRotation(photoPath: String) {
        try {
            val exif = ExifInterface(photoPath)
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_UNDEFINED
            )

            val bitmap = BitmapFactory.decodeFile(photoPath)
            val rotatedBitmap = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> rotateImage(bitmap, 90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> rotateImage(bitmap, 180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> rotateImage(bitmap, 270f)
                else -> bitmap
            }

            // Sauvegarder l'image corrigée
            FileOutputStream(photoPath).use { out ->
                rotatedBitmap.compress(Bitmap.CompressFormat.JPEG, 100, out)
            }

            // Nettoyer les bitmaps
            if (bitmap != rotatedBitmap) {
                bitmap.recycle()
                rotatedBitmap.recycle()
            }
        } catch (e: Exception) {
            Log.e("PhotoManager", "Erreur lors de la correction de la rotation", e)
        }
    }

    private fun rotateImage(source: Bitmap, angle: Float): Bitmap {
        val matrix = Matrix()
        matrix.postRotate(angle)
        return Bitmap.createBitmap(
            source, 0, 0,
            source.width, source.height,
            matrix, true
        )
    }

    fun loadExistingPhoto(photoPath: String?) {
        photoPath?.let { path ->
            showLoading()
            lifecycleScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        fixImageRotation(path)
                        val bitmap = BitmapFactory.decodeFile(path)
                        withContext(Dispatchers.Main) {
                            if (bitmap != null) {
                                photoImageView.setImageBitmap(bitmap)
                                showPhoto()
                            } else {
                                hidePhotoContainer()
                            }
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        hidePhotoContainer()
                        Toast.makeText(context, R.string.error_loading_photo, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } ?: hidePhotoContainer()
    }

    fun handleGalleryImage(uri: Uri) {
        showLoading()
        lifecycleScope.launch {
            try {
                val photoFile = PhotoUtils.createImageFile(context, "GALLERY")
                val photoPath = photoFile.absolutePath

                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(photoFile).use { output ->
                            input.copyTo(output)
                        }
                    }

                    fixImageRotation(photoPath)
                    val bitmap = BitmapFactory.decodeFile(photoPath)

                    withContext(Dispatchers.Main) {
                        if (bitmap != null) {
                            photoImageView.setImageBitmap(bitmap)
                            showPhoto()
                            onPhotoTaken(photoPath)
                        } else {
                            hidePhotoContainer()
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    hidePhotoContainer()
                    Toast.makeText(context, R.string.error_loading_photo, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun updatePhotoAfterCapture(success: Boolean) {
        val photoPath = pendingCameraPhotoPath
        pendingCameraPhotoPath = null
        // Certaines caméras retournent success=false même si la photo a bien été écrite.
        val photoReady = success || (photoPath != null && java.io.File(photoPath).let { it.exists() && it.length() > 0 })
        if (photoReady && photoPath != null) {
            showLoading()
            lifecycleScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        fixImageRotation(photoPath)
                        val bitmap = BitmapFactory.decodeFile(photoPath)
                        withContext(Dispatchers.Main) {
                            if (bitmap != null) {
                                photoImageView.setImageBitmap(bitmap)
                                showPhoto()
                                onPhotoTaken(photoPath)
                            } else {
                                hidePhotoContainer()
                            }
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        hidePhotoContainer()
                        Toast.makeText(context, R.string.error_loading_photo, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } else {
            hidePhotoContainer()
        }
    }

    fun getPendingCameraPhotoPath(): String? = pendingCameraPhotoPath

    fun clearPendingCameraPhotoPath() {
        pendingCameraPhotoPath = null
    }

    /**
     * Vérifie si une photo existe réellement à ce chemin (taille > 0).
     * Utile quand success=false mais que la caméra a quand même écrit le fichier
     * (comportement de certains fabricants : Samsung, Xiaomi, etc.)
     */
    fun hasPendingCameraPhoto(): Boolean {
        val path = pendingCameraPhotoPath ?: return false
        val file = java.io.File(path)
        return file.exists() && file.length() > 0
    }

    private fun showLoading() {
        photoCardView.visibility = View.VISIBLE
        photoLoadingIndicator.visibility = View.VISIBLE
        photoPlaceholder.visibility = View.GONE
        photoImageView.visibility = View.GONE
        deletePhotoButton?.visibility = View.GONE
    }

    private fun hideLoading() {
        photoLoadingIndicator.visibility = View.GONE
    }

    private fun showPhoto() {
        hideLoading()
        photoCardView.visibility = View.VISIBLE
        photoImageView.visibility = View.VISIBLE
        photoPlaceholder.visibility = View.GONE
        deletePhotoButton?.visibility = View.VISIBLE
    }

    private fun hidePhotoContainer() {
        hideLoading()
        photoCardView.visibility = View.GONE
        photoImageView.visibility = View.GONE
        photoPlaceholder.visibility = View.GONE
        deletePhotoButton?.visibility = View.GONE
    }
}