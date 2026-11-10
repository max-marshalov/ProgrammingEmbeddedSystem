"""Index source manifests for the GDB Hyperresearch run; no web fetches."""
from pathlib import Path
from collections import defaultdict
import json

root = Path(__file__).resolve().parents[2]
tag = 'luch-gdb-integration-b64a7f'
run = root / 'research/runs' / tag
sources = []
failed = []
for batch in sorted((run / 'temp').glob('batch-*.json')):
    data = json.loads(batch.read_text(encoding='utf-8-sig'))
    sources.extend(data['sources'])
    failed.extend(data.get('failed', []))
sources.sort(key=lambda s: s['id'])
assert len({s['id'] for s in sources}) == len(sources)
assert len({s['url'].rstrip('/') for s in sources}) == len(sources)
for index, source in enumerate(sources, 1):
    source['citation_number'] = index
    if source['id'].startswith('hpr-runtime-'):
        sections = {int(n) for n in source.get('spec_sections', [])}
        mapped = []
        if 3 in sections: mapped.append('Q1')
        if 9 in sections: mapped.append('Q5')
        if 7 in sections: mapped.append('Q6')
        if 10 in sections: mapped.append('Q7')
        if 11 in sections: mapped.append('Q8')
        if 13 in sections: mapped.append('Q9')
        source['atomic_items'] = mapped
    else:
        source['atomic_items'] = [q for q in source['topics'] if q.startswith('Q')]
    source.setdefault('independence_group', source['url'].split('/')[2].replace('www.', ''))
    source['spec_sections'] = [str(n) for n in source.get('spec_sections', [])]
    assert (root / 'research/notes' / (source['id'] + '.md')).is_file()

directory = root / 'research/gdb-integration'
directory.mkdir(exist_ok=True)
(run / 'source-registry.json').write_text(json.dumps(sources, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
lines = ['# Реестр первичных источников', '',
    f'Проверено {len(sources)} различных первичных страниц/файлов; способ чтения '
    '(web tools или локальное извлечение PDF) указан в карточке. '
    'Карточки содержат краткие выдержки и собственные резюме, не полные копии. '
    'Документация current/main/master не является version-pinned подтверждением проекта. '
    'Несколько страниц одного upstream не считаются независимыми голосами.', '',
    '| № | Источник и карточка | R-DEBUG-1 | Проверки |', '|---|---|---|---|']
for s in sources:
    title = s['title'].replace('|', '/')
    lines.append(f"| {s['citation_number']} | [{title}]({s['url']}) · [карточка](../notes/{s['id']}.md) | "
                 f"{', '.join(s['spec_sections'])} | {', '.join(s.get('acceptance_ids', []))} |")
lines += ['', '## Недоступные варианты', '',
          'Эти попытки не учитываются как прочитанные источники. При наличии замены она указана в batch manifest.', '']
for item in failed:
    lines.append('- ' + (json.dumps(item, ensure_ascii=False) if not isinstance(item, str) else item))
(directory / 'source-registry.md').write_text('\n'.join(lines) + '\n', encoding='utf-8')

coverage = defaultdict(list)
for source in sources:
    for item in source['atomic_items']:
        coverage[item].append(source['id'])
lines = ['# Coverage after width sweep', '',
    '| Item | Read pages | Source IDs |', '|---|---:|---|']
for n in range(1, 10):
    q = 'Q' + str(n)
    lines.append(f"| {q} | {len(coverage[q])} | {', '.join(coverage[q])} |")
    assert len(coverage[q]) >= 3, q + ' remains thin'
lines += ['', 'No atomic item has fewer than three relevant primary pages. This is technical coverage, '
          'not three independent organizations agreeing about one proposition. Compiler availability, '
          'version-pinned LLVM23 behavior, probe/board access and cLab GDB remain open empirical gates.', '',
          'Raw source cards are intentionally short. No source-analysis threshold is triggered by their '
          'word counts; relevant primary sections were opened by the assigned researchers.']
(run / 'temp/coverage-gaps.md').write_text('\n'.join(lines) + '\n', encoding='utf-8')

audit = ['# Redundancy and independence audit', '',
    'Unique source URLs and note IDs verified. LLVM/Clang/upstream code belong to the LLVM project; '
    'GDB and binutils to GNU with separate implementation roles; each OpenOCD/QEMU family remains one upstream. '
    'Arm ABI standards and their copies on GitHub are one normative family, not independent measurements. '
    'ANTLR and Kotlin provide distinct contracts whose composition must be tested. '
    'No secondary rewrites or syndicated articles were selected. No empirical three-source consensus is claimed.', '',
    'CLI independence output: `independence-audit.json`. Domain scores are a mechanical signal and do not '
    'establish organizational independence; the analytical grouping above overrides that interpretation.']
(run / 'temp/redundancy-audit.md').write_text('\n'.join(audit) + '\n', encoding='utf-8')

digest = ['# Evidence digest', '', 'Claims refer to short, actually read primary-source excerpts. '
          'Quoted support is repeated only from the source card/claim file; no invented quotations.', '']
claim_count = 0
for q in ['Q' + str(n) for n in range(1, 10)]:
    digest += ['### Atomic item: ' + q, '']
    for source in sources:
        primary_group = source['atomic_items'] and q == source['atomic_items'][0]
        acceptance_group = q == 'Q9' and source['id'] in {
            'hpr-llvm-07', 'hpr-llvm-05', 'hpr-llvm-15', 'hpr-arm-08',
            'hpr-arm-17', 'hpr-runtime-03', 'hpr-runtime-07', 'hpr-runtime-13',
            'hpr-process-02', 'hpr-process-03'}
        if not (primary_group or acceptance_group):
            continue
        data = json.loads((run / 'temp' / ('claims-' + source['id'] + '.json')).read_text(encoding='utf-8-sig'))
        claims = data if isinstance(data, list) else data.get('claims', [])
        for claim in (claims[:1] if acceptance_group else claims):
            if not (claim.get('confidence') == 'high' or claim.get('evidence_type') in ('empirical', 'statistical')):
                continue
            digest += [f"- {claim.get('claim', claim.get('text', ''))} "
                       f"([{source['id']}]({source['url']}))"]
            quote = claim.get('quoted_support')
            if quote:
                digest.append('  > ' + quote)
            claim_count += 1
    digest.append('')
digest += ['### Contested interpretations', '',
           'These are scoped design tensions, not independent experts voting against each other.', '']
for tension in json.loads((run / 'temp/contradiction-graph.json').read_text(encoding='utf-8')):
    digest.append('- **' + tension['fight'] + '**')
    for side in ('side_a', 'side_b'):
        item = tension[side]
        digest.append('  - ' + item['position'] + ' Sources: ' + ', '.join(item['sources']) + '.')
    digest.append('  - Scope: ' + tension['scope_overlap'])
digest += ['', 'Consensus claims: none asserted; normative obligations and implementation contracts '
           'are not an independent empirical consensus. Quotes above are included only where '
           'the original extracted claim actually supplied quoted_support.']
(run / 'temp/evidence-digest.md').write_text('\n'.join(digest) + '\n', encoding='utf-8')
print(json.dumps({'sources': len(sources), 'evidence_items': claim_count,
                  'coverage': {q: len(ids) for q, ids in coverage.items()}}))
