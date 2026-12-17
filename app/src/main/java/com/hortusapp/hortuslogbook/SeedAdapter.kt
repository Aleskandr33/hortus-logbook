package com.hortusapp.hortuslogbook

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.hortusapp.hortuslogbook.databinding.SeedItemBinding
import java.io.File

class SeedAdapter(
    private val onEditClick: (Seed) -> Unit,
    private val onDeleteClick: (Seed) -> Unit,
    private val onHistoryClick: (Seed) -> Unit,
    private val onStatisticsClick: (Seed) -> Unit,
    private val onPhotosClick: (Seed) -> Unit,
    private val onSeedClick: (Seed) -> Unit
) : ListAdapter<Seed, SeedAdapter.ViewHolder>(SeedDiffCallback()) {

    private val currentYear = java.time.Year.now().value

    inner class ViewHolder(private val binding: SeedItemBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(seed: Seed) {

            binding.apply {
                // Nom
                seedNameTextView.text = seed.name

                // Variété
                seedVarietyTextView.text = seed.variety
                seedVarietyTextView.isVisible = !seed.variety.isNullOrEmpty()

                // Origine (grainothèque)
                val origin = SeedExchange.cardLabel(itemView.context, seed)
                seedOriginTextView.isVisible = origin != null
                seedOriginTextView.text = origin

                // Badge « à renouveler »
                val reason = SeedViability.renewalReason(seed, currentYear)
                seedRenewalBadge.isVisible = reason != null
                reason?.let { seedRenewalBadge.text = SeedRenewal.label(itemView.context, it) }

                // Notes
                seedNotesTextView.text = seed.notes
                seedNotesTextView.isVisible = !seed.notes.isNullOrEmpty()

                seedPhotoImageView.apply {
                    if (seed.photoPath != null && File(seed.photoPath).exists()) {
                        visibility = View.VISIBLE
                        Glide.with(itemView.context)
                            .load(File(seed.photoPath))
                            .centerCrop()
                            .into(this)
                    } else {
                        visibility = View.GONE
                    }
                }

                // Click sur toute la carte
                root.setOnClickListener { onSeedClick(seed) }

                // Boutons d'action
                editButton.setOnClickListener { onEditClick(seed) }
                deleteButton.setOnClickListener { onDeleteClick(seed) }
                historyButton.setOnClickListener { onHistoryClick(seed) }
                statisticsButton.setOnClickListener { onStatisticsClick(seed) }
                photosButton.setOnClickListener { onPhotosClick(seed) }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(
            SeedItemBinding.inflate(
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

class SeedDiffCallback : DiffUtil.ItemCallback<Seed>() {
    override fun areItemsTheSame(oldItem: Seed, newItem: Seed): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: Seed, newItem: Seed): Boolean {
        return oldItem == newItem
    }
}