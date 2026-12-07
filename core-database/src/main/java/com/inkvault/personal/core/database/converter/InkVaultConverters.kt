package com.inkvault.personal.core.database.converter

import androidx.room.TypeConverter
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.BookTemplateKind
import com.inkvault.personal.core.common.model.CaptureKind
import com.inkvault.personal.core.common.model.ReaderThemeChoice
import com.inkvault.personal.core.common.model.ReadingModeLayout
import com.inkvault.personal.core.common.model.ScriptDirection

class InkVaultConverters {
  @TypeConverter fun fromBookStatus(status: BookStatus): String = status.name

  @TypeConverter
  fun toBookStatus(raw: String): BookStatus =
    BookStatus.entries.firstOrNull { it.name == raw } ?: BookStatus.DRAFT

  @TypeConverter fun fromScriptDirection(direction: ScriptDirection): String = direction.name

  @TypeConverter
  fun toScriptDirection(raw: String): ScriptDirection =
    ScriptDirection.entries.firstOrNull { it.name == raw } ?: ScriptDirection.MIXED

  @TypeConverter fun fromTemplateKind(kind: BookTemplateKind): String = kind.name

  @TypeConverter
  fun toTemplateKind(raw: String): BookTemplateKind =
    BookTemplateKind.entries.firstOrNull { it.name == raw } ?: BookTemplateKind.CUSTOM

  @TypeConverter fun fromReadingMode(mode: ReadingModeLayout): String = mode.name

  @TypeConverter
  fun toReadingMode(raw: String): ReadingModeLayout =
    ReadingModeLayout.entries.firstOrNull { it.name == raw }
      ?: ReadingModeLayout.HORIZONTAL_PAGE_TURN

  @TypeConverter fun fromReaderTheme(theme: ReaderThemeChoice): String = theme.name

  @TypeConverter
  fun toReaderTheme(raw: String): ReaderThemeChoice =
    ReaderThemeChoice.entries.firstOrNull { it.name == raw } ?: ReaderThemeChoice.SEPIA

  @TypeConverter fun fromCaptureKind(kind: CaptureKind): String = kind.name

  @TypeConverter
  fun toCaptureKind(raw: String): CaptureKind =
    CaptureKind.entries.firstOrNull { it.name == raw } ?: CaptureKind.TEXT
}
