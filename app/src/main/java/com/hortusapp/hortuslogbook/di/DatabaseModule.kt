package com.hortusapp.hortuslogbook.di

import android.content.Context
import com.hortusapp.hortuslogbook.ActivityPlantAssociationDao
import com.hortusapp.hortuslogbook.GardenActivityDao
import com.hortusapp.hortuslogbook.GardenDatabase
import com.hortusapp.hortuslogbook.GardenPlanDao
import com.hortusapp.hortuslogbook.GardenPlotDao
import com.hortusapp.hortuslogbook.NoteDao
import com.hortusapp.hortuslogbook.PlantProblemDao
import com.hortusapp.hortuslogbook.PerennialDao
import com.hortusapp.hortuslogbook.PlantPlacementDao
import com.hortusapp.hortuslogbook.SeedDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideGardenDatabase(@ApplicationContext context: Context): GardenDatabase {
        return GardenDatabase.getInstance(context)
    }

    @Provides
    fun provideGardenActivityDao(db: GardenDatabase): GardenActivityDao =
        db.gardenActivityDao()

    @Provides
    fun provideSeedDao(db: GardenDatabase): SeedDao =
        db.seedDao()

    @Provides
    fun providePerennialDao(db: GardenDatabase): PerennialDao =
        db.perennialDao()

    @Provides
    fun provideNoteDao(db: GardenDatabase): NoteDao =
        db.noteDao()

    @Provides
    fun providePlantProblemDao(db: GardenDatabase): PlantProblemDao =
        db.plantProblemDao()

    @Provides
    fun provideGardenPlanDao(db: GardenDatabase): GardenPlanDao =
        db.gardenPlanDao()

    @Provides
    fun provideGardenPlotDao(db: GardenDatabase): GardenPlotDao =
        db.gardenPlotDao()

    @Provides
    fun providePlantPlacementDao(db: GardenDatabase): PlantPlacementDao =
        db.plantPlacementDao()

    @Provides
    fun provideActivityPlantAssociationDao(db: GardenDatabase): ActivityPlantAssociationDao =
        db.activityPlantAssociationDao()
}
