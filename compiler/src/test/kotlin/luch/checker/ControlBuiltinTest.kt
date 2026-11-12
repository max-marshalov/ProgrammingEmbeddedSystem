package luch.checker

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ControlBuiltinTest {
    @TempDir lateinit var temp: Path
    private fun compile(source: String) = Compiler.compile(temp.resolve("main.luch").toString(), source.toByteArray())
    private fun ok(source: String) = assertInstanceOf(CompileResult.Success::class.java, compile(source), source).llvmIr
    private fun bad(source: String, code: String) {
        val result = assertInstanceOf(CompileResult.Failure::class.java, compile(source), source)
        assertTrue(result.diagnostics.any { it.code == code }, result.toString())
    }

    @Test fun `barriers and interrupt signatures are checked and never folded`() {
        val ir = ok("fn f() { @dsb(); @isb(); let s: u32 = @irq_save(); @irq_restore(s); } fn mask() -> u32 { return @irq_save(); }")
        assertTrue(ir.contains("dsb sy")); assertTrue(ir.contains("isb sy"))
        for (name in listOf("@dsb", "@isb", "@irq_save", "@trap", "@unreachable")) {
            bad("fn f() { $name(1); }", "WRONG_ARGUMENT_COUNT")
        }
        bad("fn f() { @irq_restore(); }", "WRONG_ARGUMENT_COUNT")
        bad("fn f() { @irq_restore(1i32); }", "TYPE_MISMATCH")
        bad("fn f() { let s: i32 = @irq_save(); }", "TYPE_MISMATCH")
        for (call in listOf("@dsb()", "@isb()", "@irq_restore(0)", "@trap()", "@unreachable()"))
            bad("fn f() { let x: u32 = $call; }", "VOID_VALUE")
        bad("const X: u32 = @irq_save();", "NON_CONSTANT_INITIALIZER")
    }

    @Test fun `terminal builtins close returns branches loops and borrow paths`() {
        ok("fn f(b: bool) -> i32 { if b { (@trap()); } else { @unreachable(); } }")
        ok("fn f() -> i32 { for (@trap(); false; ) { break; } }")
        ok("fn f() -> i32 { for (;; @unreachable()) { continue; } }")
        ok("fn f(x: i32, b: bool) { let m: mref i32 = mref x; if b { let n: mref i32 = m; @trap(); } *m = 2; }")
        bad("fn f(b: bool) -> i32 { if b { @trap(); } }", "MISSING_RETURN")
        bad("fn f() -> i32 { @dsb(); }", "MISSING_RETURN")
        bad("fn f() { let x: i32 = 1; let m: mref i32 = mref x; let n: mref i32 = m; *m = 1; @trap(); }", "USE_AFTER_MOVE")
    }

    @Test fun `manual interrupt control is forbidden directly inside critical`() {
        bad("fn f() { @critical { @irq_save(); } }", "IRQ_CONTROL_IN_CRITICAL")
        bad("fn f() { @critical { @critical { @irq_restore(1); } } }", "IRQ_CONTROL_IN_CRITICAL")
        ok("fn f() { @critical { @dsb(); @isb(); @trap(); } }")
    }

    @Test fun `critical rejects transitive recursive and imported enabling effects`() {
        bad("fn enable() { @irq_restore(0); } fn call() { enable(); } fn f() { @critical { call(); } }", "IRQ_ENABLE_IN_CRITICAL")
        bad("fn a(n: u32) { if n == 0 { @irq_restore(0); return; } b(n-1); } fn b(n: u32) { a(n); } fn f() { @critical { b(2); } }", "IRQ_ENABLE_IN_CRITICAL")
        bad("fn restore(s: u32) { @irq_restore(s); } fn f() { @critical { restore(0); } }", "IRQ_ENABLE_IN_CRITICAL")
        Files.writeString(temp.resolve("irq.luch"), "pub fn enable() { @irq_restore(0); }")
        bad("import irq; fn f() { @critical { irq.enable(); } }", "IRQ_ENABLE_IN_CRITICAL")
    }

    @Test fun `safe helpers and nonexecuted size paths remain valid`() {
        ok("fn safe() { @irq_restore(1); } fn nested() { @critical { safe(); } } fn f() { @critical { nested(); } }")
        ok("fn index() -> u32 { @irq_restore(0); return 0; } fn f() { let a: u32[2] = [0; 2]; @critical { @size_of(a[index()]); } }")
        bad("fn index() -> u32 { @irq_restore(0); return 0; } fn f() { let a: u32[2] = [0; 2]; @critical { @addr_of(a[index()]); } }", "IRQ_ENABLE_IN_CRITICAL")
    }

    @Test fun `balanced helpers are safe unless saved state is mutated or escapes`() {
        ok("fn helper() { let s: u32 = @irq_save(); let copy: u32 = s; @irq_restore(copy); } fn f() { @critical { helper(); } }")
        ok("fn helper() { @irq_restore(@irq_save()); } fn f() { @critical { helper(); } }")
        bad("fn helper() { let s: u32 = @irq_save(); s = 0; @irq_restore(s); } fn f() { @critical { helper(); } }", "IRQ_ENABLE_IN_CRITICAL")
        bad("fn edit(x: mref u32) { *x = 0; } fn helper() { let s: u32 = @irq_save(); edit(mref s); @irq_restore(s); } fn f() { @critical { helper(); } }", "IRQ_ENABLE_IN_CRITICAL")
        bad("fn helper() { let s: u32 = @irq_save(); @write_volatile_u32(@addr_of(s), 0); @irq_restore(s); } fn f() { @critical { helper(); } }", "IRQ_ENABLE_IN_CRITICAL")
        bad("fn helper() { let s: u32 = @irq_save(); { let s: u32 = 0; @irq_restore(s); } @irq_restore(s); } fn f() { @critical { helper(); } }", "IRQ_ENABLE_IN_CRITICAL")
    }
}
