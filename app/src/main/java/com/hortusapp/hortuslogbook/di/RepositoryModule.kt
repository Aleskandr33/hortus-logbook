package com.hortusapp.hortuslogbook.di

import com.hortusapp.hortuslogbook.ActivityPlantAssociationDao
import com.hortusapp.hortuslogbook.ActivityPlantAssociationRepository
import com.hortusapp.hortuslogbook.GardenActivityDao
import com.hortusapp.hortuslogbook.GardenPlanDao
import com.hortusapp.hortuslogbook.GardenPlanRepository
import com.hortusapp.hortuslogbook.GardenPlotDao
import com.hortusapp.hortuslogbook.GardenRepository
import com.hortusapp.hortuslogbook.NoteDao
import com.hortusapp.hortuslogbook.NoteRepository
import com.hortusapp.hortuslogbook.PerennialDao
import com.hortusapp.hortuslogbook.PerennialRepository
import com.hortusapp.hortuslogbook.PlantPlacementDao
import com.hortusapp.hortuslogbook.SeedDao
import com.hortusapp.hortuslogbook.SeedRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideGardenRepository(dao: GardenActivityDao): GardenRepository =
        GardenRepository(dao)

    @Provides
    @Singleton
    fun provideSeedRepository(dao: SeedDao): SeedRepository =
        SeedRepository(dao)

    @Provides
    @Singleton
    fun providePerennialRepository(dao: PerennialDao): PerennialRepository =
        PerennialRepository(dao)

    @Provides
    @Singleton
    fun provideNoteRepository(dao: NoteDao): NoteRepository =
        NoteRepository(dao)

    @Provides
    @Singleton
    fun provideGardenPlanRepository(
        planDao: GardenPlanDao,
        plotDao: GardenPlotDao,
        placementDao: PlantPlacementDao
    ): GardenPlanRepository =
        GardenPlanRepository(planDao, plotDao, placementDao)

    @Provides
    @Singleton
    fun provideActivityPlantAssociationRepository(
        dao: ActivityPlantAssociationDao
    ): ActivityPlantAssociationRepository =
        ActivityPlantAssociationRepository(dao)
}
