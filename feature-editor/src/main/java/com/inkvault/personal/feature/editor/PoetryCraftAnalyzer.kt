package com.inkvault.personal.feature.editor

import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.RichDocument
import kotlin.math.roundToInt

data class PoeticLineStat(
  val lineNumber: Int,
  val text: String,
  val isUrduScript: Boolean,
  val wordCount: Int,
  val measureUnits: Int, // Syllables for English/Roman-Urdu, letter cadence for Urdu
  val endToken: String,
)

data class RhymeClusterStat(
  val ending: String,
  val lineNumbers: List<Int>,
)

data class PoetryCraftAnalysis(
  val lineStats: List<PoeticLineStat> = emptyList(),
  val stanzaCount: Int = 0,
  val averageWordsPerLine: Int = 0,
  val rhymeClusters: List<RhymeClusterStat> = emptyList(),
)

object PoetryCraftAnalyzer {
  private val WORD_REGEX = Regex("[\\p{L}\\p{N}\\u0600-\\u06FF']+")
  private val VOWEL_GROUP_REGEX = Regex("[aeiouyAEIOUY]+")

  fun analyze(document: RichDocument): PoetryCraftAnalysis {
    val lineStats = mutableListOf<PoeticLineStat>()
    var stanzas = 0
    var lineNum = 0

    for (block in document.blocks) {
      if (block.type == DocumentBlockType.PAGE_BREAK ||
        block.type == DocumentBlockType.IMAGE ||
        block.type == DocumentBlockType.HEADING
      ) {
        continue
      }
      val nonEmptyLines =
        block.text
          .replace("\r\n", "\n")
          .split('\n')
          .map { it.trim() }
          .filter { it.isNotEmpty() }

      if (nonEmptyLines.isNotEmpty()) {
        stanzas++
      }
      for (line in nonEmptyLines) {
        lineNum++
        val words = WORD_REGEX.findAll(line).map { it.value }.toList()
        val isUrdu = line.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }
        val measure =
          if (isUrdu) {
            line.count { it in '\u0621'..'\u06D3' }
          } else {
            words.sumOf { countEnglishSyllables(it) }
          }
        val tail = words.lastOrNull().orEmpty().trim('،', '۔', ',', '.', '!', '?', ';', ':')
        lineStats +=
          PoeticLineStat(
            lineNumber = lineNum,
            text = line,
            isUrduScript = isUrdu,
            wordCount = words.size,
            measureUnits = measure,
            endToken = tail,
          )
      }
    }

    val avgWords =
      if (lineStats.isEmpty()) 0
      else (lineStats.sumOf { it.wordCount }.toFloat() / lineStats.size).roundToInt()

    // Detect repeating end tokens (radif / rhyme refrain) across 2+ lines
    val endingGroups =
      lineStats
        .filter { it.endToken.isNotBlank() }
        .groupBy { it.endToken.lowercase() }
        .values
        .filter { it.size >= 2 }
        .map { items ->
          RhymeClusterStat(
            ending = items.first().endToken,
            lineNumbers = items.map { it.lineNumber },
          )
        }
        .sortedByDescending { it.lineNumbers.size }
        .take(5)

    return PoetryCraftAnalysis(
      lineStats = lineStats,
      stanzaCount = stanzas,
      averageWordsPerLine = avgWords,
      rhymeClusters = endingGroups,
    )
  }

  private fun countEnglishSyllables(word: String): Int {
    val clean = word.lowercase().filter { it in 'a'..'z' }
    if (clean.length <= 3) return if (clean.isNotEmpty()) 1 else 0
    var matches = VOWEL_GROUP_REGEX.findAll(clean).count()
    if (clean.endsWith("e") && !clean.endsWith("le") && matches > 1) {
      matches--
    }
    return matches.coerceAtLeast(1)
  }
}
