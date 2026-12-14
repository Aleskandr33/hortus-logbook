package com.hortusapp.hortuslogbook.di

import com.hortusapp.hortuslogbook.ActivityPlantAssociationRepository
import com.hortusapp.hortuslogbook.GardenDatabase
import com.hortusapp.hortuslogbook.GardenPlanRepository
import com.hortusapp.hortuslogbook.GardenPlotDao
import com.hortusapp.hortuslogbook.PerennialRepository
import com.hortusapp.hortuslogbook.PlantPlacementDao
import com.hortusapp.hortuslogbook.SeedRepository
import com.hortusapp.hortuslogbook.SettingsManager
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DialogEntryPoint {
    fun seedRepository(): SeedRepository
    fun perennialRepository(): PerennialRepository
    fun activityPlantAssociationRepository(): ActivityPlantAssociationRepository
    fun gardenPlanRepository(): GardenPlanRepository
    fun gardenDatabase(): GardenDatabase
    fun plantPlacementDao(): PlantPlacementDao
    fun gardenPlotDao(): GardenPlotDao
    fun settingsManager(): SettingsManager
}
