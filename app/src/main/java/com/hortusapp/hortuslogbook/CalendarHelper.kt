package com.hortusapp.hortuslogbook

import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.isVisible
import com.hortusapp.hortuslogbook.DateUtils.toEpochMilli
import com.hortusapp.hortuslogbook.DateUtils.toLocalDate
import com.hortusapp.hortuslogbook.constants.ActivityType
import com.hortusapp.hortuslogbook.databinding.FragmentHomeBinding
import com.kizitonwose.calendar.core.CalendarDay
import com.kizitonwose.calendar.core.CalendarMonth
import com.kizitonwose.calendar.core.DayPosition
import com.kizitonwose.calendar.core.WeekDay
import com.kizitonwose.calendar.core.WeekDayPosition
import com.kizitonwose.calendar.core.daysOfWeek
import com.kizitonwose.calendar.view.MonthDayBinder
import com.kizitonwose.calendar.view.MonthHeaderFooterBinder
import com.kizitonwose.calendar.view.ViewContainer
import com.kizitonwose.calendar.view.WeekDayBinder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

object CalendarHelper {

    class DayViewContainer(view: View) : ViewContainer(view) {
        val textView: TextView = view.findViewById(R.id.calendarDayText)
        val background: View = view.findViewById(R.id.dayBackground)
        val periodHighlightLeft: View = view.findViewById(R.id.periodHighlightLeft)
        val periodHighlightRight: View = view.findViewById(R.id.periodHighlightRight)
        val activityDotsContainer: LinearLayout = view.findViewById(R.id.activityDotsContainer)
    }

    class MonthViewContainer(view: View) : ViewContainer(view) {
        val monthText: TextView = view.findViewById(R.id.headerTextView)
        val yearText: TextView = view.findViewById(R.id.yearTextView)
        val daysOfWeekContainer: LinearLayout = view.findViewById(R.id.daysOfWeekContainer)
        val todayButton: ImageButton = view.findViewById(R.id.todayButton)
        val toggleButton: ImageButton = view.findViewById(R.id.calendarViewToggle)
    }

    fun setupCalendar(
        binding: FragmentHomeBinding,
        viewModel: GardenViewModel,
        fragment: HomeFragment,
        onSurfaceColor: Int,
        onSurfaceVariantColor: Int,
        onDayClicked: (Long) -> Unit,
        onToggleClick: (() -> Unit)? = null
    ) {
        val currentMonth = YearMonth.now()
        val startMonth = currentMonth.minusYears(10)
        val endMonth = currentMonth.plusYears(10)
        val daysOfWeek = daysOfWeek(firstDayOfWeek = DayOfWeek.MONDAY)

        binding.calendarView.apply {
            setup(startMonth, endMonth, daysOfWeek.first())
            scrollToMonth(currentMonth)

            dayBinder = object : MonthDayBinder<DayViewContainer> {
                override fun create(view: View) = DayViewContainer(view)

                override fun bind(container: DayViewContainer, data: CalendarDay) {
                    container.textView.text = String.format(
                        Locale.getDefault(),
                        "%d",
                        data.date.dayOfMonth
                    )

                    if (data.position == DayPosition.MonthDate) {
                        container.textView.visibility = View.VISIBLE
                        container.textView.setTextColor(onSurfaceColor)
                        container.view.isClickable = true

                        container.background.visibility = View.GONE

                        // Surbrillance de la période sélectionnée
                        setupPeriodHighlight(container, data.date, viewModel, fragment)

                        // Indicateur d'activités planifiées
                        setupActivityChipIndicator(container, data.date, viewModel, fragment)

                        container.view.setOnClickListener {
                            val selectedTime = data.date.toEpochMilli()
                            viewModel.setSelectedDate(selectedTime)

                            // Si une période est en surbrillance, créer une activité
                            if (viewModel.highlightedPeriod.value != null) {
                                onDayClicked(selectedTime)
                            }

                            notifyCalendarChanged()
                        }

                        // Gestion de la sélection
                        when {
                            viewModel.selectedDate.value?.let { selectedDate ->
                                val selected = selectedDate.toLocalDate()
                                data.date == selected
                            } == true -> {
                                container.background.visibility = View.VISIBLE
                                val drawable = ContextCompat.getDrawable(fragment.requireContext(), R.drawable.circle_background)?.mutate()
                                DrawableCompat.setTint(drawable!!, ContextCompat.getColor(fragment.requireContext(), R.color.calendar_selected_day))
                                container.background.background = drawable
                            }
                            data.date == LocalDate.now() -> {
                                container.background.visibility = View.VISIBLE
                                val drawable = ContextCompat.getDrawable(fragment.requireContext(), R.drawable.circle_background)?.mutate()
                                DrawableCompat.setTint(drawable!!, ContextCompat.getColor(fragment.requireContext(), R.color.calendar_current_day))
                                container.background.background = drawable
                            }
                            else -> {
                                container.background.visibility = View.GONE
                            }
                        }
                    } else {
                        // Hide out-of-month days completely
                        container.textView.visibility = View.INVISIBLE
                        container.background.visibility = View.GONE
                        container.view.isClickable = false
                        clearHighlightBindings(container)
                    }
                }
            }

            // Configuration du header du mois (avec toggle)
            monthHeaderBinder = createMonthHeaderBinder(binding, onToggleClick)
        }
    }

    private fun setupPeriodHighlight(
        container: DayViewContainer,
        currentDate: LocalDate,
        viewModel: GardenViewModel,
        fragment: HomeFragment
    ) {
        container.periodHighlightLeft.isVisible = false
        container.periodHighlightRight.isVisible = false

        val highlighted = viewModel.highlightedPeriod.value ?: return
        val periodInfo = highlighted.periodInfo
        val currentMonthDay = MonthDay.from(currentDate)

        if (!GardenViewModel.isDateInPeriod(currentMonthDay, periodInfo.startMonthDay, periodInfo.endMonthDay)) {
            return
        }

        val color = ContextCompat.getColor(fragment.requireContext(), highlighted.color)
        val highlightColor = ColorUtils.setAlphaComponent(color, 70)

        val isStart = currentMonthDay == periodInfo.startMonthDay
        val isEnd = currentMonthDay == periodInfo.endMonthDay
        val isSingleDay = isStart && isEnd

        if (isSingleDay) {
            // Jour unique : afficher le fond circulaire avec la couleur de la période
            container.background.visibility = View.VISIBLE
            val drawable = ContextCompat.getDrawable(fragment.requireContext(), R.drawable.circle_background)?.mutate()
            DrawableCompat.setTint(drawable!!, highlightColor)
            container.background.background = drawable
        } else {
            // Jour de début : seulement la moitié droite
            if (!isStart) {
                container.periodHighlightLeft.isVisible = true
                container.periodHighlightLeft.setBackgroundColor(highlightColor)
            }
            // Jour de fin : seulement la moitié gauche
            if (!isEnd) {
                container.periodHighlightRight.isVisible = true
                container.periodHighlightRight.setBackgroundColor(highlightColor)
            }

            // Afficher aussi un fond circulaire pour le premier et dernier jour
            if (isStart || isEnd) {
                container.background.visibility = View.VISIBLE
                val drawable = ContextCompat.getDrawable(fragment.requireContext(), R.drawable.circle_background)?.mutate()
                DrawableCompat.setTint(drawable!!, highlightColor)
                container.background.background = drawable
            }
        }
    }

    private fun setupActivityChipIndicator(
        container: DayViewContainer,
        currentDate: LocalDate,
        viewModel: GardenViewModel,
        fragment: HomeFragment
    ) {
        container.activityDotsContainer.removeAllViews()

        val dayActivities = viewModel.activitiesByDate.value[currentDate]
        if (dayActivities != null && dayActivities.isNotEmpty()) {
            container.activityDotsContainer.isVisible = true

            // Récupérer les types d'activité uniques pour ce jour (tous les types, pas seulement PeriodType)
            val uniqueTypes = dayActivities
                .mapNotNull { activity ->
                    try { ActivityType.fromStorageKey(activity.typeKey) } catch (_: Exception) { null }
                }
                .distinct()

            val context = fragment.requireContext()
            val dotSize = (5 * context.resources.displayMetrics.density).toInt()
            val dotMargin = (1 * context.resources.displayMetrics.density).toInt()

            for (activityType in uniqueTypes) {
                val dot = View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                        setMargins(dotMargin, 0, dotMargin, 0)
                    }
                    background = ContextCompat.getDrawable(context, R.drawable.dot_activity_indicator)?.mutate()
                    DrawableCompat.setTint(background, ContextCompat.getColor(context, activityType.toColorRes()))
                }
                container.activityDotsContainer.addView(dot)
            }
        } else {
            container.activityDotsContainer.isVisible = false
        }
    }

    private fun clearHighlightBindings(container: DayViewContainer) {
        container.apply {
            periodHighlightLeft.isVisible = false
            periodHighlightRight.isVisible = false
            activityDotsContainer.removeAllViews()
            activityDotsContainer.isVisible = false
        }
    }

    fun setupWeekCalendar(
        binding: FragmentHomeBinding,
        viewModel: GardenViewModel,
        fragment: HomeFragment,
        onSurfaceColor: Int,
        onSurfaceVariantColor: Int,
        onDayClicked: (Long) -> Unit
    ) {
        val today = LocalDate.now()
        val startDate = today.minusYears(10)
        val endDate = today.plusYears(10)
        val daysOfWeek = daysOfWeek(firstDayOfWeek = DayOfWeek.MONDAY)

        // Peupler les jours de la semaine dans le header
        val daysContainer = binding.weekHeader.weekDaysOfWeekContainer
        if (daysContainer.childCount == 0) {
            val context = fragment.requireContext()
            for (day in daysOfWeek) {
                val tv = TextView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    text = day.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                    gravity = android.view.Gravity.CENTER
                    textSize = 12f
                    setTextColor(ContextCompat.getColor(context, R.color.on_surface_variant))
                }
                daysContainer.addView(tv)
            }
        }

        binding.weekCalendarView.apply {
            setup(startDate, endDate, daysOfWeek.first())
            scrollToWeek(today)

            dayBinder = object : WeekDayBinder<DayViewContainer> {
                override fun create(view: View) = DayViewContainer(view)

                override fun bind(container: DayViewContainer, data: WeekDay) {
                    container.textView.text = String.format(
                        Locale.getDefault(),
                        "%d",
                        data.date.dayOfMonth
                    )

                    if (data.position == WeekDayPosition.RangeDate) {
                        container.textView.visibility = View.VISIBLE
                        container.textView.setTextColor(onSurfaceColor)
                        container.view.isClickable = true

                        container.background.visibility = View.GONE

                        // Surbrillance de la période sélectionnée
                        setupPeriodHighlight(container, data.date, viewModel, fragment)

                        // Indicateur d'activités planifiées
                        setupActivityChipIndicator(container, data.date, viewModel, fragment)

                        container.view.setOnClickListener {
                            val selectedTime = data.date.toEpochMilli()
                            viewModel.setSelectedDate(selectedTime)

                            if (viewModel.highlightedPeriod.value != null) {
                                onDayClicked(selectedTime)
                            }

                            notifyCalendarChanged()
                        }

                        // Gestion de la sélection
                        when {
                            viewModel.selectedDate.value?.let { selectedDate ->
                                val selected = selectedDate.toLocalDate()
                                data.date == selected
                            } == true -> {
                                container.background.visibility = View.VISIBLE
                                val drawable = ContextCompat.getDrawable(fragment.requireContext(), R.drawable.circle_background)?.mutate()
                                DrawableCompat.setTint(drawable!!, ContextCompat.getColor(fragment.requireContext(), R.color.calendar_selected_day))
                                container.background.background = drawable
                            }
                            data.date == LocalDate.now() -> {
                                container.background.visibility = View.VISIBLE
                                val drawable = ContextCompat.getDrawable(fragment.requireContext(), R.drawable.circle_background)?.mutate()
                                DrawableCompat.setTint(drawable!!, ContextCompat.getColor(fragment.requireContext(), R.color.calendar_current_day))
                                container.background.background = drawable
                            }
                            else -> {
                                container.background.visibility = View.GONE
                            }
                        }
                    } else {
                        container.textView.visibility = View.INVISIBLE
                        container.background.visibility = View.GONE
                        container.view.isClickable = false
                        clearHighlightBindings(container)
                    }
                }
            }

            // Mise à jour du header semaine quand on scrolle
            weekScrollListener = { weekDays ->
                val middleDay = weekDays.days.getOrNull(3)?.date
                if (middleDay != null) {
                    val yearMonth = YearMonth.from(middleDay)
                    viewModel.setVisibleMonth(yearMonth)
                    // Réinitialiser la sélection de jour (même comportement que monthScrollListener)
                    viewModel.setSelectedDate(null)

                    binding.weekHeader.weekHeaderMonthText.text =
                        yearMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
                            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                    binding.weekHeader.weekHeaderYearText.text =
                        String.format(Locale.getDefault(), "%d", yearMonth.year)

                    // Afficher/masquer le bouton "Aujourd'hui"
                    fragment.updateTodayButtonVisibility()
                }
            }
        }
    }

    fun createMonthHeaderBinder(
        binding: FragmentHomeBinding,
        onToggleClick: (() -> Unit)? = null
    ) = object : MonthHeaderFooterBinder<MonthViewContainer> {
        override fun create(view: View) = MonthViewContainer(view)

        override fun bind(container: MonthViewContainer, data: CalendarMonth) {
            container.yearText.text = String.format(Locale.getDefault(), "%d", data.yearMonth.year)
            container.monthText.text = data.yearMonth.month.getDisplayName(
                TextStyle.FULL,
                Locale.getDefault()
            ).replaceFirstChar { it.titlecase(Locale.getDefault()) }

            // Tap sur l'année → sélecteur d'année (NumberPicker)
            container.yearText.setOnClickListener {
                val context = container.yearText.context
                val currentYear = data.yearMonth.year
                val currentMonth = data.yearMonth.month

                val picker = NumberPicker(context).apply {
                    minValue = currentYear - 10
                    maxValue = currentYear + 10
                    value = currentYear
                    wrapSelectorWheel = false
                }

                val padding = (24 * context.resources.displayMetrics.density).toInt()
                val wrapper = LinearLayout(context).apply {
                    gravity = android.view.Gravity.CENTER
                    setPadding(padding, padding, padding, 0)
                    addView(picker)
                }

                AlertDialog.Builder(context)
                    .setTitle(R.string.select_year)
                    .setView(wrapper)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        val selectedYear = picker.value
                        val targetMonth = YearMonth.of(selectedYear, currentMonth)
                        binding.calendarView.smoothScrollToMonth(targetMonth)
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }

            // Bouton "Aujourd'hui" — visible seulement si on n'est pas sur le mois courant
            val isCurrentMonth = data.yearMonth == YearMonth.now()
            container.todayButton.visibility = if (isCurrentMonth) View.GONE else View.VISIBLE
            container.todayButton.setOnClickListener {
                binding.calendarView.smoothScrollToMonth(YearMonth.now())
            }

            // Toggle semaine/mois
            container.toggleButton.setOnClickListener { onToggleClick?.invoke() }

            // Populate days of week header (only once per container)
            if (container.daysOfWeekContainer.childCount == 0) {
                val daysOfWeek = daysOfWeek(firstDayOfWeek = DayOfWeek.MONDAY)
                val context = container.daysOfWeekContainer.context
                for (day in daysOfWeek) {
                    val tv = TextView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            1f
                        )
                        text = day.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                        gravity = android.view.Gravity.CENTER
                        textSize = 12f
                        setTextColor(ContextCompat.getColor(context, R.color.on_surface_variant))
                    }
                    container.daysOfWeekContainer.addView(tv)
                }
            }
        }
    }
}
