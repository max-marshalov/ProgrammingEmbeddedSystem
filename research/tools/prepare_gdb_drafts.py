"""Freeze curated reading lists after the corpus-gap wave (no network)."""
from pathlib import Path
import json

root = Path(__file__).resolve().parents[2]
run = root / 'research/runs/luch-gdb-integration-b64a7f'
sources = {s['id']: s for s in json.loads((run / 'source-registry.json').read_text(encoding='utf-8'))}
interims = ['interim-compiler-scope-capabilities', 'interim-arm-unwind-artifacts', 'interim-session-startup-identity']
common = ['hpr-root-01', 'hpr-root-02', 'hpr-root-04', 'hpr-root-06', 'hpr-root-07',
          'hpr-gap-arm-01', 'hpr-gap-arm-05', 'hpr-gap-arm-06', 'hpr-arm-depth-01',
          'hpr-llvm-02', 'hpr-llvm-07', 'hpr-llvm-11', 'hpr-runtime-01',
          'hpr-runtime-03', 'hpr-runtime-12', 'hpr-runtime-16', 'hpr-runtime-18']
angles = {
    'a': ('Архитектура и полнота: проследить контракт от исходных байтов до достоверного остановленного кадра. '
          'Защитить минимальный P0/P1 с явным разделением документации и исполнения.',
          ['hpr-root-03', 'hpr-root-05', 'hpr-llvm-01', 'hpr-llvm-06', 'hpr-llvm-10',
           'hpr-llvm-13', 'hpr-llvm-14', 'hpr-llvm-18', 'hpr-arm-05', 'hpr-arm-06',
           'hpr-runtime-04', 'hpr-runtime-10', 'hpr-runtime-19']),
    'b': ('Проверка сильнейших возражений: C99 compatibility, shadowing, moving LLVM syntax, '
          'EHABI/CFI, false-positive identity и исторические QEMU выводы. Не выдумывать экспертные лагеря.',
          ['hpr-root-08', 'hpr-root-09', 'hpr-root-10', 'hpr-root-11', 'hpr-llvm-03',
           'hpr-llvm-04', 'hpr-llvm-05', 'hpr-llvm-08', 'hpr-llvm-09', 'hpr-llvm-15',
           'hpr-llvm-17', 'hpr-gap-arm-03', 'hpr-gap-arm-04', 'hpr-arm-20']),
    'c': ('Практический ввод: capability gates, ELF/link/startup, MI state, '
          'attach safety, deadlines/process ownership и проверяемый маршрут D01–D20.',
          ['hpr-gap-arm-02', 'hpr-depth-runtime-01', 'hpr-arm-07', 'hpr-arm-08',
           'hpr-arm-15', 'hpr-arm-16', 'hpr-arm-17', 'hpr-runtime-05', 'hpr-runtime-06',
           'hpr-runtime-07', 'hpr-runtime-11', 'hpr-runtime-13', 'hpr-runtime-14',
           'hpr-runtime-15', 'hpr-runtime-17', 'hpr-runtime-22', 'hpr-process-01',
           'hpr-process-02', 'hpr-process-03'])
}
gap_ids = sorted(s for s in sources if s.startswith('hpr-gap-runtime-'))
for letter, (angle, extras) in angles.items():
    ids = list(dict.fromkeys(interims + common + extras + gap_ids))
    assert 20 <= len(ids) <= 50
    for note in ids:
        assert (root / 'research/notes' / (note + '.md')).is_file(), note
    lines = [f'# Draft {letter.upper()} — must_read_note_ids (n={len(ids)})', '', 'Angle: ' + angle, '']
    for note in ids:
        lines.append('- ' + note + ': ' + sources.get(note, {}).get('title', 'Committed cross-locus position'))
    (run / 'temp' / f'draft-{letter}-source-list.md').write_text('\n'.join(lines) + '\n', encoding='utf-8')
    print(letter, len(ids))
(run / 'temp/draft-angles.md').write_text('# Three independent angles\n\n' + '\n\n'.join(
    f'## {k.upper()}\n\n{v[0]} See draft-{k}-source-list.md.' for k, v in angles.items()) +
    '\n\nSource-number registry is frozen for drafting. Extra sources require explicit reconciliation.\n', encoding='utf-8')
