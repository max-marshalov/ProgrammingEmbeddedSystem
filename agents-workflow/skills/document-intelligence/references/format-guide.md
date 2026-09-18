# Format-Specific Extraction Guide

## DOCX (Word)

- Use `python-docx` for structured access: paragraphs, runs, tables, styles, headers/footers.
- Use `mammoth` when you need clean Markdown or HTML output without proprietary style noise.
- Heading styles (`Heading 1`, `Heading 2`) map to document sections — use `para.style.name` to detect them.
- Inline images are stored as relationships; extract via `doc.inline_shapes` or raw XML.
- Tracked changes and comments are in the XML but not exposed by `python-docx` — read raw `doc.element.xml` if needed.
- Encoding: DOCX is always UTF-8 internally; no encoding issues unless the file is corrupt.

## XLSX / ODS (Spreadsheets)

- `openpyxl`: open with `data_only=True` to get computed cell values instead of formulas.
- Merged cells: check `ws.merged_cells` and unmerge/fill before row iteration to avoid `None` gaps.
- Named ranges: `wb.defined_names` — useful for catalog templates with named parameter blocks.
- Multi-sheet files: iterate `wb.sheetnames` and filter by name patterns.
- ODS: use `odfpy` or `pandas` with `engine="odf"`.
- Large files (> 50 MB): use `openpyxl` in read-only mode (`read_only=True`) to avoid loading the full workbook into memory.

## CSV / TSV

- Always specify `encoding` explicitly (`utf-8`, `utf-8-sig` for BOM, `cp1252` for legacy Windows files).
- Sniff delimiter with `csv.Sniffer().sniff(f.read(4096))` when format is unknown.
- Check for embedded newlines inside quoted fields — `csv.reader` handles them; raw `split(",")` does not.
- Large CSVs: use `pandas` with `chunksize` parameter for streaming.

## PPTX (PowerPoint)

- Slide text lives in `shape.text_frame.paragraphs` — iterate all shapes per slide.
- Tables in slides: `shape.has_table` → `shape.table.rows[i].cells[j].text`.
- Images: `shape.shape_type == 13` (MSO_SHAPE_TYPE.PICTURE) → extract via `shape.image.blob`.
- Slide notes: `slide.notes_slide.notes_text_frame.text` — often contains speaker context.
- ODP (OpenDocument Presentation): convert with LibreOffice headless or use `odfpy`.

## ODT (OpenDocument Text)

- `python-docx` can open ODT partially; for full fidelity use `odfpy` or convert via LibreOffice:
  ```bash
  libreoffice --headless --convert-to docx file.odt
  ```
- `odfpy`: iterate `doc.getElementsByType(text.P)` for paragraphs.

## HTML

- `BeautifulSoup4` with `lxml` parser: `soup = BeautifulSoup(html, "lxml")`.
- Strip navigation/footer boilerplate before extracting body content.
- Tables: `soup.find_all("table")` → iterate `tr`/`td` tags.
- `html2text` converts HTML to readable plain text / Markdown in one call:
  ```python
  import html2text
  h = html2text.HTML2Text()
  h.ignore_links = False
  print(h.handle(html_string))
  ```

## Images (OCR)

- Pre-process before OCR: convert to grayscale, apply threshold, remove noise.
  ```python
  from PIL import Image, ImageFilter
  img = Image.open("scan.png").convert("L")   # grayscale
  img = img.point(lambda x: 0 if x < 128 else 255, "1")  # binarize
  ```
- Tesseract language packs: `eng`, `rus`, `deu`, etc. Install via system package manager.
- `pytesseract.image_to_data()` returns confidence scores per word — use to flag low-quality regions.
- EasyOCR: no binary dependency, supports 80+ languages, but slower than Tesseract on CPU.
- Minimum DPI for reliable OCR: 150 DPI; recommended 200–300 DPI for small/dense text.

## Email (EML / MSG)

- EML (RFC 5322): use `mailparser`:
  ```python
  import mailparser
  mail = mailparser.parse_from_file("email.eml")
  print(mail.subject, mail.body, mail.attachments)
  ```
- MSG (Outlook): use `extract-msg`:
  ```python
  import extract_msg
  msg = extract_msg.Message("email.msg")
  print(msg.subject, msg.body)
  for att in msg.attachments:
      att.save(customPath="attachments/")
  ```
- Attachments in email often contain the actual document — extract and process them recursively.

## Encoding Pitfalls

| Symptom | Likely cause | Fix |
|---|---|---|
| `UnicodeDecodeError` on CSV | Wrong encoding specified | Try `utf-8-sig`, `cp1252`, `latin-1` |
| Garbled text in PDF | Missing `/ToUnicode` CMap | Switch to render+OCR |
| `???` in DOCX output | Corrupt font embedding | Use `mammoth` for HTML fallback |
| Empty OCR output | Image DPI too low or inverted | Re-render at higher DPI; invert colors |
| Wrong numbers in XLSX | Formula not evaluated | Open with `data_only=True` in openpyxl |
