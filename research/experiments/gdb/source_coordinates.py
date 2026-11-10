"""Reference-model probe for coordinate contracts; not an ANTLR/compiler test."""
from bisect import bisect_right
import json
from pathlib import Path

source = '// кириллица и 😀\r\nlet x: i32 = 1;\r\nreturn;'
raw = source.encode('utf-8')
cp_to_byte = [0]
cp_to_utf16 = [0]
for char in source:
    cp_to_byte.append(cp_to_byte[-1] + len(char.encode('utf-8')))
    cp_to_utf16.append(cp_to_utf16[-1] + len(char.encode('utf-16-le')) // 2)
line_starts = [0]
for index, byte in enumerate(raw):
    if byte == 10:
        line_starts.append(index + 1)

observed = []
for token, expected_line in [('let', 2), ('return', 3)]:
    start_cp = source.index(token)
    stop_cp_inclusive = start_cp + len(token) - 1
    begin_byte = cp_to_byte[start_cp]
    end_byte = cp_to_byte[stop_cp_inclusive + 1]
    line = bisect_right(line_starts, begin_byte)
    assert raw[begin_byte:end_byte].decode('utf-8') == token
    assert line == expected_line
    observed.append(dict(token=token, codepoint_start=start_cp,
                         utf16_start=cp_to_utf16[start_cp],
                         byte_span=[begin_byte, end_byte], line=line,
                         dwarf_column=0))

emoji_cp = source.index('😀')
assert cp_to_byte[emoji_cp + 1] - cp_to_byte[emoji_cp] == 4
assert cp_to_utf16[emoji_cp + 1] - cp_to_utf16[emoji_cp] == 2
assert len(line_starts) == 3
assert not raw.endswith(b'\n')
assert observed[0]['codepoint_start'] != observed[0]['utf16_start']
assert observed[0]['utf16_start'] != observed[0]['byte_span'][0]

result = dict(status='PASS', kind='reference-model-only',
              limitations=['No Kotlin/ANTLR execution', 'No compiler DWARF or GDB test'],
              encoding='utf-8', newline='CRLF', final_newline=False,
              source=source, source_byte_length=len(raw), tokens=observed)
out = Path(__file__).with_name('source-coordinates-result.json')
out.write_text(json.dumps(result, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
print(json.dumps(result, ensure_ascii=True))
