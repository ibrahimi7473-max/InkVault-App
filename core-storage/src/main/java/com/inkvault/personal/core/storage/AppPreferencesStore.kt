package com.inkvault.personal.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.inkvault.personal.core.common.model.AppLanguage
import com.inkvault.personal.core.common.model.AppThemeMode
import com.inkvault.personal.core.common.model.AuthorProfile
import com.inkvault.personal.core.common.model.AutoBackupFrequency
import com.inkvault.personal.core.common.model.BackupScheduleConfig
import com.inkvault.personal.core.common.model.BookshelfLayoutMode
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.model.VaultPreferencesSnapshot
import com.inkvault.personal.core.common.model.WritingGoalsConfig
import com.inkvault.personal.core.security.SecurityVaultCoordinator
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.inkVaultPrefsDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "inkvault_preferences")

class AppPreferencesStore(private val context: Context) {
  private object Keys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val APP_LANGUAGE = stringPreferencesKey("app_language")
    val BOOKSHELF_LAYOUT = stringPreferencesKey("bookshelf_layout")
    val AUTO_BACKUP_FREQUENCY = stringPreferencesKey("auto_backup_frequency")
    val AUTO_BACKUP_RETENTION = intPreferencesKey("auto_backup_retention")
    val LAST_BACKUP_AT_MILLIS = longPreferencesKey("last_backup_at_millis")
    val LAST_BACKUP_INCREMENTAL = booleanPreferencesKey("last_backup_incremental")
    val LAST_BACKUP_SUMMARY = stringPreferencesKey("last_backup_summary")
    val LAST_BACKUP_BASELINE_JSON = stringPreferencesKey("last_backup_baseline_json")
    val AUTHOR_NAME = stringPreferencesKey("author_name")
    val PEN_NAME = stringPreferencesKey("author_pen_name")
    val VAULT_SIGNATURE = stringPreferencesKey("author_vault_signature")
    val AUTHOR_SCRIPT = stringPreferencesKey("author_preferred_script")
    val DAILY_WORD_GOAL = intPreferencesKey("writing_daily_word_goal")
    val FOCUS_SPRINT_MINUTES = intPreferencesKey("writing_focus_sprint_minutes")
    val TODAY_DATE_ISO = stringPreferencesKey("writing_today_date_iso")
    val TODAY_WORDS_WRITTEN = intPreferencesKey("writing_today_words_written")
    val TOTAL_FOCUS_SESSIONS = intPreferencesKey("writing_total_focus_sessions")
    val TOTAL_FOCUS_MINUTES = intPreferencesKey("writing_total_focus_minutes")
  }

  val themeMode: Flow<AppThemeMode> =
    context.inkVaultPrefsDataStore.data.map { prefs ->
      val raw = prefs[Keys.THEME_MODE]
      AppThemeMode.entries.firstOrNull { it.name == raw } ?: AppThemeMode.DARK_CHARCOAL_GOLD
    }

  val appLanguage: Flow<AppLanguage> =
    context.inkVaultPrefsDataStore.data.map { prefs ->
      val raw = prefs[Keys.APP_LANGUAGE]
      AppLanguage.entries.firstOrNull { it.name == raw } ?: AppLanguage.ENGLISH
    }

  val bookshelfLayoutMode: Flow<BookshelfLayoutMode> =
    context.inkVaultPrefsDataStore.data.map { prefs ->
      val raw = prefs[Keys.BOOKSHELF_LAYOUT]
      BookshelfLayoutMode.entries.firstOrNull { it.name == raw }
        ?: BookshelfLayoutMode.TWO_COLUMN_GRID
    }

  val autoBackupFrequency: Flow<AutoBackupFrequency> =
    context.inkVaultPrefsDataStore.data.map { prefs ->
      val raw = prefs[Keys.AUTO_BACKUP_FREQUENCY]
      AutoBackupFrequency.entries.firstOrNull { it.name == raw } ?: AutoBackupFrequency.OFF
    }

  val autoBackupRetentionCount: Flow<Int> =
    context.inkVaultPrefsDataStore.data.map { prefs ->
      (prefs[Keys.AUTO_BACKUP_RETENTION] ?: 5).coerceIn(1, 30)
    }

  val backupScheduleState: Flow<BackupScheduleConfig> =
    context.inkVaultPrefsDataStore.data.map { prefs ->
      val freq =
        AutoBackupFrequency.entries.firstOrNull { it.name == prefs[Keys.AUTO_BACKUP_FREQUENCY] }
          ?: AutoBackupFrequency.OFF
      BackupScheduleConfig(
        frequency = freq,
        retentionCount = (prefs[Keys.AUTO_BACKUP_RETENTION] ?: 5).coerceIn(1, 30),
        hasAutoBackupPassphrase = false,
        lastBackupAtMillis = prefs[Keys.LAST_BACKUP_AT_MILLIS] ?: 0L,
        lastBackupWasIncremental = prefs[Keys.LAST_BACKUP_INCREMENTAL] ?: false,
        lastBackupSummary = prefs[Keys.LAST_BACKUP_SUMMARY].orEmpty(),
      )
    }

  val authorProfile: Flow<AuthorProfile> =
    context.inkVaultPrefsDataStore.data.map { prefs ->
      val script =
        ScriptDirection.entries.firstOrNull { it.name == prefs[Keys.AUTHOR_SCRIPT] }
          ?: ScriptDirection.MIXED
      AuthorProfile(
        authorName = prefs[Keys.AUTHOR_NAME].orEmpty(),
        penName = prefs[Keys.PEN_NAME].orEmpty(),
        vaultSignature = prefs[Keys.VAULT_SIGNATURE] ?: "InkVault Personal Edition",
        preferredScript = script,
      )
    }

  val writingGoalsConfig: Flow<WritingGoalsConfig> =
    context.inkVaultPrefsDataStore.data.map { prefs ->
      val today = LocalDate.now().toString()
      val storedDate = prefs[Keys.TODAY_DATE_ISO].orEmpty()
      val todayWords = if (storedDate == today) (prefs[Keys.TODAY_WORDS_WRITTEN] ?: 0).coerceAtLeast(0) else 0
      WritingGoalsConfig(
        dailyWordGoal = (prefs[Keys.DAILY_WORD_GOAL] ?: 500).coerceIn(50, 20_000),
        focusSprintMinutes = (prefs[Keys.FOCUS_SPRINT_MINUTES] ?: 25).coerceIn(5, 120),
        todayDateIso = today,
        todayWordsWritten = todayWords,
        totalFocusSessionsCompleted = (prefs[Keys.TOTAL_FOCUS_SESSIONS] ?: 0).coerceAtLeast(0),
        totalFocusMinutes = (prefs[Keys.TOTAL_FOCUS_MINUTES] ?: 0).coerceAtLeast(0),
      )
    }

  suspend fun setThemeMode(mode: AppThemeMode) {
    context.inkVaultPrefsDataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
  }

  suspend fun setAppLanguage(language: AppLanguage) {
    context.inkVaultPrefsDataStore.edit { prefs -> prefs[Keys.APP_LANGUAGE] = language.name }
  }

  suspend fun setBookshelfLayoutMode(mode: BookshelfLayoutMode) {
    context.inkVaultPrefsDataStore.edit { prefs -> prefs[Keys.BOOKSHELF_LAYOUT] = mode.name }
  }

  suspend fun setAutoBackupFrequency(frequency: AutoBackupFrequency) {
    context.inkVaultPrefsDataStore.edit { prefs -> prefs[Keys.AUTO_BACKUP_FREQUENCY] = frequency.name }
  }

  suspend fun setAutoBackupRetentionCount(count: Int) {
    context.inkVaultPrefsDataStore.edit { prefs ->
      prefs[Keys.AUTO_BACKUP_RETENTION] = count.coerceIn(1, 30)
    }
  }

  suspend fun exportPreferencesSnapshot(): VaultPreferencesSnapshot {
    val prefs = context.inkVaultPrefsDataStore.data.first()
    val theme =
      AppThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] }
        ?: AppThemeMode.DARK_CHARCOAL_GOLD
    val lang =
      AppLanguage.entries.firstOrNull { it.name == prefs[Keys.APP_LANGUAGE] }
        ?: AppLanguage.ENGLISH
    val layout =
      BookshelfLayoutMode.entries.firstOrNull { it.name == prefs[Keys.BOOKSHELF_LAYOUT] }
        ?: BookshelfLayoutMode.TWO_COLUMN_GRID
    return VaultPreferencesSnapshot(
      themeMode = theme,
      appLanguage = lang,
      bookshelfLayoutMode = layout,
    )
  }

  suspend fun applyPreferencesSnapshot(snapshot: VaultPreferencesSnapshot) {
    context.inkVaultPrefsDataStore.edit { prefs ->
      prefs[Keys.THEME_MODE] = snapshot.themeMode.name
      prefs[Keys.APP_LANGUAGE] = snapshot.appLanguage.name
      prefs[Keys.BOOKSHELF_LAYOUT] = snapshot.bookshelfLayoutMode.name
    }
  }

  suspend fun getLastBackupBaselineJson(): String? =
    context.inkVaultPrefsDataStore.data.first()[Keys.LAST_BACKUP_BASELINE_JSON]

  suspend fun saveLastBackupRecord(
    timestampMillis: Long,
    isIncremental: Boolean,
    summary: String,
    baselineJson: String?,
  ) {
    context.inkVaultPrefsDataStore.edit { prefs ->
      prefs[Keys.LAST_BACKUP_AT_MILLIS] = timestampMillis
      prefs[Keys.LAST_BACKUP_INCREMENTAL] = isIncremental
      prefs[Keys.LAST_BACKUP_SUMMARY] = summary
      if (baselineJson != null) {
        prefs[Keys.LAST_BACKUP_BASELINE_JSON] = baselineJson
      }
    }
  }

  suspend fun saveAuthorProfile(profile: AuthorProfile) {
    context.inkVaultPrefsDataStore.edit { prefs ->
      prefs[Keys.AUTHOR_NAME] = profile.authorName.trim()
      prefs[Keys.PEN_NAME] = profile.penName.trim()
      prefs[Keys.VAULT_SIGNATURE] = profile.vaultSignature.trim().ifBlank { "InkVault Personal Edition" }
      prefs[Keys.AUTHOR_SCRIPT] = profile.preferredScript.name
    }
  }

  suspend fun updateDailyWordGoal(goalWords: Int) {
    context.inkVaultPrefsDataStore.edit { prefs ->
      prefs[Keys.DAILY_WORD_GOAL] = goalWords.coerceIn(50, 20_000)
    }
  }

  suspend fun updateFocusSprintMinutes(minutes: Int) {
    context.inkVaultPrefsDataStore.edit { prefs ->
      prefs[Keys.FOCUS_SPRINT_MINUTES] = minutes.coerceIn(5, 120)
    }
  }

  suspend fun recordWordsWrittenToday(addedWords: Int) {
    if (addedWords <= 0) return
    val today = LocalDate.now().toString()
    context.inkVaultPrefsDataStore.edit { prefs ->
      val currentCount =
        if (prefs[Keys.TODAY_DATE_ISO] == today) prefs[Keys.TODAY_WORDS_WRITTEN] ?: 0 else 0
      prefs[Keys.TODAY_DATE_ISO] = today
      prefs[Keys.TODAY_WORDS_WRITTEN] = (currentCount + addedWords).coerceAtLeast(0)
    }
  }

  suspend fun recordCompletedFocusSprint(durationMinutes: Int) {
    val cleanMinutes = durationMinutes.coerceAtLeast(1)
    context.inkVaultPrefsDataStore.edit { prefs ->
      prefs[Keys.TOTAL_FOCUS_SESSIONS] = (prefs[Keys.TOTAL_FOCUS_SESSIONS] ?: 0) + 1
      prefs[Keys.TOTAL_FOCUS_MINUTES] = (prefs[Keys.TOTAL_FOCUS_MINUTES] ?: 0) + cleanMinutes
    }
  }
}

class PrivateStorageManager(private val securityVault: SecurityVaultCoordinator) {
  fun fileCrypto(): com.inkvault.personal.core.common.ports.VaultFileCryptoPort =
    securityVault.fileCrypto

  fun attachmentsDirectory(): File = ensureSubDir("attachments")

  fun audioDirectory(): File = ensureSubDir("audio")

  fun fontsDirectory(): File = ensureSubDir("fonts")

  fun coversDirectory(): File = ensureSubDir("covers")

  fun exportsDirectory(): File = ensureSubDir("exports")

  fun backupsDirectory(): File = ensureSubDir("backups")

  fun safetyBackupsDirectory(): File = ensureSubDir("backups_safety")

  fun tempDirectory(): File = ensureSubDir("temp")

  suspend fun secureWipeTempDirectory() {
    securityVault.fileCrypto.secureWipeDirectoryContents(tempDirectory())
  }

  private fun ensureSubDir(name: String): File {
    val dir = File(securityVault.privateVaultRoot(), name)
    if (!dir.exists()) {
      dir.mkdirs()
    }
    return dir
  }
}
