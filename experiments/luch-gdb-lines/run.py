"""Reproduce the stock vs annotated-IR control on Linux, from any working directory."""
import argparse
from pathlib import Path
import subprocess
import tempfile
import time


HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
SOURCE = (HERE / "main.luch").relative_to(ROOT).as_posix()


def run(*command):
    return subprocess.run(command, cwd=ROOT, capture_output=True, text=True,
                          timeout=120, check=True).stdout


def annotate(ir):
    # This fixture pins its three stores and return by exact IR text.
    # Fail on emitter drift instead of silently assigning a line to the wrong op.
    locations = {
        "define void @luch_main() {": "define void @luch_main() noinline optnone !dbg !4 {",
        "  store i32 7, ptr %v0": "  store i32 7, ptr %v0, !dbg !10\n"
                                  "  #dbg_declare(ptr %v0, !8, !DIExpression(), !10)",
        "  store i32 8, ptr %v0": "  store i32 8, ptr %v0, !dbg !11",
        "  store i32 9, ptr %v0": "  store i32 9, ptr %v0, !dbg !12",
        "  ret void": "  ret void, !dbg !13",
    }
    lines = ir.splitlines()
    for instruction in locations:
        if lines.count(instruction) != 1:
            raise ValueError(f"Expected one fixture instruction: {instruction}")
    return "\n".join(locations.get(line, line) for line in lines) + f'''
!llvm.dbg.cu = !{{!0}}
!llvm.module.flags = !{{!2, !3}}
!0 = distinct !DICompileUnit(language: DW_LANG_C99, file: !1, producer: "Luch research control", isOptimized: false, runtimeVersion: 0, emissionKind: FullDebug)
!1 = !DIFile(filename: "{SOURCE}", directory: ".")
!2 = !{{i32 2, !"Dwarf Version", i32 4}}
!3 = !{{i32 2, !"Debug Info Version", i32 3}}
!4 = distinct !DISubprogram(name: "main", linkageName: "luch_main", scope: !1, file: !1, line: 1, type: !5, scopeLine: 1, spFlags: DISPFlagDefinition, unit: !0)
!5 = !DISubroutineType(types: !6)
!6 = !{{null}}
!7 = !DIBasicType(name: "u32", size: 32, encoding: DW_ATE_unsigned)
!8 = !DILocalVariable(name: "count", scope: !4, file: !1, line: 2, type: !7)
!10 = !DILocation(line: 2, column: 5, scope: !4)
!11 = !DILocation(line: 3, column: 5, scope: !4)
!12 = !DILocation(line: 4, column: 5, scope: !4)
!13 = !DILocation(line: 5, column: 1, scope: !4)
'''


def observe(work, qemu, gdb):
    endpoint = work / "gdb.sock"
    image = work / "control.bin"
    with subprocess.Popen([qemu, "-M", "netduinoplus2", "-display", "none",
                           "-monitor", "none", "-serial", "none", "-S",
                           "-gdb", f"unix:{endpoint},server=on,wait=off",
                           "-device", f"loader,file={image},addr=0,force-raw=on",
                           "-device", f"loader,file={image},addr=0x20000000,force-raw=on"]) as vm:
        try:
            deadline = time.monotonic() + 10
            while not endpoint.exists():
                if vm.poll() is not None or time.monotonic() > deadline:
                    raise RuntimeError("QEMU gdbstub did not start")
                time.sleep(0.05)
            commands = [f"target remote {endpoint}", f"break {SOURCE}:3", "continue",
                        "python assert gdb.selected_frame().find_sal().line == 3",
                        f"python assert gdb.selected_frame().find_sal().symtab.filename.endswith('{SOURCE}')",
                        "print count", "python assert int(gdb.parse_and_eval('count')) == 7",
                        "next", "python assert gdb.selected_frame().find_sal().line == 4",
                        "print count", "python assert int(gdb.parse_and_eval('count')) == 8",
                        "disconnect"]
            script = work / "session.gdb"
            script.write_text("\n".join(commands) + "\n", encoding="utf-8")
            print(run(gdb, "-nx", "-batch", work / "control.elf", "-x", script))
        finally:
            if vm.poll() is None:
                vm.terminate()
                try:
                    vm.wait(timeout=5)
                except subprocess.TimeoutExpired:
                    vm.kill()


def verify_elf(dump, elf):
    verification = subprocess.run([dump, "--verify", elf], capture_output=True,
                                  text=True, timeout=30)
    if verification.returncode == 0:
        print(f"{elf.name}: whole-ELF DWARF verification passed.")
        return []
    summary = [line for line in verification.stdout.splitlines()
               if line.startswith("error:") and "occurred " in line]
    if not summary:
        raise RuntimeError(f"Unexpected verifier output for {elf.name}: {verification.stderr}")
    print(f"{elf.name}: whole-ELF verification FAILED. " + " ".join(summary))
    return summary


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", required=True, type=Path)
    parser.add_argument("--llvm-bin", default="/usr/lib/llvm-23/bin", type=Path)
    parser.add_argument("--gdb", default="gdb-multiarch")
    parser.add_argument("--qemu", default="qemu-system-arm")
    args = parser.parse_args()
    compiler = ["java", "-jar", args.jar.resolve(), SOURCE, "--profile", "qemu"]
    llvm = args.llvm_bin.resolve()
    runtime = ROOT / "compiler/runtime"
    with tempfile.TemporaryDirectory(prefix="luch-lines-") as directory:
        work = Path(directory)
        ir = work / "program.ll"
        run(*compiler, "-o", ir)
        run(*compiler, "--runtime", runtime, "--llvm-bin", llvm, "-o", work / "stock.bin")
        dump = llvm / "llvm-dwarfdump"
        baseline_errors = verify_elf(dump, work / "stock.elf")
        rows = run(dump, "--debug-line", work / "stock.elf")
        if "startup.c" not in rows or "main.luch" in rows:
            raise RuntimeError("Stock source-line baseline changed")
        print("Stock line table: startup.c present, main.luch absent.")

        ir.write_text(annotate(ir.read_text(encoding="utf-8")), encoding="utf-8")
        helper = work / "build-control.jar"
        jar = args.jar.resolve()
        run("kotlinc", HERE / "BuildControl.kt", "-classpath", jar, "-d", helper)
        run("java", "-cp", f"{helper}:{jar}", "BuildControlKt", ir, runtime, llvm, work)
        # Check the Luch control unit in isolation and compare the linked-image diagnostics.
        obj = work / "control.o"
        run(llvm / "clang", "--target=armv7em-none-eabihf", "-mcpu=cortex-m4", "-mthumb",
            "-mfpu=fpv4-sp-d16", "-mfloat-abi=hard", "-Os", "-c", ir, "-o", obj)
        run(dump, "--verify", obj)
        print("Annotated Luch object: DWARF verification passed.")
        if verify_elf(dump, work / "control.elf") != baseline_errors:
            raise RuntimeError("The whole-ELF verifier diagnostics changed with Luch metadata")
        rows = run(dump, "--debug-line", work / "control.elf")
        if "main.luch" not in rows:
            raise RuntimeError("Control ELF has no main.luch line table")
        observe(work, args.qemu, args.gdb)


if __name__ == "__main__":
    try:
        main()
    except subprocess.CalledProcessError as error:
        raise SystemExit(f"{error.cmd[0]} exited {error.returncode}\n{error.stdout}\n{error.stderr}")
