package com.cloestro.kdrivegallery.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cloestro.kdrivegallery.data.auth.AuthRepository
import com.cloestro.kdrivegallery.data.model.MediaItem
import com.cloestro.kdrivegallery.data.repository.MediaRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class SearchUiState(
    val query: String = "",
    val selectedYear: Int? = null,
    val selectedMonth: Int? = null,
    val selectedType: SearchType = SearchType.All,
)

enum class SearchType(val label: String) { All("All"), Photos("Photos"), Videos("Videos") }

data class SearchResults(
    val items: List<MediaItem> = emptyList(),
    val availableYears: List<Int> = emptyList(),
    val availableMonths: List<Int> = emptyList(),
    val hint: String = "Search by filename, month, or year — for example \"August 2025\".",
)

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModel(
    repository: MediaRepository,
    authRepository: AuthRepository,
) : ViewModel() {
    val uiState = MutableStateFlow(SearchUiState())

    private val allItems: StateFlow<List<MediaItem>> = authRepository.state
        .flatMapLatest { state ->
            if (state.isSignedIn && state.driveId != 0) {
                repository.observePhotos(state.driveId, state.folderId)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val results: StateFlow<SearchResults> = combine(allItems, uiState) { items, state ->
        val years = items.map { it.takenAt.year }.distinct().sortedDescending()
        val months = if (state.selectedYear != null) {
            items.filter { it.takenAt.year == state.selectedYear }
                .map { it.takenAt.monthValue }
                .distinct()
                .sorted()
        } else {
            emptyList()
        }

        val parsed = parseDateQuery(state.query)
        val q = state.query.trim().lowercase(Locale.getDefault())
        val hasAnyFilter = q.isNotBlank() || state.selectedYear != null || state.selectedMonth != null || state.selectedType != SearchType.All

        val filtered = if (!hasAnyFilter) {
            emptyList()
        } else {
            items.filter { item ->
                val typeOk = when (state.selectedType) {
                    SearchType.All -> true
                    SearchType.Photos -> !item.isVideo
                    SearchType.Videos -> item.isVideo
                }
                if (!typeOk) return@filter false

                val yearOk = state.selectedYear?.let { item.takenAt.year == it } ?: true
                val monthOk = state.selectedMonth?.let { item.takenAt.monthValue == it } ?: true
                if (!yearOk || !monthOk) return@filter false

                if (q.isBlank()) return@filter true

                val nameMatch = item.name.lowercase(Locale.getDefault()).contains(q)
                val dateMatch = matchesDate(item, q, parsed)
                nameMatch || dateMatch
            }
        }

        val hint = when {
            !hasAnyFilter -> "Search by filename, month, or year — for example \"August 2025\"."
            filtered.isEmpty() -> "No results."
            else -> "${filtered.size} result${if (filtered.size == 1) "" else "s"}"
        }

        SearchResults(items = filtered, availableYears = years, availableMonths = months, hint = hint)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchResults())

    fun setQuery(value: String) {
        uiState.value = uiState.value.copy(query = value)
    }

    fun setYear(year: Int?) {
        val current = uiState.value
        uiState.value = current.copy(
            selectedYear = year,
            selectedMonth = if (year == null) null else current.selectedMonth,
        )
    }

    fun setMonth(month: Int?) {
        uiState.value = uiState.value.copy(selectedMonth = month)
    }

    fun setType(type: SearchType) {
        uiState.value = uiState.value.copy(selectedType = type)
    }
}

private data class ParsedDateQuery(
    val year: Int? = null,
    val month: Int? = null,
    val day: Int? = null,
)

private fun parseDateQuery(query: String): ParsedDateQuery {
    val q = query.trim().lowercase(Locale.getDefault())
    if (q.isBlank()) return ParsedDateQuery()

    val year = Regex("""\b(19\d{2}|20\d{2})\b""").find(q)?.groupValues?.get(1)?.toIntOrNull()

    val monthNames = buildMap<String, Int> {
        for (m in Month.values()) {
            put(m.getDisplayName(TextStyle.FULL, Locale.getDefault()).lowercase(Locale.getDefault()), m.value)
            put(m.getDisplayName(TextStyle.SHORT, Locale.getDefault()).lowercase(Locale.getDefault()).trimEnd('.'), m.value)
            put(m.getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase(Locale.ENGLISH), m.value)
            put(m.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).lowercase(Locale.ENGLISH).trimEnd('.'), m.value)
        }
    }
    val month = monthNames.entries.firstOrNull { (name, _) -> name.length >= 3 && q.contains(name) }?.value

    val day = Regex("""\b([1-9]|[12]\d|3[01])\b""").find(q)
        ?.groupValues?.get(1)?.toIntOrNull()
        ?.takeIf { month != null || q.matches(Regex(""".*\b\d{1,2}[ /.-]\d{1,2}[ /.-](19\d{2}|20\d{2})\b.*""")) }

    // numeric formats: 2025-08, 08/2025, 12/08/2025
    val yMonth = Regex("""\b(20\d{2}|19\d{2})[-/](0?[1-9]|1[0-2])\b""").find(q)
    if (yMonth != null) {
        return ParsedDateQuery(year = yMonth.groupValues[1].toInt(), month = yMonth.groupValues[2].toInt(), day = day)
    }
    val monthY = Regex("""\b(0?[1-9]|1[0-2])[-/](20\d{2}|19\d{2})\b""").find(q)
    if (monthY != null) {
        return ParsedDateQuery(year = monthY.groupValues[2].toInt(), month = monthY.groupValues[1].toInt(), day = day)
    }
    val dmy = Regex("""\b([0-3]?\d)[/.-]([01]?\d)[/.-](20\d{2}|19\d{2})\b""").find(q)
    if (dmy != null) {
        return ParsedDateQuery(
            year = dmy.groupValues[3].toInt(),
            month = dmy.groupValues[2].toInt(),
            day = dmy.groupValues[1].toInt(),
        )
    }

    return ParsedDateQuery(year = year, month = month, day = day)
}

private fun matchesDate(item: MediaItem, query: String, parsed: ParsedDateQuery): Boolean {
    val t = item.takenAt
    val q = query.trim().lowercase(Locale.getDefault())

    // direct textual matches like "2025", "august", "12 august"
    val yearStr = t.year.toString()
    val monthFull = t.month.getDisplayName(TextStyle.FULL, Locale.getDefault()).lowercase(Locale.getDefault())
    val monthShort = t.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()).lowercase(Locale.getDefault()).trimEnd('.')
    val monthFullEn = t.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase(Locale.ENGLISH)
    val monthShortEn = t.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).lowercase(Locale.ENGLISH).trimEnd('.')

    val monthNameMatches = q.contains(monthFull) || q.contains(monthShort) || q.contains(monthFullEn) || q.contains(monthShortEn)
    val yearMatches = q.contains(yearStr)

    if (parsed.year != null && parsed.month != null) {
        val base = t.year == parsed.year && t.monthValue == parsed.month
        return if (parsed.day != null) base && t.dayOfMonth == parsed.day else base
    }
    if (parsed.year != null && parsed.month == null) {
        // "august 2025" handled above; plain year
        if (yearMatches && !monthNameMatches) return t.year == parsed.year
        if (monthNameMatches && yearMatches) return t.year == parsed.year && (t.monthValue == parsed.month || monthNameMatches)
    }
    if (parsed.month != null && parsed.year == null) {
        return t.monthValue == parsed.month && (parsed.day == null || t.dayOfMonth == parsed.day)
    }

    // fallback: formatted date contains query
    val formatted = t.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault())).lowercase(Locale.getDefault())
    val formatted2 = t.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())).lowercase(Locale.getDefault())
    val iso = t.toLocalDate().toString()
    return formatted.contains(q) || formatted2.contains(q) || iso.contains(q) || yearStr == q
}
