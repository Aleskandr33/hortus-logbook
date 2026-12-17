package com.hortusapp.hortuslogbook

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.chip.Chip
import com.hortusapp.hortuslogbook.databinding.FragmentSeasonReviewBinding
import com.hortusapp.hortuslogbook.databinding.ItemSeasonReviewRowBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.text.NumberFormat

/**
 * Bilan de saison (phase 10.8) : récapitulatif d'une année, partageable en image.
 */
@AndroidEntryPoint
class SeasonReviewFragment : Fragment() {

    private var _binding: FragmentSeasonReviewBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SeasonReviewViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSeasonReviewBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.shareButton.setOnClickListener {
            val year = viewModel.state.value.selectedYear ?: return@setOnClickListener
            SeasonReviewShare.shareCard(requireContext(), viewLifecycleOwner.lifecycleScope, binding.reviewCard, year)
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { render(it) }
            }
        }
    }

    private fun render(state: SeasonReviewViewModel.UiState) {
        if (state.loading) return
        renderYears(state)
        val review = state.review
        val empty = review == null || review.isEmpty
        binding.emptyText.isVisible = empty
        binding.reviewCard.isVisible = !empty
        binding.shareButton.isEnabled = !empty
        if (review != null && !empty) renderReview(review, state.currency)
    }

    private fun renderYears(state: SeasonReviewViewModel.UiState) {
        val group = binding.yearChipGroup
        if (group.childCount != state.years.size) {
            group.removeAllViews()
            state.years.forEach { year ->
                group.addView(Chip(requireContext()).apply {
                    id = View.generateViewId()
                    text = year.toString()
                    tag = year
                    isCheckable = true
                    setOnClickListener { viewModel.selectYear(year) }
                })
            }
        }
        for (i in 0 until group.childCount) {
            val chip = group.getChildAt(i) as Chip
            chip.isChecked = chip.tag == state.selectedYear
        }
    }

    private fun renderReview(review: SeasonReview, currency: String) {
        val context = requireContext()
        binding.reviewHeadline.text = getString(R.string.season_review_headline, review.year)
        binding.harvestedText.text = getString(R.string.weight_format_with_unit, review.harvestedKg)
        binding.harvestedSubtitle.text = buildString {
            append(resources.getQuantityString(R.plurals.season_review_harvest_count, review.harvestCount, review.harvestCount))
            review.changeVsPreviousYear?.let { change ->
                append(" · ")
                append(getString(R.string.season_review_vs_previous, signedPercent(change), review.year - 1))
            }
        }

        val sections = binding.sectionsLayout
        sections.removeAllViews()

        // Récoltes
        if (review.harvestCount > 0) {
            addSection(R.string.season_review_section_harvests)
            review.bestMonth?.let { month ->
                addRow(getString(R.string.season_review_best_month), context.resources.getStringArray(R.array.month_names)[month - 1])
            }
            review.kgByCategory.forEach { (category, kg) ->
                addRow(category.toLocalizedString(context), getString(R.string.weight_format_with_unit, kg))
            }
        }

        // Podium
        if (review.topPlants.isNotEmpty()) {
            addSection(R.string.season_review_section_top)
            review.topPlants.forEachIndexed { index, plant ->
                addRow("${index + 1}. ${plant.name}", getString(R.string.weight_format_with_unit, plant.kg))
            }
        }

        // Économies
        if (review.producedValue != null || review.purchaseCost != null) {
            addSection(R.string.season_review_section_savings)
            review.producedValue?.let { addRow(getString(R.string.season_review_produced_value), getString(R.string.produced_value_format, it, currency)) }
            review.purchaseCost?.let { addRow(getString(R.string.season_review_purchases), getString(R.string.purchase_cost_format, it, currency)) }
            review.savings?.let { addRow(getString(R.string.season_review_savings), getString(R.string.produced_value_format, it, currency)) }
        }

        // Au jardin
        addSection(R.string.season_review_section_garden)
        addRow(getString(R.string.season_review_sowings), review.sowingCount.toString())
        addRow(getString(R.string.season_review_plantings), review.plantingCount.toString())
        addRow(getString(R.string.season_review_completed), review.completedCount.toString())
        review.germinationRate?.let { addRow(getString(R.string.season_review_germination), GerminationText.percent(it)) }

        // Nouvelles plantes
        if (review.newPlants.isNotEmpty()) {
            addSection(R.string.season_review_section_new_plants)
            addText(
                resources.getQuantityString(R.plurals.season_review_new_plants, review.newPlants.size, review.newPlants.size) +
                    "\n" + review.newPlants.joinToString(", ")
            )
        }
    }

    private fun signedPercent(value: Double): String {
        val formatted = NumberFormat.getPercentInstance().apply { maximumFractionDigits = 0 }.format(value / 100.0)
        return if (value > 0) "+$formatted" else formatted
    }

    private fun addSection(titleRes: Int) {
        val title = layoutInflater.inflate(R.layout.item_season_review_section, binding.sectionsLayout, false) as TextView
        title.setText(titleRes)
        binding.sectionsLayout.addView(title)
    }

    private fun addRow(label: String, value: String) {
        val row = ItemSeasonReviewRowBinding.inflate(layoutInflater, binding.sectionsLayout, false)
        row.rowLabel.text = label
        row.rowValue.text = value
        binding.sectionsLayout.addView(row.root)
    }

    private fun addText(text: String) {
        val row = ItemSeasonReviewRowBinding.inflate(layoutInflater, binding.sectionsLayout, false)
        row.rowLabel.text = text
        row.rowValue.isVisible = false
        binding.sectionsLayout.addView(row.root)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance() = SeasonReviewFragment()
    }
}
