package com.hortusapp.hortuslogbook

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/**
 * Maladie ou ravageur observé au jardin (phase 10.5).
 *
 * Comme les notes, un problème est rattaché à des plantes et à une parcelle par leurs
 * identifiants, sans clé étrangère : une plante supprimée est simplement ignorée.
 */
@Serializable
@Entity(tableName = "plant_problems")
data class PlantProblem(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    /** [com.hortusapp.hortuslogbook.constants.PlantProblemType] */
    @ColumnInfo(name = "problem_key")
    val problemKey: String,

    /** Nom saisi librement quand le problème n'est pas dans la liste (OTHER). */
    @ColumnInfo(name = "custom_name", defaultValue = "NULL")
    val customName: String? = null,

    /** Date d'observation */
    @ColumnInfo(name = "date")
    val date: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "seed_ids", defaultValue = "'[]'")
    val seedIds: List<Int> = emptyList(),

    @ColumnInfo(name = "perennial_ids", defaultValue = "'[]'")
    val perennialIds: List<Int> = emptyList(),

    @ColumnInfo(name = "garden_plot_id", defaultValue = "NULL")
    val gardenPlotId: Int? = null,

    @ColumnInfo(name = "treatment", defaultValue = "''")
    val treatment: String = "",

    /** [com.hortusapp.hortuslogbook.constants.PlantProblemOutcome] */
    @ColumnInfo(name = "outcome_key", defaultValue = "'ONGOING'")
    val outcomeKey: String = "ONGOING",

    @ColumnInfo(name = "notes", defaultValue = "''")
    val notes: String = ""
)

@Dao
interface PlantProblemDao {
    @Query("SELECT * FROM plant_problems ORDER BY date DESC")
    fun getAllProblems(): Flow<List<PlantProblem>>

    @Insert
    suspend fun insertProblem(problem: PlantProblem): Long

    @Update
    suspend fun updateProblem(problem: PlantProblem)

    @Delete
    suspend fun deleteProblem(problem: PlantProblem)
}
