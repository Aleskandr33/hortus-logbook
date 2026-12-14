package com.hortusapp.hortuslogbook

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hortusapp.hortuslogbook.databinding.ItemDashboardCategoryBinding

/**
 * Data for a category card in the dashboard grid
 */
data class DashboardCategoryItem(
    val type: GardenAssistant.AdviceType,
    val label: String,
    val count: Int,
    val overdueCount: Int,
    val previewTitle: String?
)

/**
 * Adapter for the dashboard grid shown in the "Tous" tab.
 * Displays category summary cards in a 2-column grid.
 */
class DashboardAdapter(
    private val onCategoryClicked: (GardenAssistant.AdviceType) -> Unit
) : ListAdapter<DashboardCategoryItem, DashboardAdapter.ViewHolder>(DiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemDashboardCategoryBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemDashboardCategoryBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: DashboardCategoryItem) {
            val context = binding.root.context

            binding.categoryName.text = item.label
            binding.categoryCount.text = item.count.toString()

            // Color the dot with the type color
            val typeColor = getTypeColor(context, item.type)
            val dotBg = binding.categoryDot.background
            if (dotBg is GradientDrawable) {
                dotBg.mutate()
                (dotBg as GradientDrawable).setColor(typeColor)
            }

            // Preview
            if (item.previewTitle != null) {
                binding.categoryPreview.isVisible = true
                binding.categoryPreview.text = item.previewTitle
            } else {
                binding.categoryPreview.isVisible = false
            }

            // Overdue count
            if (item.overdueCount > 0) {
                binding.categoryOverdueCount.isVisible = true
                binding.categoryOverdueCount.text = context.getString(
                    R.string.assistant_urgency_banner, item.overdueCount
                )
            } else {
                binding.categoryOverdueCount.isVisible = false
            }

            // Click to switch to that type's tab
            binding.root.setOnClickListener {
                onCategoryClicked(item.type)
            }
        }
    }

    private class DiffCallback : DiffUtil.ItemCallback<DashboardCategoryItem>() {
        override fun areItemsTheSame(old: DashboardCategoryItem, new: DashboardCategoryItem) =
            old.type == new.type
        override fun areContentsTheSame(old: DashboardCategoryItem, new: DashboardCategoryItem) =
            old == new
    }
}
