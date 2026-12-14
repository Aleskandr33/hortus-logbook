package com.hortusapp.hortuslogbook

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView

/**
 * Classes pour représenter les différents types d'éléments de classement
 */
sealed class PlantRankingItem {
    abstract val position: Int

    data class ProductivityItem(val ranking: PlantProductivityRanking, override val position: Int) : PlantRankingItem()
    data class YieldItem(val ranking: PlantYieldRanking, override val position: Int) : PlantRankingItem()
    data class FrequencyItem(val ranking: PlantFrequencyRanking, override val position: Int) : PlantRankingItem()
}

/**
 * Adaptateur générique pour les classements de plantes
 */
class PlantRankingAdapter : ListAdapter<PlantRankingItem, PlantRankingAdapter.ViewHolder>(DiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_plant_ranking, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val rankingPosition: TextView = itemView.findViewById(R.id.rankingPosition)
        private val plantName: TextView = itemView.findViewById(R.id.plantName)
        private val primaryMetric: TextView = itemView.findViewById(R.id.primaryMetric)
        private val secondaryMetric: TextView = itemView.findViewById(R.id.secondaryMetric)

        fun bind(item: PlantRankingItem) {
            // Utilise le formatage avec ressources au lieu de toString()
            rankingPosition.text = itemView.context.getString(
                R.string.ranking_position_format,
                item.position
            )

            when (item) {
                is PlantRankingItem.ProductivityItem -> {
                    plantName.text = item.ranking.displayName
                    primaryMetric.text = item.ranking.formatProduction(itemView.context)
                    secondaryMetric.text = "" // Pas de métrique secondaire
                }
                is PlantRankingItem.YieldItem -> {
                    plantName.text = item.ranking.displayName
                    primaryMetric.text = item.ranking.formatYield()
                    secondaryMetric.text = item.ranking.formatArea()
                }
                is PlantRankingItem.FrequencyItem -> {
                    plantName.text = item.ranking.displayName
                    primaryMetric.text = itemView.context.getString(
                        R.string.cultivations_count_format,
                        item.ranking.cultivationCount
                    )
                    secondaryMetric.text = ""
                }
            }
        }
    }

    private class DiffCallback : DiffUtil.ItemCallback<PlantRankingItem>() {
        override fun areItemsTheSame(oldItem: PlantRankingItem, newItem: PlantRankingItem): Boolean {
            return when {
                oldItem is PlantRankingItem.ProductivityItem && newItem is PlantRankingItem.ProductivityItem ->
                    oldItem.ranking.plantName == newItem.ranking.plantName && oldItem.ranking.plantVariety == newItem.ranking.plantVariety
                oldItem is PlantRankingItem.YieldItem && newItem is PlantRankingItem.YieldItem ->
                    oldItem.ranking.plantName == newItem.ranking.plantName && oldItem.ranking.plantVariety == newItem.ranking.plantVariety
                oldItem is PlantRankingItem.FrequencyItem && newItem is PlantRankingItem.FrequencyItem ->
                    oldItem.ranking.plantName == newItem.ranking.plantName && oldItem.ranking.plantVariety == newItem.ranking.plantVariety
                else -> false
            }
        }

        override fun areContentsTheSame(oldItem: PlantRankingItem, newItem: PlantRankingItem): Boolean {
            return oldItem == newItem
        }
    }
}