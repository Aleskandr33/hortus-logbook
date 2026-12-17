package com.hortusapp.hortuslogbook

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "notes")
data class Note(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "content")
    val content: String,

    @ColumnInfo(name = "date")
    val date: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "photo_path", defaultValue = "NULL")
    val photoPath: String? = null,

    // Frise photo (phase 10.6) : plantes et parcelle concernées par la note.
    // Pas de clé étrangère : un identifiant disparu (plante supprimée) est simplement ignoré.
    @ColumnInfo(name = "seed_ids", defaultValue = "'[]'")
    val seedIds: List<Int> = emptyList(),

    @ColumnInfo(name = "perennial_ids", defaultValue = "'[]'")
    val perennialIds: List<Int> = emptyList(),

    @ColumnInfo(name = "garden_plot_id", defaultValue = "NULL")
    val gardenPlotId: Int? = null
)