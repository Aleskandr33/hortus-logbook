package com.hortusapp.hortuslogbook

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hortusapp.hortuslogbook.PhotoTimeline.Subject
import com.hortusapp.hortuslogbook.constants.PlantProblemOutcome
import com.hortusapp.hortuslogbook.constants.PlantProblemType
import com.hortusapp.hortuslogbook.databinding.FragmentPlantProblemsBinding
import com.hortusapp.hortuslogbook.databinding.ItemPlantProblemBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date
import javax.inject.Inject

/**
 * Journal des maladies et ravageurs (phase 10.5) : liste des problèmes observés et
 * problèmes récurrents (même problème, même plante ou parcelle, plusieurs années).
 */
@AndroidEntryPoint
class PlantProblemsFragment : Fragment() {

    @Inject lateinit var database: GardenDatabase

    private var _binding: FragmentPlantProblemsBinding? = null
    private val binding get() = _binding!!

    private val adapter = ProblemAdapter()
    private var problems: List<PlantProblem> = emptyList()
    private var seeds: List<Seed> = emptyList()
    private var perennials: List<Perennial> = emptyList()
    private var plots: List<GardenPlot> = emptyList()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPlantProblemsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.problemRecyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.problemRecyclerView.adapter = adapter
        binding.addProblemButton.setOnClickListener { openForm(null) }
        binding.recurringButton.setOnClickListener { showRecurring() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    database.plantProblemDao().getAllProblems(),
                    database.seedDao().getAllSeeds(),
                    database.perennialDao().getAllPerennials(),
                    database.gardenPlotDao().getAllPlots()
                ) { p, s, pe, pl ->
                    problems = p
                    seeds = s
                    perennials = pe
                    plots = pl
                }.collect {
                    render()
                }
            }
        }
    }

    private fun render() {
        adapter.submitList(problems)
        binding.emptyText.isVisible = problems.isEmpty()
        val recurrences = PlantProblemStats.recurrences(problems)
            .filter { PlantProblemText.subjectName(it.subject, seeds, perennials, plots) != null }
        binding.recurringButton.isVisible = recurrences.isNotEmpty()
        binding.recurringButton.text = getString(R.string.problem_recurring_button, recurrences.size)
    }

    private fun openForm(problem: PlantProblem?) {
        PlantProblemFormDialog(requireContext(), viewLifecycleOwner, problem) { saved ->
            viewLifecycleOwner.lifecycleScope.launch {
                if (saved.id == 0) database.plantProblemDao().insertProblem(saved)
                else database.plantProblemDao().updateProblem(saved)
            }
        }.show()
    }

    private fun confirmDelete(problem: PlantProblem) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.problem_delete_title)
            .setMessage(PlantProblemText.name(requireContext(), problem))
            .setPositiveButton(R.string.delete_button) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch { database.plantProblemDao().deleteProblem(problem) }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Problèmes récurrents par plante et par parcelle, avec la période habituelle. */
    private fun showRecurring() {
        val context = requireContext()
        val today = LocalDate.now()
        val lines = PlantProblemStats.recurrences(problems).mapNotNull { recurrence ->
            val subject = PlantProblemText.subjectName(recurrence.subject, seeds, perennials, plots) ?: return@mapNotNull null
            val title = getString(R.string.problem_recurring_line, PlantProblemText.name(context, recurrence), subject)
            val detail = getString(
                R.string.problem_recurring_detail,
                recurrence.years.joinToString(", "),
                PlantProblemText.dayAndMonth(recurrence.nextTypicalDate(today))
            )
            "$title\n$detail"
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.problem_recurring_title)
            .setMessage(lines.joinToString("\n\n"))
            .setPositiveButton(R.string.ok_button, null)
            .show()
    }

    private fun linksText(problem: PlantProblem): String {
        val names = problem.seedIds.mapNotNull { PlantProblemText.subjectName(Subject.OfSeed(it), seeds, perennials, plots) } +
            problem.perennialIds.mapNotNull { PlantProblemText.subjectName(Subject.OfPerennial(it), seeds, perennials, plots) }
        val plot = problem.gardenPlotId?.let { PlantProblemText.subjectName(Subject.OfPlot(it), seeds, perennials, plots) }
        return listOfNotNull(names.takeIf { it.isNotEmpty() }?.joinToString(", "), plot).joinToString(" · ")
    }

    private inner class ProblemAdapter : ListAdapter<PlantProblem, ProblemAdapter.Holder>(
        object : DiffUtil.ItemCallback<PlantProblem>() {
            override fun areItemsTheSame(oldItem: PlantProblem, newItem: PlantProblem) = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: PlantProblem, newItem: PlantProblem) = oldItem == newItem
        }
    ) {
        private val dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM)

        inner class Holder(val binding: ItemPlantProblemBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemPlantProblemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val problem = getItem(position)
            val context = holder.binding.root.context
            val type = PlantProblemType.fromStorageKey(problem.problemKey)
            with(holder.binding) {
                nameText.text = PlantProblemText.name(context, problem)
                dateText.text = dateFormat.format(Date(problem.date))
                kindText.text = context.getString(type.kind.labelRes)
                val links = linksText(problem)
                linksText.text = links
                linksText.isVisible = links.isNotEmpty()
                treatmentText.text = context.getString(R.string.problem_treatment_format, problem.treatment)
                treatmentText.isVisible = problem.treatment.isNotBlank()
                notesText.text = problem.notes
                notesText.isVisible = problem.notes.isNotBlank()
                outcomeChip.text = PlantProblemOutcome.fromStorageKey(problem.outcomeKey).toLocalizedString(context)
                root.setOnClickListener { openForm(problem) }
                editButton.setOnClickListener { openForm(problem) }
                deleteButton.setOnClickListener { confirmDelete(problem) }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
