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
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.hortusapp.hortuslogbook.databinding.FragmentSeedListBinding
import com.hortusapp.hortuslogbook.constants.ProductCategory
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@AndroidEntryPoint
class SeedListFragment : Fragment(R.layout.fragment_seed_list) {
    private var _binding: FragmentSeedListBinding? = null
    private val binding get() = _binding!!
    private val viewModel: SeedViewModel by viewModels()
    private lateinit var seedAdapter: SeedAdapter
    val photoHandler = PhotoPermissionHandler(this)
    private var currentDialog: SeedFormDialog? = null

    @Inject lateinit var seedPacketRecognizer: SeedPacketRecognizer
    @Inject lateinit var settingsManager: SettingsManager

    private var onSeedSelectedListener: ((Int, String) -> Unit)? = null

    companion object {
        private const val ARG_OPEN_ID = "open_id"

        /** Liste avec la fiche de cette plante ouverte. */
        fun newInstanceWithSheet(seedId: Int) = SeedListFragment().apply {
            arguments = Bundle().apply { putInt(ARG_OPEN_ID, seedId) }
        }

        fun newInstance(onSeedSelected: (Int, String) -> Unit): SeedListFragment {
            return SeedListFragment().apply {
                this.onSeedSelectedListener = onSeedSelected
            }
        }
    }

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) exportPdf() else {
            showMessage(getString(R.string.storage_permission_required))
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentSeedListBinding.bind(view)

        setupRecyclerView()
        setupAddButton()
        observeSeeds()
        setupFilterButton()
        setupRenewalButton()
        setupPdfExport()
        openRequestedSheet()
    }

    /** Fiche demandée à l'ouverture, une seule fois (pas au retour sur la liste). */
    private fun openRequestedSheet() {
        val seedId = arguments?.getInt(ARG_OPEN_ID, 0)?.takeIf { it != 0 } ?: return
        arguments?.remove(ARG_OPEN_ID)
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.getSeedById(seedId).first()?.let { showEditDialog(it) }
        }
    }

    /** Liste des graines à renouveler (toutes les graines, sans tenir compte du filtre). */
    private fun setupRenewalButton() {
        binding.renewalButton.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                val seeds = viewModel.getAllSeedsForExport()
                SeedRenewal.showDialog(requireContext(), seeds)
            }
        }
        // Graines à échanger (grainothèque), elles aussi sur toutes les graines
        binding.exchangeButton.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                SeedExchange.showDialog(requireContext(), viewModel.getAllSeedsForExport())
            }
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
                    items = ProductCategory.entries,
                    selectedItems = viewModel.selectedCategories.first(),  // Utiliser la valeur du ViewModel
                    onSelectionChanged = { newSelection ->
                        viewModel.updateCategoryFilters(newSelection)
                    }
                )
            }
        }
    }

    private fun setupRecyclerView() {
        seedAdapter = SeedAdapter(
            onEditClick = { seed -> showEditDialog(seed) },
            onDeleteClick = { seed -> showDeleteDialog(seed) },
            onHistoryClick = { seed -> showSeedHistory(seed) },
            onStatisticsClick = { seed -> showSeedStatistics(seed) },
            onPhotosClick = { seed ->
                requireActivity().supportFragmentManager.beginTransaction()
                    .replace(R.id.fragmentContainer, PhotoTimelineFragment.newInstanceForSeed(seed))
                    .addToBackStack(null)
                    .commit()
            },
            onSeedClick = { seed ->
                // Si un listener est défini, l'appeler, sinon comportement normal
                if (onSeedSelectedListener != null) {
                    onSeedSelectedListener?.invoke(seed.id, seed.name)
                    // Si dans un dialogue, on peut le fermer
                    if (this.parentFragment is DialogFragment) {
                        (this.parentFragment as DialogFragment).dismiss()
                    }
                } else {
                    // Comportement normal existant - dialogue d'édition, etc.
                    showEditDialog(seed)
                }
            }
        )
        binding.seedRecyclerView.apply {
            adapter = seedAdapter
            layoutManager = LinearLayoutManager(requireContext())
        }
    }

    private fun setupAddButton() {
        binding.addSeedButton.setOnClickListener {
            currentDialog = SeedFormDialog(
                context = requireContext(),
                lifecycleOwner = this,
                photoHandler = photoHandler,
                seedPacketRecognizer = seedPacketRecognizer,
                fragmentManager = parentFragmentManager,
                settingsManager = settingsManager,
                onSeedCreated = { (seed, _) ->
                    lifecycleScope.launch {
                        viewModel.insertSeed(seed)
                    }
                }
            ).also { it.show() }
        }
    }

    private fun showEditDialog(seed: Seed) {
        currentDialog = SeedFormDialog(
            context = requireContext(),
            lifecycleOwner = this,
            photoHandler = photoHandler,
            existingSeed = seed,
            seedPacketRecognizer = seedPacketRecognizer,
            fragmentManager = parentFragmentManager,
            settingsManager = settingsManager,
            onSeedCreated = { (updatedSeed, oldPhotoPath) ->
                lifecycleScope.launch {
                    viewModel.updateSeed(updatedSeed, oldPhotoPath)
                }
            }
        ).also { it.show() }
    }

    private fun showDeleteDialog(seed: Seed) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.delete_seed_title))
            .setMessage(getString(R.string.delete_seed_message))
            .setPositiveButton(getString(R.string.delete_button)) { _, _ ->
                lifecycleScope.launch {
                    viewModel.deleteSeed(seed)
                }
            }
            .setNegativeButton(getString(R.string.cancel_button), null)
            .show()
    }

    private fun showSeedHistory(seed: Seed) {
        val fragment = PlantHistoryFragment.newInstanceForSeed(seed.id, seed.name)
        requireActivity().supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .addToBackStack(null)
            .commit()
    }

    private fun showSeedStatistics(seed: Seed) {
        val fragment = PlantStatisticsFragment.newInstanceForSeed(seed)
        requireActivity().supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .addToBackStack(null)
            .commit()
    }

    private fun observeSeeds() {
        val highlightId = arguments?.getInt(SearchFragment.ARG_HIGHLIGHT_ID, -1) ?: -1
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.filteredSeeds
                    .flowWithLifecycle(viewLifecycleOwner.lifecycle)
                    .collect { seeds ->
                        withContext(Dispatchers.Main) {
                            if (highlightId != -1) {
                                val position = seeds.indexOfFirst { it.id == highlightId }
                                seedAdapter.submitList(seeds) {
                                    if (position >= 0) {
                                        binding.seedRecyclerView.post {
                                            binding.seedRecyclerView.scrollToPosition(position)
                                        }
                                        arguments?.remove(SearchFragment.ARG_HIGHLIGHT_ID)
                                    }
                                }
                            } else {
                                seedAdapter.submitList(seeds)
                            }
                            updateEmptyState(seeds)
                        }
                    }
            }
        }
    }

    private fun updateEmptyState(seeds: List<Seed>) {
        binding.emptySeedText.visibility =
            if (seeds.isEmpty()) View.VISIBLE else View.GONE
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
            .setTitle(R.string.storage_permission_title)
            .setMessage(R.string.storage_permission_message)
            .setPositiveButton(R.string.ok_button) { _, _ ->
                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            .setNegativeButton(R.string.cancel_button, null)
            .show()
    }

    private fun exportPdf() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val fileName = getString(R.string.pdf_calendar_filename, System.currentTimeMillis())
                val file = File(requireContext().getExternalFilesDir(null), fileName)
                file.parentFile?.mkdirs()

                PdfGenerator(requireContext()).generateSeedingCalendar(
                    seeds = viewModel.getAllSeedsForExport(),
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

    override fun onDestroyView() {
        super.onDestroyView()
        currentDialog = null
        _binding = null
    }

    private fun showMessage(message: String) {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(message)
            .setPositiveButton(getString(R.string.ok_button), null)
            .show()
    }
}