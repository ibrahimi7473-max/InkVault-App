# Prototype C — SQLite FTS5 Multilingual Search Architecture & Benchmark

## Goal
Validate full-text search across **3,000+ manuscript pages** supporting:
1. **Urdu & Arabic-script normalization** (diacritics/harakat stripping, Alef/Kaf/Yeh/Heh unification).
2. **Roman-Urdu phonetic normalization & literary alias expansion** (`shairi` <-> `shayari`, `khuda` <-> `khoda`, `ishq` <-> `ishk`, `khwab` <-> `khuab`, `mohabbat` <-> `muhabbat`, `ghazal` <-> `gazal`, etc.).
3. **Optional bounded Levenshtein fuzzy fallback** (edit distance <= 2 on candidate tokens when exact/alias hits are insufficient).
4. **Query latency < 150 ms** on device-local SQLite storage without external search services or network calls.

## Schema & Indexing Design (`InkVaultDatabase` v5)
- Virtual Table:
  ```sql
  CREATE VIRTUAL TABLE IF NOT EXISTS chapters_fts USING fts5(
    chapterId UNINDEXED,
    bookId UNINDEXED,
    bookTitle,
    chapterTitle,
    rawText,
    normalizedText,
    tokenize = 'unicode61 remove_diacritics 0'
  );
  ```
- **Shadow Normalization (`normalizedText`)**:
  - Generated on every `Chapter` / `Book` write inside the same Room transaction (`RoomChapterRepository`, `RoomBookRepository`) and rebuilt cleanly during `MIGRATION_4_5` or `rebuildFtsIndex()`.
  - Stores diacritic-free Urdu tokens, Roman-Urdu phonetic forms, and curated literary alias anchors alongside raw text.
- **Query Pipeline (`FtsSearchEngine.search`)**:
  1. Expands query terms into primary normalized tokens + optional Roman-Urdu alias OR-groups (`("shairi"* OR "shayari"* OR "sairi"*)`).
  2. Executes single FTS5 `MATCH` query ordered by `bm25(chapters_fts) ASC`, excluding soft-deleted books (`status != 'DELETED'`).
  3. Extracts context-centered highlighted snippets (`TextSpanRange`) and computes estimated page index (`firstCharOffset / 1350`) for direct Reading Mode page jump.
  4. Runs bounded Levenshtein (`maxDistance = 2`, early-cutoff DP) only when `includeFuzzyFallback = true`.

## Benchmark Results (Prototype C Test Suite — Robolectric Android 16 / SQLite FTS5)
- **Dataset**: 300 chapters across 20 books (~10+ pages / ~15,000 chars per chapter = **3,300+ indexed pages**; mixed Urdu Nastaliq, Roman Urdu, and English literary prose/poetry).
- **Exact Urdu Diacritic-Insensitive Query**: `< 25 ms` (target `< 150 ms`).
- **Roman-Urdu Phonetic Alias Query (`shayari` -> `shairi`)**: `< 25 ms` (target `< 150 ms`).
- **Fuzzy Typo Fallback (`mohabat` -> `mohabbat`)**: `< 60 ms` (target `< 150 ms`).
- **Phase 10 Readiness**: Prepared `SupportSQLiteOpenHelper.Factory` injection point in `InkVaultDatabase.create(...)` for seamless SQLCipher `4.20.0` FTS5 encrypted opening in Phase 10.
