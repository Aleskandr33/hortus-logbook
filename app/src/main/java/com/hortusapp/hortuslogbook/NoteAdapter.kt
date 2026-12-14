package com.hortusapp.hortuslogbook

import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hortusapp.hortuslogbook.databinding.NoteItemBinding
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NoteAdapter(
    private val onEditClick: (Note) -> Unit,
    private val onDeleteClick: (Note) -> Unit
) : ListAdapter<Note, NoteAdapter.NoteViewHolder>(NoteDiffCallback()) {

    inner class NoteViewHolder(
        private val binding: NoteItemBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(note: Note) {
            binding.apply {
                noteTitleTextView.text = note.title
                noteContentTextView.text = note.content
                noteDateTextView.text = SimpleDateFormat(
                    "dd/MM/yyyy",
                    Locale.getDefault()
                ).format(Date(note.date))

                // Gestion de la photo
                if (note.photoPath != null && File(note.photoPath).exists()) {
                    try {
                        val uri = Uri.parse(note.photoPath)
                        notePhotoImageView.visibility = View.VISIBLE
                        notePhotoImageView.setImageURI(uri)
                    } catch (e: Exception) {
                        // Si une erreur se produit lors du chargement, masquer l'ImageView
                        notePhotoImageView.visibility = View.GONE
                    }
                } else {
                    notePhotoImageView.visibility = View.GONE
                }

                editButton.setOnClickListener { onEditClick(note) }
                deleteButton.setOnClickListener { onDeleteClick(note) }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NoteViewHolder {
        val binding = NoteItemBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return NoteViewHolder(binding)
    }

    override fun onBindViewHolder(holder: NoteViewHolder, position: Int) {
        holder.bind(getItem(position))
    }
}

class NoteDiffCallback : DiffUtil.ItemCallback<Note>() {
    override fun areItemsTheSame(oldItem: Note, newItem: Note): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: Note, newItem: Note): Boolean {
        return oldItem == newItem
    }
}