#!/usr/bin/env python3
"""MI transcript fixture for lifecycle and SVD tests; never opens a target."""
import json
from pathlib import Path
import re
import sys

def console(text):
    print("~" + json.dumps(text), flush=True)

for line in sys.stdin:
    token, command = re.fullmatch(r"(\d+)(.*)",line.rstrip()).groups()
    with Path("commands.log").open("a") as log:
        print(command,file=log)
    result = "done"
    if command.startswith("-file-list-exec-source-files"):
        result += ',files=[{file="main.luch"}]'
    elif command.startswith("-target-select"):
        print('*stopped,reason="signal-received",thread-id="1"',flush=True)
        result="connected"
    elif command == "-target-download":
        print(token + '+download,{section=".isr_vector",section-size="392",total-size="32421"}', flush=True)
        print(token + '+download,{section=".isr_vector",section-sent="392",section-size="392",total-sent="392",total-size="32421"}', flush=True)
        if Path("download-error").exists():
            result = 'error,msg="Flash write failed"'
    elif "compare-sections" in command:
        console("Section .vectors, range 0x08000000 -- 0x08000010: matched.\n")
        console("Section .text: "+("MIS-MATCHED!" if Path("mismatch").exists() else "matched.")+"\n")
    elif command.startswith("-break-insert"):
        result+=',bkpt={number="1",addr="0x08000100"}'
    elif command.startswith("-stack-info-frame"):
        result+=',frame={addr="0x08000100"}'
    elif command.startswith("-exec-continue"):
        print('*running,thread-id="all"',flush=True)
        result="running"
    elif command.startswith("-exec-interrupt"):
        if Path("hit-during-interrupt").exists():
            print('*stopped,reason="breakpoint-hit",bkptno="7",thread-id="1"',flush=True)
        else:
            print('*stopped,reason="signal-received",signal-name="SIGINT",thread-id="1"',flush=True)
    elif command.startswith("-data-read-memory-bytes"):
        _, addr, count = command.split()
        value = {"0xe000ed28":0x8200, "0xe000ed2c":0x40000000, "0xe000ed38":0x20000030}.get(addr,1)
        result+=f',memory=[{{begin="{addr}",contents="{value.to_bytes(int(count),"little").hex()}"}}]'
    print(token+"^"+result,flush=True)
