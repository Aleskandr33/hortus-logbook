package com.hortusapp.hortuslogbook

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.chip.Chip
import com.hortusapp.hortuslogbook.PhotoTimeline.Subject
import com.hortusapp.hortuslogbook.databinding.FragmentPhotoTimelineBinding
import com.hortusapp.hortuslogbook.databinding.ItemPhotoTimelinePhotoBinding
import com.hortusapp.hortuslogbook.databinding.ItemPhotoTimelineYearBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.io.File
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

/**
 * Frise photo d'une plante ou d'une parcelle (phase 10.6) : photos des notes rattachées,
 * une ligne par année, avec un filtre par mois pour comparer les années à la même période.
 */
@AndroidEntryPoint
class PhotoTimelineFragment : Fragment() {

    @Inject lateinit var database: GardenDatabase

    private var _binding: FragmentPhotoTimelineBinding? = null
    private val binding get() = _binding!!

    private var entries: List<PhotoTimeline.Entry> = emptyList()
    private var selectedMonth: Int? = null
    private val yearAdapter = YearAdapter()

    private val subject: Subject by lazy {
        val id = requireArguments().getInt(ARG_ID)
        when (requireArguments().getString(ARG_KIND)) {
            KIND_SEED -> Subject.OfSeed(id)
            KIND_PERENNIAL -> Subject.OfPerennial(id)
            else -> Subject.OfPlot(id)
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPhotoTimelineBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        selectedMonth = savedInstanceState?.getInt(STATE_MONTH, 0)?.takeIf { it in 1..12 }
        binding.subjectNameText.text = requireArguments().getString(ARG_NAME)
        binding.yearRecyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.yearRecyclerView.adapter = yearAdapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                database.noteDao().getAllNotes().collect { notes ->
                    entries = PhotoTimeline.entries(notes, subject).filter { File(it.photoPath).exists() }
                    render()
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_MONTH, selectedMonth ?: 0)
    }

    private fun render() {
        val months = PhotoTimeline.monthsWithPhotos(entries)
        if (selectedMonth !in months) selectedMonth = null
        renderMonthChips(months)
        val rows = PhotoTimeline.byYear(entries, selectedMonth)
        binding.emptyText.isVisible = rows.isEmpty()
        binding.yearRecyclerView.isVisible = rows.isNotEmpty()
        yearAdapter.rows = rows
    }

    private fun renderMonthChips(months: List<Int>) {
        val group = binding.monthChipGroup
        group.removeAllViews()
        if (months.isEmpty()) return
        val monthNames = resources.getStringArray(R.array.month_names)
        (listOf<Int?>(null) + months).forEach { month ->
            group.addView(Chip(requireContext()).apply {
                id = View.generateViewId()
                text = month?.let { monthNames[it - 1] } ?: getString(R.string.photo_timeline_all_year)
                isCheckable = true
                isChecked = month == selectedMonth
                setOnClickListener {
                    selectedMonth = month
                    render()
                }
            })
        }
    }

    private fun openPhoto(path: String) {
        val context = requireContext()
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", File(path))
            startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "image/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.photo_timeline_no_viewer, Toast.LENGTH_SHORT).show()
        } catch (e: IllegalArgumentException) {
            Toast.makeText(context, R.string.photo_timeline_no_viewer, Toast.LENGTH_SHORT).show()
        }
    }

    private inner class YearAdapter : RecyclerView.Adapter<YearAdapter.Holder>() {
        var rows: List<PhotoTimeline.YearRow> = emptyList()
            set(value) {
                field = value
                @Suppress("NotifyDataSetChanged") // Petite liste (une ligne par année), recalculée en entier
                notifyDataSetChanged()
            }

        inner class Holder(val binding: ItemPhotoTimelineYearBinding) : RecyclerView.ViewHolder(binding.root) {
            init {
                binding.photoRecyclerView.layoutManager =
                    LinearLayoutManager(binding.root.context, LinearLayoutManager.HORIZONTAL, false)
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemPhotoTimelineYearBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount() = rows.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val row = rows[position]
            holder.binding.yearText.text = row.year.toString()
            holder.binding.photoRecyclerView.adapter = PhotoAdapter(row.entries)
        }
    }

    private inner class PhotoAdapter(private val items: List<PhotoTimeline.Entry>) :
        RecyclerView.Adapter<PhotoAdapter.Holder>() {

        private val dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM)

        inner class Holder(val binding: ItemPhotoTimelinePhotoBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemPhotoTimelinePhotoBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount() = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val entry = items[position]
            Glide.with(holder.binding.photoImageView).load(File(entry.photoPath)).centerCrop().into(holder.binding.photoImageView)
            holder.binding.dateText.text = dateFormat.format(Date(entry.date))
            holder.binding.titleText.text = entry.title
            holder.binding.root.setOnClickListener { openPhoto(entry.photoPath) }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_KIND = "kind"
        private const val ARG_ID = "id"
        private const val ARG_NAME = "name"
        private const val STATE_MONTH = "month"
        private const val KIND_SEED = "seed"
        private const val KIND_PERENNIAL = "perennial"
        private const val KIND_PLOT = "plot"

        private fun create(kind: String, id: Int, name: String) = PhotoTimelineFragment().apply {
            arguments = bundleOf(ARG_KIND to kind, ARG_ID to id, ARG_NAME to name)
        }

        fun newInstanceForSeed(seed: Seed) =
            create(KIND_SEED, seed.id, seed.variety?.takeIf { it.isNotBlank() }?.let { "${seed.name} ($it)" } ?: seed.name)

        fun newInstanceForPerennial(perennial: Perennial) =
            create(KIND_PERENNIAL, perennial.id, perennial.variety?.takeIf { it.isNotBlank() }?.let { "${perennial.name} ($it)" } ?: perennial.name)

        fun newInstanceForPlot(plotId: Int, plotName: String) = create(KIND_PLOT, plotId, plotName)
    }
}
