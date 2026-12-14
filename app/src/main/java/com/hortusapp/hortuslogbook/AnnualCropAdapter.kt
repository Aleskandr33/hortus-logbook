package com.hortusapp.hortuslogbook

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.hortusapp.hortuslogbook.constants.ActivityType

/**
 * Adaptateur pour la liste des cultures annuelles dans le dialogue de détails de parcelle.
 */
class AnnualCropAdapter(
    private var activities: List<GardenActivity> = emptyList(),
    private val onMarkCompletedClick: (GardenActivity) -> Unit
) : RecyclerView.Adapter<AnnualCropAdapter.ActivityViewHolder>() {

    inner class ActivityViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val cropName: TextView = itemView.findViewById(R.id.crop_name)
        val cropDetails: TextView = itemView.findViewById(R.id.crop_details)
        val markCompletedButton: MaterialButton = itemView.findViewById(R.id.mark_completed_button)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ActivityViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_annual_crop, parent, false)
        return ActivityViewHolder(view)
    }

    override fun onBindViewHolder(holder: ActivityViewHolder, position: Int) {
        val activity = activities[position]
        
        // Extraire le nom de la culture de la description
        val desc = activity.description.split("\n\n").firstOrNull() ?: activity.description
        holder.cropName.text = desc
        
        // Déterminer le type d'activité
        val activityType = ActivityType.fromStorageKey(activity.typeKey)
        val formattedDate = DateUtils.formatDateMedium(activity.date)
        
        val context = holder.itemView.context
        
        // Afficher les détails en fonction du type d'activité
        if (activityType == ActivityType.SOWING) {
            // Pour les semis, afficher "Semis" au lieu du nombre de plantes
            val sowingText = context.getString(R.string.type_sowing)
            holder.cropDetails.text = context.getString(R.string.activity_details_with_date, sowingText, formattedDate)
        } else {
            // Pour les autres types (notamment PLANTING), afficher le nombre de plantes
            val plantsCount = activity.plantsCount ?: 1
            val plantsText = if (plantsCount > 1) 
                context.getString(R.string.plants)
            else 
                context.getString(R.string.plant)
            
            holder.cropDetails.text = context.getString(R.string.plants_count_with_date, plantsCount, plantsText, formattedDate)
        }
        
        // Configurer le bouton pour marquer comme terminé
        holder.markCompletedButton.setOnClickListener {
            onMarkCompletedClick(activity)
        }
    }

    override fun getItemCount(): Int = activities.size

    fun updateActivities(newActivities: List<GardenActivity>) {
        val diffCallback = ActivityDiffCallback(activities, newActivities)
        val diffResult = DiffUtil.calculateDiff(diffCallback)
        
        activities = newActivities
        diffResult.dispatchUpdatesTo(this)
    }
    
    private class ActivityDiffCallback(
        private val oldList: List<GardenActivity>,
        private val newList: List<GardenActivity>
    ) : DiffUtil.Callback() {
        
        override fun getOldListSize(): Int = oldList.size
        
        override fun getNewListSize(): Int = newList.size
        
        override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
            return oldList[oldItemPosition].id == newList[newItemPosition].id
        }
        
        override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
            return oldList[oldItemPosition] == newList[newItemPosition]
        }
    }
}