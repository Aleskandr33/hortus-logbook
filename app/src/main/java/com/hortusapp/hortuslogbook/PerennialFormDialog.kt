package com.hortusapp.hortuslogbook

import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.content.Context
import android.util.Log
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.hortusapp.hortuslogbook.databinding.DialogAddPerennialBinding
import com.hortusapp.hortuslogbook.constants.HarvestCategory
import com.hortusapp.hortuslogbook.constants.MultiplicationMethod
import com.hortusapp.hortuslogbook.constants.PeriodType
import com.hortusapp.hortuslogbook.constants.PlantType
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale

class PerennialFormDialog(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val photoHandler: PhotoPermissionHandler? = null,
    private val existingPerennial: Perennial? = null,
    private val plantIdentificationService: PlantIdentificationService? = null,
    private val fragmentManager: FragmentManager? = null,
    private val settingsManager: SettingsManager? = null,
    private val onPerennialCreated: (Pair<Perennial, String?>) -> Unit
) : PhotoPermissionHandler.DialogInterface {
    private lateinit var dialog: BottomSheetDialog
    private lateinit var binding: DialogAddPerennialBinding
    private lateinit var harvestCategoryField: HarvestCategoryField
    private var currentPhotoPath: String? = null
    private var originalPhotoPath: String? = null
    private lateinit var photoManager: PhotoManager
    private val periods = mutableListOf<PerennialPeriod>()
    private var dateFormatter = DateTimeFormatter.ofPattern("dd MMMM", Locale.getDefault())
    private var isIdentifyMode = false  // true quand on attend une photo pour PlantNet


    fun show() {
        dialog = BottomSheetDialog(context)
        binding = DialogAddPerennialBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(binding.root)

        setupTypeDropdown()
        setupMultiplicationMethodDropdown()
        setupPhotoManager()
        setupPhotoButton()
        setupIdentifyButton()
        setupPeriodButtons()
        setupButtons()

        // Initialize date formatter with system locale
        dateFormatter = DateTimeFormatter.ofPattern("dd MMMM", Locale.getDefault())

        // Load existing data
        setupExistingData()

        // Apply currency from settings
        lifecycleOwner.lifecycleScope.launch {
            val currency = settingsManager?.currency?.first() ?: "€"
            binding.pricePerKgInputLayout.suffixText = "$currency/kg"
            binding.pricePerKgInputLayout.hint = context.getString(R.string.price_per_kg_hint_format, currency)
        }

        dialog.show()
    }

    private fun setupTypeDropdown() {
        val types = PlantType.entries
            .map { it.toLocalizedString(context) }

        val adapter = ArrayAdapter(context, R.layout.list_item, types)
        binding.typeDropdown.setAdapter(adapter)

        // « Ce que je récolte » : proposé selon le type choisi
        harvestCategoryField = HarvestCategoryField(context, binding.harvestCategoryDropdown)
        binding.typeDropdown.setOnItemClickListener { _, _, position, _ ->
            harvestCategoryField.suggest(
                HarvestCategory.suggestedForPlantType(PlantType.entries[position].storageKey)
            )
        }

        existingPerennial?.let { perennial ->
            val plantType = PlantType.fromStorageKey(perennial.typeKey)
            binding.typeDropdown.setText(plantType.toLocalizedString(context), false)
            harvestCategoryField.setInitialValue(perennial.harvestCategoryKey)
        }
    }

    private fun setupMultiplicationMethodDropdown() {
        val methods = MultiplicationMethod.entries
            .filter { it != MultiplicationMethod.OTHER }
            .map { it.toLocalizedString(context) }

        val adapter = ArrayAdapter(context, R.layout.list_item, methods)
        binding.multiplicationMethodDropdown.setAdapter(adapter)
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
        if (photoHandler == null) {
            binding.addPhotoButton.isVisible = false
            return
        }
        binding.addPhotoButton.setOnClickListener {
            isIdentifyMode = false
            photoHandler.currentDialog = this
            photoHandler.showPhotoSourceOptions("PERENNIAL")
        }
    }

    private fun setupIdentifyButton() {
        if (plantIdentificationService == null || photoHandler == null) {
            binding.identifyPlantButton.isVisible = false
            return
        }
        binding.identifyPlantButton.setOnClickListener {
            isIdentifyMode = true
            photoHandler.currentDialog = this
            photoHandler.showPhotoSourceOptions("IDENTIFY_PLANT")
        }
    }

    private fun runPlantNetIdentification(imagePath: String) {
        Log.d("PerennialFormDialog", "runPlantNetIdentification: imagePath=$imagePath, service=$plantIdentificationService")
        if (plantIdentificationService == null) {
            Log.e("PerennialFormDialog", "ERREUR: plantIdentificationService est null!")
            return
        }
        if (fragmentManager == null) {
            Log.e("PerennialFormDialog", "ERREUR: fragmentManager null (non passé à la construction du dialog)")
            return
        }

        binding.plantnetLoadingContainer.isVisible = true
        binding.identifyPlantButton.isEnabled = false

        lifecycleOwner.lifecycleScope.launch {
            val result = plantIdentificationService.identify(imagePath)

            binding.plantnetLoadingContainer.isVisible = false
            binding.identifyPlantButton.isEnabled = true

            when (result) {
                is PlantIdentificationResult.Success -> {
                    ScanResultBottomSheet.forPlantNet(result) { suggestion ->
                        val displayName = suggestion.commonName
                            ?.takeIf { it.isNotBlank() }
                            ?: suggestion.scientificName
                        binding.nameInput.setText(displayName)
                        binding.varietyInput.setText(suggestion.scientificName)
                    }.show(fragmentManager)
                }
                is PlantIdentificationResult.NoConnection -> {
                    ScanResultBottomSheet.forError(context.getString(R.string.plantnet_no_connection))
                        .show(fragmentManager)
                }
                is PlantIdentificationResult.Error -> {
                    ScanResultBottomSheet.forError(result.message).show(fragmentManager)
                }
            }
        }
    }

    private fun setupPeriodButtons() {
        binding.apply {
            addFloweringPeriodButton.setOnClickListener {
                showPeriodPicker(PeriodType.FLOWERING)
            }
            addHarvestPeriodButton.setOnClickListener {
                showPeriodPicker(PeriodType.HARVEST)
            }
            addPruningPeriodButton.setOnClickListener {
                showPeriodPicker(PeriodType.PRUNING)
            }
            addMultiplicationPeriodButton.setOnClickListener {
                showPeriodPicker(PeriodType.MULTIPLICATION)
            }
        }
    }

    private fun showPeriodPicker(type: PeriodType) {
        showDatePickerDialog(context.getString(R.string.period_start)) { startDate ->
            showDatePickerDialog(context.getString(R.string.period_end)) { endDate ->
                addPeriod(
                    PerennialPeriod(
                    type = type,  // paramètre nommé explicite
                    startDate = startDate,  // paramètre nommé explicite
                    endDate = endDate  // paramètre nommé explicite
                )
                )
            }
        }
    }

    private fun updatePeriodChips() {
        binding.apply {
            floweringPeriodsChipGroup.removeAllViews()
            harvestPeriodsChipGroup.removeAllViews()
            pruningPeriodsChipGroup.removeAllViews()
            multiplicationPeriodsChipGroup.removeAllViews()

            periods.forEach { period ->
                val chipGroup = when (period.type) {
                    PeriodType.FLOWERING -> floweringPeriodsChipGroup
                    PeriodType.HARVEST -> harvestPeriodsChipGroup
                    PeriodType.PRUNING -> pruningPeriodsChipGroup
                    PeriodType.MULTIPLICATION -> multiplicationPeriodsChipGroup
                    else -> null
                }

                chipGroup?.let {
                    createPeriodChip(period, it)
                }
            }
        }
    }

    private fun createPeriodChip(period: PerennialPeriod, chipGroup: ChipGroup) {
        Chip(context).apply {
            layoutParams = ChipGroup.LayoutParams(
                ChipGroup.LayoutParams.WRAP_CONTENT,
                ChipGroup.LayoutParams.WRAP_CONTENT
            )
            text = context.getString(
                R.string.period_date_range_format,
                period.startDate.format(dateFormatter),
                period.endDate.format(dateFormatter)
            )
            isCloseIconVisible = true
            isClickable = true

            if (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES) {
                setTextColor(ContextCompat.getColor(context, R.color.on_secondary_dark))
                closeIconTint = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.on_secondary_dark))
            }

            setOnClickListener {
                // Montrer le dialogue d'édition
                showPeriodEditDialog(period) { newStartDate, newEndDate ->
                    // Retirer l'ancienne période
                    periods.remove(period)
                    // Ajouter la nouvelle période
                    addPeriod(
                        PerennialPeriod(
                        type = period.type,
                        startDate = newStartDate,
                        endDate = newEndDate
                    )
                    )
                }
            }

            setOnCloseIconClickListener {
                periods.remove(period)
                chipGroup.removeView(this)
            }
            chipGroup.addView(this)
        }
    }

    private fun showPeriodEditDialog(
        period: PerennialPeriod,
        onDatesSelected: (LocalDate, LocalDate) -> Unit
    ) {
        var newStartDate = period.startDate
        var newEndDate = period.endDate

        MaterialAlertDialogBuilder(context)
            .setTitle(context.getString(R.string.edit_period))
            .setView(R.layout.dialog_edit_period)
            .setPositiveButton(context.getString(R.string.save)) { _, _ ->
                onDatesSelected(newStartDate, newEndDate)
            }
            .setNegativeButton(context.getString(R.string.cancel), null)
            .create()
            .apply {
                setOnShowListener { dialog ->
                    val alertDialog = dialog as androidx.appcompat.app.AlertDialog

                    // Configurer les boutons pour changer les dates
                    alertDialog.findViewById<Button>(R.id.startDateButton)?.apply {
                        text = period.startDate.format(dateFormatter)
                        setOnClickListener {
                            showDatePickerDialog(context.getString(R.string.period_start)) { date ->
                                newStartDate = date
                                text = date.format(dateFormatter)
                            }
                        }
                    }

                    alertDialog.findViewById<Button>(R.id.endDateButton)?.apply {
                        text = period.endDate.format(dateFormatter)
                        setOnClickListener {
                            showDatePickerDialog(context.getString(R.string.period_end)) { date ->
                                newEndDate = date
                                text = date.format(dateFormatter)
                            }
                        }
                    }
                }
            }.show()
    }

    private fun setupExistingData() {
        existingPerennial?.let { perennial ->
            binding.apply {
                nameInput.setText(perennial.name)
                varietyInput.setText(perennial.variety)
                notesInput.setText(perennial.notes)
                pricePerKgInput.setText(
                    perennial.pricePerKg?.let { String.format(java.util.Locale.getDefault(), "%.2f", it) } ?: ""
                )
            }

            perennial.photoPath?.let { path ->
                originalPhotoPath = path
                currentPhotoPath = path
                photoManager.loadExistingPhoto(path)
            }

            val plantType = PlantType.fromStorageKey(perennial.typeKey)
            binding.typeDropdown.setText(plantType.toLocalizedString(context), false)

            // Vider les périodes d'abord pour éviter la duplication
            periods.clear()
            periods.addAll(perennial.periods)
            updatePeriodChips()
        }
    }

    private fun validateForm(): Boolean {
        var isValid = true

        if (binding.nameInput.text.isNullOrEmpty()) {
            binding.nameInputLayout.error = context.getString(R.string.error_enter_name)
            isValid = false
        } else {
            binding.nameInputLayout.error = null
        }

        if (binding.typeDropdown.text.isNullOrEmpty()) {
            binding.typeInputLayout.error = context.getString(R.string.error_select_type)
            isValid = false
        } else {
            binding.typeInputLayout.error = null
        }

        return isValid
    }

    private fun createPerennial() {
        if (!validateForm()) return

        val plantType = PlantType.fromLocalizedString(
            binding.typeDropdown.text.toString(),
            context
        )
        val multiplicationMethodStr = binding.multiplicationMethodDropdown.text.toString()
        val multiplicationMethod = if (multiplicationMethodStr.isNotEmpty()) {
            MultiplicationMethod.fromLocalizedString(multiplicationMethodStr, context).storageKey
        } else null

        val pricePerKg = binding.pricePerKgInput.text.toString()
            .replace(",", ".").toFloatOrNull()
            ?.takeIf { it > 0f }

        val perennial = Perennial(
            id = existingPerennial?.id ?: 0,
            name = binding.nameInput.text.toString(),
            variety = binding.varietyInput.text.toString().takeIf { it.isNotEmpty() },
            typeKey = plantType.storageKey,
            periods = periods.toList(),
            multiplicationMethod = multiplicationMethod,
            syncToCalendar = true,
            photoPath = currentPhotoPath,
            notes = binding.notesInput.text.toString().takeIf { it.isNotEmpty() },
            pricePerKg = pricePerKg,
            harvestCategoryKey = harvestCategoryField.storageKey
        )

        onPerennialCreated(Pair(perennial, originalPhotoPath))

    }

    @SuppressLint("DiscouragedApi")
    private fun showDatePickerDialog(title: String, onDateSelected: (LocalDate) -> Unit) {
        val calendar = Calendar.getInstance()

        DatePickerDialog(
            context,
            { _, _, month, dayOfMonth ->
                val selectedDate = LocalDate.now()
                    .withMonth(month + 1)
                    .withDayOfMonth(dayOfMonth)
                onDateSelected(selectedDate)
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).apply {
            setTitle(title)
            datePicker.apply {
                try {
                    findViewById<View>(
                        Resources.getSystem().getIdentifier("year", "id", "android")
                    )?.visibility = View.GONE
                } catch (e: Exception) {
                    // Ignorer si on ne peut pas masquer l'année
                }
            }
        }.show()
    }

    private fun addPeriod(period: PerennialPeriod) {
        periods.add(period)
        updatePeriodChips()
    }


    private fun setupButtons() {
        binding.apply {
            cancelButton.setOnClickListener {
                dialog.dismiss()
            }

            saveButton.setOnClickListener {
                if (validateForm()) {
                    createPerennial()
                    dialog.dismiss()
                }
            }
        }
    }

    override fun handlePictureResult(success: Boolean) {
        Log.d("PerennialFormDialog", "handlePictureResult: success=$success, isIdentifyMode=$isIdentifyMode")
        if (isIdentifyMode) {
            isIdentifyMode = false
            val imagePath = photoManager.getPendingCameraPhotoPath()
            val fileExists = photoManager.hasPendingCameraPhoto()
            Log.d("PerennialFormDialog", "Mode identify — imagePath=$imagePath, fileExists=$fileExists")
            // Certaines caméras (Samsung, Xiaomi…) retournent success=false même si la
            // photo a bien été écrite. On vérifie donc aussi l'existence du fichier.
            val photoReady = success || fileExists
            photoManager.clearPendingCameraPhotoPath()
            if (photoReady && imagePath != null) {
                Log.d("PerennialFormDialog", "Lancement PlantNet sur $imagePath")
                runPlantNetIdentification(imagePath)
            } else {
                Log.e("PerennialFormDialog", "PlantNet annulé: photoReady=$photoReady, imagePath=$imagePath")
            }
        } else {
            photoManager.updatePhotoAfterCapture(success)
        }
    }

    override fun handleGalleryResult(uri: Uri) {
        if (isIdentifyMode) {
            isIdentifyMode = false
            lifecycleOwner.lifecycleScope.launch {
                val photoFile = PhotoUtils.createImageFile(context, "IDENTIFY_PLANT")
                val photoPath = photoFile.absolutePath
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        java.io.FileOutputStream(photoFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
                runPlantNetIdentification(photoPath)
            }
        } else {
            photoManager.handleGalleryImage(uri)
        }
    }

    fun getPhotoManager(): PhotoManager = photoManager
}