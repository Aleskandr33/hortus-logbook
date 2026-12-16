package com.hortusapp.hortuslogbook

import dagger.hilt.android.AndroidEntryPoint
import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.hortusapp.hortuslogbook.databinding.FragmentNoteListBinding
import kotlinx.coroutines.launch

@AndroidEntryPoint
class NoteListFragment : Fragment() {
    private var _binding: FragmentNoteListBinding? = null
    private val binding get() = _binding!!
    val photoHandler = PhotoPermissionHandler(this)

    private val viewModel: NoteViewModel by viewModels()
    private lateinit var noteAdapter: NoteAdapter
    private var currentDialog: NoteFormDialog? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentNoteListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        observeNotes()
        setupAddButton()

        // Raccourci de l'icône « Nouvelle note »
        if (QuickAction.consume(this) == QuickAction.NEW_NOTE) {
            view.post { if (isAdded) showAddDialog() }
        }
    }

    private fun setupRecyclerView() {
        noteAdapter = NoteAdapter(
            onEditClick = { note -> showEditDialog(note) },
            onDeleteClick = { note -> showDeleteDialog(note) }
        )
        binding.noteRecyclerView.apply {
            adapter = noteAdapter
            layoutManager = LinearLayoutManager(context)
        }
    }

    private fun observeNotes() {
        val highlightId = arguments?.getInt(SearchFragment.ARG_HIGHLIGHT_ID, -1) ?: -1
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.allNotes.collect { notes ->
                noteAdapter.submitList(notes)
                updateEmptyState(notes)
                if (highlightId != -1) {
                    val position = notes.indexOfFirst { it.id == highlightId }
                    if (position >= 0) {
                        binding.noteRecyclerView.scrollToPosition(position)
                        arguments?.remove(SearchFragment.ARG_HIGHLIGHT_ID)
                    }
                }
            }
        }
    }

    private fun updateEmptyState(notes: List<Note>) {
        binding.emptyNoteText.visibility =
            if (notes.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun setupAddButton() {
        binding.addNoteButton.setOnClickListener {
            showAddDialog()
        }
    }

    private fun showAddDialog() {
        currentDialog = NoteFormDialog(
            context = requireContext(),
            lifecycleOwner = this,
            photoHandler = photoHandler,
            onNoteCreated = { (note, _) ->
                lifecycleScope.launch {
                    viewModel.insertNote(note)
                }
            }
        ).also { it.show() }
    }

    private fun showEditDialog(note: Note) {
        currentDialog = NoteFormDialog(
            context = requireContext(),
            lifecycleOwner = this,
            photoHandler = photoHandler,
            existingNote = note,
            onNoteCreated = { (updatedNote, oldPhotoPath) ->
                lifecycleScope.launch {
                    viewModel.updateNote(updatedNote, oldPhotoPath)
                }
            }
        ).also { it.show() }
    }

    private fun showDeleteDialog(note: Note) {
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.delete_note_title))
            .setMessage(getString(R.string.delete_note_message))
            .setPositiveButton(getString(R.string.delete_button)) { _, _ ->
                lifecycleScope.launch {
                    viewModel.deleteNote(note)
                }
            }
            .setNegativeButton(getString(R.string.cancel_button), null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        currentDialog = null
        _binding = null
    }
}