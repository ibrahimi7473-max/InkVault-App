package com.inkvault.personal.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.model.SearchHistoryEntry
import com.inkvault.personal.core.common.model.SearchHit
import com.inkvault.personal.core.common.model.SearchQueryOptions
import com.inkvault.personal.core.common.repository.SearchRepository
import com.inkvault.personal.core.common.text.UrduNormalizer
import java.util.UUID
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SearchUiState(
  val query: String = "",
  val includeRomanAliases: Boolean = true,
  val includeFuzzyFallback: Boolean = false,
  val scriptFilter: ScriptDirection? = null,
  val results: List<SearchHit> = emptyList(),
  val history: List<SearchHistoryEntry> = emptyList(),
  val indexedChapters: Int = 0,
  val lastQueryMs: Long = 0L,
  val isSearching: Boolean = false,
  val hasSearched: Boolean = false,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(
  private val searchRepository: SearchRepository,
) : ViewModel() {

  private val queryFlow = MutableStateFlow("")
  private val aliasFlow = MutableStateFlow(true)
  private val fuzzyFlow = MutableStateFlow(false)
  private val scriptFlow = MutableStateFlow<ScriptDirection?>(null)
  private val resultsFlow = MutableStateFlow<List<SearchHit>>(emptyList())
  private val indexedCountFlow = MutableStateFlow(0)
  private val latencyMsFlow = MutableStateFlow(0L)
  private val searchingFlow = MutableStateFlow(false)
  private val hasSearchedFlow = MutableStateFlow(false)

  private val controlsFlow =
    combine(queryFlow, aliasFlow, fuzzyFlow, scriptFlow) { q, a, f, s ->
      SearchControls(q, a, f, s)
    }

  private val statusFlow =
    combine(resultsFlow, indexedCountFlow, latencyMsFlow, searchingFlow, hasSearchedFlow) {
      results,
      indexed,
      latency,
      searching,
      hasSearched ->
      SearchExecutionStatus(results, indexed, latency, searching, hasSearched)
    }

  val uiState: StateFlow<SearchUiState> =
    combine(controlsFlow, searchRepository.observeSearchHistory(limit = 12), statusFlow) {
        controls,
        history,
        exec ->
        SearchUiState(
          query = controls.query,
          includeRomanAliases = controls.includeRomanAliases,
          includeFuzzyFallback = controls.includeFuzzyFallback,
          scriptFilter = controls.scriptFilter,
          results = exec.results,
          history = history,
          indexedChapters = exec.indexedChapters,
          lastQueryMs = exec.lastQueryMs,
          isSearching = exec.isSearching,
          hasSearched = exec.hasSearched,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState(),
      )

  init {
    refreshIndexStats()
    controlsFlow
      .debounce(80L)
      .onEach { controls -> executeSearch(controls, recordHistory = false) }
      .launchIn(viewModelScope)
  }

  fun refreshIndexStats() {
    viewModelScope.launch {
      indexedCountFlow.value = searchRepository.getIndexedChapterCount()
    }
  }

  fun setQuery(query: String) {
    queryFlow.value = query
  }

  fun toggleRomanAliases() {
    aliasFlow.value = !aliasFlow.value
  }

  fun toggleFuzzyFallback() {
    fuzzyFlow.value = !fuzzyFlow.value
  }

  fun setScriptFilter(script: ScriptDirection?) {
    scriptFlow.value = script
  }

  fun submitSearch() {
    viewModelScope.launch {
      executeSearch(
        SearchControls(
          query = queryFlow.value,
          includeRomanAliases = aliasFlow.value,
          includeFuzzyFallback = fuzzyFlow.value,
          scriptFilter = scriptFlow.value,
        ),
        recordHistory = true,
      )
    }
  }

  fun applyHistoryEntry(entry: SearchHistoryEntry) {
    queryFlow.value = entry.query
    aliasFlow.value = entry.includeAliases
    fuzzyFlow.value = entry.includeFuzzy
    viewModelScope.launch {
      executeSearch(
        SearchControls(
          query = entry.query,
          includeRomanAliases = entry.includeAliases,
          includeFuzzyFallback = entry.includeFuzzy,
          scriptFilter = scriptFlow.value,
        ),
        recordHistory = true,
      )
    }
  }

  fun deleteHistoryEntry(historyId: String) {
    viewModelScope.launch { searchRepository.deleteSearchHistory(historyId) }
  }

  fun clearHistory() {
    viewModelScope.launch { searchRepository.clearSearchHistory() }
  }

  fun rebuildIndex() {
    viewModelScope.launch {
      searchingFlow.value = true
      searchRepository.rebuildFtsIndex()
      indexedCountFlow.value = searchRepository.getIndexedChapterCount()
      executeSearch(
        SearchControls(
          query = queryFlow.value,
          includeRomanAliases = aliasFlow.value,
          includeFuzzyFallback = fuzzyFlow.value,
          scriptFilter = scriptFlow.value,
        ),
        recordHistory = false,
      )
      searchingFlow.value = false
    }
  }

  private suspend fun executeSearch(controls: SearchControls, recordHistory: Boolean) {
    val cleanQuery = controls.query.trim()
    if (cleanQuery.isEmpty()) {
      resultsFlow.value = emptyList()
      latencyMsFlow.value = 0L
      hasSearchedFlow.value = false
      searchingFlow.value = false
      return
    }
    searchingFlow.value = true
    var hits: List<SearchHit> = emptyList()
    val elapsed = measureTimeMillis {
      hits =
        searchRepository.search(
          SearchQueryOptions(
            query = cleanQuery,
            includeRomanAliases = controls.includeRomanAliases,
            includeFuzzyFallback = controls.includeFuzzyFallback,
            scriptFilter = controls.scriptFilter,
          )
        )
    }
    resultsFlow.value = hits
    latencyMsFlow.value = elapsed
    hasSearchedFlow.value = true
    searchingFlow.value = false
    indexedCountFlow.value = searchRepository.getIndexedChapterCount()

    if (recordHistory) {
      val norm = UrduNormalizer.normalizeRomanUrdu(UrduNormalizer.normalizeUrdu(cleanQuery))
      searchRepository.recordSearchHistory(
        SearchHistoryEntry(
          id = UUID.randomUUID().toString(),
          query = cleanQuery,
          normalizedQuery = norm.ifBlank { cleanQuery.lowercase() },
          resultCount = hits.size,
          includeAliases = controls.includeRomanAliases,
          includeFuzzy = controls.includeFuzzyFallback,
          searchedAtMillis = System.currentTimeMillis(),
        )
      )
    }
  }

  private data class SearchControls(
    val query: String,
    val includeRomanAliases: Boolean,
    val includeFuzzyFallback: Boolean,
    val scriptFilter: ScriptDirection?,
  )

  private data class SearchExecutionStatus(
    val results: List<SearchHit>,
    val indexedChapters: Int,
    val lastQueryMs: Long,
    val isSearching: Boolean,
    val hasSearched: Boolean,
  )

  companion object {
    fun factory(searchRepository: SearchRepository): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return SearchViewModel(searchRepository = searchRepository) as T
        }
      }
  }
}
