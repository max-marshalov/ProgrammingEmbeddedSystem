"""Build the flash ELF with native Python, Java and the project's LLVM 23.1."""
import os
from pathlib import Path
import re
import shutil
import struct
import subprocess


here = Path(__file__).resolve().parent
root = here.parents[1]
build = here / "build"
runtime = root / "compiler/runtime"
board = here.parent / "f4discovery-debugger/runtime"
local_llvm = root / ".tools/llvm-23.1/bin" if os.name == "nt" else Path("/usr/lib/llvm-23/bin")
llvm = Path(os.environ.get("LUCH_LLVM_BIN", local_llvm))
jar = Path(os.environ.get("LUCH_JAR", root / "compiler/target/compiler-0.1.0-SNAPSHOT.jar"))


def run(*args):
    subprocess.run(args, cwd=here, check=True)


def build_firmware():
    if not jar.is_file():
        raise SystemExit(f"Build the Luch compiler first (see compiler/README.md): {jar}")
    tools = {}
    for name in ("clang", "ld.lld", "llvm-objcopy"):
        tool = shutil.which(name, path=str(llvm))
        if not tool or not re.search(r"\b23\.1\.", subprocess.check_output([tool, "--version"], text=True)):
            raise SystemExit(f"Expected LLVM 23.1 {name} in {llvm}. Set LUCH_LLVM_BIN.")
        tools[name] = tool
    verify = shutil.which("llvm-dwarfdump", path=str(llvm)) or shutil.which("llvm-dwarfdump")
    if not verify:
        raise SystemExit("Install llvm-dwarfdump or add it to PATH.")
    build.mkdir(exist_ok=True)
    shutil.copyfile(runtime / "rtos_debug.luch", build / "rtos_debug.luch")
    run("java", "-jar", jar, here / "main.luch", "--profile", "flash", "-g", "-o", build / "main.ll")
    flags = ["--target=armv7em-none-eabihf", "-mcpu=cortex-m4", "-mthumb", "-mfpu=fpv4-sp-d16",
             "-mfloat-abi=hard", "-ffreestanding", "-fno-builtin", "-fno-stack-protector",
             "-ffunction-sections", "-fdata-sections"]
    objects = []
    for src, extra in [(build / "main.ll", ["-x", "ir", "-O0"]), (here / "board.c", ["-O0"]),
                       (here / "stack.S", []), (board / "vectors.S", []),
                       (runtime / "startup.c", ["-Os", "-DLUCH_DEBUG_CFI=1", "-Dluch_main=demo_dispatch"])]:
        obj = build / (src.stem + ".o")
        run(tools["clang"], *flags, "-g", "-gdwarf-4", *extra, "-c", src, "-o", obj)
        objects.append(obj)
    linked = build / "linked.elf"
    elf, binary = build / "debug-lab.elf", build / "debug-lab.bin"
    run(tools["ld.lld"], "-T", board / "flash.ld", "--gc-sections", "--no-undefined",
        "-z", "dead-reloc-in-nonalloc=.debug_*=0xffffffff",
        "-z", "dead-reloc-in-nonalloc=.debug_ranges=0xfffffffe",
        "-z", "dead-reloc-in-nonalloc=.debug_loc=0xfffffffe", *objects, "-o", linked)
    run(tools["llvm-objcopy"], "--strip-unneeded-symbol=__aeabi_unwind_cpp_pr0",
        "--strip-unneeded-symbol=__aeabi_unwind_cpp_pr1", linked, elf)
    run(verify, "--verify", elf)
    run(tools["llvm-objcopy"], "-O", "binary", elf, binary)
    image = binary.read_bytes()
    sp, reset = struct.unpack_from("<II", image)
    if sp != 0x20020000 or not reset & 1 or not 0x08000000 <= reset - 1 < 0x08000000 + len(image):
        raise SystemExit("Invalid F407 reset vectors")
    print(f"{elf}\n{len(image)} bytes, SP={sp:#010x}, reset={reset:#010x}")


if __name__ == "__main__":
    build_firmware()
