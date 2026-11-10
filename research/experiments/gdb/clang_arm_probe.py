"""Inspect ARM objects produced by local Clang; no linker or board required."""
import hashlib
import json
from pathlib import Path
import re
import shutil
import struct
import subprocess

here = Path(__file__).resolve().parent
out = here / 'artifacts'
out.mkdir(exist_ok=True)
clang = shutil.which('clang')
if not clang:
    raise SystemExit('clang unavailable')

def elf32(path):
    raw = path.read_bytes()
    assert raw[:6] == b'\x7fELF\x01\x01', 'expected ELF32 little-endian'
    header = struct.unpack_from('<16sHHIIIIIHHHHHH', raw)
    shoff, shentsize, shnum, shstrndx = header[6], header[11], header[12], header[13]
    sections = [struct.unpack_from('<IIIIIIIIII', raw, shoff + i * shentsize)
                for i in range(shnum)]
    strings_hdr = sections[shstrndx]
    strings = raw[strings_hdr[4]:strings_hdr[4] + strings_hdr[5]]
    def string(table, index):
        return table[index:table.find(b'\0', index)].decode('utf-8', errors='replace')
    result = []
    undefined = []
    for section in sections:
        name = string(strings, section[0])
        item = {'name': name, 'size': section[5], 'flags': section[2],
                'allocated': bool(section[2] & 2)}
        if name == '.text':
            item['sha256'] = hashlib.sha256(raw[section[4]:section[4] + section[5]]).hexdigest()
        if name == '.ARM.exidx':
            item['entry_word_2'] = [struct.unpack_from('<I', raw, j + 4)[0]
                                    for j in range(section[4], section[4] + section[5], 8)]
        if section[1] == 2:  # SHT_SYMTAB
            table_hdr = sections[section[6]]
            table = raw[table_hdr[4]:table_hdr[4] + table_hdr[5]]
            for j in range(section[4], section[4] + section[5], section[9]):
                st_name, _, _, st_info, _, st_shndx = struct.unpack_from('<IIIBBH', raw, j)
                if st_name and st_shndx == 0:
                    undefined.append(string(table, st_name))
        result.append(item)
    return {'machine': header[2], 'sections': result, 'undefined_symbols': undefined}

configs = {
    'none': [],
    'line': ['-gdwarf-4', '-gline-tables-only'],
    'line-flags-reversed': ['-gline-tables-only', '-gdwarf-4'],
    'full': ['-g', '-gdwarf-4'],
    'full-no-unwind': ['-g', '-gdwarf-4', '-fno-unwind-tables', '-fno-asynchronous-unwind-tables'],
    'full-ehabi': ['-g', '-gdwarf-4', '-funwind-tables'],
}
results = []
for name, flags in configs.items():
    base = [clang, '--target=arm-none-eabi', '-mcpu=cortex-m4', '-mthumb',
            '-ffreestanding', '-O0', *flags, str(here / 'control.c')]
    commands = []
    for suffix, extra in [('s', ['-S']), ('ll', ['-S', '-emit-llvm']), ('o', ['-c'])]:
        command = [*base, *extra, '-o', str(out / (name + '.' + suffix))]
        process = subprocess.run(command, capture_output=True, timeout=30)
        commands.append({'argv': command, 'exit_code': process.returncode,
                         'stdout': process.stdout.decode('utf-8', errors='replace'),
                         'stderr': process.stderr.decode('utf-8', errors='replace')})
        if process.returncode:
            raise SystemExit(json.dumps(commands, indent=2))
    assembly = (out / (name + '.s')).read_text(encoding='utf-8')
    ir = (out / (name + '.ll')).read_text(encoding='utf-8')
    obj = elf32(out / (name + '.o'))
    assert obj['machine'] == 40, 'expected EM_ARM'
    for section in obj['sections']:
        if section['name'].startswith('.debug_'):
            assert not section['allocated'], 'debug section unexpectedly allocated'
    readelf = shutil.which('readelf')
    readelf_result = None
    if readelf:
        dumps = {}
        for kind in ('info', 'frames', 'decodedline'):
            command = [readelf, '--debug-dump=' + kind, str(out / (name + '.o'))]
            process = subprocess.run(command, capture_output=True, timeout=30)
            assert process.returncode == 0, process.stderr.decode('utf-8', errors='replace')
            text = process.stdout.decode('utf-8', errors='replace').replace('\r\n', '\n')
            (out / (name + '.' + kind + '.txt')).write_text(text, encoding='utf-8')
            dumps[kind] = text
        readelf_result = {
            'path': readelf,
            'variable_dies': dumps['info'].count('DW_TAG_variable'),
            'parameter_dies': dumps['info'].count('DW_TAG_formal_parameter'),
            'subprogram_dies': dumps['info'].count('DW_TAG_subprogram'),
            'frame_entries': dumps['frames'].count('FDE cie='),
            'bool_byte_size_1': bool(re.search(r'DW_AT_name[^\n]*_Bool\b[\s\S]{0,200}DW_AT_byte_size[^\n]*1', dumps['info'])),
        }
        if name == 'line':
            assert readelf_result['variable_dies'] == 0
            assert readelf_result['parameter_dies'] == 0
            assert readelf_result['frame_entries'] == 3
        if name.startswith('full'):
            assert readelf_result['variable_dies'] > 0
            assert readelf_result['parameter_dies'] > 0
            assert readelf_result['bool_byte_size_1']
    results.append({'mode': name, 'commands': commands, 'object': obj,
        'readelf': readelf_result,
        'cfi_sections': re.findall(r'\.cfi_sections[^\n]*', assembly),
        'cantunwind_directives': assembly.count('.cantunwind'),
        'cu_metadata': re.findall(r'!DICompileUnit\([^\n]*', ir),
        'bool_type_metadata': re.findall(r'!DIBasicType\(name: "_Bool"[^\n]*', ir),
        'local_variables': ir.count('!DILocalVariable(')})

result = {'status': 'PASS', 'kind': 'clang-control-objects-only',
          'compiler': subprocess.check_output([clang, '--version']).decode('utf-8', errors='replace'),
          'limitations': ['Clang C control, not Luch compiler',
                          'Local Clang 22 differs from intended LLVM 23',
                          'No final ELF link, no DWARF verifier, no GDB ARM execution or board'],
          'results': results}
(here / 'clang-arm-result.json').write_text(json.dumps(result, indent=2) + '\n', encoding='utf-8')
for result in results:
    print(json.dumps({'mode': result['mode'], 'cfi_sections': result['cfi_sections'],
                      'locals': result['local_variables'],
                      'emitted_dies': result['readelf'],
                      'undefined_symbols': result['object']['undefined_symbols'],
                      'debug_frame': any(s['name'] == '.debug_frame' for s in result['object']['sections'])}))
