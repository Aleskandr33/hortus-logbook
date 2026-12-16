package com.hortusapp.hortuslogbook

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hortusapp.hortuslogbook.constants.ActivityType
import com.hortusapp.hortuslogbook.constants.HarvestCategory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class GardenActivityAdapter(
    private val onEditClick: (GardenActivity) -> Unit,
    private val onDeleteClick: (GardenActivity) -> Unit
) : ListAdapter<GardenActivity, GardenActivityAdapter.ActivityViewHolder>(ActivityDiffCallback()) {

    class ActivityViewHolder(
        itemView: View,
        private val onEdit: (GardenActivity) -> Unit,
        private val onDelete: (GardenActivity) -> Unit
    ) : RecyclerView.ViewHolder(itemView) {
        private val activityType: TextView = itemView.findViewById(R.id.activityType)
        private val activityDate: TextView = itemView.findViewById(R.id.activityDate)
        private val activityDescription: TextView = itemView.findViewById(R.id.activityDescription)
        private val extraInfoLayout: LinearLayout = itemView.findViewById(R.id.extraInfoLayout)
        private val categoryText: TextView = itemView.findViewById(R.id.categoryText)
        private val quantityText: TextView = itemView.findViewById(R.id.quantityText)
        private val editButton: ImageButton = itemView.findViewById(R.id.editButton)
        private val deleteButton: ImageButton = itemView.findViewById(R.id.deleteButton)
        private val germinationText: TextView = itemView.findViewById(R.id.germinationText)
        private val recordEmergenceButton: View = itemView.findViewById(R.id.recordEmergenceButton)
        private val colorStrip: View = itemView.findViewById(R.id.activityColorStrip)
        private val activityDot: View = itemView.findViewById(R.id.activityDot)
        private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())

        fun bind(activity: GardenActivity) {
            val context = itemView.context
            val activityType = ActivityType.fromStorageKey(activity.typeKey)
            this.activityType.text = activityType.toLocalizedString(context)

            // Couleur du type d'activité
            val typeColor = ContextCompat.getColor(context, getActivityTypeColor(activityType))

            // Barre colorée selon le type d'activité (coins arrondis pour suivre le contour de la carte)
            val stripDrawable = GradientDrawable()
            stripDrawable.setColor(typeColor)
            val cornerRadius = context.resources.getDimension(R.dimen.card_corner_radius)
            stripDrawable.cornerRadii = floatArrayOf(
                cornerRadius, cornerRadius,  // top-left
                0f, 0f,                      // top-right
                0f, 0f,                      // bottom-right
                cornerRadius, cornerRadius   // bottom-left
            )
            colorStrip.background = stripDrawable

            // Point coloré selon le type d'activité
            val dotDrawable = activityDot.background
            if (dotDrawable is GradientDrawable) {
                dotDrawable.setColor(typeColor)
            } else {
                val dot = GradientDrawable()
                dot.shape = GradientDrawable.OVAL
                dot.setColor(typeColor)
                activityDot.background = dot
            }

            activityDate.text = dateFormat.format(Date(activity.date))
            activityDescription.text = activity.description

            // Gestion des informations supplémentaires (catégorie et quantité)
            extraInfoLayout.isVisible = activity.categoryKey != null || activity.quantity != null

            categoryText.apply {
                isVisible = activity.categoryKey != null
                activity.categoryKey?.let { categoryKey ->
                    val category = HarvestCategory.fromStorageKey(categoryKey)
                    text = category.toLocalizedString(context)
                }
            }

            quantityText.apply {
                isVisible = activity.quantity != null
                activity.quantity?.let { quantity ->
                    text = context.getString(R.string.quantity_format, quantity)
                }
            }

            // Série de semis (« Série 2/5 ») et germination : résultat, ou bouton pour noter la levée
            val seriesLabel = if (activity.seriesIndex != null && activity.seriesSize != null) {
                context.getString(R.string.series_card_label, activity.seriesIndex, activity.seriesSize)
            } else null
            val semisInfo = listOfNotNull(seriesLabel, GerminationText.summary(context, activity))
                .takeIf { it.isNotEmpty() }?.joinToString(" · ")
            germinationText.isVisible = semisInfo != null
            germinationText.text = semisInfo
            recordEmergenceButton.isVisible = Germination.awaitsEmergence(activity)
            recordEmergenceButton.setOnClickListener { onEdit(activity) }

            editButton.setOnClickListener { onEdit(activity) }
            deleteButton.setOnClickListener { onDelete(activity) }
        }

        private fun getActivityTypeColor(type: ActivityType): Int = when (type) {
            ActivityType.SOWING -> R.color.sowing_chip_color
            ActivityType.PLANTING -> R.color.planting_chip_color
            ActivityType.FLOWERING -> R.color.flowering_chip_color
            ActivityType.HARVEST -> R.color.harvest_chip_color
            ActivityType.PRUNING -> R.color.pruning_chip_color
            ActivityType.MULTIPLICATION -> R.color.multiplication_chip_color
            ActivityType.REPOTTING -> R.color.repotting_chip_color
            ActivityType.WATERING -> R.color.watering_chip_color
            ActivityType.AMENDMENT -> R.color.amendment_chip_color
            ActivityType.TREATMENT -> R.color.treatment_chip_color
            ActivityType.PURCHASE -> R.color.purchase_chip_color
            ActivityType.OTHER -> R.color.other_chip_color
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ActivityViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.activity_item, parent, false)
        return ActivityViewHolder(view, onEditClick, onDeleteClick)
    }

    override fun onBindViewHolder(holder: ActivityViewHolder, position: Int) {
        holder.bind(getItem(position))
    }
}

class ActivityDiffCallback : DiffUtil.ItemCallback<GardenActivity>() {
    override fun areItemsTheSame(oldItem: GardenActivity, newItem: GardenActivity): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: GardenActivity, newItem: GardenActivity): Boolean {
        return oldItem == newItem
    }
}