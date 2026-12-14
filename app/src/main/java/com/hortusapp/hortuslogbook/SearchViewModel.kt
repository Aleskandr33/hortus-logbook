package com.hortusapp.hortuslogbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

enum class SearchResultType { SEED, PERENNIAL, ACTIVITY, TODO_ACTIVITY, NOTE }

data class SearchResultItem(
    val id: Int,
    val title: String,
    val subtitle: String?,
    val type: SearchResultType
)

data class SearchResultSection(
    val type: SearchResultType,
    val results: List<SearchResultItem>,
    val totalCount: Int
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val seedDao: SeedDao,
    private val perennialDao: PerennialDao,
    private val gardenActivityDao: GardenActivityDao,
    private val noteDao: NoteDao
) : ViewModel() {

    private val _query = MutableStateFlow("")

    val searchResults: StateFlow<List<SearchResultSection>> = _query
        .debounce(300)
        .flatMapLatest { query ->
            if (query.isBlank()) {
                flowOf(emptyList())
            } else {
                combine(
                    seedDao.getAllSeeds(),
                    perennialDao.getAllPerennials(),
                    gardenActivityDao.getAllActivities(),
                    noteDao.getAllNotes()
                ) { seeds, perennials, activities, notes ->
                    val sections = mutableListOf<SearchResultSection>()

                    val matchingSeeds = seeds.filter { seed ->
                        seed.name.contains(query, ignoreCase = true) ||
                                seed.variety?.contains(query, ignoreCase = true) == true ||
                                seed.notes?.contains(query, ignoreCase = true) == true
                    }.map { seed ->
                        SearchResultItem(
                            id = seed.id,
                            title = seed.name,
                            subtitle = seed.variety,
                            type = SearchResultType.SEED
                        )
                    }
                    if (matchingSeeds.isNotEmpty()) {
                        sections.add(
                            SearchResultSection(
                                type = SearchResultType.SEED,
                                results = matchingSeeds.take(5),
                                totalCount = matchingSeeds.size
                            )
                        )
                    }

                    val matchingPerennials = perennials.filter { p ->
                        p.name.contains(query, ignoreCase = true) ||
                                p.variety?.contains(query, ignoreCase = true) == true ||
                                p.notes?.contains(query, ignoreCase = true) == true
                    }.map { p ->
                        SearchResultItem(
                            id = p.id,
                            title = p.name,
                            subtitle = p.variety,
                            type = SearchResultType.PERENNIAL
                        )
                    }
                    if (matchingPerennials.isNotEmpty()) {
                        sections.add(
                            SearchResultSection(
                                type = SearchResultType.PERENNIAL,
                                results = matchingPerennials.take(5),
                                totalCount = matchingPerennials.size
                            )
                        )
                    }

                    val now = System.currentTimeMillis()
                    val matchingPastActivities = activities.filter { a ->
                        a.description.contains(query, ignoreCase = true) && a.date <= now
                    }.map { a ->
                        SearchResultItem(
                            id = a.id.toInt(),
                            title = a.description,
                            subtitle = null,
                            type = SearchResultType.ACTIVITY
                        )
                    }
                    if (matchingPastActivities.isNotEmpty()) {
                        sections.add(
                            SearchResultSection(
                                type = SearchResultType.ACTIVITY,
                                results = matchingPastActivities.take(5),
                                totalCount = matchingPastActivities.size
                            )
                        )
                    }

                    val matchingTodoActivities = activities.filter { a ->
                        a.description.contains(query, ignoreCase = true) && a.date > now
                    }.map { a ->
                        SearchResultItem(
                            id = a.id.toInt(),
                            title = a.description,
                            subtitle = null,
                            type = SearchResultType.TODO_ACTIVITY
                        )
                    }
                    if (matchingTodoActivities.isNotEmpty()) {
                        sections.add(
                            SearchResultSection(
                                type = SearchResultType.TODO_ACTIVITY,
                                results = matchingTodoActivities.take(5),
                                totalCount = matchingTodoActivities.size
                            )
                        )
                    }

                    val matchingNotes = notes.filter { n ->
                        n.title.contains(query, ignoreCase = true) ||
                                n.content.contains(query, ignoreCase = true)
                    }.map { n ->
                        SearchResultItem(
                            id = n.id,
                            title = n.title,
                            subtitle = n.content.take(80),
                            type = SearchResultType.NOTE
                        )
                    }
                    if (matchingNotes.isNotEmpty()) {
                        sections.add(
                            SearchResultSection(
                                type = SearchResultType.NOTE,
                                results = matchingNotes.take(5),
                                totalCount = matchingNotes.size
                            )
                        )
                    }

                    sections.toList()
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    fun setQuery(query: String) {
        _query.value = query
    }
}
