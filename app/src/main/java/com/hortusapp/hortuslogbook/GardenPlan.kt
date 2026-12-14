package com.hortusapp.hortuslogbook

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "garden_plans")
data class GardenPlan(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "width_cm")
    val widthCm: Int,

    @ColumnInfo(name = "height_cm")
    val heightCm: Int,

    @ColumnInfo(name = "grid_size_cm")
    val gridSizeCm: Int = 10,

    @ColumnInfo(name = "is_default")
    val isDefault: Boolean = false,

    @ColumnInfo(name = "created_date")
    val createdDate: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "last_modified_date")
    val lastModifiedDate: Long = System.currentTimeMillis()
)