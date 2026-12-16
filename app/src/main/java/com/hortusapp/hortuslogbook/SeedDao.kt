package com.hortusapp.hortuslogbook

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SeedDao {
    @Query("""
        SELECT * FROM seeds 
        ORDER BY name ASC
    """)
    fun getAllSeeds(): Flow<List<Seed>>

    @Query("""
        SELECT * FROM seeds 
        WHERE category_key = :categoryKey 
        ORDER BY name ASC
    """)
    fun getSeedsByCategory(categoryKey: String): Flow<List<Seed>>

    @Query("""
        SELECT * FROM seeds 
        WHERE id = :seedId
    """)
    fun getSeedById(seedId: Int): Flow<Seed?>

    @Insert
    suspend fun insertSeed(seed: Seed): Long

    @Insert
    suspend fun insertSeeds(seeds: List<Seed>)

    @Update
    suspend fun updateSeed(seed: Seed)

    @Query("UPDATE seeds SET harvest_category_key = :harvestCategoryKey WHERE id IN (:seedIds)")
    suspend fun setHarvestCategory(seedIds: List<Int>, harvestCategoryKey: String?)

    @Delete
    suspend fun deleteSeed(seed: Seed)

    @Query("""
        SELECT DISTINCT category_key
        FROM seeds
        WHERE category_key IS NOT NULL
    """)
    fun getAllCategories(): Flow<List<String>>
}