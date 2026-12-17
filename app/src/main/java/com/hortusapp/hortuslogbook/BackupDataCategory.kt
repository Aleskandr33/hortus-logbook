package com.hortusapp.hortuslogbook

import android.content.Context

enum class BackupDataCategory(val stringRes: Int, val isEssential: Boolean = false) {
    ACTIVITIES(R.string.backup_category_activities),
    SEEDS(R.string.backup_category_seeds, true),
    PERENNIALS(R.string.backup_category_perennials, true),
    NOTES(R.string.backup_category_notes),
    GARDEN_PLANS(R.string.backup_category_garden_plans),
    GARDEN_PLOTS(R.string.backup_category_garden_plots),
    PLANT_PLACEMENTS(R.string.backup_category_plant_placements),
    ASSOCIATIONS(R.string.backup_category_associations),
    PLANT_PROBLEMS(R.string.problem_menu_title);

    fun getDisplayName(context: Context): String {
        return context.getString(stringRes)
    }

    companion object {
        fun getDefaultSelected(): Set<BackupDataCategory> {
            return entries.toSet()
        }

        fun getDependencies(category: BackupDataCategory): Set<BackupDataCategory> {
            return when (category) {
                ASSOCIATIONS -> setOf(ACTIVITIES, SEEDS, PERENNIALS)
                GARDEN_PLOTS -> setOf(GARDEN_PLANS)
                PLANT_PLACEMENTS -> setOf(GARDEN_PLOTS, GARDEN_PLANS)
                else -> emptySet()
            }
        }

        fun getRequiredByDependencies(category: BackupDataCategory): Set<BackupDataCategory> {
            return entries.filter { 
                category in getDependencies(it) 
            }.toSet()
        }
    }
}