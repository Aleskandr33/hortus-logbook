package com.hortusapp.hortuslogbook.constants

import android.content.Context
import com.hortusapp.hortuslogbook.R

enum class NavItemType : EnumWithLocalizedString {
    CALENDAR,
    SEEDS,
    PERENNIALS,
    LOG,
    TODO,
    HARVESTS,
    NOTES,
    ASSISTANT,
    GARDEN_PLAN,
    GENERAL_STATISTICS,
    PLANT_PROBLEMS,
    EDIT_NAV; // Élément spécial pour l'édition

    override val storageKey: String
        get() = name

    override fun toLocalizedString(context: Context): String {
        return context.getString(when (this) {
            CALENDAR -> R.string.calendar_menu_title
            SEEDS -> R.string.seed_menu_title
            PERENNIALS -> R.string.perennial_menu_title
            LOG -> R.string.log_menu_title
            TODO -> R.string.todo_menu_title
            HARVESTS -> R.string.harvests_menu_title
            NOTES -> R.string.notes_menu_title
            ASSISTANT -> R.string.garden_assistant_menu_title
            GARDEN_PLAN -> R.string.garden_plan_menu_title
            GENERAL_STATISTICS -> R.string.general_statistics_menu_title
            PLANT_PROBLEMS -> R.string.problem_menu_title
            EDIT_NAV -> R.string.edit_nav_title
        })
    }

    companion object {
        fun fromStorageKey(key: String): NavItemType {
            return entries.find { it.storageKey == key }
                ?: throw IllegalArgumentException("Invalid navigation item type: $key")
        }

        // Liste des éléments disponibles pour la navigation (exclure EDIT_NAV)
        val AVAILABLE_ITEMS = entries.filter { it != EDIT_NAV }

        // Mappings vers les icônes
        val ICONS = mapOf(
            CALENDAR to R.drawable.calendrier,
            SEEDS to R.drawable.annuelles,
            PERENNIALS to R.drawable.vivaces,
            LOG to R.drawable.journal,
            TODO to R.drawable.afaire,
            HARVESTS to R.drawable.recolte,
            NOTES to R.drawable.notes,
            ASSISTANT to R.drawable.assistant,
            GARDEN_PLAN to R.drawable.plan,
            GENERAL_STATISTICS to R.drawable.statistiques2,
            PLANT_PROBLEMS to R.drawable.ic_plant_problems,
            EDIT_NAV to R.drawable.edition
        )
    }
}