package com.hortusapp.hortuslogbook

import android.content.Context
import android.net.Uri
import android.view.LayoutInflater
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.hortusapp.hortuslogbook.databinding.DialogAddNoteBinding
import com.google.android.material.bottomsheet.BottomSheetDialog

class NoteFormDialog(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val photoHandler: PhotoPermissionHandler,
    private val existingNote: Note? = null,
    private val onNoteCreated: (Pair<Note, String?>) -> Unit
) : PhotoPermissionHandler.DialogInterface {
    private lateinit var dialog: BottomSheetDialog
    private lateinit var binding: DialogAddNoteBinding
    private var currentPhotoPath: String? = null
    private var originalPhotoPath: String? = null
    private lateinit var photoManager: PhotoManager

    // Frise photo : plantes et parcelle concernées
    private lateinit var links: PlantLinkSelector

    fun show() {
        dialog = BottomSheetDialog(context)
        binding = DialogAddNoteBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(binding.root)

        setupPhotoManager()
        setupPhotoButton()
        setupExistingData()
        setupButtons()
        links = PlantLinkSelector(
            context, lifecycleOwner, binding.selectPlantsButton, binding.selectPlotButton, binding.linksSummaryText,
            existingNote?.seedIds.orEmpty(), existingNote?.perennialIds.orEmpty(), existingNote?.gardenPlotId
        )

        dialog.show()
    }

    private fun setupPhotoManager() {
        photoManager = PhotoManager(
            context = context,
            parentBinding = binding,
            lifecycleScope = lifecycleOwner.lifecycleScope,
            onPhotoTaken = { path ->
                currentPhotoPath = path
            },
            onPhotoDeleted = {
                currentPhotoPath = null
            }
        )
    }

    private fun setupPhotoButton() {
        binding.addPhotoButton.setOnClickListener {
            photoHandler.currentDialog = this
            photoHandler.showPhotoSourceOptions("NOTE")
        }
    }

    private fun setupExistingData() {
        existingNote?.let { note ->
            binding.apply {
                titleInput.setText(note.title)
                contentInput.setText(note.content)
            }

            note.photoPath?.let { path ->
                originalPhotoPath = path
                currentPhotoPath = path
                photoManager.loadExistingPhoto(path)
            }
        }
    }

    private fun setupButtons() {
        binding.cancelButton.setOnClickListener {
            dialog.dismiss()
        }

        binding.saveButton.setOnClickListener {
            if (validateForm()) {
                createNote()
                dialog.dismiss()
            }
        }
    }

    private fun validateForm(): Boolean {
        var isValid = true

        if (binding.titleInput.text.isNullOrEmpty()) {
            binding.titleInputLayout.error = context.getString(R.string.error_enter_title)
            isValid = false
        } else {
            binding.titleInputLayout.error = null
        }

        if (binding.contentInput.text.isNullOrEmpty()) {
            binding.contentInputLayout.error = context.getString(R.string.error_enter_content)
            isValid = false
        } else {
            binding.contentInputLayout.error = null
        }

        return isValid
    }

    private fun createNote() {
        // Partir de la note modifiée pour garder sa date (sinon elle prendrait la date du jour)
        val note = (existingNote ?: Note(title = "", content = "")).copy(
            title = binding.titleInput.text.toString(),
            content = binding.contentInput.text.toString(),
            photoPath = currentPhotoPath,
            seedIds = links.seedIds,
            perennialIds = links.perennialIds,
            gardenPlotId = links.plotId
        )
        onNoteCreated(Pair(note, originalPhotoPath))

    }

    override fun handlePictureResult(success: Boolean) {
        photoManager.updatePhotoAfterCapture(success)
    }

    override fun handleGalleryResult(uri: Uri) {
        photoManager.handleGalleryImage(uri)
    }

    fun getPhotoManager(): PhotoManager = photoManager
}