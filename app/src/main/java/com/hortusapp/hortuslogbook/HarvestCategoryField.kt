package com.hortusapp.hortuslogbook

import android.content.Context
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import com.hortusapp.hortuslogbook.constants.HarvestCategory

/**
 * Liste déroulante « Ce que je récolte » des fiches graines et vivaces.
 *
 * Propose une valeur selon la catégorie (annuelles) ou le type (vivaces) choisi,
 * tant que l'utilisateur n'a pas fait son propre choix.
 */
class HarvestCategoryField(
    private val context: Context,
    private val dropdown: AutoCompleteTextView
) {
    private val options: List<HarvestCategory?> = listOf(null) + HarvestCategory.entries
    private var userChoice = false

    init {
        val labels = options.map { label(it) }
        dropdown.setAdapter(ArrayAdapter(context, R.layout.list_item, labels))
        dropdown.setOnItemClickListener { _, _, _, _ -> userChoice = true }
        setValue(null)
    }

    /** Valeur enregistrée d'une fiche existante : elle n'est plus remplacée par les suggestions. */
    fun setInitialValue(key: String?) {
        setValue(HarvestCategory.fromStorageKeyOrNull(key))
        userChoice = key != null
    }

    /** Suggestion liée à la catégorie ou au type, ignorée si l'utilisateur a déjà choisi. */
    fun suggest(category: HarvestCategory?) {
        if (!userChoice) setValue(category)
    }

    /** Clé à enregistrer (null = aucune récolte / non renseigné). */
    val storageKey: String?
        get() {
            val text = dropdown.text.toString()
            return options.firstOrNull { label(it) == text }?.storageKey
        }

    private fun setValue(category: HarvestCategory?) {
        dropdown.setText(label(category), false)
    }

    private fun label(category: HarvestCategory?): String =
        category?.toLocalizedString(context) ?: context.getString(R.string.harvest_category_none)
}
