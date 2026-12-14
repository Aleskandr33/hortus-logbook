package com.hortusapp.hortuslogbook

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hortusapp.hortuslogbook.constants.ActivityType
import com.hortusapp.hortuslogbook.databinding.PlantHistoryItemBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PlantHistoryAdapter :
    ListAdapter<GardenActivity, PlantHistoryAdapter.ViewHolder>(ActivityDiffCallback()) {

    class ViewHolder(private val binding: PlantHistoryItemBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(activity: GardenActivity) {
            // Type d'activité
            binding.activityTypeTextView.text = activity.getLocalizedType(binding.root.context)

            // Date
            val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
            binding.activityDateTextView.text = dateFormat.format(Date(activity.date))

            // Afficher la quantité selon le type d'activité
            when (activity.type) {
                ActivityType.HARVEST -> {
                    // Pour les récoltes
                    if (activity.quantity != null && activity.quantity > 0) {
                        binding.activityQuantityTextView.visibility = View.VISIBLE
                        binding.activityQuantityTextView.text = binding.root.context.getString(R.string.harvest_quantity, activity.quantity)
                    } else {
                        binding.activityQuantityTextView.visibility = View.GONE
                    }
                }
                ActivityType.PLANTING -> {
                    // Pour les plantations
                    if (activity.plantsCount != null && activity.plantsCount > 0) {
                        binding.activityQuantityTextView.visibility = View.VISIBLE
                        binding.activityQuantityTextView.text = binding.root.context.getString(
                            R.string.planting_quantity,
                            activity.plantsCount
                        )
                    } else {
                        binding.activityQuantityTextView.visibility = View.GONE
                    }
                }
                else -> {
                    binding.activityQuantityTextView.visibility = View.GONE
                }
            }
        }

        companion object {
            fun from(parent: ViewGroup): ViewHolder {
                val layoutInflater = LayoutInflater.from(parent.context)
                val binding = PlantHistoryItemBinding.inflate(
                    layoutInflater, parent, false
                )
                return ViewHolder(binding)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder.from(parent)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        holder.bind(item)
    }

    class ActivityDiffCallback : DiffUtil.ItemCallback<GardenActivity>() {
        override fun areItemsTheSame(oldItem: GardenActivity, newItem: GardenActivity): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: GardenActivity, newItem: GardenActivity): Boolean {
            return oldItem == newItem
        }
    }
}