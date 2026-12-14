package com.hortusapp.hortuslogbook

import android.app.AlertDialog
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.fragment.app.Fragment
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class PhotoPermissionHandler(private val fragment: Fragment) {
    var currentDialog: Any? = null
    private var currentPhotoPath: String? = null
    private var currentPrefix: String = "PHOTO"


    interface DialogInterface {
        fun handlePictureResult(success: Boolean)
        fun handleGalleryResult(uri: Uri)
    }

    val takePictureLauncher = fragment.registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        Log.d("PhotoHandler", "takePictureLauncher callback: success=$success, currentDialog=${currentDialog?.javaClass?.simpleName}")
        val dialog = currentDialog as? DialogInterface
        if (dialog == null) {
            Log.e("PhotoHandler", "ERREUR: currentDialog est null ou ne cast pas en DialogInterface! currentDialog=$currentDialog")
        } else {
            dialog.handlePictureResult(success)
        }
    }

    val selectImageLauncher = fragment.registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let {
            (currentDialog as? DialogInterface)?.handleGalleryResult(it)
        }
    }

    private fun launchPhotoPicker() {
        selectImageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    fun showPhotoSourceOptions(prefix: String = "PHOTO") {
        this.currentPrefix = prefix

        val options = arrayOf(
            fragment.getString(R.string.take_photo),
            fragment.getString(R.string.choose_from_gallery)
        )

        AlertDialog.Builder(fragment.requireContext())
            .setTitle(fragment.getString(R.string.add_photo))
            .setItems(options) { _, which ->
                when (which) {
                    0 -> checkCameraPermissionAndLaunch()
                    1 -> launchPhotoPicker()
                }
            }
            .show()
    }

    private fun checkCameraPermissionAndLaunch() {
        when {
            ContextCompat.checkSelfPermission(
                fragment.requireContext(),
                android.Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED -> {
                launchCamera()
            }
            fragment.shouldShowRequestPermissionRationale(android.Manifest.permission.CAMERA) -> {
                showPermissionRationaleDialog()
            }
            else -> {
                requestPermissionLauncher.launch(android.Manifest.permission.CAMERA)
            }
        }
    }

    private fun launchCamera() {
        Log.d("PhotoHandler", "launchCamera: currentDialog=${currentDialog?.javaClass?.simpleName}, prefix=$currentPrefix")
        try {
            val photoManager = when (currentDialog) {
                is NoteFormDialog -> (currentDialog as NoteFormDialog).getPhotoManager()
                is SeedFormDialog -> (currentDialog as SeedFormDialog).getPhotoManager()
                is PerennialFormDialog -> (currentDialog as PerennialFormDialog).getPhotoManager()
                else -> null
            }

            if (photoManager != null) {
                val photoURI = photoManager.handleCameraPhoto(currentPrefix)
                Log.d("PhotoHandler", "Lancement caméra avec URI=$photoURI")
                takePictureLauncher.launch(photoURI)
            } else {
                Log.e("PhotoHandler", "ERREUR: photoManager null pour dialog=${currentDialog?.javaClass?.simpleName}")
                Toast.makeText(
                    fragment.requireContext(),
                    fragment.getString(R.string.error_photo_file_creation),
                    Toast.LENGTH_SHORT
                ).show()
            }
        } catch (ex: Exception) {
            Log.e("PhotoHandler", "Exception dans launchCamera", ex)
            Toast.makeText(
                fragment.requireContext(),
                fragment.getString(R.string.error_photo_file_creation),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private val requestPermissionLauncher = fragment.registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            launchCamera()
        }
    }

    private fun showPermissionRationaleDialog() {
        AlertDialog.Builder(fragment.requireContext())
            .setTitle(fragment.getString(R.string.camera_permission_title))
            .setMessage(fragment.getString(R.string.camera_permission_message))
            .setPositiveButton(fragment.getString(R.string.permission_allow)) { _, _ ->
                requestPermissionLauncher.launch(android.Manifest.permission.CAMERA)
            }
            .setNegativeButton(fragment.getString(R.string.permission_cancel), null)
            .show()
    }
}
