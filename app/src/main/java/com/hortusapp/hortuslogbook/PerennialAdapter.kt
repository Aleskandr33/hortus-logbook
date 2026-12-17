package com.hortusapp.hortuslogbook

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.hortusapp.hortuslogbook.databinding.PerennialItemBinding
import com.hortusapp.hortuslogbook.constants.PlantType
import java.io.File

class PerennialAdapter(
    private val onEditClick: (Perennial) -> Unit,
    private val onDeleteClick: (Perennial) -> Unit,
    private val onHistoryClick: (Perennial) -> Unit,
    private val onStatisticsClick: (Perennial) -> Unit,
    private val onPhotosClick: (Perennial) -> Unit,
    private val onPerennialClick: (Perennial) -> Unit
) : ListAdapter<Perennial, PerennialAdapter.ViewHolder>(PerennialDiffCallback()) {

    inner class ViewHolder(private val binding: PerennialItemBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(perennial: Perennial) {
            val context = binding.root.context

            binding.apply {
                // Nom
                perennialNameTextView.text = perennial.name

                // Type de plante
                val plantType = PlantType.fromStorageKey(perennial.typeKey)
                perennialTypeTextView.text = plantType.toLocalizedString(context)

                // Variété
                perennialVarietyTextView.text = perennial.variety
                perennialVarietyTextView.isVisible = !perennial.variety.isNullOrEmpty()

                // Notes
                perennialNotesTextView.text = perennial.notes
                perennialNotesTextView.isVisible = !perennial.notes.isNullOrEmpty()

                perennialPhotoImageView.apply {
                    if (perennial.photoPath != null && File(perennial.photoPath).exists()) {
                        visibility = View.VISIBLE
                        Glide.with(itemView.context)
                            .load(File(perennial.photoPath))
                            .centerCrop()
                            .into(this)
                    } else {
                        visibility = View.GONE
                    }
                }

                // Click sur toute la carte
                root.setOnClickListener { onPerennialClick(perennial) }

                // Boutons d'action
                editButton.setOnClickListener { onEditClick(perennial) }
                deleteButton.setOnClickListener { onDeleteClick(perennial) }
                historyButton.setOnClickListener { onHistoryClick(perennial) }
                statisticsButton.setOnClickListener { onStatisticsClick(perennial) }
                photosButton.setOnClickListener { onPhotosClick(perennial) }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(
            PerennialItemBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
        )
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }
}

class PerennialDiffCallback : DiffUtil.ItemCallback<Perennial>() {
    override fun areItemsTheSame(oldItem: Perennial, newItem: Perennial): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: Perennial, newItem: Perennial): Boolean {
        return oldItem == newItem
    }
}