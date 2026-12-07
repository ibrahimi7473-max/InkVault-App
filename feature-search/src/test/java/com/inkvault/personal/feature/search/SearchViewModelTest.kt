package com.inkvault.personal.feature.search

import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.model.SearchHistoryEntry
import com.inkvault.personal.core.common.model.SearchHit
import com.inkvault.personal.core.common.model.SearchQueryOptions
import com.inkvault.personal.core.common.model.TextSpanRange
import com.inkvault.personal.core.common.repository.SearchRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  @Before
  fun setup() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun fakeSearchRepo(): Pair<SearchRepository, MutableStateFlow<List<SearchHistoryEntry>>> {
    val historyFlow = MutableStateFlow<List<SearchHistoryEntry>>(emptyList())
    val hits =
      listOf(
        SearchHit(
          bookId = "b1",
          bookTitle = "Diwan",
          chapterId = "c1",
          chapterTitle = "Ghazal 1",
          chapterOrderIndex = 0,
          estimatedPageIndex = 2,
          scriptDirection = ScriptDirection.URDU_RTL,
          snippet = "یہ شاعری کی کتاب ہے — Shairi",
          matchRanges = listOf(TextSpanRange(3, 9)),
          matchCount = 1,
          matchedViaAlias = false,
        ),
        SearchHit(
          bookId = "b2",
          bookTitle = "Letters",
          chapterId = "c2",
          chapterTitle = "Note 2",
          chapterOrderIndex = 0,
          estimatedPageIndex = 0,
          scriptDirection = ScriptDirection.ROMAN_URDU_LTR,
          snippet = "Classical shayari reflections.",
          matchRanges = listOf(TextSpanRange(10, 17)),
          matchCount = 1,
          matchedViaAlias = true,
        ),
      )

    val repo =
      object : SearchRepository {
        override suspend fun search(options: SearchQueryOptions): List<SearchHit> {
          return hits.filter { hit ->
            val scriptOk = options.scriptFilter == null || hit.scriptDirection == options.scriptFilter
            val aliasOk = options.includeRomanAliases || !hit.matchedViaAlias
            scriptOk && aliasOk && options.query.isNotBlank()
          }
        }

        override suspend fun rebuildFtsIndex() = Unit

        override suspend fun getIndexedChapterCount(): Int = 12

        override fun observeSearchHistory(limit: Int): Flow<List<SearchHistoryEntry>> =
          historyFlow.map { it.take(limit) }

        override suspend fun recordSearchHistory(entry: SearchHistoryEntry) {
          historyFlow.value =
            listOf(entry) + historyFlow.value.filterNot { it.normalizedQuery == entry.normalizedQuery }
        }

        override suspend fun deleteSearchHistory(historyId: String) {
          historyFlow.value = historyFlow.value.filterNot { it.id == historyId }
        }

        override suspend fun clearSearchHistory() {
          historyFlow.value = emptyList()
        }
      }
    return repo to historyFlow
  }

  @Test
  fun `submitSearch records history filters by script and alias toggles and replays history`() =
    runTest {
      val (repo, _) = fakeSearchRepo()
      val vm = SearchViewModel(repo)
      val collectJob = backgroundScope.launch { vm.uiState.collect() }

      vm.setQuery("shayari")
      vm.submitSearch()
      advanceUntilIdle()

      assertTrue(vm.uiState.value.hasSearched)
      assertEquals(2, vm.uiState.value.results.size)
      assertEquals(1, vm.uiState.value.history.size)

      vm.toggleRomanAliases()
      advanceUntilIdle()
      assertFalse(vm.uiState.value.includeRomanAliases)
      assertEquals(1, vm.uiState.value.results.size)

      vm.setScriptFilter(ScriptDirection.URDU_RTL)
      advanceUntilIdle()
      assertEquals("c1", vm.uiState.value.results.single().chapterId)

      val entry = vm.uiState.value.history.first()
      vm.setScriptFilter(null)
      vm.setQuery("")
      advanceUntilIdle()
      vm.applyHistoryEntry(entry)
      advanceUntilIdle()
      assertEquals("shayari", vm.uiState.value.query)
      assertEquals(2, vm.uiState.value.results.size)

      collectJob.cancel()
    }
}
