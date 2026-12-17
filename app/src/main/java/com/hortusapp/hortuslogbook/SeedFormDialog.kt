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
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.hortusapp.hortuslogbook.databinding.DialogAddSeedBinding
import com.hortusapp.hortuslogbook.constants.PeriodType
import com.hortusapp.hortuslogbook.constants.HarvestCategory
import com.hortusapp.hortuslogbook.constants.ProductCategory
import com.hortusapp.hortuslogbook.constants.SeedOrigin
import com.hortusapp.hortuslogbook.constants.SeedStockLevel
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Calendar
import java.util.Locale

class SeedFormDialog(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val photoHandler: PhotoPermissionHandler? = null,
    private val existingSeed: Seed? = null,
    private val seedPacketRecognizer: SeedPacketRecognizer? = null,
    private val fragmentManager: FragmentManager? = null,
    private val settingsManager: SettingsManager? = null,
    private val onSeedCreated: (Pair<Seed, String?>) -> Unit
) : PhotoPermissionHandler.DialogInterface {
    private lateinit var dialog: BottomSheetDialog
    private lateinit var binding: DialogAddSeedBinding
    private lateinit var harvestCategoryField: HarvestCategoryField
    private var currentPhotoPath: String? = null
    private var originalPhotoPath: String? = null
    private lateinit var photoManager: PhotoManager
    private val periods = mutableListOf<SeedPeriod>()
    private var dateFormatter = DateTimeFormatter.ofPattern("dd MMMM", Locale.getDefault())
    private var isScanMode = false  // true quand on attend une photo pour l'OCR
    private var frostDates: FrostDates? = null


    fun show() {
        dialog = BottomSheetDialog(context)
        binding = DialogAddSeedBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(binding.root)

        setupCategoryDropdown()
        setupStockFields()
        setupOriginFields()
        setupPhotoManager()
        setupPhotoButton()
        setupScanButton()
        setupPeriodButtons()
        setupButtons()

        // Initialize date formatter with system locale
        dateFormatter = DateTimeFormatter.ofPattern("dd MMMM", Locale.getDefault())

        // Load existing data
        setupExistingSeedData()

        // Apply currency from settings
        lifecycleOwner.lifecycleScope.launch {
            val currency = settingsManager?.currency?.first() ?: "€"
            binding.pricePerKgInputLayout.suffixText = "$currency/kg"
            binding.pricePerKgInputLayout.hint = context.getString(R.string.price_per_kg_hint_format, currency)
        }

        dialog.show()
    }

    private fun setupCategoryDropdown() {
        val categories = ProductCategory.entries
            .map { it.toLocalizedString(context) }

        val adapter = ArrayAdapter(context, R.layout.list_item, categories)
        binding.categoryDropdown.setAdapter(adapter)

        // « Ce que je récolte » : proposé selon la catégorie choisie
        harvestCategoryField = HarvestCategoryField(context, binding.harvestCategoryDropdown)
        binding.categoryDropdown.setOnItemClickListener { _, _, position, _ ->
            harvestCategoryField.suggest(
                HarvestCategory.suggestedForSeedCategory(ProductCategory.entries[position].storageKey)
            )
        }

        existingSeed?.let { seed ->
            val category = ProductCategory.fromStorageKey(seed.categoryKey)
            binding.categoryDropdown.setText(category.toLocalizedString(context), false)
            harvestCategoryField.setInitialValue(seed.harvestCategoryKey)
        }
    }

    /** Année des graines et niveau de stock, avec la durée de germination indicative. */
    private fun setupStockFields() {
        val levels: List<SeedStockLevel?> = listOf(null) + SeedStockLevel.entries
        val labels = levels.map { it?.toLocalizedString(context) ?: context.getString(R.string.seed_stock_unknown) }
        binding.stockLevelDropdown.setAdapter(ArrayAdapter(context, R.layout.list_item, labels))
        val current = SeedStockLevel.fromStorageKeyOrNull(existingSeed?.stockLevelKey)
        binding.stockLevelDropdown.setText(labels[levels.indexOf(current)], false)

        existingSeed?.seedYear?.let { binding.seedYearInput.setText(it.toString()) }

        binding.seedYearInput.doAfterTextChanged { updateViabilityHelper() }
        binding.nameInput.doAfterTextChanged {
            updateViabilityHelper()
            updateFrostWarning()
        }
        updateViabilityHelper()
        loadFrostDates()
    }

    /** Grainothèque : origine, provenance libre et disponibilité à l'échange. */
    private fun setupOriginFields() {
        val origins: List<SeedOrigin?> = listOf(null) + SeedOrigin.entries
        val labels = origins.map { it?.toLocalizedString(context) ?: context.getString(R.string.seed_origin_unknown) }
        binding.originDropdown.setAdapter(ArrayAdapter(context, R.layout.list_item, labels))
        val current = SeedOrigin.fromStorageKeyOrNull(existingSeed?.originKey)
        binding.originDropdown.setText(labels[origins.indexOf(current)], false)
        existingSeed?.originSource?.let { binding.originSourceInput.setText(it) }
        binding.forExchangeSwitch.isChecked = existingSeed?.forExchange == true
    }

    private fun selectedOriginKey(): String? {
        val text = binding.originDropdown.text.toString()
        return SeedOrigin.entries.firstOrNull { it.toLocalizedString(context) == text }?.storageKey
    }

    private fun selectedStockLevelKey(): String? {
        val text = binding.stockLevelDropdown.text.toString()
        return SeedStockLevel.entries.firstOrNull { it.toLocalizedString(context) == text }?.storageKey
    }

    private fun enteredSeedYear(): Int? = binding.seedYearInput.text?.toString()?.trim()?.toIntOrNull()

    /** Sous le champ année : durée de conservation de l'espèce, ou avertissement si trop vieilles. */
    private fun updateViabilityHelper() {
        val lifetime = SeedViability.lifetimeYears(binding.nameInput.text?.toString().orEmpty())
        val year = enteredSeedYear()
        val currentYear = java.time.Year.now().value
        binding.seedYearInputLayout.helperText = when {
            lifetime == null -> null
            year != null && currentYear - year > lifetime ->
                context.resources.getQuantityString(R.plurals.seed_viability_too_old, lifetime, lifetime)
            else -> context.resources.getQuantityString(R.plurals.seed_viability_lifetime, lifetime, lifetime)
        }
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
            isScanMode = false
            photoHandler.currentDialog = this
            photoHandler.showPhotoSourceOptions("SEED")
        }
    }

    private fun setupScanButton() {
        if (seedPacketRecognizer == null || photoHandler == null) {
            binding.scanSeedPacketButton.isVisible = false
            return
        }
        binding.scanSeedPacketButton.setOnClickListener {
            isScanMode = true
            photoHandler.currentDialog = this
            photoHandler.showPhotoSourceOptions("SCAN_SEED")
        }
    }

    private fun runOcrOnPhoto(imagePath: String) {
        Log.d("SeedFormDialog", "runOcrOnPhoto: imagePath=$imagePath, seedPacketRecognizer=$seedPacketRecognizer")
        if (seedPacketRecognizer == null) {
            Log.e("SeedFormDialog", "ERREUR: seedPacketRecognizer est null!")
            return
        }
        if (fragmentManager == null) {
            Log.e("SeedFormDialog", "ERREUR: fragmentManager null (non passé à la construction du dialog)")
            return
        }

        binding.ocrLoadingContainer.isVisible = true
        binding.scanSeedPacketButton.isEnabled = false

        lifecycleOwner.lifecycleScope.launch {
            val result = seedPacketRecognizer.recognizeFromImagePath(imagePath)

            binding.ocrLoadingContainer.isVisible = false
            binding.scanSeedPacketButton.isEnabled = true

            when (result) {
                is OcrScanResult.Success -> {
                    if (!result.hasAnyData()) {
                        ScanResultBottomSheet.forError(context.getString(R.string.ocr_no_text))
                            .show(fragmentManager)
                    } else {
                        ScanResultBottomSheet.forOcr(result) { name, variety ->
                            prefillFromOcrResult(result, name, variety)
                        }.show(fragmentManager)
                    }
                }
                is OcrScanResult.NoTextFound -> {
                    ScanResultBottomSheet.forError(context.getString(R.string.ocr_no_text))
                        .show(fragmentManager)
                }
                is OcrScanResult.Error -> {
                    ScanResultBottomSheet.forError(
                        result.exception.message ?: context.getString(R.string.ocr_no_text)
                    ).show(fragmentManager)
                }
            }
        }
    }

    private fun prefillFromOcrResult(result: OcrScanResult.Success, name: String, variety: String) {
        if (name.isNotBlank()) binding.nameInput.setText(name)
        if (variety.isNotBlank()) binding.varietyInput.setText(variety)

        // Convertir et ajouter les périodes de semis
        result.sowingPeriods.forEach { (start, end) ->
            monthNamesToSeedPeriod(PeriodType.SOWING, start, end)?.let { addPeriod(it) }
        }
        result.plantingPeriods.forEach { (start, end) ->
            monthNamesToSeedPeriod(PeriodType.PLANTING, start, end)?.let { addPeriod(it) }
        }
        result.harvestPeriods.forEach { (start, end) ->
            monthNamesToSeedPeriod(PeriodType.HARVEST, start, end)?.let { addPeriod(it) }
        }
    }

    /**
     * Convertit une paire de noms de mois français en [SeedPeriod].
     * Le jour est fixé au 1er du mois de début et au dernier jour du mois de fin.
     */
    private fun monthNamesToSeedPeriod(type: PeriodType, startName: String, endName: String): SeedPeriod? {
        val startMonth = parseMonthName(startName) ?: return null
        val endMonth = parseMonthName(endName) ?: return null
        val year = LocalDate.now().year
        val startDate = LocalDate.of(year, startMonth, 1)
        val endDate = LocalDate.of(year, endMonth, endMonth.length(false))
        return SeedPeriod(type = type, startDate = startDate, endDate = endDate)
    }

    private fun parseMonthName(name: String): Month? {
        val lower = name.lowercase().trim()
        return Month.values().firstOrNull { month ->
            month.getDisplayName(TextStyle.FULL, Locale.FRENCH).lowercase() == lower ||
            month.getDisplayName(TextStyle.SHORT, Locale.FRENCH).lowercase() == lower ||
            month.getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase() == lower ||
            month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).lowercase() == lower
        }
    }

    private fun setupPeriodButtons() {
        binding.apply {
            addSowingPeriodButton.setOnClickListener {
                showPeriodPicker(PeriodType.SOWING)
            }
            addPlantingPeriodButton.setOnClickListener {
                showPeriodPicker(PeriodType.PLANTING)
            }
            addFloweringPeriodButton.setOnClickListener {
                showPeriodPicker(PeriodType.FLOWERING)
            }
            addHarvestPeriodButton.setOnClickListener {
                showPeriodPicker(PeriodType.HARVEST)
            }
        }
    }

    private fun showPeriodPicker(type: PeriodType) {
        showDatePickerDialog(context.getString(R.string.period_start)) { startDate ->
            showDatePickerDialog(context.getString(R.string.period_end)) { endDate ->
                addPeriod(
                    SeedPeriod(
                    type = type,
                    startDate = startDate,
                    endDate = endDate
                )
                )
            }
        }
    }

    private fun loadFrostDates() {
        lifecycleOwner.lifecycleScope.launch {
            val manager = settingsManager ?: dagger.hilt.android.EntryPointAccessors.fromApplication(
                context.applicationContext, com.hortusapp.hortuslogbook.di.DialogEntryPoint::class.java
            ).settingsManager()
            frostDates = manager.frostSettings.first()?.dates
            updateFrostWarning()
        }
    }

    /** Plante frileuse dont la plantation commence avant la dernière gelée moyenne (phase 10.10). */
    private fun updateFrostWarning() {
        if (!::binding.isInitialized) return
        val frost = frostDates
        val show = frost?.lastSpringFrost != null &&
            FrostSensitivePlants.isFrostSensitive(binding.nameInput.text?.toString().orEmpty()) &&
            FrostAdvice.plantingStartsBeforeLastFrost(periods, frost)
        binding.frostWarningText.visibility = if (show) android.view.View.VISIBLE else android.view.View.GONE
        if (show) {
            binding.frostWarningText.text =
                context.getString(R.string.frost_seed_warning, FrostText.format(frost!!.lastSpringFrost!!))
        }
    }

    private fun updatePeriodChips() {
        updateFrostWarning()
        binding.apply {
            sowingPeriodsChipGroup.removeAllViews()
            plantingPeriodsChipGroup.removeAllViews()
            floweringPeriodsChipGroup.removeAllViews()
            harvestPeriodsChipGroup.removeAllViews()

            periods.forEach { period ->
                val chipGroup = when (period.type) {
                    PeriodType.SOWING -> sowingPeriodsChipGroup
                    PeriodType.PLANTING -> plantingPeriodsChipGroup
                    PeriodType.FLOWERING -> floweringPeriodsChipGroup
                    PeriodType.HARVEST -> harvestPeriodsChipGroup
                    else -> null
                }

                chipGroup?.let {
                    createPeriodChip(period, it)
                }
            }
        }
    }

    private fun setupExistingSeedData() {
        existingSeed?.let { seed ->
            binding.apply {
                nameInput.setText(seed.name)
                varietyInput.setText(seed.variety)
                notesInput.setText(seed.notes)
                pricePerKgInput.setText(
                    seed.pricePerKg?.let { String.format(java.util.Locale.getDefault(), "%.2f", it) } ?: ""
                )
            }

            seed.photoPath?.let { path ->
                originalPhotoPath = path
                currentPhotoPath = path
                photoManager.loadExistingPhoto(path)
            }

            val category = ProductCategory.fromStorageKey(seed.categoryKey)
            binding.categoryDropdown.setText(category.toLocalizedString(context), false)

            // Vider les périodes d'abord pour éviter la duplication
            periods.clear()
            periods.addAll(seed.periods)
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

        if (binding.categoryDropdown.text.isNullOrEmpty()) {
            binding.categoryInputLayout.error = context.getString(R.string.error_select_type)
            isValid = false
        } else {
            binding.categoryInputLayout.error = null
        }

        val yearText = binding.seedYearInput.text?.toString()?.trim().orEmpty()
        val year = yearText.toIntOrNull()
        if (yearText.isNotEmpty() && (year == null || year < 1950 || year > java.time.Year.now().value + 1)) {
            binding.seedYearInputLayout.error = context.getString(R.string.error_seed_year)
            isValid = false
        } else {
            binding.seedYearInputLayout.error = null
        }

        return isValid
    }

    private fun createSeed() {
        if (!validateForm()) return

        val category = ProductCategory.fromLocalizedString(
            binding.categoryDropdown.text.toString(),
            context
        )

        val pricePerKg = binding.pricePerKgInput.text.toString()
            .replace(",", ".").toFloatOrNull()
            ?.takeIf { it > 0f }

        val seed = Seed(
            id = existingSeed?.id ?: 0,
            categoryKey = category.storageKey,
            name = binding.nameInput.text.toString(),
            variety = binding.varietyInput.text.toString().takeIf { it.isNotEmpty() },
            periods = periods.toList(),
            syncToCalendar = true,
            photoPath = currentPhotoPath,
            notes = binding.notesInput.text.toString().takeIf { it.isNotEmpty() },
            pricePerKg = pricePerKg,
            harvestCategoryKey = harvestCategoryField.storageKey,
            seedYear = enteredSeedYear(),
            stockLevelKey = selectedStockLevelKey(),
            originKey = selectedOriginKey(),
            originSource = binding.originSourceInput.text?.toString()?.trim()?.takeIf { it.isNotEmpty() },
            forExchange = binding.forExchangeSwitch.isChecked
        )

        onSeedCreated(Pair(seed, originalPhotoPath))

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

    private fun addPeriod(period: SeedPeriod) {
        periods.add(period)
        updatePeriodChips()
    }


    private fun createPeriodChip(period: SeedPeriod, chipGroup: ChipGroup) {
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
                        SeedPeriod(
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
        period: SeedPeriod,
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


    private fun setupButtons() {
        binding.apply {
            cancelButton.setOnClickListener {
                dialog.dismiss()
            }

            saveButton.setOnClickListener {
                if (validateForm()) {
                    createSeed()
                    dialog.dismiss()
                }
            }
        }
    }

    override fun handlePictureResult(success: Boolean) {
        Log.d("SeedFormDialog", "handlePictureResult: success=$success, isScanMode=$isScanMode")
        if (isScanMode) {
            isScanMode = false
            val imagePath = photoManager.getPendingCameraPhotoPath()
            val fileExists = photoManager.hasPendingCameraPhoto()
            Log.d("SeedFormDialog", "Mode scan — imagePath=$imagePath, fileExists=$fileExists")
            // Certaines caméras (Samsung, Xiaomi…) retournent success=false même si la
            // photo a bien été écrite. On vérifie donc aussi l'existence du fichier.
            val photoReady = success || fileExists
            photoManager.clearPendingCameraPhotoPath()
            if (photoReady && imagePath != null) {
                Log.d("SeedFormDialog", "Lancement OCR sur $imagePath")
                runOcrOnPhoto(imagePath)
            } else {
                Log.e("SeedFormDialog", "OCR annulé: photoReady=$photoReady, imagePath=$imagePath")
            }
        } else {
            photoManager.updatePhotoAfterCapture(success)
        }
    }

    override fun handleGalleryResult(uri: Uri) {
        if (isScanMode) {
            isScanMode = false
            lifecycleOwner.lifecycleScope.launch {
                val photoFile = PhotoUtils.createImageFile(context, "SCAN_SEED")
                val photoPath = photoFile.absolutePath
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        java.io.FileOutputStream(photoFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
                runOcrOnPhoto(photoPath)
            }
        } else {
            photoManager.handleGalleryImage(uri)
        }
    }

    fun getPhotoManager(): PhotoManager = photoManager
}