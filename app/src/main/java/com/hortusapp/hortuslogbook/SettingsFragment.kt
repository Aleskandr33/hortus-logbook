package com.hortusapp.hortuslogbook

import android.content.Intent
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.hortusapp.hortuslogbook.databinding.FragmentSettingsBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SettingsFragment : Fragment() {
    private lateinit var importLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var exportLauncher: ActivityResultLauncher<String>
    private lateinit var exportZipLauncher: ActivityResultLauncher<String>

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!
    @Inject lateinit var settingsManager: SettingsManager
    @Inject lateinit var consentManager: ConsentManager
    @Inject lateinit var backupManager: BackupManager
    @Inject lateinit var calendarSyncService: CalendarSyncService
    @Inject lateinit var openMeteoClient: OpenMeteoClient
    private val viewModel: GardenViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupThemeSelection()
        setupNotificationSettings()
        setupCalendarSync()
        setupCurrencySelection()
        setupFrostDates()
        setupVersionInfo()
        setupIconsCredits()
        setupLicenseInfo()
        setupOnboardingButton()
        setupBackupOptions()
        setupPrivacySettings()
        loadCurrentSettings()
    }




    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let {
                try {
                    takePersistablePermissions(it)
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.restore_backup_title)
                        .setMessage(R.string.restore_backup_method_choice)
                        .setPositiveButton(R.string.merge) { _, _ ->
                            showConfirmationDialog(it, true)
                        }
                        .setNegativeButton(R.string.replace) { _, _ ->
                            showConfirmationDialog(it, false)
                        }
                        .setNeutralButton(R.string.cancel, null)
                        .show()
                } catch (e: Exception) {
                    showSnackbar(getString(R.string.file_access_error, e.localizedMessage))
                }
            }
        }

        exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            uri?.let {
                lifecycleScope.launch {
                    try {
                        val sharedPrefs = requireContext().getSharedPreferences("backup_settings", Context.MODE_PRIVATE)
                        val selectedCategoryNames = sharedPrefs.getStringSet("selected_categories", null)

                        val success = if (selectedCategoryNames != null) {
                            val selectedCategories = selectedCategoryNames.mapNotNull { categoryName ->
                                try {
                                    BackupDataCategory.valueOf(categoryName)
                                } catch (e: IllegalArgumentException) {
                                    null
                                }
                            }.toSet()

                            if (selectedCategories.isNotEmpty()) {
                                backupManager.exportSelectiveToFile(it, selectedCategories)
                            } else {
                                backupManager.exportToFile(it)
                            }
                        } else {
                            backupManager.exportToFile(it)
                        }

                        sharedPrefs.edit().remove("selected_categories").apply()

                        if (success) {
                            showSnackbar(getString(R.string.backup_success))
                        } else {
                            showSnackbar(getString(R.string.backup_error))
                        }
                    } catch (e: Exception) {
                        showSnackbar(getString(R.string.backup_error_with_message, e.localizedMessage))
                    }
                }
            }
        }

        exportZipLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            uri?.let {
                lifecycleScope.launch {
                    try {
                        val sharedPrefs = requireContext().getSharedPreferences("backup_settings", Context.MODE_PRIVATE)
                        val selectedCategoryNames = sharedPrefs.getStringSet("selected_categories", null)

                        val success = if (selectedCategoryNames != null) {
                            val selectedCategories = selectedCategoryNames.mapNotNull { categoryName ->
                                try {
                                    BackupDataCategory.valueOf(categoryName)
                                } catch (e: IllegalArgumentException) {
                                    null
                                }
                            }.toSet()

                            if (selectedCategories.isNotEmpty()) {
                                backupManager.exportSelectiveWithPhotosToFile(it, selectedCategories)
                            } else {
                                backupManager.exportWithPhotosToFile(it)
                            }
                        } else {
                            backupManager.exportWithPhotosToFile(it)
                        }

                        sharedPrefs.edit().remove("selected_categories").apply()

                        if (success) {
                            showSnackbar(getString(R.string.backup_success))
                        } else {
                            showSnackbar(getString(R.string.backup_error))
                        }
                    } catch (e: Exception) {
                        showSnackbar(getString(R.string.backup_error_with_message, e.localizedMessage))
                    }
                }
            }
        }
    }

    private val calendarPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        if (allGranted) {
            enableCalendarSync()
        } else {
            binding.calendarSyncSwitch.isChecked = false
            Toast.makeText(requireContext(), R.string.calendar_permission_denied, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showConfirmationDialog(uri: Uri, isMerge: Boolean) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (isMerge) R.string.merge_confirmation_title else R.string.replace_confirmation_title)
            .setMessage(if (isMerge) R.string.merge_confirmation_message else R.string.replace_confirmation_message)
            .setPositiveButton(R.string.confirm) { _, _ ->
                lifecycleScope.launch {
                    try {
                        val result = if (isMerge) {
                            backupManager.mergeFromFile(uri)
                        } else {
                            backupManager.importFromFile(uri)
                        }

                        when (result) {
                            is ImportResult.Success -> {
                                if (result.warnings.isNotEmpty()) {
                                    MaterialAlertDialogBuilder(requireContext())
                                        .setTitle(R.string.import_partial_success_title)
                                        .setMessage(getString(R.string.import_partial_success_message,
                                            result.warnings.joinToString("\n")))
                                        .setPositiveButton(R.string.ok, null)
                                        .show()
                                } else {
                                    showSnackbar(getString(R.string.restore_success))
                                }
                            }
                            is ImportResult.Error -> {
                                showSnackbar(getString(R.string.restore_error))
                            }
                        }
                    } catch (e: Exception) {
                        Log.e("SettingsFragment", getString(R.string.import_error), e)
                        showSnackbar(getString(R.string.import_file_access_error, e.localizedMessage))
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }


    private fun setupThemeSelection() {
        // Désactiver temporairement le listener
        binding.themeRadioGroup.setOnCheckedChangeListener(null)

        // Charger le thème initial
        viewLifecycleOwner.lifecycleScope.launch {
            when (settingsManager.theme.first()) {
                "light" -> binding.lightThemeRadio.isChecked = true
                "dark" -> binding.darkThemeRadio.isChecked = true
                else -> binding.systemThemeRadio.isChecked = true
            }

            // Réactiver le listener seulement après avoir défini l'état initial
            binding.themeRadioGroup.setOnCheckedChangeListener { _, checkedId ->
                val newTheme = when (checkedId) {
                    R.id.lightThemeRadio -> "light"
                    R.id.darkThemeRadio -> "dark"
                    else -> "system"
                }

                viewLifecycleOwner.lifecycleScope.launch {
                    val currentTheme = settingsManager.theme.first()
                    // Ne mettre à jour que si le thème a réellement changé
                    if (currentTheme != newTheme) {
                        settingsManager.setTheme(newTheme)
                        updateTheme(newTheme)
                    }
                }
            }
        }
    }

    private fun updateTheme(theme: String) {
        val nightMode = when (theme) {
            "light" -> AppCompatDelegate.MODE_NIGHT_NO
            "dark" -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(nightMode)
    }

    private fun setupNotificationSettings() {
        binding.daysSlider.contentDescription = getString(R.string.notification_slider_hint)

        binding.notificationSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                checkAndRequestNotificationPermission()
            } else {
                viewLifecycleOwner.lifecycleScope.launch {
                    settingsManager.setNotificationsEnabled(false)
                    updateNotificationSettingsVisibility(false)
                }
            }
        }

        binding.daysSlider.addOnChangeListener { _, value, _ ->
            updateDaysText(value.toInt())
            viewLifecycleOwner.lifecycleScope.launch {
                settingsManager.setDaysBeforeNotification(value.toInt())
            }
            binding.notificationDaysContainer.visibility = View.VISIBLE
        }
    }

    private fun loadCurrentSettings() {
        viewLifecycleOwner.lifecycleScope.launch {
            // Charger les paramètres de thème
            when (settingsManager.theme.first()) {
                "light" -> binding.lightThemeRadio.isChecked = true
                "dark" -> binding.darkThemeRadio.isChecked = true
                else -> binding.systemThemeRadio.isChecked = true
            }

            // Charger les paramètres de notification
            binding.notificationSwitch.isChecked = settingsManager.notificationsEnabled.first()
            val days = settingsManager.daysBeforeNotification.first()
            binding.daysSlider.value = days.toFloat()
            updateDaysText(days)
            updateNotificationSettingsVisibility(binding.notificationSwitch.isChecked)
        }
    }

    private fun checkAndRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when {
                ContextCompat.checkSelfPermission(
                    requireContext(),
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED -> {
                    viewLifecycleOwner.lifecycleScope.launch {
                        settingsManager.setNotificationsEnabled(true)
                        updateNotificationSettingsVisibility(true)
                    }
                }
                shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) -> {
                    showNotificationPermissionDialog()
                }
                else -> {
                    requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        } else {
            viewLifecycleOwner.lifecycleScope.launch {
                settingsManager.setNotificationsEnabled(true)
                updateNotificationSettingsVisibility(true)
            }
        }
    }

    private fun updateNotificationSettingsVisibility(enabled: Boolean) {
        binding.notificationDaysContainer.visibility = if (enabled) View.VISIBLE else View.GONE
    }

    private fun updateDaysText(days: Int) {
        binding.daysValueText.text = when (days) {
            0 -> getString(R.string.notification_days_format_same_day)
            1 -> getString(R.string.notification_days_format_singular, days)
            else -> getString(R.string.notification_days_format_plural, days)
        }
    }


    private fun updateNotificationSettings() {
        viewLifecycleOwner.lifecycleScope.launch {
            settingsManager.setNotificationsEnabled(true)
            updateNotificationSettingsVisibility(true)
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        binding.notificationSwitch.isChecked = isGranted
        if (!isGranted) {
            showNotificationPermissionDialog()
        } else {
            updateNotificationSettings()
        }
    }

    private fun showNotificationPermissionDialog() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.notification_disabled_title))
            .setMessage(getString(R.string.notification_description))
            .setPositiveButton(getString(R.string.settings_button)) { _, _ ->
                openAppSettings()
            }
            .setNegativeButton(getString(R.string.cancel_button), null)
            .show()
    }

    private fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", requireContext().packageName, null)
        }
        startActivity(intent)
    }

    private fun setupBackupOptions() {
        // Charger la préférence d'inclusion des photos
        lifecycleScope.launch {
            binding.includePhotosSwitch.isChecked = settingsManager.includePhotosInBackup.first()
        }
        binding.includePhotosSwitch.setOnCheckedChangeListener { _, isChecked ->
            lifecycleScope.launch {
                settingsManager.setIncludePhotosInBackup(isChecked)
            }
        }

        binding.exportButton.setOnClickListener {
            showSelectiveBackupDialog()
        }

        binding.importButton.setOnClickListener {
            importLauncher.launch(arrayOf(
                "application/json",
                "text/json",
                "text/plain",
                "application/octet-stream",
                "application/zip",
                "*/*"
            ))
        }
    }

    private fun showSelectiveBackupDialog() {
        val dialog = SelectiveBackupDialog.newInstance { selectedCategories ->
            // Store selected categories for use in export launcher
            requireContext().getSharedPreferences("backup_settings", Context.MODE_PRIVATE)
                .edit()
                .putStringSet("selected_categories", selectedCategories.map { it.name }.toSet())
                .apply()

            lifecycleScope.launch {
                val includePhotos = settingsManager.includePhotosInBackup.first()
                if (includePhotos) {
                    val filename = getString(R.string.backup_filename_zip, System.currentTimeMillis())
                    exportZipLauncher.launch(filename)
                } else {
                    val filename = getString(R.string.backup_filename, System.currentTimeMillis())
                    exportLauncher.launch(filename)
                }
            }
        }
        dialog.show(parentFragmentManager, "SelectiveBackupDialog")
    }

    /** Dates moyennes de gel (phase 10.10) : calcul via Open-Meteo ou saisie manuelle. */
    private fun setupFrostDates() {
        viewLifecycleOwner.lifecycleScope.launch {
            settingsManager.frostSettings.collect { settings ->
                val b = _binding ?: return@collect
                b.frostSummaryText.text = FrostText.summary(requireContext(), settings)
                b.frostClearButton.visibility = if (settings != null) View.VISIBLE else View.GONE
            }
        }
        binding.frostSearchButton.setOnClickListener { askFrostPlace() }
        binding.frostManualButton.setOnClickListener { enterFrostDatesManually() }
        binding.frostClearButton.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch { settingsManager.setFrostSettings(null) }
        }
    }

    private fun setFrostBusy(busy: Boolean) {
        val b = _binding ?: return
        b.frostProgress.visibility = if (busy) View.VISIBLE else View.GONE
        b.frostSearchButton.isEnabled = !busy
        b.frostManualButton.isEnabled = !busy
    }

    private fun askFrostPlace() {
        val input = com.google.android.material.textfield.TextInputEditText(requireContext()).apply {
            hint = getString(R.string.frost_search_hint)
            setSingleLine()
        }
        val container = android.widget.FrameLayout(requireContext()).apply {
            val padding = (20 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding / 2, padding, 0)
            addView(input)
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.frost_search_button)
            .setMessage(R.string.frost_search_privacy)
            .setView(container)
            .setPositiveButton(R.string.frost_search_action) { _, _ ->
                val query = input.text?.toString()?.trim().orEmpty()
                if (query.length >= 2) searchFrostPlace(query)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun searchFrostPlace(query: String) {
        setFrostBusy(true)
        viewLifecycleOwner.lifecycleScope.launch {
            val places = runCatching { openMeteoClient.searchPlaces(query) }
            setFrostBusy(false)
            places.onFailure { showFrostError() }.onSuccess { list ->
                if (list.isEmpty()) {
                    Toast.makeText(requireContext(), R.string.frost_no_place, Toast.LENGTH_LONG).show()
                    return@onSuccess
                }
                val labels = list.map { place ->
                    if (place.detail.isBlank()) place.name else "${place.name} (${place.detail})"
                }
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.frost_choose_place)
                    .setItems(labels.toTypedArray()) { _, which -> computeFrostDates(list[which]) }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            }
        }
    }

    private fun computeFrostDates(place: OpenMeteoClient.Place) {
        setFrostBusy(true)
        viewLifecycleOwner.lifecycleScope.launch {
            val result = runCatching { openMeteoClient.frostDates(place.latitude, place.longitude) }
            setFrostBusy(false)
            result.onFailure { showFrostError() }.onSuccess { dates ->
                settingsManager.setFrostSettings(SettingsManager.FrostSettings(dates, place.name))
            }
        }
    }

    private fun showFrostError() {
        if (!isAdded) return
        Toast.makeText(requireContext(), R.string.frost_network_error, Toast.LENGTH_LONG).show()
    }

    /** Saisie à la main : dernière gelée de printemps, puis première gelée d'automne (jour et mois). */
    private fun enterFrostDatesManually() {
        viewLifecycleOwner.lifecycleScope.launch {
            val current = settingsManager.frostSettings.first()?.dates
            pickMonthDay(R.string.frost_last_spring_label, current?.lastSpringFrost ?: java.time.MonthDay.of(4, 15)) { spring ->
                pickMonthDay(R.string.frost_first_autumn_label, current?.firstAutumnFrost ?: java.time.MonthDay.of(10, 25)) { autumn ->
                    viewLifecycleOwner.lifecycleScope.launch {
                        settingsManager.setFrostSettings(SettingsManager.FrostSettings(FrostDates(spring, autumn), null))
                    }
                }
            }
        }
    }

    private fun pickMonthDay(titleRes: Int, initial: java.time.MonthDay, onPicked: (java.time.MonthDay) -> Unit) {
        // Année non bissextile : la date ne sert que pour le jour et le mois
        val year = 2001
        android.app.DatePickerDialog(requireContext(), { _, _, month, day ->
            onPicked(java.time.MonthDay.of(month + 1, day))
        }, year, initial.monthValue - 1, initial.dayOfMonth.coerceAtMost(28.takeIf { initial.monthValue == 2 } ?: 31)).apply {
            setTitle(titleRes)
            show()
        }
    }

    private fun setupCurrencySelection() {
        // Disponibles devises avec leur symbole
        val currencies = arrayOf("€", "$", "£", "CHF", "CAD$", "AUD$", "¥", "₹", "R$", "kr")

        // Mettre à jour le label du bouton avec la devise actuelle
        viewLifecycleOwner.lifecycleScope.launch {
            settingsManager.currency.collect { currentSymbol ->
                binding.currencyButton.text = getString(R.string.currency_current_label, currentSymbol)
            }
        }

        binding.currencyButton.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                val currentSymbol = settingsManager.currency.first()
                val currentIndex = currencies.indexOf(currentSymbol).takeIf { it >= 0 } ?: 0

                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(getString(R.string.currency_settings_title))
                    .setSingleChoiceItems(currencies, currentIndex) { dialog, which ->
                        val selectedSymbol = currencies[which]
                        viewLifecycleOwner.lifecycleScope.launch {
                            settingsManager.setCurrency(selectedSymbol)
                        }
                        dialog.dismiss()
                    }
                    .setNegativeButton(getString(R.string.cancel), null)
                    .show()
            }
        }
    }

    private fun setupOnboardingButton() {
        binding.showOnboardingButton.setOnClickListener {
            val intent = Intent(requireContext(), OnboardingActivity::class.java)
            startActivity(intent)
        }
    }

    private fun showSnackbar(message: String) {
        view?.let {
            Snackbar.make(it, message, Snackbar.LENGTH_LONG).show()
        }
    }


    private fun takePersistablePermissions(uri: Uri) {
        val contentResolver = requireContext().contentResolver
        val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            contentResolver.takePersistableUriPermission(uri, takeFlags)
        } catch (e: Exception) {
            Log.e("SettingsFragment", getString(R.string.error_persistent_permissions), e)
        }
    }

    private fun setupVersionInfo() {
        try {
            val packageManager = requireContext().packageManager
            val versionName = packageManager.getPackageInfo(requireContext().packageName, 0).versionName
            binding.versionTextView.text = getString(R.string.version_format_string, versionName)
        } catch (e: Exception) {
            e.printStackTrace()
            binding.versionTextView.text = getString(R.string.version_unknown)
        }
    }

    private fun setupLicenseInfo() {
        binding.licenseTextView.setOnClickListener {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.gnu.org/licenses/gpl-3.0.html"))
            startActivity(intent)
        }
        binding.sourceCodeTextView.setOnClickListener {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Aleskandr33/hortus-logbook"))
            startActivity(intent)
        }
    }

    private fun setupIconsCredits() {
        binding.iconsCreditsTextView.setOnClickListener {
            val url = "https://fonts.google.com/icons"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        }
    }

    private fun setupCalendarSync() {
        // Charger l'état initial
        viewLifecycleOwner.lifecycleScope.launch {
            val syncEnabled = settingsManager.calendarSyncEnabled.first()
            binding.calendarSyncSwitch.isChecked = syncEnabled
            binding.calendarSyncOptions.visibility = if (syncEnabled) View.VISIBLE else View.GONE

            // Mettre à jour le label du bouton calendrier
            updateCalendarButtonLabel()
            updateReminderButtonLabel()
        }

        binding.calendarSyncSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                // Vérifier les permissions calendrier
                val readGranted = ContextCompat.checkSelfPermission(
                    requireContext(), Manifest.permission.READ_CALENDAR
                ) == PackageManager.PERMISSION_GRANTED
                val writeGranted = ContextCompat.checkSelfPermission(
                    requireContext(), Manifest.permission.WRITE_CALENDAR
                ) == PackageManager.PERMISSION_GRANTED

                if (readGranted && writeGranted) {
                    enableCalendarSync()
                } else {
                    calendarPermissionLauncher.launch(arrayOf(
                        Manifest.permission.READ_CALENDAR,
                        Manifest.permission.WRITE_CALENDAR
                    ))
                }
            } else {
                disableCalendarSync()
            }
        }

        binding.selectCalendarButton.setOnClickListener {
            showCalendarPicker()
        }

        binding.calendarReminderButton.setOnClickListener {
            showReminderPicker()
        }
    }

    private fun enableCalendarSync() {
        val calendars = calendarSyncService.getAvailableCalendars()
        if (calendars.isEmpty()) {
            binding.calendarSyncSwitch.isChecked = false
            Toast.makeText(requireContext(), R.string.calendar_sync_no_calendars, Toast.LENGTH_SHORT).show()
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val currentCalendarId = settingsManager.calendarId.first()
            // Si aucun calendrier sélectionné, pré-sélectionner le premier
            if (currentCalendarId == -1L) {
                settingsManager.setCalendarId(calendars.first().id)
            }

            settingsManager.setCalendarSyncEnabled(true)
            binding.calendarSyncOptions.visibility = View.VISIBLE
            updateCalendarButtonLabel()

            // Synchroniser toutes les activités futures
            val count = viewModel.syncAllFutureActivities()
            if (count > 0) {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.calendar_sync_enabled_toast, count),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun disableCalendarSync() {
        viewLifecycleOwner.lifecycleScope.launch {
            settingsManager.setCalendarSyncEnabled(false)
            binding.calendarSyncOptions.visibility = View.GONE

            // Supprimer tous les événements calendrier
            viewModel.removeAllCalendarEvents()
            Toast.makeText(requireContext(), R.string.calendar_sync_disabled_toast, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showCalendarPicker() {
        val calendars = calendarSyncService.getAvailableCalendars()
        if (calendars.isEmpty()) {
            Toast.makeText(requireContext(), R.string.calendar_sync_no_calendars, Toast.LENGTH_SHORT).show()
            return
        }

        val names = calendars.map { "${it.name} (${it.accountName})" }.toTypedArray()

        viewLifecycleOwner.lifecycleScope.launch {
            val currentId = settingsManager.calendarId.first()
            val currentIndex = calendars.indexOfFirst { it.id == currentId }.takeIf { it >= 0 } ?: 0

            MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.calendar_sync_select))
                .setSingleChoiceItems(names, currentIndex) { dialog, which ->
                    val selectedCalendar = calendars[which]
                    viewLifecycleOwner.lifecycleScope.launch {
                        settingsManager.setCalendarId(selectedCalendar.id)
                        updateCalendarButtonLabel()
                    }
                    dialog.dismiss()
                }
                .setNegativeButton(getString(R.string.cancel), null)
                .show()
        }
    }

    private fun showReminderPicker() {
        val reminderLabels = arrayOf(
            getString(R.string.calendar_sync_reminder_none),
            getString(R.string.calendar_sync_reminder_30min),
            getString(R.string.calendar_sync_reminder_1h),
            getString(R.string.calendar_sync_reminder_2h),
            getString(R.string.calendar_sync_reminder_1d),
            getString(R.string.calendar_sync_reminder_2d)
        )
        val reminderValues = intArrayOf(0, 30, 60, 120, 1440, 2880)

        viewLifecycleOwner.lifecycleScope.launch {
            val currentMinutes = settingsManager.calendarReminderMinutes.first()
            val currentIndex = reminderValues.indexOf(currentMinutes).takeIf { it >= 0 } ?: 2

            MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.calendar_sync_reminder))
                .setSingleChoiceItems(reminderLabels, currentIndex) { dialog, which ->
                    val selectedMinutes = reminderValues[which]
                    viewLifecycleOwner.lifecycleScope.launch {
                        settingsManager.setCalendarReminderMinutes(selectedMinutes)
                        updateReminderButtonLabel()
                    }
                    dialog.dismiss()
                }
                .setNegativeButton(getString(R.string.cancel), null)
                .show()
        }
    }

    private suspend fun updateCalendarButtonLabel() {
        val calendarId = settingsManager.calendarId.first()
        if (calendarId != -1L) {
            val calendars = calendarSyncService.getAvailableCalendars()
            val selected = calendars.find { it.id == calendarId }
            if (selected != null) {
                binding.selectCalendarButton.text = "${getString(R.string.calendar_sync_select)} : ${selected.name}"
                return
            }
        }
        binding.selectCalendarButton.text = getString(R.string.calendar_sync_select)
    }

    private suspend fun updateReminderButtonLabel() {
        val minutes = settingsManager.calendarReminderMinutes.first()
        val label = when (minutes) {
            0 -> getString(R.string.calendar_sync_reminder_none)
            30 -> getString(R.string.calendar_sync_reminder_30min)
            60 -> getString(R.string.calendar_sync_reminder_1h)
            120 -> getString(R.string.calendar_sync_reminder_2h)
            1440 -> getString(R.string.calendar_sync_reminder_1d)
            2880 -> getString(R.string.calendar_sync_reminder_2d)
            else -> getString(R.string.calendar_sync_reminder_1h)
        }
        binding.calendarReminderButton.text = "${getString(R.string.calendar_sync_reminder)} : $label"
    }

    private fun setupPrivacySettings() {
        binding.privacySettingsButton.setOnClickListener {
            ConsentDialogFragment.newInstance().show(parentFragmentManager, ConsentDialogFragment.TAG)
        }
    }
    
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}