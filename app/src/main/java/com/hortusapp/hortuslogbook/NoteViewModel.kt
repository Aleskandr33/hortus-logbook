package com.hortusapp.hortuslogbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class NoteViewModel @Inject constructor(
    private val repository: NoteRepository
) : ViewModel() {

    val allNotes = repository.getAllNotes()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    suspend fun insertNote(note: Note): Long =
        repository.insertNote(note)

    suspend fun updateNote(note: Note, oldPhotoPath: String? = null) =
        repository.updateNote(note, oldPhotoPath)

    suspend fun deleteNote(note: Note) =
        repository.deleteNote(note)
}