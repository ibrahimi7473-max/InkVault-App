package com.inkvault.personal.core.common.text

import kotlin.math.abs
import kotlin.math.min

/**
 * Normalizes Urdu, Arabic-script, and Roman-Urdu text for deterministic FTS5 indexing and search.
 * Strips diacritics (harakat), unifies Urdu/Arabic letter variants (Keheh/Kaf, Farsi Yeh/Alef
 * Maksura/Yeh, Heh Goal/Teh Marbuta, Alef Madda/Hamza forms), maps curated Roman-Urdu phonetic
 * aliases, and provides bounded Levenshtein fuzzy matching + snippet extraction.
 */
object UrduNormalizer {

  private val DIACRITICS_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
  private val MULTI_SPACE_REGEX = Regex("\\s+")
  private val WORD_SPLIT_REGEX = Regex("[\\s,.;:!?()\\[\\]{}\"'«»—\\-_/]+")

  private val ROMAN_URDU_ALIAS_GROUPS: List<List<String>> =
    listOf(
      listOf("khuda", "khoda", "kuda"),
      listOf("ishq", "ishk", "eshq"),
      listOf("shairi", "shayari", "shaeri", "shayri", "shayeri"),
      listOf("khwab", "khuab", "khwaab", "khaab"),
      listOf("mohabbat", "muhabbat", "mahabbat", "mohabat"),
      listOf("ghazal", "gazal", "ghazl"),
      listOf("zindagi", "zindgi", "zindagee"),
      listOf("subah", "subha", "subh"),
      listOf("yaad", "yad"),
      listOf("dunya", "duniya"),
      listOf("waqt", "wakt"),
      listOf("kitab", "kitaab", "kitaabain", "kitaben"),
      listOf("ashaar", "ashar", "shaar"),
      listOf("nazm", "nazam"),
      listOf("sukhan", "sukhun"),
      listOf("diwan", "deewan"),
      listOf("kulliyat", "kuliyat", "kulliyaat"),
      listOf("firaq", "firaaq", "firak"),
      listOf("visal", "wisaal", "visaal", "wisal"),
      listOf("jaan", "jan"),
      listOf("shaam", "sham"),
      listOf("raat", "rat"),
      listOf("aankh", "ankh", "aankhain", "ankhen"),
      listOf("dost", "doost"),
      listOf("safar", "safer"),
      listOf("tanhai", "tanhaai", "tanhaee"),
      listOf("umeed", "ummid", "umeid"),
      listOf("qismat", "kismat", "qismat"),
      listOf("dua", "duaa"),
      listOf("sabr", "sabar"),
    )

  private val ALIAS_LOOKUP: Map<String, Set<String>> = buildMap {
    for (group in ROMAN_URDU_ALIAS_GROUPS) {
      val expanded = linkedSetOf<String>()
      for (term in group) {
        expanded += term
        expanded += normalizeRomanUrdu(term)
      }
      for (item in expanded) {
        val current = getOrPut(item) { linkedSetOf() }
        (current as MutableSet<String>).addAll(expanded)
      }
    }
  }

  data class QueryExpansion(
    val rawTerms: List<String>,
    val primaryNormalizedTerms: List<String>,
    val aliasExpandedTerms: List<String>,
  )

  data class SnippetExtraction(
    val snippet: String,
    val matchRanges: List<Pair<Int, Int>>,
    val matchCount: Int,
  )

  fun normalizeUrdu(input: String): String {
    if (input.isBlank()) return ""
    val withoutDiacritics = DIACRITICS_REGEX.replace(input, "")
    val sb = StringBuilder(withoutDiacritics.length)
    for (ch in withoutDiacritics) {
      val mapped =
        when (ch) {
          '\u0622', '\u0623', '\u0625', '\u0671' -> '\u0627' // Alef variants -> ا
          '\u0643', '\u06AC', '\u06AD', '\u06AE' -> '\u06A9' // Kaf -> ک
          '\u064A', '\u0649', '\u06D2', '\u06D3' -> '\u06CC' // Yeh / Bari Ye -> ی
          '\u0629', '\u06C0', '\u06C2', '\u06BE', '\u0647' -> '\u06C1' // Heh variants -> ہ
          '\u0624' -> '\u0648' // Waw with Hamza -> و
          '\u0626' -> '\u06CC' // Yeh with Hamza -> ی
          '\u06BA' -> '\u0646' // Noon Ghunna -> ن
          else -> ch
        }
      sb.append(mapped)
    }
    return MULTI_SPACE_REGEX.replace(sb.toString().trim(), " ")
  }

  fun normalizeRomanUrdu(input: String): String {
    if (input.isBlank()) return ""
    return input
      .lowercase()
      .replace("aa", "a")
      .replace("ee", "i")
      .replace("oo", "u")
      .replace("kh", "k")
      .replace("gh", "g")
      .replace("sh", "s")
      .replace("zh", "z")
      .replace("q", "k")
      .replace("w", "v")
      .replace(MULTI_SPACE_REGEX, " ")
      .trim()
  }

  fun buildSearchTokens(rawText: String): String {
    if (rawText.isBlank()) return ""
    val urduNorm = normalizeUrdu(rawText)
    val romanNorm = normalizeRomanUrdu(urduNorm)
    val tokens = LinkedHashSet<String>()
    for (word in urduNorm.split(WORD_SPLIT_REGEX)) {
      if (word.isNotBlank()) tokens += word
    }
    for (word in romanNorm.split(WORD_SPLIT_REGEX)) {
      if (word.isNotBlank()) tokens += word
    }
    // Include canonical alias anchors for Roman-Urdu literary tokens found in the document
    for (word in romanNorm.split(WORD_SPLIT_REGEX)) {
      val aliases = ALIAS_LOOKUP[word]
      if (aliases != null) {
        tokens.addAll(aliases)
      }
    }
    return tokens.joinToString(" ")
  }

  fun expandRomanAliases(token: String): Set<String> {
    val clean = token.trim().lowercase()
    if (clean.isEmpty()) return emptySet()
    val norm = normalizeRomanUrdu(clean)
    return buildSet {
      add(clean)
      if (norm.isNotBlank()) add(norm)
      ALIAS_LOOKUP[clean]?.let(::addAll)
      ALIAS_LOOKUP[norm]?.let(::addAll)
    }
  }

  fun expandQueryTerms(rawQuery: String, includeRomanAliases: Boolean): QueryExpansion {
    val rawTokens =
      rawQuery.trim().split(WORD_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
    val primary = linkedSetOf<String>()
    val aliasSet = linkedSetOf<String>()
    for (token in rawTokens) {
      val urduNorm = normalizeUrdu(token)
      val romanNorm = normalizeRomanUrdu(urduNorm)
      if (urduNorm.isNotBlank()) primary += urduNorm
      if (romanNorm.isNotBlank()) primary += romanNorm
      if (includeRomanAliases) {
        aliasSet.addAll(expandRomanAliases(token))
        aliasSet.addAll(expandRomanAliases(urduNorm))
      }
    }
    return QueryExpansion(
      rawTerms = rawTokens,
      primaryNormalizedTerms = primary.toList(),
      aliasExpandedTerms = (primary + aliasSet).toList(),
    )
  }

  /**
   * Computes bounded Levenshtein edit distance with an early cutoff so candidate-token fuzzy
   * search stays sub-millisecond across large manuscripts. Returns `maxDistance + 1` when exceeded.
   */
  fun levenshteinDistance(source: String, target: String, maxDistance: Int = 2): Int {
    if (source == target) return 0
    val sLen = source.length
    val tLen = target.length
    if (abs(sLen - tLen) > maxDistance) return maxDistance + 1
    if (sLen == 0) return tLen.coerceAtMost(maxDistance + 1)
    if (tLen == 0) return sLen.coerceAtMost(maxDistance + 1)

    var prev = IntArray(tLen + 1) { it }
    var curr = IntArray(tLen + 1)

    for (i in 1..sLen) {
      curr[0] = i
      var rowMin = curr[0]
      val sChar = source[i - 1]
      for (j in 1..tLen) {
        val cost = if (sChar == target[j - 1]) 0 else 1
        val del = prev[j] + 1
        val ins = curr[j - 1] + 1
        val sub = prev[j - 1] + cost
        val best = min(min(del, ins), sub)
        curr[j] = best
        if (best < rowMin) rowMin = best
      }
      if (rowMin > maxDistance) return maxDistance + 1
      val tmp = prev
      prev = curr
      curr = tmp
    }
    return prev[tLen]
  }

  fun findFuzzyMatchInTokens(
    queryTokens: List<String>,
    candidateText: String,
    maxDistance: Int = 2,
  ): String? {
    if (queryTokens.isEmpty() || candidateText.isBlank()) return null
    val normalizedWords =
      candidateText.split(WORD_SPLIT_REGEX).map { normalizeRomanUrdu(normalizeUrdu(it)) }.filter {
        it.length >= 3
      }
    for (q in queryTokens) {
      val cleanQ = normalizeRomanUrdu(normalizeUrdu(q))
      if (cleanQ.length < 3) continue
      val limit = if (cleanQ.length <= 4) 1 else maxDistance
      for (word in normalizedWords) {
        if (abs(word.length - cleanQ.length) <= limit) {
          val dist = levenshteinDistance(cleanQ, word, limit)
          if (dist <= limit) return word
        }
      }
    }
    return null
  }

  fun extractHighlightedSnippet(
    fullText: String,
    matchTerms: List<String>,
    maxLength: Int = 150,
  ): SnippetExtraction {
    val cleanText = MULTI_SPACE_REGEX.replace(fullText.trim(), " ")
    if (cleanText.isEmpty()) return SnippetExtraction("", emptyList(), 0)

    val cleanedTerms =
      matchTerms
        .map { it.trim() }
        .filter { it.length >= 2 }
        .distinctBy { it.lowercase() }

    // Locate match positions across words in the raw text (comparing normalized form of each word)
    val wordMatches = mutableListOf<Pair<Int, Int>>()
    val normSearchTerms = cleanedTerms.map { normalizeRomanUrdu(normalizeUrdu(it)) }.toSet()
    val urduSearchTerms = cleanedTerms.map { normalizeUrdu(it) }.toSet()

    val wordRegex = Regex("[^\\s,.;:!?()\\[\\]{}\"'«»—\\-_/]+")
    for (match in wordRegex.findAll(cleanText)) {
      val word = match.value
      val urduWord = normalizeUrdu(word)
      val romanWord = normalizeRomanUrdu(urduWord)
      val hit =
        cleanedTerms.any { word.contains(it, ignoreCase = true) } ||
          urduSearchTerms.any { it.isNotBlank() && urduWord.contains(it, ignoreCase = true) } ||
          normSearchTerms.any { it.isNotBlank() && romanWord.contains(it, ignoreCase = true) }
      if (hit) {
        wordMatches += match.range.first to (match.range.last + 1)
      }
    }

    if (wordMatches.isEmpty()) {
      val snippet =
        if (cleanText.length <= maxLength) cleanText
        else cleanText.take(maxLength).trimEnd() + "…"
      return SnippetExtraction(snippet, emptyList(), 0)
    }

    val firstHit = wordMatches.first()
    val halfWindow = maxLength / 3
    val rawStart = (firstHit.first - halfWindow).coerceAtLeast(0)
    val alignedStart =
      if (rawStart == 0) 0
      else cleanText.indexOf(' ', rawStart).let { if (it in 1 until firstHit.first) it + 1 else rawStart }
    val rawEnd = (alignedStart + maxLength).coerceAtMost(cleanText.length)
    val alignedEnd =
      if (rawEnd >= cleanText.length) cleanText.length
      else cleanText.lastIndexOf(' ', rawEnd).let { if (it > firstHit.second) it else rawEnd }

    val prefix = if (alignedStart > 0) "…" else ""
    val suffix = if (alignedEnd < cleanText.length) "…" else ""
    val slice = cleanText.substring(alignedStart, alignedEnd)
    val snippet = "$prefix$slice$suffix"
    val offsetDelta = prefix.length - alignedStart

    val shiftedRanges =
      wordMatches.mapNotNull { (s, e) ->
        if (s >= alignedStart && e <= alignedEnd) {
          (s + offsetDelta) to (e + offsetDelta)
        } else {
          null
        }
      }
    return SnippetExtraction(
      snippet = snippet,
      matchRanges = shiftedRanges,
      matchCount = wordMatches.size,
    )
  }
}

