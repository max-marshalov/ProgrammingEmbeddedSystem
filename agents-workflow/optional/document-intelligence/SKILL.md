---
name: document-intelligence
description: Extract and verify information from documents. Use when work depends on what is inside a file — not on memory. Covers PDF, DOCX, XLSX, CSV, PPTX, ODT/ODS/ODP, HTML, images (PNG/JPEG/TIFF), and email (EML/MSG). Handles text extraction, tables, figures, OCR, cross-version comparison, and conversion to code/specs/datasets/summaries.
compatibility: Requires Python 3.11+ plus per-format libraries (pypdf, pdfplumber, python-docx, openpyxl, python-pptx); OCR needs tesseract
license: Apache-2.0
metadata:
  kind: toolkit
---

# Document Intelligence

Optional skill: this directory is not part of automatic discovery. Read this
file explicitly when a document needs extraction beyond the built-in reader.

Use when the answer lives inside a file, not in memory or code.

## Format Coverage

| Format | Extensions | Recommended library |
|---|---|---|
| PDF (text) | `.pdf` | `pypdf`, `pdfplumber` |
| PDF (scanned / image) | `.pdf` | `PyMuPDF` (`fitz`) + `pytesseract` |
| Word | `.docx`, `.doc` | `python-docx`, `mammoth` |
| Excel / spreadsheet | `.xlsx`, `.xls`, `.ods` | `openpyxl`, `pandas` |
| CSV / TSV | `.csv`, `.tsv` | `csv` (stdlib), `pandas` |
| PowerPoint | `.pptx`, `.ppt`, `.odp` | `python-pptx` |
| OpenDocument text | `.odt` | `python-docx` (partial), `odfpy` |
| HTML | `.html`, `.htm` | `BeautifulSoup4`, `html2text` |
| Images | `.png`, `.jpg`, `.jpeg`, `.tiff`, `.bmp` | `Pillow`, `pytesseract`, `easyocr` |
| Email | `.eml`, `.msg` | `mailparser`, `extract-msg` |
| Multi-format (LLM-ready) | all above | `markitdown`, `docling` |

## Workflow

### Step 0 — Identify the artifact (mandatory)
Record: path, extension, file size, page or sheet count, and whether a quick text check returns readable output.
```bash
# quick triage: does text extraction work?
python -c "import pypdf; r=pypdf.PdfReader('file.pdf'); print(r.pages[0].extract_text()[:300])"
# or for DOCX
python -c "import docx; d=docx.Document('file.docx'); print(d.paragraphs[0].text)"
```
Never infer document content without inspecting it. Prefer local extraction before any web or LLM call.

### Step 1 — Choose extraction path

See **Extraction paths by format** below. Key rules:
- Text PDF → `pypdf` first; fall back to `pdfplumber` for tables or broken order.
- Scanned PDF → render pages with `PyMuPDF`, then run `pytesseract` or `easyocr`.
- Multi-format or LLM pipeline → `markitdown` for speed; `docling` for accuracy on complex PDFs.
- DOCX → `python-docx` for structured access; `mammoth` for clean HTML/Markdown conversion.
- XLSX / ODS → `openpyxl` for cell-level access; `pandas` for analysis.

### Step 2 — Extract and normalize
- Keep page/sheet/section reference with every important fact.
- Normalize units and symbols explicitly; preserve original codes and names exactly.
- Separate: **confirmed values** | **assumptions** | **inferred / unclear values**.
- For catalogs: preserve part numbers, ratings, units, selection constraints in a table.

### Step 3 — Validate critical data
- Cross-check numeric data with ≥ 2 nearby document cues: table header, row label, units, caption, page title.
- OCR traps to check: decimal commas vs dots, minus signs, superscripts/subscripts, merged cells, line wrapping, repeated headers.
- For code changes derived from extracted data: add a smoke test or deterministic assertion.

### Step 4 — Deliver
- Cite file path and page/sheet/section for every important fact.
- Summarize only the relevant extracted facts — do not paste raw extraction output.
- State extraction limits if the document is image-only, partially decoded, or structurally ambiguous.

## Extraction Paths by Format

### PDF — text-based
```python
# Fast: pypdf (no C deps, works in Lambda/containers)
import pypdf
reader = pypdf.PdfReader("doc.pdf")
text = "\n".join(p.extract_text() for p in reader.pages)

# Tables and layout-sensitive: pdfplumber
import pdfplumber
with pdfplumber.open("doc.pdf") as pdf:
    page = pdf.pages[0]
    text  = page.extract_text()
    table = page.extract_table()   # list of rows
```

### PDF — scanned (image-based)
```python
# Render to image, then OCR
import fitz          # pip install PyMuPDF
import pytesseract   # pip install pytesseract; needs Tesseract binary
from PIL import Image
import io

doc = fitz.open("scanned.pdf")
for i, page in enumerate(doc):
    pix = page.get_pixmap(dpi=200)
    img = Image.open(io.BytesIO(pix.tobytes("png")))
    text = pytesseract.image_to_string(img, lang="eng")
    print(f"--- page {i+1} ---\n{text}")
```

### DOCX
```python
# Structured access: python-docx
import docx
doc = docx.Document("report.docx")
for para in doc.paragraphs:
    print(para.style.name, para.text)
for table in doc.tables:
    for row in table.rows:
        print([cell.text for cell in row.cells])

# Clean Markdown/HTML output: mammoth
import mammoth
with open("report.docx", "rb") as f:
    result = mammoth.convert_to_markdown(f)   # or .convert_to_html()
print(result.value)
```

### XLSX / ODS
```python
# Cell-level access: openpyxl
import openpyxl
wb = openpyxl.load_workbook("data.xlsx", data_only=True)
ws = wb.active
for row in ws.iter_rows(values_only=True):
    print(row)

# Analysis: pandas
import pandas as pd
df = pd.read_excel("data.xlsx", sheet_name=0)
print(df.describe())
```

### CSV / TSV
```python
import csv
with open("data.csv", newline="", encoding="utf-8") as f:
    reader = csv.DictReader(f)
    for row in reader:
        print(row)
# or: pd.read_csv("data.csv", sep=",")
```

### PPTX
```python
from pptx import Presentation
prs = Presentation("slides.pptx")
for slide_num, slide in enumerate(prs.slides, 1):
    for shape in slide.shapes:
        if shape.has_text_frame:
            for para in shape.text_frame.paragraphs:
                print(f"slide {slide_num}: {para.text}")
        if shape.has_table:
            for row in shape.table.rows:
                print([cell.text for cell in row.cells])
```

### Images (OCR)
```python
from PIL import Image
import pytesseract
img = Image.open("scan.png")
text = pytesseract.image_to_string(img, lang="eng")
# EasyOCR alternative (no Tesseract binary needed):
import easyocr
reader = easyocr.Reader(["en"])
results = reader.readtext("scan.png")  # returns [(bbox, text, confidence)]
```

### Multi-format (LLM pipeline)
```python
# MarkItDown (Microsoft) — fast, 15+ formats → Markdown
from markitdown import MarkItDown
md = MarkItDown()
result = md.convert("report.pdf")   # also: .docx, .xlsx, .pptx, .html, .eml, images
print(result.text_content)

# Docling (IBM) — high accuracy, complex PDF tables, scientific docs
from docling.document_converter import DocumentConverter
converter = DocumentConverter()
doc = converter.convert("report.pdf").document
print(doc.export_to_markdown())
```

## Tools Reference

| Library | Install | Purpose |
|---|---|---|
| `pypdf` | `pip install pypdf` | Text extraction from text-based PDFs; no C deps |
| `pdfplumber` | `pip install pdfplumber` | Text + table extraction; coordinate-based layout control |
| `PyMuPDF` | `pip install PyMuPDF` | Page rendering, image extraction, fast text, scanned PDF support |
| `pytesseract` | `pip install pytesseract` + Tesseract binary | OCR on images and rendered PDF pages |
| `easyocr` | `pip install easyocr` | OCR without Tesseract binary; multi-language |
| `python-docx` | `pip install python-docx` | Read/write DOCX: paragraphs, tables, styles, runs |
| `mammoth` | `pip install mammoth` | DOCX → clean Markdown or HTML, stripping proprietary styles |
| `openpyxl` | `pip install openpyxl` | Read/write XLSX at cell level; formula and style access |
| `pandas` | `pip install pandas openpyxl` | Tabular analysis from XLSX, CSV, ODS |
| `python-pptx` | `pip install python-pptx` | Read/write PPTX: slides, shapes, text frames, tables |
| `odfpy` | `pip install odfpy` | OpenDocument formats: ODT, ODS, ODP |
| `markitdown` | `pip install markitdown` | Multi-format → Markdown; fast; 15+ formats; ideal for LLM pipelines |
| `docling` | `pip install docling` | High-accuracy PDF/DOCX → structured output; best for complex tables and scientific docs |
| `camelot-py` | `pip install camelot-py[cv]` | PDF table extraction with bounding-box control |
| `tabula-py` | `pip install tabula-py` | PDF tables via Java Tabula; good for bordered tables |
| `html2text` | `pip install html2text` | HTML → readable plain text / Markdown |
| `BeautifulSoup4` | `pip install beautifulsoup4 lxml` | HTML/XML parsing and structured extraction |
| `mailparser` | `pip install mail-parser` | EML email parsing: headers, body, attachments |
| `extract-msg` | `pip install extract-msg` | Outlook MSG file parsing |

## Practical Rules

- Prefer existing project extractors before adding dependencies.
- For PDFs with broken text order: combine `pdfplumber` text with `PyMuPDF` page rendering.
- For catalogs: preserve part numbers, ratings, units, and selection constraints in a table.
- For images/figures: crop only when the crop helps verify a value or explain a result.
- For generated specs: include how to rerun extraction or regenerate outputs.
- Use `markitdown` for quick multi-format pipelines; use `docling` when table accuracy or complex layout matters.
- Do not run OCR on a text-based PDF — check text extraction first.

## References

- `references/pdf-extraction.md`: PDF extraction strategy choices and common traps.
- `references/format-guide.md`: per-format extraction notes, OCR settings, encoding pitfalls.

## Guardrails

- **Never assume document content without inspecting it.**
- Text extraction returning empty or garbled output on a PDF is a signal to switch to render+OCR — not to trust the empty result.
- OCR confidence < 0.7 on `easyocr` or fragmented words in Tesseract output: flag as low-confidence and verify against a page screenshot.
- For numeric data in catalogs or standards: cite the source cell/page and the unit explicitly.
- Keep `markitdown` / `docling` for pipeline use; prefer deterministic per-library extraction when you need cell-level precision.
- Do not commit large rendered images or raw extraction dumps to the repo.
