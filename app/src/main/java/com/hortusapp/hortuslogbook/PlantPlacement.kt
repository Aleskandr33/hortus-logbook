package com.hortusapp.hortuslogbook

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "plant_placements",
    foreignKeys = [
        ForeignKey(
            entity = GardenPlot::class,
            parentColumns = ["id"],
            childColumns = ["garden_plot_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["garden_plot_id"])]
)
data class PlantPlacement(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    @ColumnInfo(name = "garden_plot_id")
    val gardenPlotId: Int,

    @ColumnInfo(name = "seed_id")
    val seedId: Int? = null,

    @ColumnInfo(name = "perennial_id")
    val perennialId: Int? = null,

    @ColumnInfo(name = "name")
    val name: String,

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

    @ColumnInfo(name = "planting_date")
    val plantingDate: Long? = null,

    @ColumnInfo(name = "activity_id")
    val activityId: Long? = null,

    @ColumnInfo(name = "completed")
    val completed: Boolean = false,

    @ColumnInfo(name = "completed_date")
    val completedDate: Long? = null,
    
    @ColumnInfo(name = "shape_type")
    val shapeType: String = "CIRCLE", // Valeurs: CIRCLE, RECTANGLE, PATH
    
    @ColumnInfo(name = "path_texture")
    val pathTexture: String? = null, // Pour les chemins: CONCRETE, WOOD_CHIPS, STRAW, STEPPING_STONES, etc.
    
    @ColumnInfo(name = "color")
    val color: Int? = null // Couleur du chemin ou de la parcelle
)

/**
 * Classe pour les requêtes JOIN avec informations de parcelle
 */
data class PlantPlacementWithPlotInfo(
    // Informations du placement
    @ColumnInfo(name = "id") val id: Int,
    @ColumnInfo(name = "garden_plot_id") val gardenPlotId: Int,
    @ColumnInfo(name = "seed_id") val seedId: Int?,
    @ColumnInfo(name = "perennial_id") val perennialId: Int?,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "x_position") val xPosition: Float,
    @ColumnInfo(name = "y_position") val yPosition: Float,
    @ColumnInfo(name = "width_cm") val widthCm: Int,
    @ColumnInfo(name = "height_cm") val heightCm: Int,
    @ColumnInfo(name = "rotation_degrees") val rotationDegrees: Float,
    @ColumnInfo(name = "planting_date") val plantingDate: Long?,
    @ColumnInfo(name = "activity_id") val activityId: Long?,
    @ColumnInfo(name = "completed") val completed: Boolean,
    @ColumnInfo(name = "completed_date") val completedDate: Long?,
    @ColumnInfo(name = "shape_type") val shapeType: String,
    @ColumnInfo(name = "path_texture") val pathTexture: String?,
    @ColumnInfo(name = "color") val color: Int?,
    
    // Informations de la parcelle (du JOIN)
    @ColumnInfo(name = "plot_width") val plotWidth: Int,
    @ColumnInfo(name = "plot_height") val plotHeight: Int
) {
    // Convertir vers PlantPlacement simple si nécessaire
    fun toPlantPlacement(): PlantPlacement {
        return PlantPlacement(
            id = id,
            gardenPlotId = gardenPlotId,
            seedId = seedId,
            perennialId = perennialId,
            name = name,
            xPosition = xPosition,
            yPosition = yPosition,
            widthCm = widthCm,
            heightCm = heightCm,
            rotationDegrees = rotationDegrees,
            plantingDate = plantingDate,
            activityId = activityId,
            completed = completed,
            completedDate = completedDate,
            shapeType = shapeType,
            pathTexture = pathTexture,
            color = color
        )
    }
}