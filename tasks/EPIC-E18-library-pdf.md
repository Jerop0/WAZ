# EPIC-E18 — Library + PDF reader  (Phase 5)

**Status:** 🧩 epic.

## Scope
- Library for books, PDFs, religious/educational material, personal documents, saved
  reading lists.
- PDF reader: smooth page navigation, zoom, text search where available, bookmarks,
  saved position, reading notes, highlighting where supported, page thumbnails, Arabic
  document support.
- Two reading modes: (1) original PDF layout; (2) reflowed comfortable reading mode
  ONLY when the file has extractable text. Adjustable font size / line spacing /
  background for reflow. Do NOT pretend scanned PDFs reflow without OCR.

## Android tech
`PdfRenderer` (AOSP) or a vetted library (check license + maintenance). Text extraction
for reflow detection.

## Acceptance
Open/navigate/zoom/search/bookmark/position/notes work; reflow only when text exists;
scanned PDFs handled honestly; Arabic documents render.
