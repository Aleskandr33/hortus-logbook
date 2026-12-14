package com.hortusapp.hortuslogbook

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hortusapp.hortuslogbook.constants.HarvestCategory
import com.hortusapp.hortuslogbook.databinding.ItemHarvestRowBinding

class HarvestsAdapter : ListAdapter<HarvestSummary, HarvestsAdapter.ViewHolder>(HarvestDiffCallback()) {

    private var maxTotal: Float = 0f

    override fun submitList(list: List<HarvestSummary>?) {
        maxTotal = list?.maxOfOrNull { it.total } ?: 0f
        super.submitList(list)
    }

    inner class ViewHolder(private val binding: ItemHarvestRowBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: HarvestSummary) {
            val context = itemView.context
            val category = item.category
            val categoryColor = getCategoryColor(category)

            // Dot couleur
            val dotDrawable = ContextCompat.getDrawable(context, R.drawable.dot_harvest)?.mutate()
            dotDrawable?.setTint(ContextCompat.getColor(context, categoryColor))
            binding.categoryDot.background = dotDrawable

            // Textes
            binding.plantName.text = item.name
            binding.categoryLabel.text = item.getLocalizedCategory(context)
            binding.totalWeight.text = context.getString(R.string.weight_format_with_unit, item.total)
            binding.harvestCount.text = context.getString(R.string.harvest_count_format, item.harvestCount)

            // Barre de progression
            val progress = if (maxTotal > 0f) ((item.total / maxTotal) * 100).toInt() else 0
            binding.progressBar.progress = progress
            binding.progressBar.setIndicatorColor(ContextCompat.getColor(context, categoryColor))
            binding.progressBar.trackColor = ContextCompat.getColor(context, R.color.surface_variant)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(
            ItemHarvestRowBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
        )
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    companion object {
        fun getCategoryColor(category: HarvestCategory): Int {
            return when (category) {
                HarvestCategory.VEGETABLE -> R.color.harvest_vegetable_color
                HarvestCategory.FRUIT -> R.color.harvest_fruit_color
                HarvestCategory.HERB -> R.color.harvest_herb_color
                HarvestCategory.OTHER -> R.color.harvest_other_color
            }
        }
    }
}

class HarvestDiffCallback : DiffUtil.ItemCallback<HarvestSummary>() {
    override fun areItemsTheSame(oldItem: HarvestSummary, newItem: HarvestSummary): Boolean {
        return oldItem.name == newItem.name && oldItem.categoryKey == newItem.categoryKey
    }

    override fun areContentsTheSame(oldItem: HarvestSummary, newItem: HarvestSummary): Boolean {
        return oldItem == newItem
    }
}
