import json
import re
import subprocess
from pathlib import Path

root = Path('compiler').resolve()
work = root / 'target/language-roadmap-audit'
work.mkdir(parents=True, exist_ok=True)
cases = {
    'entry_void': 'fn main() -> void {}',
    'string_literal': 'fn main() { let s: str = "я"; }',
    'dsb': 'fn main() { @dsb(); }',
    'isb': 'fn main() { @isb(); }',
    'irq': 'fn main() { let saved: u32 = @irq_save(); @irq_restore(saved); }',
    'trap': 'fn main() { @trap(); }',
    'unreachable': 'fn f() -> i32 { @unreachable(); } fn main() {}',
    'isr_const': 'import stdlib; const V: stdlib.Irq = stdlib.Irq::SysTick; #[isr(V)] fn tick() {} fn main() {}',
    'irq_nmi': 'import stdlib; #[isr(stdlib.Irq::NMI)] fn tick() {} fn main() {}',
    'irq_uart7': 'import stdlib; #[isr(stdlib.Irq::UART7)] fn tick() {} fn main() {}',
    'float_extension': 'fn main() { let f: float = 1.0; }',
    'atomic_extension': 'static A: atomic_u32 = 0u32; fn main() { @atomic_store(A, 1u32); }',
}
results = []
for name, source in cases.items():
    directory = work / name
    directory.mkdir(exist_ok=True)
    path = directory / 'main.luch'
    path.write_text(source, encoding='utf-8')
    if name.startswith('irq_') and name not in ('irq',):
        variant = 'NMI = 2' if name == 'irq_nmi' else 'UART7 = 98'
    else:
        variant = 'SysTick = 15'
    (directory / 'stdlib.luch').write_text('pub enum Irq { ' + variant + ' }', encoding='utf-8')
    result = subprocess.run(['java', '-jar', str(root / 'target/compiler-0.1.0-SNAPSHOT.jar'),
                             str(path), '-o', str(directory / 'out.ll')], capture_output=True, text=True, timeout=30)
    row = {'case': name, 'exit': result.returncode, 'codes': sorted(set(re.findall(r': ([A-Z_]+):', result.stderr))), 'source': source}
    results.append(row)
    print(json.dumps(row, ensure_ascii=False), flush=True)
(work / 'results.json').write_text(json.dumps(results, ensure_ascii=False, indent=2), encoding='utf-8')
