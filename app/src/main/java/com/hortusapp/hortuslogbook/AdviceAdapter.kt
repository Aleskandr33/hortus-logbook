package com.hortusapp.hortuslogbook

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.transition.TransitionManager
import androidx.transition.AutoTransition
import com.hortusapp.hortuslogbook.databinding.ItemGardenAdviceBinding
import com.hortusapp.hortuslogbook.databinding.ItemPlantActivityBinding
import com.hortusapp.hortuslogbook.databinding.ItemPlantNameBinding
import com.hortusapp.hortuslogbook.databinding.ItemCompanionPlantBinding

/**
 * Items for the unified advice list with section headers
 */
sealed class AdviceListItem {
    data class SectionHeader(val title: String, val colorResId: Int) : AdviceListItem()
    data class Advice(val item: GardenAssistant.AdviceItem) : AdviceListItem()
}

/**
 * Standalone adapter for garden advice, used in the BottomSheet.
 * Supports section headers, expandable advice cards, and grouped plant activities.
 */
class AdviceAdapter(
    private val onPlantClick: (GardenAssistant.PlantInfo, GardenAssistant.AdviceItem) -> Unit
) : ListAdapter<AdviceListItem, RecyclerView.ViewHolder>(AdviceListDiffCallback()) {

    companion object {
        private const val VIEW_TYPE_SECTION_HEADER = 0
        private const val VIEW_TYPE_ADVICE = 1
        private const val VIEW_TYPE_PLANT_ACTIVITY = 2
    }

    // Track which items are expanded (by title, stable across rebinds)
    private val expandedItems = mutableSetOf<String>()

    override fun getItemViewType(position: Int): Int {
        return when (val item = getItem(position)) {
            is AdviceListItem.SectionHeader -> VIEW_TYPE_SECTION_HEADER
            is AdviceListItem.Advice -> {
                if (item.item.isGroupedPlantActivity) VIEW_TYPE_PLANT_ACTIVITY
                else VIEW_TYPE_ADVICE
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_TYPE_SECTION_HEADER -> {
                val view = inflater.inflate(R.layout.item_advice_section_header, parent, false)
                SectionHeaderViewHolder(view)
            }
            VIEW_TYPE_PLANT_ACTIVITY -> {
                val binding = ItemPlantActivityBinding.inflate(inflater, parent, false)
                PlantActivityViewHolder(binding, onPlantClick)
            }
            else -> {
                val binding = ItemGardenAdviceBinding.inflate(inflater, parent, false)
                AdviceViewHolder(binding)
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is SectionHeaderViewHolder -> {
                val item = getItem(position) as AdviceListItem.SectionHeader
                holder.bind(item)
            }
            is AdviceViewHolder -> {
                val item = (getItem(position) as AdviceListItem.Advice).item
                holder.bind(
                    item, expandedItems,
                    onToggle = { title ->
                        if (expandedItems.contains(title)) expandedItems.remove(title)
                        else expandedItems.add(title)
                    },
                    onPlantClick = onPlantClick
                )
            }
            is PlantActivityViewHolder -> {
                val item = (getItem(position) as AdviceListItem.Advice).item
                holder.bind(item)
            }
        }
    }

    class SectionHeaderViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val titleView: TextView = itemView.findViewById(R.id.sectionTitle)
        private val dotView: View = itemView.findViewById(R.id.sectionDot)

        fun bind(item: AdviceListItem.SectionHeader) {
            val color = ContextCompat.getColor(itemView.context, item.colorResId)
            titleView.text = item.title
            titleView.setTextColor(color)
            val dotBg = dotView.background
            if (dotBg is GradientDrawable) {
                dotBg.setColor(color)
            }
        }
    }

    class AdviceViewHolder(
        private val binding: ItemGardenAdviceBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(
            item: GardenAssistant.AdviceItem,
            expandedItems: MutableSet<String>,
            onToggle: (String) -> Unit,
            onPlantClick: (GardenAssistant.PlantInfo, GardenAssistant.AdviceItem) -> Unit
        ) {
            val context = binding.root.context

            binding.adviceTitle.text = item.title
            binding.adviceDescription.text = item.description

            // Type color strip (always visible)
            val typeColor = getTypeColor(context, item.type)
            if (item.isOverdue) {
                binding.typeStrip.setBackgroundColor(
                    ContextCompat.getColor(context, R.color.overdue_strip_color)
                )
            } else {
                binding.typeStrip.setBackgroundColor(typeColor)
            }

            // Priority chip
            val (chipColor, chipText) = getPriorityChipInfo(context, item.priority)
            binding.priorityChip.apply {
                text = chipText
                chipBackgroundColor = ColorStateList.valueOf(chipColor)
            }

            // Card background
            val typedValue = android.util.TypedValue()
            context.theme.resolveAttribute(
                com.google.android.material.R.attr.colorSurface, typedValue, true
            )
            binding.root.setCardBackgroundColor(typedValue.data)

            // Overdue badge
            if (item.isOverdue) {
                binding.overdueBadge.isVisible = true
                binding.overdueBadge.text = context.getString(R.string.assistant_overdue_badge)
                binding.overdueBadge.setTextColor(
                    ContextCompat.getColor(context, R.color.overdue_badge_text)
                )
                val badgeBg = GradientDrawable().apply {
                    setColor(ContextCompat.getColor(context, R.color.overdue_badge_background))
                    cornerRadius = 4f * context.resources.displayMetrics.density
                }
                binding.overdueBadge.background = badgeBg
                binding.priorityChip.isVisible = false
            } else {
                binding.overdueBadge.isVisible = false
                binding.priorityChip.isVisible = true
            }

            // Expand/collapse state
            val isExpanded = item.isOverdue || expandedItems.contains(item.title)
            binding.expandableContent.isVisible = isExpanded
            // Un retard reste déplié : le toucher propose de le noter
            binding.expandIcon.setImageResource(if (item.isOverdue) R.drawable.ic_chevron_right else R.drawable.ic_expand_more)
            binding.expandIcon.rotation = if (isExpanded && !item.isOverdue) 180f else 0f

            // Click to toggle expand
            binding.root.setOnClickListener {
                if (item.isOverdue) {
                    item.plants.firstOrNull()?.let { onPlantClick(it, item) }
                } else {
                    onToggle(item.title)
                    val nowExpanded = expandedItems.contains(item.title)

                    val parent = binding.root.parent as? RecyclerView
                    if (parent != null) {
                        val transition = AutoTransition().apply { duration = 200 }
                        TransitionManager.beginDelayedTransition(parent, transition)
                    }

                    binding.expandableContent.isVisible = nowExpanded
                    binding.expandIcon.animate()
                        .rotation(if (nowExpanded) 180f else 0f)
                        .setDuration(200)
                        .start()
                }
            }
        }
    }

    class PlantActivityViewHolder(
        private val binding: ItemPlantActivityBinding,
        private val onPlantClick: (GardenAssistant.PlantInfo, GardenAssistant.AdviceItem) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        private var boundItem: GardenAssistant.AdviceItem? = null
        private val plantAdapter = PlantNameAdapter { plant -> boundItem?.let { onPlantClick(plant, it) } }
        private val companionAdapter = CompanionPlantAdapter()

        init {
            binding.plantsRecyclerView.adapter = plantAdapter
        }

        fun bind(item: GardenAssistant.AdviceItem) {
            boundItem = item
            binding.activityTitle.text = item.title
            binding.activityDescription.text = item.description
            binding.activityDescription.isVisible = item.description.isNotBlank()

            val context = binding.root.context
            val (chipColor, chipText) = getPriorityChipInfo(context, item.priority)

            binding.priorityChip.apply {
                text = chipText
                chipBackgroundColor = ColorStateList.valueOf(chipColor)
            }

            if (item.type == GardenAssistant.AdviceType.COMPANION_PLANTING) {
                binding.plantsRecyclerView.adapter = companionAdapter
                companionAdapter.submitList(item.plants)
            } else {
                binding.plantsRecyclerView.adapter = plantAdapter
                plantAdapter.submitList(item.plants)
            }
        }
    }

    class PlantNameAdapter(
        private val onClick: (GardenAssistant.PlantInfo) -> Unit
    ) : ListAdapter<GardenAssistant.PlantInfo, PlantNameViewHolder>(
        object : DiffUtil.ItemCallback<GardenAssistant.PlantInfo>() {
            override fun areItemsTheSame(o: GardenAssistant.PlantInfo, n: GardenAssistant.PlantInfo) =
                o.name == n.name && o.variety == n.variety
            override fun areContentsTheSame(o: GardenAssistant.PlantInfo, n: GardenAssistant.PlantInfo) =
                o == n
        }
    ) {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PlantNameViewHolder {
            val binding = ItemPlantNameBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return PlantNameViewHolder(binding)
        }
        override fun onBindViewHolder(holder: PlantNameViewHolder, position: Int) =
            holder.bind(getItem(position), onClick)
    }

    class PlantNameViewHolder(private val binding: ItemPlantNameBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(plant: GardenAssistant.PlantInfo, onClick: (GardenAssistant.PlantInfo) -> Unit) {
            binding.plantName.text = listOfNotNull(plant.getDisplayName(), plant.startsOn).joinToString(" · ")
            binding.plantChevron.isVisible = plant.hasSheet
            binding.root.setOnClickListener(if (plant.hasSheet) View.OnClickListener { onClick(plant) } else null)
            binding.root.isClickable = plant.hasSheet
        }
    }

    class CompanionPlantAdapter : ListAdapter<GardenAssistant.PlantInfo, CompanionPlantViewHolder>(
        object : DiffUtil.ItemCallback<GardenAssistant.PlantInfo>() {
            override fun areItemsTheSame(o: GardenAssistant.PlantInfo, n: GardenAssistant.PlantInfo) =
                o.name == n.name && o.variety == n.variety
            override fun areContentsTheSame(o: GardenAssistant.PlantInfo, n: GardenAssistant.PlantInfo) =
                o == n
        }
    ) {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CompanionPlantViewHolder {
            val binding = ItemCompanionPlantBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return CompanionPlantViewHolder(binding)
        }
        override fun onBindViewHolder(holder: CompanionPlantViewHolder, position: Int) = holder.bind(getItem(position))
    }

    class CompanionPlantViewHolder(private val binding: ItemCompanionPlantBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(plant: GardenAssistant.PlantInfo) {
            binding.mainPlantName.text = plant.name.replace(Regex("^\\[\\w+] "), "")
            if (!plant.variety.isNullOrEmpty()) {
                binding.companionPlants.visibility = View.VISIBLE
                binding.companionPlants.text = plant.variety
            } else {
                binding.companionPlants.visibility = View.GONE
            }
        }
    }
}

/**
 * Get the type-specific color for the advice strip
 */
fun getTypeColor(context: android.content.Context, type: GardenAssistant.AdviceType): Int {
    val colorRes = when (type) {
        GardenAssistant.AdviceType.SOWING -> R.color.sowing_chip_color
        GardenAssistant.AdviceType.PLANTING -> R.color.planting_chip_color
        GardenAssistant.AdviceType.FLOWERING -> R.color.flowering_chip_color
        GardenAssistant.AdviceType.HARVEST -> R.color.harvest_chip_color
        GardenAssistant.AdviceType.PRUNING -> R.color.pruning_chip_color
        GardenAssistant.AdviceType.MULTIPLICATION -> R.color.multiplication_chip_color
        GardenAssistant.AdviceType.COMPANION_PLANTING -> R.color.companion_planting_type_color
        GardenAssistant.AdviceType.ROTATION -> R.color.rotation_type_color
        GardenAssistant.AdviceType.PROBLEMS -> R.color.problems_type_color
    }
    return ContextCompat.getColor(context, colorRes)
}

private fun getPriorityChipInfo(context: android.content.Context, priority: GardenAssistant.AdvicePriority): Pair<Int, String> {
    return when (priority) {
        GardenAssistant.AdvicePriority.HIGH -> Pair(
            ContextCompat.getColor(context, R.color.priority_high),
            context.getString(R.string.priority_high)
        )
        GardenAssistant.AdvicePriority.MEDIUM -> Pair(
            ContextCompat.getColor(context, R.color.priority_medium),
            context.getString(R.string.priority_medium)
        )
        GardenAssistant.AdvicePriority.LOW -> Pair(
            ContextCompat.getColor(context, R.color.priority_low),
            context.getString(R.string.priority_low)
        )
    }
}

private class AdviceListDiffCallback : DiffUtil.ItemCallback<AdviceListItem>() {
    override fun areItemsTheSame(oldItem: AdviceListItem, newItem: AdviceListItem): Boolean {
        return when {
            oldItem is AdviceListItem.SectionHeader && newItem is AdviceListItem.SectionHeader ->
                oldItem.title == newItem.title
            oldItem is AdviceListItem.Advice && newItem is AdviceListItem.Advice ->
                oldItem.item.title == newItem.item.title
            else -> false
        }
    }

    override fun areContentsTheSame(oldItem: AdviceListItem, newItem: AdviceListItem): Boolean {
        return oldItem == newItem
    }
}
