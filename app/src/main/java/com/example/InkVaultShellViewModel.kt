package com.example

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.di.InkVaultContainer
import com.inkvault.personal.core.common.model.AppLanguage
import com.inkvault.personal.core.common.model.AppThemeMode
import com.inkvault.personal.core.common.model.AuthorProfile
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookTemplate
import com.inkvault.personal.core.common.model.CaptureItem
import com.inkvault.personal.core.common.model.WritingGoalsConfig
import com.inkvault.personal.core.common.ports.CloudSyncGateway
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.CaptureRepository
import com.inkvault.personal.core.database.repository.RoomCoverDesignRepository
import com.inkvault.personal.core.database.repository.RoomTemplateRepository
import com.inkvault.personal.core.storage.AppPreferencesStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class InkVaultShellUiState(
  val themeMode: AppThemeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
  val appLanguage: AppLanguage = AppLanguage.ENGLISH,
  val books: List<Book> = emptyList(),
  val templates: List<BookTemplate> = emptyList(),
  val inboxCaptures: List<CaptureItem> = emptyList(),
  val cloudProviderLabel: String = "Offline Only",
  val authorProfile: AuthorProfile = AuthorProfile(),
  val writingGoals: WritingGoalsConfig = WritingGoalsConfig(),
) {
  val totalBooks: Int
    get() = books.size

  val totalPages: Int
    get() = books.sumOf { it.pageCountEstimate }
}

class InkVaultShellViewModel(
  private val preferencesStore: AppPreferencesStore,
  private val templateRepository: RoomTemplateRepository,
  private val coverDesignRepository: RoomCoverDesignRepository,
  private val bookRepository: BookRepository,
  captureRepository: CaptureRepository,
  private val cloudSyncGateway: CloudSyncGateway,
) : ViewModel() {

  val uiState: StateFlow<InkVaultShellUiState> =
    combine(
        preferencesStore.themeMode,
        preferencesStore.appLanguage,
        bookRepository.observeBooks(),
        templateRepository.observeTemplates(),
        captureRepository.observeCaptures(),
      ) { themeMode, language, books, templates, captures ->
        InkVaultShellUiState(
          themeMode = themeMode,
          appLanguage = language,
          books = books,
          templates = templates,
          inboxCaptures = captures,
          cloudProviderLabel = cloudSyncGateway.providerName,
        )
      }
      .combine(preferencesStore.authorProfile) { state, profile ->
        state.copy(authorProfile = profile)
      }
      .combine(preferencesStore.writingGoalsConfig) { state, goals ->
        state.copy(writingGoals = goals)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = InkVaultShellUiState(),
      )

  init {
    viewModelScope.launch {
      templateRepository.ensureBuiltInTemplatesSeeded()
      coverDesignRepository.ensureBuiltInCoverTemplatesSeeded()
    }
  }

  fun setThemeMode(mode: AppThemeMode) {
    viewModelScope.launch { preferencesStore.setThemeMode(mode) }
  }

  fun setAppLanguage(language: AppLanguage) {
    viewModelScope.launch { preferencesStore.setAppLanguage(language) }
  }

  companion object {
    fun factory(container: InkVaultContainer): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return InkVaultShellViewModel(
            preferencesStore = container.preferencesStore,
            templateRepository = container.templateRepository,
            coverDesignRepository = container.coverDesignRepository,
            bookRepository = container.bookRepository,
            captureRepository = container.captureRepository,
            cloudSyncGateway = container.cloudSyncGateway,
          )
            as T
        }
      }
  }
}
