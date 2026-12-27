package com.hortusapp.hortuslogbook

import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.hortusapp.hortuslogbook.databinding.FragmentPerennialListBinding
import com.hortusapp.hortuslogbook.constants.PlantType
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@AndroidEntryPoint
class PerennialListFragment : Fragment(R.layout.fragment_perennial_list) {
    private var _binding: FragmentPerennialListBinding? = null
    private val binding get() = _binding!!
    private val viewModel: PerennialViewModel by viewModels()
    private lateinit var perennialAdapter: PerennialAdapter
    val photoHandler = PhotoPermissionHandler(this)
    private var currentDialog: PerennialFormDialog? = null

    @Inject lateinit var plantIdentificationService: PlantIdentificationService
    @Inject lateinit var settingsManager: SettingsManager

    private var onPerennialSelectedListener: ((Int, String) -> Unit)? = null

    companion object {
        private const val ARG_OPEN_ID = "open_id"

        /** Liste avec la fiche de cette plante ouverte. */
        fun newInstanceWithSheet(perennialId: Int) = PerennialListFragment().apply {
            arguments = Bundle().apply { putInt(ARG_OPEN_ID, perennialId) }
        }

        fun newInstance(onPerennialSelected: (Int, String) -> Unit): PerennialListFragment {
            return PerennialListFragment().apply {
                this.onPerennialSelectedListener = onPerennialSelected
            }
        }
    }

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) exportPdf() else {
            showMessage(getString(R.string.permission_storage_required))
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentPerennialListBinding.bind(view)

        setupRecyclerView()
        observePerennials()
        setupAddButton()
        setupFilterButton()
        setupPdfExport()
        openRequestedSheet()
    }

    /** Fiche demandée à l'ouverture, une seule fois (pas au retour sur la liste). */
    private fun openRequestedSheet() {
        val perennialId = arguments?.getInt(ARG_OPEN_ID, 0)?.takeIf { it != 0 } ?: return
        arguments?.remove(ARG_OPEN_ID)
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.getPerennialById(perennialId).first()?.let { showEditDialog(it) }
        }
    }

    override fun onResume() {
        super.onResume()
        // Reconnecte le dialog au photoHandler au retour de la caméra.
        // Nécessaire si Android a recréé le Fragment (mémoire basse, appel entrant…)
        // alors que currentDialog était encore ouvert.
        val dialog = currentDialog
        if (dialog != null && photoHandler.currentDialog == null) {
            photoHandler.currentDialog = dialog
        }
    }

    private fun setupFilterButton() {
        binding.filterButton.setOnClickListener { button ->
            viewLifecycleOwner.lifecycleScope.launch {
                MenuUtils.createFilterMenu(
                    context = requireContext(),
                    anchorView = button,
                    items = PlantType.entries,
                    selectedItems = viewModel.selectedTypes.first(),
                    onSelectionChanged = { newSelection ->
                        viewModel.updateTypeFilters(newSelection)
                    }
                )
            }
        }
    }

    private fun setupRecyclerView() {
        perennialAdapter = PerennialAdapter(
            onEditClick = { perennial -> showEditDialog(perennial) },
            onDeleteClick = { perennial -> showDeleteDialog(perennial) },
            onHistoryClick = { perennial -> showPerennialHistory(perennial) },
            onStatisticsClick = { perennial -> showPerennialStatistics(perennial) },
            onPhotosClick = { perennial ->
                requireActivity().supportFragmentManager.beginTransaction()
                    .replace(R.id.fragmentContainer, PhotoTimelineFragment.newInstanceForPerennial(perennial))
                    .addToBackStack(null)
                    .commit()
            },
            onPerennialClick = { perennial ->
                // Si un listener est défini, l'appeler, sinon comportement normal
                if (onPerennialSelectedListener != null) {
                    onPerennialSelectedListener?.invoke(perennial.id, perennial.name)
                    // Si dans un dialogue, on peut le fermer
                    if (this.parentFragment is DialogFragment) {
                        (this.parentFragment as DialogFragment).dismiss()
                    }
                } else {
                    // Comportement normal existant - dialogue d'édition, etc.
                    showEditDialog(perennial)
                }
            }
        )
        binding.perennialRecyclerView.apply {
            adapter = perennialAdapter
            layoutManager = LinearLayoutManager(context)
        }
    }

    private fun showAddDialog() {
        currentDialog = PerennialFormDialog(
            context = requireContext(),
            lifecycleOwner = this,
            photoHandler = photoHandler,
            plantIdentificationService = plantIdentificationService,
            fragmentManager = parentFragmentManager,
            settingsManager = settingsManager,
            onPerennialCreated = { (perennial, _) ->
                lifecycleScope.launch {
                    viewModel.insertPerennial(perennial)
                }
            }
        ).also { it.show() }
    }

    private fun showEditDialog(perennial: Perennial) {
        currentDialog = PerennialFormDialog(
            context = requireContext(),
            lifecycleOwner = this,
            photoHandler = photoHandler,
            existingPerennial = perennial,
            plantIdentificationService = plantIdentificationService,
            fragmentManager = parentFragmentManager,
            settingsManager = settingsManager,
            onPerennialCreated = { (updatedPerennial, oldPhotoPath) ->
                lifecycleScope.launch {
                    viewModel.updatePerennial(updatedPerennial, oldPhotoPath)
                }
            }
        ).also { it.show() }
    }

    private fun showDeleteDialog(perennial: Perennial) {
        viewLifecycleOwner.lifecycleScope.launch {
            // Prévenir que la vivace sera aussi retirée du plan du jardin, si elle y est placée
            val isOnGardenPlan = viewModel.countGardenPlanPlacements(perennial) > 0
            val message = if (isOnGardenPlan) {
                getString(R.string.delete_perennial_message) + "\n\n" +
                    getString(R.string.delete_perennial_garden_plan_warning)
            } else {
                getString(R.string.delete_perennial_message)
            }

            MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.delete_perennial_title))
                .setMessage(message)
                .setPositiveButton(getString(R.string.delete_button)) { _, _ ->
                    lifecycleScope.launch {
                        viewModel.deletePerennial(perennial)
                    }
                }
                .setNegativeButton(getString(R.string.cancel_button), null)
                .show()
        }
    }

    private fun showPerennialHistory(perennial: Perennial) {
        val fragment = PlantHistoryFragment.newInstanceForPerennial(perennial.id, perennial.name)
        requireActivity().supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .addToBackStack(null)
            .commit()
    }

    private fun showPerennialStatistics(perennial: Perennial) {
        val fragment = PlantStatisticsFragment.newInstanceForPerennial(perennial)
        requireActivity().supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .addToBackStack(null)
            .commit()
    }

    private fun setupAddButton() {
        binding.addPerennialButton.setOnClickListener {
            showAddDialog()
        }
    }

    private fun observePerennials() {
        val highlightId = arguments?.getInt(SearchFragment.ARG_HIGHLIGHT_ID, -1) ?: -1
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.filteredPerennials
                    .flowWithLifecycle(viewLifecycleOwner.lifecycle)
                    .collect { perennials ->
                        withContext(Dispatchers.Main) {
                            if (highlightId != -1) {
                                val position = perennials.indexOfFirst { it.id == highlightId }
                                perennialAdapter.submitList(perennials) {
                                    if (position >= 0) {
                                        binding.perennialRecyclerView.post {
                                            binding.perennialRecyclerView.scrollToPosition(position)
                                        }
                                        arguments?.remove(SearchFragment.ARG_HIGHLIGHT_ID)
                                    }
                                }
                            } else {
                                perennialAdapter.submitList(perennials)
                            }
                            updateEmptyState(perennials)
                        }
                    }
            }
        }
    }

    private fun updateEmptyState(perennials: List<Perennial>) {
        binding.emptyPerennialText.isVisible = perennials.isEmpty()
    }

    private fun setupPdfExport() {
        binding.exportPdfButton.setOnClickListener {
            checkStoragePermissionAndExport()
        }
    }

    private fun checkStoragePermissionAndExport() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            when {
                ContextCompat.checkSelfPermission(
                    requireContext(),
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED -> exportPdf()
                shouldShowRequestPermissionRationale(Manifest.permission.WRITE_EXTERNAL_STORAGE) ->
                    showStoragePermissionDialog()
                else -> storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        } else {
            exportPdf()
        }
    }

    private fun showStoragePermissionDialog() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.permission_storage_title)
            .setMessage(R.string.permission_storage_message)
            .setPositiveButton(R.string.permission_allow) { _, _ ->
                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            .setNegativeButton(R.string.permission_later, null)
            .show()
    }

    private fun exportPdf() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val fileName = getString(R.string.perennial_calendar_filename, System.currentTimeMillis())
                val file = File(requireContext().getExternalFilesDir(null), fileName)
                file.parentFile?.mkdirs()

                PdfGenerator(requireContext()).generatePerennialCalendar(
                    perennials = viewModel.getAllPerennialsForExport(),
                    filePath = file.absolutePath
                )

                openPdf(file)
                showMessage(getString(R.string.pdf_export_success))
            } catch (e: Exception) {
                showMessage(getString(R.string.pdf_error_message, e.message))
            }
        }
    }

    private fun openPdf(file: File) {
        val uri = FileProvider.getUriForFile(
            requireContext(),
            "${requireContext().packageName}.provider",
            file
        )
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            startActivity(this)
        }
    }

    private fun showMessage(message: String) {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(message)
            .setPositiveButton(getString(R.string.ok_button), null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        currentDialog = null
        _binding = null
    }
}