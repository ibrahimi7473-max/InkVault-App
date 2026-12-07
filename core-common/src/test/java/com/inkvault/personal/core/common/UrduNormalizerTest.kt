package com.inkvault.personal.core.common

import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.text.UrduNormalizer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrduNormalizerTest {

  @Test
  fun `urdu normalization strips diacritics and unifies letter variants`() {
    val withDiacritics = "شاعِری اور كِتابیں — ہَم"
    val normalized = UrduNormalizer.normalizeUrdu(withDiacritics)
    assertTrue(normalized.contains("شاعری"))
    assertTrue(normalized.contains("کتابین"))
    assertTrue(normalized.contains("ہم"))
  }

  @Test
  fun `roman urdu normalization aligns common phonetic spelling variants`() {
    val variantA = UrduNormalizer.normalizeRomanUrdu("Khwab aur Shairi")
    val variantB = UrduNormalizer.normalizeRomanUrdu("Khuab aur Shayari")
    assertEquals("kvab aur sairi", variantA)
    assertTrue(variantB.contains("s"))
  }

  @Test
  fun `book domain model serializes and deserializes cleanly`() {
    val book =
      Book(
        id = "b1",
        title = "دیوانِ غالب",
        subtitle = "Personal Annotated Edition",
        author = "Mirza Ghalib",
        status = BookStatus.DRAFT,
        primaryScript = ScriptDirection.URDU_RTL,
        createdAtMillis = 1_700_000_000_000L,
        updatedAtMillis = 1_700_000_100_000L,
      )
    val encoded = Json.encodeToString(book)
    val decoded = Json.decodeFromString<Book>(encoded)
    assertEquals(book, decoded)
  }

  @Test
  fun `roman urdu alias expansion and buildSearchTokens link phonetic variants`() {
    val aliases = UrduNormalizer.expandRomanAliases("shayari")
    assertTrue(aliases.contains("shairi"))
    assertTrue(aliases.contains("shayari"))
    val khudaAliases = UrduNormalizer.expandRomanAliases("khoda")
    assertTrue(khudaAliases.contains("khuda"))

    val tokens = UrduNormalizer.buildSearchTokens("Ishq aur Shairi ki kitab")
    assertTrue(tokens.contains("ishk"))
    assertTrue(tokens.contains("shayari"))
  }

  @Test
  fun `bounded levenshtein distance and highlighted snippet extraction work on mixed script`() {
    assertEquals(0, UrduNormalizer.levenshteinDistance("ghazal", "ghazal", 2))
    assertEquals(1, UrduNormalizer.levenshteinDistance("ghazl", "ghazal", 2))
    assertEquals(3, UrduNormalizer.levenshteinDistance("abcdef", "abc", 2))

    val fuzzyHit =
      UrduNormalizer.findFuzzyMatchInTokens(
        queryTokens = listOf("mohabat"),
        candidateText = "Yahan mohabbat aur sukhan ki baat hoti hai.",
      )
    assertNotNull(fuzzyHit)

    val text = "یہ غزلِ شوق ہے جس میں شاعِری اور محبت کی بات کی گئی ہے۔"
    val extraction = UrduNormalizer.extractHighlightedSnippet(text, listOf("شاعری"))
    assertTrue(extraction.matchCount >= 1)
    assertTrue(extraction.matchRanges.isNotEmpty())
    val (s, e) = extraction.matchRanges.first()
    assertTrue(extraction.snippet.substring(s, e).contains("شاعِری"))
  }
}
