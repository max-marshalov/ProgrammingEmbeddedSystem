"""Register already-read external evidence in HPR's URL-to-note relation.

The pinned sync command indexes note.source but does not populate sources;
citecheck resolves inline references through that separate table. This adapter
imports audited registry relations, not fabricated native fetches or full pages.
"""
from pathlib import Path
from urllib.parse import urlsplit
import datetime
import json
import re
import sqlite3

root = Path(__file__).resolve().parents[2]
run = root / 'research/runs/luch-gdb-integration-b64a7f'
registry = json.loads((run / 'source-registry.json').read_text(encoding='utf-8'))
log = {'imported_at': datetime.datetime.now(datetime.timezone.utc).isoformat(),
       'semantics': 'External evidence relations only; fetched_at has day precision from source-card provenance; content_hash=NULL because source cards are not full fetched pages.',
       'added': [], 'already_present': []}
with sqlite3.connect(root / '.hyperresearch/hyperresearch.db') as conn:
    for source in registry:
        note = root / 'research/notes' / (source['id'] + '.md')
        text = note.read_text(encoding='utf-8')
        assert source['url'] in text
        assert conn.execute('SELECT id FROM notes WHERE id=?', (source['id'],)).fetchone()
        existing = conn.execute('SELECT note_id FROM sources WHERE url=?', (source['url'],)).fetchone()
        if existing:
            assert existing[0] == source['id'], (source['id'], existing)
            log['already_present'].append(source['id'])
            continue
        day = re.search(r'^created:\s*[\"\x27]?(\d{4}-\d{2}-\d{2})', text, re.M)
        assert day, source['id']
        provider = re.search(r'^fetch_provider:\s*[\"\x27]?([^\"\x27\r\n]+)', text, re.M)
        method = provider[1].strip() if provider else 'external-evidence'
        conn.execute('INSERT INTO sources(url,note_id,domain,fetched_at,provider,content_hash) VALUES(?,?,?,?,?,NULL)',
                     (source['url'], source['id'], urlsplit(source['url']).netloc,
                      day[1], 'external-import:' + method))
        log['added'].append(source['id'])
(run / 'temp/external-source-registration.json').write_text(json.dumps(log, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
print(json.dumps({'added': len(log['added']), 'already_present': len(log['already_present'])}))
