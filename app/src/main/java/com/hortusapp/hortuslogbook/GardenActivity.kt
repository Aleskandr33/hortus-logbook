package com.hortusapp.hortuslogbook

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.hortusapp.hortuslogbook.constants.ActivityType
import com.hortusapp.hortuslogbook.constants.HarvestCategory
import com.hortusapp.hortuslogbook.constants.MultiplicationMethod
import com.hortusapp.hortuslogbook.constants.PurchaseCategory
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "activities")
data class GardenActivity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "type")
    val typeKey: String,           // Stocké comme ActivityType.storageKey

    @ColumnInfo(name = "date")
    val date: Long,

    @ColumnInfo(name = "description")
    val description: String,

    @ColumnInfo(name = "category")
    val categoryKey: String? = null,     // Stocké comme ProductCategory.storageKey

    @ColumnInfo(name = "quantity")
    val quantity: Float? = null,

    @ColumnInfo(name = "plants_count")
    val plantsCount: Int? = null,
    
    @ColumnInfo(name = "garden_plot_id")
    val gardenPlotId: Long? = null,
    
    @ColumnInfo(name = "is_completed")
    val isCompleted: Boolean = false,
    
    @ColumnInfo(name = "completed_date")
    val completedDate: Long? = null,
    
    @ColumnInfo(name = "multiplication_method")
    val multiplicationMethodKey: String? = null,

    @ColumnInfo(name = "cost")
    val cost: Float? = null,

    @ColumnInfo(name = "purchase_category")
    val purchaseCategoryKey: String? = null,

    @ColumnInfo(name = "calendar_event_id")
    val calendarEventId: Long? = null,

    // Suivi de la germination (semis) : graines semées, date de levée, plants levés
    @ColumnInfo(name = "seeds_sown", defaultValue = "NULL")
    val seedsSown: Int? = null,

    @ColumnInfo(name = "emergence_date", defaultValue = "NULL")
    val emergenceDate: Long? = null,

    @ColumnInfo(name = "emerged_count", defaultValue = "NULL")
    val emergedCount: Int? = null,

    // Semis échelonnés : identifiant commun de la série, rang (à partir de 1) et taille
    @ColumnInfo(name = "series_id", defaultValue = "NULL")
    val seriesId: String? = null,

    @ColumnInfo(name = "series_index", defaultValue = "NULL")
    val seriesIndex: Int? = null,

    @ColumnInfo(name = "series_size", defaultValue = "NULL")
    val seriesSize: Int? = null
) {
    // Propriétés dérivées
    val type: ActivityType
        get() = ActivityType.fromStorageKey(typeKey)

    val category: HarvestCategory?
        get() = categoryKey?.let { HarvestCategory.fromStorageKey(it) }

    val multiplicationMethod: MultiplicationMethod?
        get() = multiplicationMethodKey?.let { MultiplicationMethod.fromStorageKey(it) }

    val purchaseCategory: PurchaseCategory?
        get() = purchaseCategoryKey?.let { PurchaseCategory.fromStorageKey(it) }

    // Méthodes d'aide pour l'affichage
    fun getLocalizedType(context: Context): String = type.toLocalizedString(context)
}