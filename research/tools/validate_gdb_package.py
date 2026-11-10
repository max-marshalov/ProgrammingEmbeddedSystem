"""Read-only consistency checks for the generated GDB research package."""
from pathlib import Path
from urllib.parse import unquote
import hashlib
import json
import re

root = Path(__file__).resolve().parents[2]
run = root / 'research/runs/luch-gdb-integration-b64a7f'
registry = json.loads((run / 'source-registry.json').read_text(encoding='utf-8'))
errors = []
assert len({s['id'] for s in registry}) == len(registry)
assert len({s['url'] for s in registry}) == len(registry)
for source in registry:
    path = root / 'research/notes' / (source['id'] + '.md')
    text = path.read_text(encoding='utf-8')
    if source['url'] not in text:
        errors.append(f'{path}: source URL absent')
    claim = run / 'temp' / ('claims-' + source['id'] + '.json')
    json.loads(claim.read_text(encoding='utf-8-sig'))

paths = list((root / 'research/gdb-integration').glob('*.md'))
paths += list((root / 'research/notes').glob('hpr-*.md'))
paths += [root / 'research/experiments/gdb/README.md', root / 'specs/2026-10-29-gdb-integration.md']
paths += [root / 'research/INDEX.md', root / 'research/inputs/gdb/README.md',
          root / 'research/notes/gdb-stm32-luch-2026-10-29.md',
          root / 'research/notes/gdb-integration-review-2026-10-29.md']
report = root / 'research/notes/final_report_luch-gdb-integration-b64a7f.md'
if report.exists():
    paths.append(report)
for path in paths:
    text = path.read_text(encoding='utf-8')
    for link in re.findall(r'!?\[[^\]\n]*\]\(([^\s)]+)\)', text):
        target = unquote(link.strip('<>').split('#')[0])
        if not target or re.match(r'[a-zA-Z][a-zA-Z0-9+.-]*:', target):
            continue
        if not (path.parent / target).resolve().exists():
            errors.append(f'{path.relative_to(root)}: broken local link {target}')

report_info = {}
if report.exists():
    text = report.read_text(encoding='utf-8')
    body = text.split('## Sources')[0]
    heading_contract = json.loads((run / 'prompt-decomposition.json').read_text(encoding='utf-8'))['required_section_headings']
    for heading in heading_contract:
        if heading not in text.splitlines():
            errors.append('Missing required report heading: ' + heading)
    source_map = {str(s['citation_number']): s['url'] for s in registry}
    for number, url in re.findall(r'\[(\d+)\]\((https?://[^\s)]+)\)', text):
        if source_map.get(number) != url:
            errors.append(f'Report citation [{number}] mismatches source registry: {url}')
    count = len(re.findall(r'\[\d+(?:,\s*\d+)*\]', body))
    report_info = {'words': len(text.split()), 'body_chars': len(body), 'body_citations': count,
                   'citation_density_per_1000_chars': round(count * 1000 / max(1, len(body)), 3),
                   'sha256': hashlib.sha256(report.read_bytes()).hexdigest()}
else:
    errors.append('Final report absent')
inputs = root / 'research/inputs/gdb'
manifest = json.loads((inputs / 'manifest.json').read_text(encoding='utf-8'))
originals = manifest['files'] + [manifest['attachment']]
for item in originals:
    path = inputs / item['snapshot']
    if hashlib.sha256(path.read_bytes()).hexdigest() != item['sha256']:
        errors.append('Input hash changed: ' + item['snapshot'])
pdf_manifest = json.loads((inputs / 'source-evidence/manifest.json').read_text(encoding='utf-8'))
pdf = inputs / 'source-evidence' / pdf_manifest['file']
if hashlib.sha256(pdf.read_bytes()).hexdigest() != pdf_manifest['sha256']:
    errors.append('Preserved RM0090 PDF hash mismatch')
json_files = list((root / 'research').rglob('*.json'))
for path in json_files:
    try:
        json.loads(path.read_text(encoding='utf-8-sig'))
    except (ValueError, UnicodeError) as exc:
        errors.append(str(path.relative_to(root)) + ': invalid UTF-8 JSON: ' + str(exc))
print(json.dumps({'sources': len(registry), 'markdown_files_checked': len(paths),
                  'original_input_hashes_checked': len(originals), 'preserved_pdf_sha256': pdf_manifest['sha256'],
                  'json_files_checked': len(json_files), 'report': report_info, 'errors': errors}, ensure_ascii=False, indent=2))
raise SystemExit(bool(errors))
