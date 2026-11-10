"""Run the repository-pinned Hyperresearch package with installed dependencies."""
from pathlib import Path
import runpy
import sys

root = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(root / 'agents-workflow/vendor/hyperresearch/src'))
for stream in (sys.stdout, sys.stderr):
    if hasattr(stream, 'reconfigure'):
        stream.reconfigure(encoding='utf-8')
runpy.run_module('hyperresearch', run_name='__main__')
