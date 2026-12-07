# InkVault PDF Engine — Prototype B Architecture & Trade-Off Evaluation

This document records the Prototype B engineering spike evaluating three offline PDF generation pipelines for InkVault Personal Edition across **Urdu Nastaliq RTL (`NotoNastaliqUrdu`)**, **Naskh Arabic (`NotoNaskhArabic`)**, **English (`Playfair Display` / `Inter`)**, **Roman Urdu**, and **mixed BiDi paragraphs**.

---

## Evaluated Engines

| Pipeline | Underlying Stack | Nastaliq Ligatures & Marks | Selectable PDF Text | Exact 1:1 TOC Page Sync | Peak Memory (1,000+ pp) | Offline Reliability |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **1. Native `PdfDocument` + HarfBuzz (Selected)** | Android `android.graphics.pdf.PdfDocument` + `StaticLayout` (Minikin / HarfBuzz) + `PaginationEngine` | **Full OpenType GSUB/GPOS** (contextual glyphs, stacked Nastaliq ligatures, nuance marks) | **Yes** (Skia PDF embeds shaped glyph outlines + Unicode `ToUnicode` CMap) | **Yes (100% deterministic)** — consumes exact `PaginationEngine` slices + `frontMatterOffset` | **Low / Bounded** (streams page-by-page with immediate `finishPage` + recycled cover/image bitmaps) | **100% Offline, Zero IPC** |
| **2. Headless WebView Chromium Print** | Android `WebView` + Blink + `createPrintDocumentAdapter` / `PrintManager` | **Full HarfBuzz** (Blink layout engine) | **Yes** | **Divergent** — CSS `@page` rules break paragraphs differently than `PaginationEngine`, desyncing TOC page numbers unless DOM re-queries print layout | **High / Fragile** (spawns isolated `chromium` renderer process; large chapters risk renderer OOM / process kills) | Local HTML5, but depends on system WebView APK |
| **3. Pure PDF-1.4 Vector Stream (PDFBox / ICU4J Baseline)** | Pure JVM stream writer / PDFBox without HarfBuzz | **Unsupported natively** — requires ICU4J + manual OpenType GSUB/GPOS table interpreter or glyph-path outline flattening | **Degraded** (either disconnected Arabic shapes or non-selectable vector curves) | Partial | Moderate (in-memory font subsetting) | 100% Offline |

---

## Why Native `PdfDocument` + HarfBuzz Was Selected

1. **Authentic Nastaliq Typography**: Android's `StaticLayout` delegates text shaping directly to **Minikin + HarfBuzz**, handling complex contextual glyph substitution (`GSUB`), stacked baseline positioning (`GPOS`), and mixed RTL/LTR bidirectional runs (`TextDirectionHeuristics.FIRSTSTRONG_LTR` / `RTL` / `LTR`) using InkVault's bundled `res/font/*.ttf` resources (`noto_nastaliq_urdu`, `noto_naskh_arabic`, `playfair_display`, `inter`).
2. **Exact Front-Matter & Table of Contents Arithmetic**: Because `PdfManuscriptEngine` shares the exact `PaginationEngine` + `AndroidStaticLayoutTextMeasurer` used by Reading Mode and Page Layout Preview, generated Table of Contents entries resolve exact exported PDF page numbers (`entry.pageIndex + 1 + frontMatterOffset`) for **A4**, **A5**, and **Custom** dimensions and arbitrary margin/font-scale configurations.
3. **Zero Renderer Process Instability**: Unlike `WebView` Print-to-PDF, `PdfDocument` draws directly onto Skia's PDF `Canvas` inside the app process without spinning up Chromium renderer IPC, avoiding `aw_browser_terminator` crashes on heavy manuscripts.
4. **In-App Verification & Native Share**: Generated PDFs are verified immediately with `android.graphics.pdf.PdfRenderer` for preview thumbnails and exported via zero-permission Android **Storage Access Framework (`CreateDocument`)** or **`FileProvider` (`ACTION_SEND`)**.

---

## Strict Manuscript Immutability Guarantee

`PdfExportViewModel` and `PdfManuscriptEngine` accept only **read-only** `Book`, `Chapter`, and `CoverDesign` snapshots and never invoke write operations on `BookRepository` or `ChapterRepository`. Before and after every PDF export, `PdfManuscriptEngine.computeManuscriptSha256(book, chapters)` computes a deterministic SHA-256 digest across book metadata and ordered chapter JSON bodies and asserts `manuscriptSha256Before == manuscriptSha256After` on `PdfExportArtifact.manuscriptUnchanged`.
