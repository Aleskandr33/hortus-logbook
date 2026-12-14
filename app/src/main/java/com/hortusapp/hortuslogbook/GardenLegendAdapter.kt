package com.hortusapp.hortuslogbook

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView

/**
 * Adaptateur pour la liste des plantes dans la légende du plan de jardin.
 * Affiche le nom de la plante et sa couleur.
 */
class GardenLegendAdapter : RecyclerView.Adapter<GardenLegendAdapter.LegendViewHolder>() {

    /**
     * Représente un élément dans la légende (plante)
     */
    data class LegendItem(
        val id: Int,
        val name: String,
        val color: Int,
        val count: Int = 1
    )

    private val items = mutableListOf<LegendItem>()

    /**
     * Met à jour la liste des éléments
     */
    fun updateItems(newItems: List<LegendItem>) {
        val diffCallback = LegendItemDiffCallback(items, newItems)
        val diffResult = DiffUtil.calculateDiff(diffCallback)
        items.clear()
        items.addAll(newItems)
        diffResult.dispatchUpdatesTo(this)
    }

    /**
     * @return true si la liste est vide
     */
    fun isEmpty(): Boolean = items.isEmpty()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LegendViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_garden_legend, parent, false)
        return LegendViewHolder(view)
    }

    override fun onBindViewHolder(holder: LegendViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    /**
     * ViewHolder pour les éléments de la légende
     */
    inner class LegendViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val nameText: TextView = view.findViewById(R.id.legend_item_name)
        private val countText: TextView = view.findViewById(R.id.legend_item_count)

        fun bind(item: LegendItem) {
            nameText.text = item.name
            
            // Toujours afficher le compteur
            countText.visibility = View.VISIBLE
            countText.text = itemView.context.getString(R.string.legend_count_format, item.count)
        }
    }

    private class LegendItemDiffCallback(
        private val oldList: List<LegendItem>,
        private val newList: List<LegendItem>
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