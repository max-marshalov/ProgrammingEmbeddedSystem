#!/usr/bin/env python3
"""MI transcript fixture for lifecycle and SVD tests; never opens a target."""
import json
from pathlib import Path
import re
import sys
import time

def console(text):
    print("~" + json.dumps(text), flush=True)

next_breakpoint = 1
for line in sys.stdin:
    token, command = re.fullmatch(r"(\d+)(.*)",line.rstrip()).groups()
    with Path("commands.log").open("a") as log:
        print(command,file=log)
    result = "done"
    if command.startswith("-file-list-exec-source-files"):
        result += ',files=[{file="main.luch"}]'
    elif command.startswith("-target-select"):
        print(token + "^connected", flush=True)
        if Path("connect-thread-state").exists():
            continue
        # Backends can confirm the connection before the first stop record.
        time.sleep(0.05)
        print('*stopped,reason="signal-received",thread-id="1"',flush=True)
        continue
    elif command == "-thread-info" and Path("connect-thread-state").exists():
        state = Path("connect-thread-state").read_text().strip()
        result += f',threads=[{{id="7",state="{state}"}}],current-thread-id="7"'
    elif command == "-target-download":
        print(token + '+download,{section=".isr_vector",section-size="392",total-size="32421"}', flush=True)
        print(token + '+download,{section=".isr_vector",section-sent="392",section-size="392",total-sent="392",total-size="32421"}', flush=True)
        if Path("download-error").exists():
            result = 'error,msg="Flash write failed"'
    elif "compare-sections" in command:
        console("Section .vectors, range 0x08000000 -- 0x08000010: matched.\n")
        console("Section .text: "+("MIS-MATCHED!" if Path("mismatch").exists() else "matched.")+"\n")
    elif command.startswith("-break-insert"):
        if command in ('-break-insert "main"', '-break-insert -t "main"', '-break-insert "main.luch:74"'):
            result += f',bkpt={{number="{next_breakpoint}",addr="0x08000100",fullname="main.luch",line="74"}}'
            next_breakpoint += 1
        else:
            result = 'error,msg="Unknown breakpoint location"'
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
        value = {"0xe000ed28":0x8200, "0xe000ed2c":0x40000000, "0xe000ed38":0x20000030,
                 "0xe000ed24":0, "0xe000ed30":0, "0x40020c14":1}.get(addr)
        if value is None or count != "4":
            result = 'error,msg="Unexpected memory read"'
        else:
            result+=f',memory=[{{begin="{addr}",contents="{value.to_bytes(4,"little").hex()}"}}]'
    print(token+"^"+result,flush=True)
