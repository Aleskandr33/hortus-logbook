package com.hortusapp.hortuslogbook

import android.content.Context
import android.view.LayoutInflater
import android.widget.CheckBox
import android.widget.LinearLayout
import com.google.android.material.bottomsheet.BottomSheetDialog
import android.view.ViewGroup
import com.hortusapp.hortuslogbook.databinding.DialogActivityTypeSelectionBinding
import com.hortusapp.hortuslogbook.constants.ActivityType

class ActivityTypeSelector(
    private val context: Context,
    private val items: List<ActivityType>,
    private val initialSelection: Set<ActivityType>,
    private val onTypesSelected: (Set<ActivityType>) -> Unit
) {
    private lateinit var dialog: BottomSheetDialog
    private lateinit var binding: DialogActivityTypeSelectionBinding
    private val checkBoxes = mutableMapOf<ActivityType, CheckBox>()


    fun show() {
        dialog = BottomSheetDialog(context)
        binding = DialogActivityTypeSelectionBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(binding.root)

        setupCheckboxes()
        setupButtons()

        // Restaurer la sélection précédente
        if (initialSelection.isEmpty()) {
            binding.allTypesCheckbox.isChecked = true
            checkBoxes.values.forEach { it.isChecked = false }
        } else {
            binding.allTypesCheckbox.isChecked = false
            initialSelection.forEach { type ->
                checkBoxes[type]?.isChecked = true
            }
        }

        dialog.show()
    }

    private fun setupCheckboxes() {
        // Gestionnaire pour la case "Toutes les activités"
        binding.allTypesCheckbox.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                checkBoxes.values.forEach { it.isChecked = false }
            }
        }

        // Création des cases à cocher pour chaque type
        items.forEach { type ->
            val checkBox = CheckBox(context).apply {
                text = type.toLocalizedString(context)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, 0, 0, 16)
                }

                setOnCheckedChangeListener { _, isChecked ->
                    if (isChecked) {
                        binding.allTypesCheckbox.isChecked = false
                    }
                }
            }

            checkBoxes[type] = checkBox
            binding.checkboxContainer.addView(checkBox)
        }
    }

    private fun setupButtons() {
        binding.cancelButton.setOnClickListener {
            dialog.dismiss()
        }

        binding.applyButton.setOnClickListener {
            val selectedTypes = if (binding.allTypesCheckbox.isChecked) {
                emptySet()
            } else {
                checkBoxes
                    .filter { it.value.isChecked }
                    .map { it.key }
                    .toSet()
            }

            onTypesSelected(selectedTypes)
            dialog.dismiss()
        }
    }
}