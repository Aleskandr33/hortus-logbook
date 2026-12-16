package com.hortusapp.hortuslogbook

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PerennialDao {
    @Query("""
        SELECT * FROM perennials 
        ORDER BY name ASC
    """)
    fun getAllPerennials(): Flow<List<Perennial>>

    @Query("""
        SELECT * FROM perennials 
        WHERE type_key = :typeKey 
        ORDER BY name ASC
    """)
    fun getPerennialsByType(typeKey: String): Flow<List<Perennial>>

    @Query("""
        SELECT * FROM perennials 
        WHERE id = :perennialId
    """)
    fun getPerennialById(perennialId: Int): Flow<Perennial?>

    @Insert
    suspend fun insertPerennial(perennial: Perennial): Long

    @Insert
    suspend fun insertPerennials(perennials: List<Perennial>)

    @Update
    suspend fun updatePerennial(perennial: Perennial)

    @Query("UPDATE perennials SET harvest_category_key = :harvestCategoryKey WHERE id IN (:perennialIds)")
    suspend fun setHarvestCategory(perennialIds: List<Int>, harvestCategoryKey: String?)

    @Delete
    suspend fun deletePerennial(perennial: Perennial)

    @Query("SELECT COUNT(*) FROM plant_placements WHERE perennial_id = :perennialId")
    suspend fun countPlacementsForPerennial(perennialId: Int): Int

    @Query("DELETE FROM plant_placements WHERE perennial_id = :perennialId")
    suspend fun deletePlacementsForPerennial(perennialId: Int)

    /**
     * Supprime la vivace du catalogue et la retire de tous les plans du jardin,
     * en une seule transaction.
     */
    @Transaction
    suspend fun deletePerennialAndPlacements(perennial: Perennial) {
        deletePlacementsForPerennial(perennial.id)
        deletePerennial(perennial)
    }

    @Query("""
        SELECT DISTINCT type_key
        FROM perennials
        WHERE type_key IS NOT NULL
    """)
    fun getAllTypes(): Flow<List<String>>
}