package com.hortusapp.hortuslogbook

import android.app.DatePickerDialog
import android.content.Context
import android.view.LayoutInflater
import android.widget.ArrayAdapter
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.LifecycleOwner
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.hortusapp.hortuslogbook.constants.PlantProblemOutcome
import com.hortusapp.hortuslogbook.constants.PlantProblemType
import com.hortusapp.hortuslogbook.databinding.DialogPlantProblemBinding
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/**
 * Saisie d'une maladie ou d'un ravageur observé (phase 10.5) : problème (liste ou saisie
 * libre), date, plantes et parcelle concernées, traitement, résultat et remarques.
 */
class PlantProblemFormDialog(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val existingProblem: PlantProblem? = null,
    private val onSaved: (PlantProblem) -> Unit
) {
    private lateinit var binding: DialogPlantProblemBinding
    private lateinit var links: PlantLinkSelector
    private var selectedType: PlantProblemType? =
        existingProblem?.let { PlantProblemType.fromStorageKey(it.problemKey) }
    private var selectedOutcome: PlantProblemOutcome =
        existingProblem?.let { PlantProblemOutcome.fromStorageKey(it.outcomeKey) } ?: PlantProblemOutcome.ONGOING
    private var date: Long = existingProblem?.date ?: System.currentTimeMillis()

    fun show() {
        val dialog = BottomSheetDialog(context)
        binding = DialogPlantProblemBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(binding.root)

        if (existingProblem != null) binding.dialogTitle.setText(R.string.problem_edit)
        setupTypeDropdown()
        setupOutcomeDropdown()
        setupDate()
        links = PlantLinkSelector(
            context, lifecycleOwner, binding.selectPlantsButton, binding.selectPlotButton, binding.linksSummaryText,
            existingProblem?.seedIds.orEmpty(), existingProblem?.perennialIds.orEmpty(), existingProblem?.gardenPlotId
        )
        existingProblem?.let {
            binding.customNameInput.setText(it.customName)
            binding.treatmentInput.setText(it.treatment)
            binding.notesInput.setText(it.notes)
        }

        binding.cancelButton.setOnClickListener { dialog.dismiss() }
        binding.saveButton.setOnClickListener {
            buildProblem()?.let { problem ->
                onSaved(problem)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    /** Maladies, puis ravageurs, puis « Autre » ; chaque groupe trié par nom. */
    private fun setupTypeDropdown() {
        val types = PlantProblemType.entries.sortedWith(
            compareBy<PlantProblemType> { it.kind.ordinal }.thenBy { it.toLocalizedString(context).lowercase() }
        )
        val labels = types.map { type ->
            if (type.kind == PlantProblemType.Kind.OTHER) type.toLocalizedString(context)
            else "${type.toLocalizedString(context)} · ${context.getString(type.kind.labelRes)}"
        }
        binding.problemTypeDropdown.setAdapter(ArrayAdapter(context, android.R.layout.simple_list_item_1, labels))
        selectedType?.let { binding.problemTypeDropdown.setText(labels[types.indexOf(it)], false) }
        binding.problemTypeDropdown.setOnItemClickListener { _, _, position, _ ->
            selectedType = types[position]
            binding.problemTypeLayout.error = null
            updateCustomNameVisibility()
        }
        binding.customNameInput.doAfterTextChanged { binding.customNameLayout.error = null }
        updateCustomNameVisibility()
    }

    private fun updateCustomNameVisibility() {
        binding.customNameLayout.isVisible = selectedType == PlantProblemType.OTHER
    }

    private fun setupOutcomeDropdown() {
        val outcomes = PlantProblemOutcome.entries
        val labels = outcomes.map { it.toLocalizedString(context) }
        binding.outcomeDropdown.setAdapter(ArrayAdapter(context, android.R.layout.simple_list_item_1, labels))
        binding.outcomeDropdown.setText(labels[outcomes.indexOf(selectedOutcome)], false)
        binding.outcomeDropdown.setOnItemClickListener { _, _, position, _ -> selectedOutcome = outcomes[position] }
    }

    private fun setupDate() {
        val format = DateFormat.getDateInstance(DateFormat.MEDIUM)
        binding.dateInput.setText(format.format(Date(date)))
        binding.dateInput.setOnClickListener {
            val calendar = Calendar.getInstance().apply { timeInMillis = date }
            DatePickerDialog(context, { _, year, month, day ->
                calendar.set(year, month, day)
                date = calendar.timeInMillis
                binding.dateInput.setText(format.format(Date(date)))
            }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show()
        }
    }

    private fun buildProblem(): PlantProblem? {
        val type = selectedType
        if (type == null) {
            binding.problemTypeLayout.error = context.getString(R.string.problem_type_required)
            return null
        }
        val customName = binding.customNameInput.text?.toString()?.trim().orEmpty()
        if (type == PlantProblemType.OTHER && customName.isEmpty()) {
            binding.customNameLayout.error = context.getString(R.string.problem_custom_name_required)
            return null
        }
        return (existingProblem ?: PlantProblem(problemKey = type.storageKey)).copy(
            problemKey = type.storageKey,
            customName = customName.takeIf { type == PlantProblemType.OTHER },
            date = date,
            seedIds = links.seedIds,
            perennialIds = links.perennialIds,
            gardenPlotId = links.plotId,
            treatment = binding.treatmentInput.text?.toString()?.trim().orEmpty(),
            outcomeKey = selectedOutcome.storageKey,
            notes = binding.notesInput.text?.toString()?.trim().orEmpty()
        )
    }
}
