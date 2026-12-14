package com.hortusapp.hortuslogbook

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.hortusapp.hortuslogbook.constants.PlotShape
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "garden_plots",
    foreignKeys = [
        ForeignKey(
            entity = GardenPlan::class,
            parentColumns = ["id"],
            childColumns = ["garden_plan_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["garden_plan_id"])]
)
data class GardenPlot(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    @ColumnInfo(name = "garden_plan_id")
    val gardenPlanId: Int,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "shape_key")
    val shapeKey: String,

    @ColumnInfo(name = "x_position")
    val xPosition: Float,

    @ColumnInfo(name = "y_position")
    val yPosition: Float,

    @ColumnInfo(name = "width_cm")
    val widthCm: Int,

    @ColumnInfo(name = "height_cm")
    val heightCm: Int,

    @ColumnInfo(name = "rotation_degrees")
    val rotationDegrees: Float = 0f,

    @ColumnInfo(name = "notes")
    val notes: String? = null,

    @ColumnInfo(name = "color")
    val color: Int? = null
) {
    val shape: PlotShape
        get() = PlotShape.fromStorageKey(shapeKey)
}