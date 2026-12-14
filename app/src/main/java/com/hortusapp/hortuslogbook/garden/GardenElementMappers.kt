package com.hortusapp.hortuslogbook.garden

import com.hortusapp.hortuslogbook.PlantPlacement
import com.hortusapp.hortuslogbook.constants.PlacementShape

/**
 * Fichier contenant les mappers pour convertir entre les entités de base de données
 * et les objets du domaine pour les éléments du jardin
 */

/**
 * Convertit un PlantPlacementElement en entité PlantPlacement pour la persistance
 */
fun PlantPlacementElement.toEntity(): PlantPlacement {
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
        shapeType = if (isCircular) PlacementShape.CIRCLE.storageKey else PlacementShape.RECTANGLE.storageKey,
        pathTexture = null  // Jamais un chemin
    )
}

/**
 * Convertit un PathElement en entité PlantPlacement pour la persistance
 */
fun PathElement.toEntity(): PlantPlacement {
    return PlantPlacement(
        id = id,
        gardenPlotId = gardenPlotId,
        seedId = null,
        perennialId = null,
        name = name,
        xPosition = xPosition,
        yPosition = yPosition,
        widthCm = widthCm,
        heightCm = heightCm,
        rotationDegrees = rotationDegrees,
        plantingDate = System.currentTimeMillis(),  // Date de création par défaut
        activityId = null,
        completed = false,
        completedDate = null,
        shapeType = PlacementShape.PATH.storageKey,  // Toujours un chemin
        pathTexture = pathTexture,
        color = color
    )
}

/**
 * Convertit une entité PlantPlacement en objet du domaine approprié
 */
fun PlantPlacement.toDomainObject(): Any {
    return when(shapeType) {
        PlacementShape.PATH.storageKey -> PathElement(
            id = id,
            gardenPlotId = gardenPlotId,
            name = name,
            xPosition = xPosition,
            yPosition = yPosition,
            widthCm = widthCm,
            heightCm = heightCm,
            rotationDegrees = rotationDegrees,
            pathTexture = pathTexture ?: "CONCRETE",
            color = color
        )
        else -> PlantPlacementElement(
            id = id,
            gardenPlotId = gardenPlotId,
            name = name,
            xPosition = xPosition,
            yPosition = yPosition,
            widthCm = widthCm,
            heightCm = heightCm,
            rotationDegrees = rotationDegrees,
            seedId = seedId,
            perennialId = perennialId,
            plantingDate = plantingDate,
            activityId = activityId,
            completed = completed,
            completedDate = completedDate,
            isCircular = shapeType == PlacementShape.CIRCLE.storageKey
        )
    }
}

/**
 * Extension pour convertir une liste d'entités PlantPlacement en objets du domaine
 * et les séparer par type
 */
fun List<PlantPlacement>.toGardenElementsState(): GardenElementsState {
    val plants = mutableMapOf<Int, MutableList<PlantPlacementElement>>()
    val paths = mutableListOf<PathElement>()
    
    forEach { entity ->
        when (val domainObject = entity.toDomainObject()) {
            is PlantPlacementElement -> {
                val plotId = domainObject.gardenPlotId
                if (!plants.containsKey(plotId)) {
                    plants[plotId] = mutableListOf()
                }
                plants[plotId]?.add(domainObject)
            }
            is PathElement -> {
                paths.add(domainObject)
            }
        }
    }
    
    return GardenElementsState(
        plantPlacements = plants,
        pathElements = paths
    )
}