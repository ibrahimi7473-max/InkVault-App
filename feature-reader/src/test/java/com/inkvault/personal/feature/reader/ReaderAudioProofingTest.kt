package com.inkvault.personal.feature.reader

import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.pagination.PaginatedBlockSlice
import com.inkvault.personal.core.common.pagination.PaginatedPage
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderAudioProofingTest {

  @Test
  fun `extractPageSpeechText joins readable slices and ignores blank slices`() {
    val page =
      PaginatedPage(
        pageIndex = 0,
        pageNumber = 1,
        chapterId = "ch-1",
        chapterTitle = "Opening",
        slices =
          listOf(
            PaginatedBlockSlice(
              chapterId = "ch-1",
              blockId = "b1",
              blockType = DocumentBlockType.HEADING,
              text = "  Chapter One  ",
            ),
            PaginatedBlockSlice(
              chapterId = "ch-1",
              blockId = "b2",
              blockType = DocumentBlockType.PAGE_BREAK,
              text = "   ",
            ),
            PaginatedBlockSlice(
              chapterId = "ch-1",
              blockId = "b3",
              blockType = DocumentBlockType.PARAGRAPH,
              text = "Stars whisper across the night.",
            ),
          ),
      )

    assertEquals(
      "Chapter One\nStars whisper across the night.",
      ReaderAudioScriptUtils.extractPageSpeechText(page),
    )
    assertEquals("", ReaderAudioScriptUtils.extractPageSpeechText(null))
  }

  @Test
  fun `detectSpeechLocaleTag and resolveLocale handle Urdu English and explicit overrides`() {
    val urduText = "ستاروں سے آگے جہاں اور بھی ہیں"
    val englishText = "Beyond the stars lie undiscovered worlds"

    assertEquals("ur-PK", ReaderAudioScriptUtils.detectSpeechLocaleTag(urduText))
    assertEquals("en-US", ReaderAudioScriptUtils.detectSpeechLocaleTag(englishText))

    assertEquals(
      "ur",
      ReaderAudioScriptUtils.resolveLocale(urduText, AudioLanguagePreference.AUTO_DETECT).language,
    )
    assertEquals(
      Locale.US,
      ReaderAudioScriptUtils.resolveLocale(urduText, AudioLanguagePreference.ENGLISH),
    )
    assertEquals(
      "ur",
      ReaderAudioScriptUtils.resolveLocale(englishText, AudioLanguagePreference.URDU).language,
    )
  }
}
