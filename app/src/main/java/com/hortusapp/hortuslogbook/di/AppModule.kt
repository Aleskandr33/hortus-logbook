package com.hortusapp.hortuslogbook.di

import android.content.Context
import com.hortusapp.hortuslogbook.BackupExporter
import com.hortusapp.hortuslogbook.BackupImporter
import com.hortusapp.hortuslogbook.BackupManager
import com.hortusapp.hortuslogbook.BackupValidator
import com.hortusapp.hortuslogbook.CalendarSyncService
import com.hortusapp.hortuslogbook.ConsentManager
import com.hortusapp.hortuslogbook.ActivityPlantAssociationDao
import com.hortusapp.hortuslogbook.GardenActivityDao
import com.hortusapp.hortuslogbook.GardenAssistant
import com.hortusapp.hortuslogbook.GardenDatabase
import com.hortusapp.hortuslogbook.GardenPlanDao
import com.hortusapp.hortuslogbook.GardenPlotDao
import com.hortusapp.hortuslogbook.PlantPlacementDao
import com.hortusapp.hortuslogbook.PlantProblemDao
import com.hortusapp.hortuslogbook.GardenRepository
import com.hortusapp.hortuslogbook.PerennialRepository
import com.hortusapp.hortuslogbook.PlantIdentificationService
import com.hortusapp.hortuslogbook.SeedPacketParser
import com.hortusapp.hortuslogbook.SeedPacketRecognizer
import com.hortusapp.hortuslogbook.SeedRepository
import com.hortusapp.hortuslogbook.SettingsManager
import dagger.Module
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideSettingsManager(@ApplicationContext context: Context): SettingsManager =
        SettingsManager.getInstance(context)

    @Provides
    @Singleton
    fun provideConsentManager(
        @ApplicationContext context: Context,
        settingsManager: SettingsManager
    ): ConsentManager =
        ConsentManager(context, settingsManager)

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    @Provides
    fun provideBackupValidator(json: Json): BackupValidator =
        BackupValidator(json)

    @Provides
    fun provideBackupExporter(
        @ApplicationContext context: Context,
        db: GardenDatabase,
        json: Json,
        validator: BackupValidator
    ): BackupExporter =
        BackupExporter(context, db, json, validator)

    @Provides
    fun provideBackupImporter(
        @ApplicationContext context: Context,
        db: GardenDatabase,
        json: Json,
        validator: BackupValidator
    ): BackupImporter =
        BackupImporter(context, db, json, validator)

    @Provides
    fun provideBackupManager(
        @ApplicationContext context: Context,
        db: GardenDatabase,
        json: Json,
        validator: BackupValidator,
        exporter: BackupExporter,
        importer: BackupImporter
    ): BackupManager =
        BackupManager(context, db, json, validator, exporter, importer)

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun provideSeedPacketParser(): SeedPacketParser = SeedPacketParser()

    @Provides
    @Singleton
    fun provideSeedPacketRecognizer(
        @ApplicationContext context: Context,
        parser: SeedPacketParser
    ): SeedPacketRecognizer = SeedPacketRecognizer(context, parser)

    @Provides
    @Singleton
    fun providePlantIdentificationService(
        @ApplicationContext context: Context,
        okHttpClient: OkHttpClient
    ): PlantIdentificationService = PlantIdentificationService(context, okHttpClient)

    @Provides
    @Singleton
    fun provideGardenAssistant(
        @ApplicationContext context: Context,
        gardenRepository: GardenRepository,
        seedRepository: SeedRepository,
        perennialRepository: PerennialRepository,
        gardenActivityDao: GardenActivityDao,
        activityPlantAssociationDao: ActivityPlantAssociationDao,
        gardenPlotDao: GardenPlotDao,
        gardenPlanDao: GardenPlanDao,
        plantPlacementDao: PlantPlacementDao,
        plantProblemDao: PlantProblemDao,
        settingsManager: SettingsManager
    ): GardenAssistant =
        GardenAssistant(context, gardenRepository, seedRepository, perennialRepository, gardenActivityDao, activityPlantAssociationDao, gardenPlotDao, gardenPlanDao, plantPlacementDao, plantProblemDao, settingsManager)

    @Provides
    @Singleton
    fun provideCalendarSyncService(
        @ApplicationContext context: Context
    ): CalendarSyncService = CalendarSyncService(context)
}
