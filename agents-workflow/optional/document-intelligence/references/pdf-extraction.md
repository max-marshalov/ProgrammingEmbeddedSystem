# PDF Extraction Notes

## Fast Triage

1. Run `pypdf` text extraction. If output is readable (product names, numbers, full sentences) — use text path.
2. If output is garbled glyphs — inspect `/ToUnicode` maps or switch to render+OCR.
3. If text extraction is empty — the PDF is likely scanned; use `PyMuPDF` render + `pytesseract`/`easyocr`.
4. If tables lose columns or rows merge — use `pdfplumber` with `extract_table()` or `camelot`/`tabula-py`.

## Library Selection

| Situation | Library |
|---|---|
| Plain text, simple layout | `pypdf` |
| Tables, columns, coordinate layout | `pdfplumber` |
| Scanned / image-only PDF | `PyMuPDF` + `pytesseract` or `easyocr` |
| Bordered tables (lattice) | `camelot-py` (lattice flavor) |
| Borderless tables (stream) | `camelot-py` (stream) or `pdfplumber` |
| LLM-ready Markdown pipeline | `markitdown` or `docling` |
| Scientific / complex tables, high accuracy | `docling` |

## Catalog Extraction

- Identify product families before selecting rows.
- Capture selection constraints: voltage, speed, rated power, torque, current, inertia, mass, frame size, notes.
- Keep catalog units exactly until conversion is needed.
- Prefer rows whose rated power is closest above the calculated requirement.
- If a required parameter is absent from the catalog: mark it as an assumption or keep an educational default.

## OCR Traps

- Decimal commas vs dots (European vs US notation) — normalize explicitly.
- Minus signs rendered as dashes or em-dashes — check numeric sign.
- Superscripts / subscripts losing position (e.g., `m²` → `m2` or `m 2`).
- Merged cells in tables — validate row/column count against a screenshot.
- Repeated table headers across pages — de-duplicate before parsing.
- Line wrapping splitting a number across two lines — check for orphaned digits.
- OCR confidence: flag `easyocr` results with confidence < 0.7; re-inspect the image crop.

## Formatting and Images

- Preserve page headings and table captions in extraction notes.
- Extract image crops when a figure or table is the only reliable source for a value.
- Always include page reference in final output even when source is a local PDF.
- Render at ≥ 150 DPI for readable OCR; 200–300 DPI for small text or dense tables.
