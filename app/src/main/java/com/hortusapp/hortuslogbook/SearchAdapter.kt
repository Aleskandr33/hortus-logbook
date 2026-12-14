package com.hortusapp.hortuslogbook

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.hortusapp.hortuslogbook.databinding.ItemSearchHeaderBinding
import com.hortusapp.hortuslogbook.databinding.ItemSearchResultBinding

class SearchAdapter(
    private val onResultClick: (SearchResultItem) -> Unit,
    private val onSeeAllClick: (SearchResultType) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private sealed class SearchListItem {
        data class Header(val section: SearchResultSection) : SearchListItem()
        data class Result(val item: SearchResultItem) : SearchListItem()
    }

    private var items: List<SearchListItem> = emptyList()

    companion object {
        private const val VIEW_TYPE_HEADER = 0
        private const val VIEW_TYPE_RESULT = 1
    }

    fun submitResults(sections: List<SearchResultSection>) {
        val newItems = mutableListOf<SearchListItem>()
        for (section in sections) {
            newItems.add(SearchListItem.Header(section))
            for (result in section.results) {
                newItems.add(SearchListItem.Result(result))
            }
        }
        items = newItems
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int = when (items[position]) {
        is SearchListItem.Header -> VIEW_TYPE_HEADER
        is SearchListItem.Result -> VIEW_TYPE_RESULT
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_TYPE_HEADER -> HeaderViewHolder(
                ItemSearchHeaderBinding.inflate(inflater, parent, false)
            )
            else -> ResultViewHolder(
                ItemSearchResultBinding.inflate(inflater, parent, false)
            )
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is SearchListItem.Header -> (holder as HeaderViewHolder).bind(item.section)
            is SearchListItem.Result -> (holder as ResultViewHolder).bind(item.item)
        }
    }

    inner class HeaderViewHolder(
        private val binding: ItemSearchHeaderBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(section: SearchResultSection) {
            val context = binding.root.context
            binding.sectionTitle.text = when (section.type) {
                SearchResultType.SEED -> context.getString(R.string.search_section_seeds)
                SearchResultType.PERENNIAL -> context.getString(R.string.search_section_perennials)
                SearchResultType.ACTIVITY -> context.getString(R.string.search_section_activities)
                SearchResultType.TODO_ACTIVITY -> context.getString(R.string.search_section_todo)
                SearchResultType.NOTE -> context.getString(R.string.search_section_notes)
            }
            if (section.totalCount > 5) {
                binding.seeAllButton.isVisible = true
                binding.seeAllButton.text = context.getString(R.string.search_see_all, section.totalCount)
                binding.seeAllButton.setOnClickListener { onSeeAllClick(section.type) }
            } else {
                binding.seeAllButton.isVisible = false
            }
        }
    }

    inner class ResultViewHolder(
        private val binding: ItemSearchResultBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: SearchResultItem) {
            binding.resultTitle.text = item.title
            if (item.subtitle.isNullOrBlank()) {
                binding.resultSubtitle.isVisible = false
            } else {
                binding.resultSubtitle.isVisible = true
                binding.resultSubtitle.text = item.subtitle
            }
            binding.resultIcon.setImageResource(
                when (item.type) {
                    SearchResultType.SEED -> R.drawable.annuelles
                    SearchResultType.PERENNIAL -> R.drawable.vivaces
                    SearchResultType.ACTIVITY -> R.drawable.calendrier
                    SearchResultType.TODO_ACTIVITY -> R.drawable.afaire
                    SearchResultType.NOTE -> R.drawable.notes
                }
            )
            binding.root.setOnClickListener { onResultClick(item) }
        }
    }
}
