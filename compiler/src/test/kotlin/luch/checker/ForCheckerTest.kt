package luch.checker

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ForCheckerTest {
    private fun accepts(source: String) = assertInstanceOf(
        CompileResult.Success::class.java, Compiler.compile("test.luch", source.toByteArray()), source,
    )

    private fun rejects(source: String, code: String, token: String? = null) {
        val result = assertInstanceOf(CompileResult.Failure::class.java,
            Compiler.compile("test.luch", source.toByteArray()), source)
        val diagnostic = result.diagnostics.firstOrNull { it.code == code }
        assertNotNull(diagnostic, result.toString())
        if (token != null) {
            val span = diagnostic!!.span
            assertEquals(token, String(source.toByteArray().copyOfRange(span.start, span.end)))
        }
    }

    @Test fun `initializer scope shadows outer binding but does not escape`() {
        accepts("fn f(i: i32) -> i32 { for (let i: bool = i > 0; i; i = false) {} return i; }")
        accepts("fn f() { for (let i: i32 = 0; i < 2; i = i + 1) { let i: bool = true; } }")
        accepts("static i: u32 = 4u32; fn f() { for (let i: bool = true; i; i = false) {} i = 5u32; }")
        rejects("fn f() { for (let i: i32 = 0; i < 2; i = i + 1) {} i; }", "UNKNOWN_NAME", "i")
        rejects("fn f() { for (let i: i32 = i;;) {} }", "UNKNOWN_NAME", "i")
        rejects("fn f() { for (;;j = 1) { let j: i32 = 0; } }", "UNKNOWN_NAME", "j")
        rejects("fn f() { for (;j > 0;) { let j: i32 = 0; } }", "UNKNOWN_NAME", "j")
        rejects("fn f() { for (let i: i32 = 0; false;) {} for (;i > 0;) {} }", "UNKNOWN_NAME", "i")
    }

    @Test fun `checks types calls and assignments in every header part`() {
        accepts("fn tick() {} fn f() { for (tick();;tick()) { break; } }")
        rejects("fn f() { for (;1;) {} }", "TYPE_MISMATCH", "1")
        rejects("fn f() { for (let i: bool = 0;;) {} }", "TYPE_MISMATCH", "0")
        rejects("fn f() { for (let i: i32 = 0;;i = true) {} }", "TYPE_MISMATCH", "true")
        rejects("fn f() { for (missing();;) {} }", "UNKNOWN_FUNCTION", "missing")
        rejects("fn f() { for (;;missing()) {} }", "UNKNOWN_FUNCTION", "missing")
        rejects("fn f() { for (;false;missing()) {} }", "UNKNOWN_FUNCTION", "missing")
        rejects("fn f() { for (;false;) { missing(); } }", "UNKNOWN_FUNCTION", "missing")
        rejects("fn tick() {} fn f() { for (;tick();) {} }", "VOID_VALUE", "tick()")
        rejects("fn f() { for (;;) { break; } continue; }", "CONTINUE_OUTSIDE_LOOP")
        rejects("fn f() { for (;;) { break; } break; }", "BREAK_OUTSIDE_LOOP")
    }

    @Test fun `flow distinguishes infinite loops returns and nearest loop breaks`() {
        accepts("fn f() -> i32 { for (;;) {} }")
        accepts("fn f() -> i32 { for (;true;) { continue; } }")
        accepts("fn f() -> i32 { for (;;) { return 3; } }")
        accepts("fn f() -> i32 { for (;;) { if false { break; } } }")
        accepts("fn f() -> i32 { for (;;) { while true { break; } for (;;) { break; } } }")
        accepts("fn f() -> i32 { while true { for (;;) { break; } } }")
        rejects("fn f() -> i32 { for (;;) { break; } }", "MISSING_RETURN")
        rejects("fn f() -> i32 { for (;false;) { return 1; } }", "MISSING_RETURN")
        rejects("fn f(b: bool) -> i32 { for (;b;) { return 1; } }", "MISSING_RETURN")
        rejects("fn f() -> i32 { for (;;) { while true { break; } break; } }", "MISSING_RETURN")
        rejects("fn f() -> i32 { for (;;) { return true; } }", "TYPE_MISMATCH", "true")
    }
}
