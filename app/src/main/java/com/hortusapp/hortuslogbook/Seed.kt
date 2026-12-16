package com.hortusapp.hortuslogbook

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.hortusapp.hortuslogbook.constants.ProductCategory
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "seeds")
data class Seed(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    @ColumnInfo(name = "name", defaultValue = "undefined")
    val name: String,

    @ColumnInfo(name = "variety", defaultValue = "NULL")
    val variety: String? = null,

    @ColumnInfo(name = "category_key", defaultValue = "VEGETABLE")
    val categoryKey: String,

    @ColumnInfo(name = "periods", defaultValue = "[]")
    val periods: List<SeedPeriod>,

    @ColumnInfo(name = "sync_to_calendar", defaultValue = "0")
    val syncToCalendar: Boolean = false,

    @ColumnInfo(name = "photo_path", defaultValue = "NULL")
    val photoPath: String? = null,

    @ColumnInfo(name = "notes", defaultValue = "NULL")
    val notes: String? = null,

    @ColumnInfo(name = "price_per_kg", defaultValue = "NULL")
    val pricePerKg: Float? = null,

    // Ce que l'on récolte sur cette plante (HarvestCategory), pour pré-remplir les récoltes
    @ColumnInfo(name = "harvest_category_key", defaultValue = "NULL")
    val harvestCategoryKey: String? = null
) {
    val category: ProductCategory
        get() = ProductCategory.fromStorageKey(categoryKey)
}