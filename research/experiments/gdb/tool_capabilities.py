"""Read-only tool capability audit; does not install or run target firmware."""
import json
from pathlib import Path
import shutil
import subprocess

names = ['clang', 'llc', 'ld.lld', 'llvm-objcopy', 'llvm-dwarfdump',
         'llvm-readelf', 'llvm-objdump', 'qemu-system-arm', 'openocd',
         'arm-none-eabi-gdb', 'gdb', 'kotlinc']
results = []
for name in names:
    executable = shutil.which(name)
    item = {'name': name, 'path': executable, 'found_on_path': executable is not None}
    if executable:
        commands = [[executable, '--version']]
        if name in ('gdb', 'arm-none-eabi-gdb'):
            commands += [[executable, '--batch', '--nx', '-ex', 'show configuration'],
                         [executable, '--batch', '--nx', '-ex', 'set architecture arm',
                          '-ex', 'show architecture'],
                         [executable, '--batch', '--nx', '-ex',
                          'python import sys; print(sys.version)']]
        item['probes'] = []
        for command in commands:
            try:
                proc = subprocess.run(command, capture_output=True, timeout=15)
                item['probes'].append({'argv': command, 'exit_code': proc.returncode,
                    'stdout': proc.stdout.decode('utf-8', errors='replace'),
                    'stderr': proc.stderr.decode('utf-8', errors='replace')})
            except (OSError, subprocess.TimeoutExpired) as error:
                item['probes'].append({'argv': command, 'error': str(error)})
    results.append(item)

output = {'kind': 'local-host-capability-audit', 'client_date': '2026-10-29',
          'limitations': ['PATH discovery only; not a full software inventory',
                          'No firmware load, QEMU run or STM32 connection'],
          'tools': results}
path = Path(__file__).with_name('tool-capabilities-result.json')
path.write_text(json.dumps(output, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
print(json.dumps({'result_file': str(path), 'tools_on_path':
                 [item['name'] for item in results if item['found_on_path']]}))
