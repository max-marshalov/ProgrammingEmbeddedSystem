"""Run a board check from the repository root with a wall-clock deadline."""
import argparse
import os
from pathlib import Path
import subprocess
import sys

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("check", choices=("verify-sdk1", "verify-discovery", "start-led-button"))
script = Path(__file__).with_name(parser.parse_args().check + ".gdb")
try:
    result = subprocess.run([os.environ.get("LUCH_GDB", "gdb-multiarch"), "-nx", "-batch",
                             "-x", str(script)], timeout=90 if script.stem == "verify-sdk1" else 30)
except subprocess.TimeoutExpired:
    sys.exit("GDB timed out. Check the target state before restarting.")
sys.exit(result.returncode)
