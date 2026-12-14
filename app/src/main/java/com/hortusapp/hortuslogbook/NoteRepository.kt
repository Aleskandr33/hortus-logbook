package com.hortusapp.hortuslogbook

import kotlinx.coroutines.flow.Flow

class NoteRepository(private val noteDao: NoteDao) {
    fun getAllNotes(): Flow<List<Note>> =
        noteDao.getAllNotes()

    suspend fun insertNote(note: Note): Long =
        noteDao.insertNote(note)

    suspend fun updateNote(note: Note, oldPhotoPath: String? = null) {
        try {
            PhotoUtils.cleanupOldPhoto(oldPhotoPath, note.photoPath)
            noteDao.updateNote(note)
        } catch (e: Exception) {
            note.photoPath?.let { PhotoUtils.deletePhoto(it) }
            throw e
        }
    }

    suspend fun deleteNote(note: Note) {
        try {
            note.photoPath?.let { PhotoUtils.deletePhoto(it) }
            noteDao.deleteNote(note)
        } catch (e: Exception) {
            throw e
        }
    }
}