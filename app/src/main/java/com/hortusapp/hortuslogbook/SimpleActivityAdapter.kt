package com.hortusapp.hortuslogbook

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hortusapp.hortuslogbook.constants.ActivityType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SimpleActivityAdapter(
    private val onEditActivity: (GardenActivity) -> Unit = {}
) : ListAdapter<GardenActivity, SimpleActivityAdapter.ActivityViewHolder>(
    SimpleActivityDiffCallback()
) {
    // Set pour suivre les éléments développés
    private val expandedItems = mutableSetOf<String>()

    class ActivityViewHolder(
        itemView: View,
        private val onEditActivity: (GardenActivity) -> Unit
    ) : RecyclerView.ViewHolder(itemView) {
        private val dateText: TextView = itemView.findViewById(R.id.dateText)
        private val activityTypeText: TextView = itemView.findViewById(R.id.activityTypeText)
        private val descriptionText: TextView = itemView.findViewById(R.id.descriptionText)
        private val fullDescriptionText: TextView = itemView.findViewById(R.id.fullDescriptionText)
        private val editButton: Button = itemView.findViewById(R.id.editButton)
        private val detailsLayout: LinearLayout = itemView.findViewById(R.id.detailsLayout)
        private val quantityText: TextView = itemView.findViewById(R.id.quantityText)

        private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())

        fun bind(activity: GardenActivity, isExpanded: Boolean, toggleExpand: (String) -> Unit) {
            dateText.text = dateFormat.format(Date(activity.date))
            activityTypeText.text = activity.getLocalizedType(itemView.context)

            // Affichage de la description
            descriptionText.text = activity.description
            fullDescriptionText.text = activity.description

            // Affichage des détails supplémentaires
            if (activity.quantity != null && activity.type == ActivityType.HARVEST) {
                quantityText.text = itemView.context.getString(
                    R.string.quantity_format,
                    activity.quantity
                )
                quantityText.visibility = View.VISIBLE
            } else {
                quantityText.visibility = View.GONE
            }

            // Gestion de l'état d'expansion
            updateExpandedState(isExpanded)

            // Configurez le listener de clic pour l'expansion (sur l'ensemble de l'élément)
            itemView.setOnClickListener {
                toggleExpand(activity.id.toString())
            }

            // Configurez le listener de clic pour l'édition
            editButton.setOnClickListener {
                onEditActivity(activity)
            }
        }

        private fun updateExpandedState(isExpanded: Boolean) {
            if (isExpanded) {
                descriptionText.visibility = View.GONE
                detailsLayout.visibility = View.VISIBLE
            } else {
                descriptionText.visibility = View.VISIBLE
                detailsLayout.visibility = View.GONE
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ActivityViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.simple_activity_item, parent, false)
        return ActivityViewHolder(view, onEditActivity)
    }

    override fun onBindViewHolder(holder: ActivityViewHolder, position: Int) {
        val activity = getItem(position)
        holder.bind(activity, expandedItems.contains(activity.id.toString())) { activityId ->
            // Bascule l'état d'expansion
            if (expandedItems.contains(activityId)) {
                expandedItems.remove(activityId)
            } else {
                expandedItems.add(activityId)
            }
            notifyItemChanged(position)
        }
    }
}

class SimpleActivityDiffCallback : DiffUtil.ItemCallback<GardenActivity>() {
    override fun areItemsTheSame(oldItem: GardenActivity, newItem: GardenActivity): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: GardenActivity, newItem: GardenActivity): Boolean {
        return oldItem == newItem
    }
}