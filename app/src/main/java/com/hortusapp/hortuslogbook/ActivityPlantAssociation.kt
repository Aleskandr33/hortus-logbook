package com.hortusapp.hortuslogbook

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "activity_seed_associations",
    foreignKeys = [
        ForeignKey(
            entity = GardenActivity::class,
            parentColumns = ["id"],
            childColumns = ["activity_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Seed::class,
            parentColumns = ["id"],
            childColumns = ["seed_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["activity_id"]),
        Index(value = ["seed_id"]),
        Index(value = ["activity_id", "seed_id"], unique = true)
    ]
)
data class ActivitySeedAssociation(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    @ColumnInfo(name = "activity_id")
    val activityId: Long,

    @ColumnInfo(name = "seed_id")
    val seedId: Int
)

@Serializable
@Entity(
    tableName = "activity_perennial_associations",
    foreignKeys = [
        ForeignKey(
            entity = GardenActivity::class,
            parentColumns = ["id"],
            childColumns = ["activity_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Perennial::class,
            parentColumns = ["id"],
            childColumns = ["perennial_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["activity_id"]),
        Index(value = ["perennial_id"]),
        Index(value = ["activity_id", "perennial_id"], unique = true)
    ]
)
data class ActivityPerennialAssociation(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    @ColumnInfo(name = "activity_id")
    val activityId: Long,

    @ColumnInfo(name = "perennial_id")
    val perennialId: Int
)

@Dao
interface ActivityPlantAssociationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivitySeedAssociation(association: ActivitySeedAssociation)

    @Query("DELETE FROM activity_seed_associations WHERE activity_id = :activityId")
    suspend fun deleteActivitySeedAssociations(activityId: Long)

    @Query("SELECT seed_id FROM activity_seed_associations WHERE activity_id = :activityId")
    fun getSeedIdsForActivity(activityId: Long): Flow<List<Int>>

    @Query("""
        SELECT s.* FROM seeds s
        INNER JOIN activity_seed_associations asa ON s.id = asa.seed_id
        WHERE asa.activity_id = :activityId
    """)
    fun getSeedsForActivity(activityId: Long): Flow<List<Seed>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivityPerennialAssociation(association: ActivityPerennialAssociation)

    @Query("DELETE FROM activity_perennial_associations WHERE activity_id = :activityId")
    suspend fun deleteActivityPerennialAssociations(activityId: Long)

    @Query("SELECT perennial_id FROM activity_perennial_associations WHERE activity_id = :activityId")
    fun getPerennialIdsForActivity(activityId: Long): Flow<List<Int>>

    @Query("""
        SELECT p.* FROM perennials p
        INNER JOIN activity_perennial_associations apa ON p.id = apa.perennial_id
        WHERE apa.activity_id = :activityId
    """)
    fun getPerennialsForActivity(activityId: Long): Flow<List<Perennial>>

    @Query("""
    SELECT a.* FROM activities a
    INNER JOIN activity_seed_associations asa ON a.id = asa.activity_id
    WHERE asa.seed_id = :seedId
    ORDER BY a.date DESC
""")
    fun getActivitiesForSeed(seedId: Int): Flow<List<GardenActivity>>

    @Query("""
    SELECT a.* FROM activities a
    INNER JOIN activity_perennial_associations apa ON a.id = apa.activity_id
    WHERE apa.perennial_id = :perennialId
    ORDER BY a.date DESC
""")
    fun getActivitiesForPerennial(perennialId: Int): Flow<List<GardenActivity>>

    @Query("SELECT activity_id FROM activity_seed_associations WHERE seed_id = :seedId")
    fun getSeedActivitiesIds(seedId: Int): Flow<List<Long>>

    @Query("SELECT activity_id FROM activity_perennial_associations WHERE perennial_id = :perennialId")
    fun getPerennialActivitiesIds(perennialId: Int): Flow<List<Long>>

    @Query("SELECT * FROM activities WHERE id IN (:activityIds)")
    fun getActivitiesByIds(activityIds: List<Long>): Flow<List<GardenActivity>>

    @Query("SELECT * FROM activity_seed_associations")
    fun getAllActivitySeedAssociations(): Flow<List<ActivitySeedAssociation>>

    @Query("SELECT * FROM activity_perennial_associations")
    fun getAllActivityPerennialAssociations(): Flow<List<ActivityPerennialAssociation>>
}

class ActivityPlantAssociationRepository(private val dao: ActivityPlantAssociationDao) {
    // Méthodes pour les associations avec les graines
    private suspend fun insertActivitySeedAssociation(activityId: Long, seedId: Int) {
        dao.insertActivitySeedAssociation(ActivitySeedAssociation(
            activityId = activityId,
            seedId = seedId
        ))
    }

    suspend fun updateActivitySeedAssociations(activityId: Long, seedIds: List<Int>) {
        dao.deleteActivitySeedAssociations(activityId)

        seedIds.forEach { seedId ->
            insertActivitySeedAssociation(activityId, seedId)
        }
    }

    fun getSeedsForActivity(activityId: Long) = dao.getSeedsForActivity(activityId)

    fun getActivitiesForSeed(seedId: Int): Flow<List<GardenActivity>> {
        return dao.getActivitiesForSeed(seedId)
    }

    fun getActivitiesForPerennial(perennialId: Int): Flow<List<GardenActivity>> {
        return dao.getActivitiesForPerennial(perennialId)
    }

    private suspend fun insertActivityPerennialAssociation(activityId: Long, perennialId: Int) {
        dao.insertActivityPerennialAssociation(ActivityPerennialAssociation(
            activityId = activityId,
            perennialId = perennialId
        ))
    }

    suspend fun updateActivityPerennialAssociations(activityId: Long, perennialIds: List<Int>) {
        dao.deleteActivityPerennialAssociations(activityId)

        perennialIds.forEach { perennialId ->
            insertActivityPerennialAssociation(activityId, perennialId)
        }
    }

    fun getPerennialsForActivity(activityId: Long) = dao.getPerennialsForActivity(activityId)

}