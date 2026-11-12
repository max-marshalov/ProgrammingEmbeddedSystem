package luch.checker

import luch.Compiler
import luch.CompileResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class SwitchCheckerTest {
    private fun ok(source: String) = assertInstanceOf(CompileResult.Success::class.java,
        Compiler.compile("test.luch", source.toByteArray()), source)
    private fun bad(source: String, code: String, text: String? = null) {
        val result = assertInstanceOf(CompileResult.Failure::class.java,
            Compiler.compile("test.luch", source.toByteArray()), source)
        val diagnostic = result.diagnostics.firstOrNull { it.code == code }
        assertNotNull(diagnostic, "$source: $result")
        if (text != null) assertTrue(diagnostic!!.message.contains(text), result.toString())
    }

    @Test fun `accepts bool integer enum and constant expression labels`() {
        ok("const YES: bool = true; fn f(b: bool) { switch b { YES => {} false => {} } }")
        ok("const N: i32 = M + 1; const M: i32 = 2; fn f(x: i32) { switch x { N | (1 | 4) => {} _ => {} }; }")
        ok("enum E { A, B = 4, C } const CHOICE: E = E::B; fn f(x: E) { switch x { E::A | CHOICE => {} E::C => {} } }")
        ok("fn f(x: u32) { switch x { 0u32 | 4294967295u32 => {} _ => {} } }")
        ok("fn f(b: bool) { switch b { true | true => {} false => {} _ => {} } }")
        ok("const default: i32 = 0; fn f(x: i32) { switch x { default => {} _ => {} } }")
    }

    @Test fun `checks complete integer domains without iterating u32`() {
        val u8 = (0..255).joinToString(" | ") { "${it}u8" }
        val i8 = (-128..127).joinToString(" | ") { "${it}i8" }
        ok("fn f(x: u8) { switch x { $u8 => {} } }")
        ok("fn f(x: i8) { switch x { $i8 => {} } }")
        bad("fn f(x: u8) { switch x { ${(0..254).joinToString(" | ") { "${it}u8" }} => {} } }", "NON_EXHAUSTIVE_SWITCH", "255")
        bad("fn f(x: u32) { switch x { 0u32 | 4294967295u32 => {} } }", "NON_EXHAUSTIVE_SWITCH", "1")
        bad("fn f(x: bool) { switch x { true => {} } }", "NON_EXHAUSTIVE_SWITCH", "false")
        bad("enum E { A, B } fn f(x: E) { switch x { E::A => {} } }", "NON_EXHAUSTIVE_SWITCH", "B")
        bad("fn f() { switch true { true => {} } }", "NON_EXHAUSTIVE_SWITCH")
        bad("fn f(x: i32) { switch x {} }", "NON_EXHAUSTIVE_SWITCH")
    }

    @Test fun `rejects wrong label types ranges nonconstant labels and duplicates`() {
        for ((source, code) in listOf(
            "fn f(x: u8) { switch x { 1 => {} _ => {} } }" to "TYPE_MISMATCH",
            "fn f(x: bool) { switch x { 0 => {} _ => {} } }" to "TYPE_MISMATCH",
            "fn f(x: i8) { switch x { 128i8 => {} _ => {} } }" to "LITERAL_OUT_OF_RANGE",
            "fn f(x: i32) { switch x { x => {} _ => {} } }" to "NON_CONSTANT_CASE",
            "static N: i32 = 1; fn f(x: i32) { switch x { N => {} _ => {} } }" to "NON_CONSTANT_CASE",
            "fn g() -> i32 { return 1; } fn f(x: i32) { switch x { g() => {} _ => {} } }" to "NON_CONSTANT_CASE",
            "const N: i32 = 1; fn f(x: i32) { switch x { N => {} 1 => {} _ => {} } }" to "DUPLICATE_CASE",
            "fn f(x: i32) { switch x { 1 + 1 => {} 2 => {} _ => {} } }" to "DUPLICATE_CASE",
            "fn f(x: bool) { switch x { true => {} true => {} false => {} } }" to "DUPLICATE_CASE",
            "enum E { A } enum F { A } fn f(x: E) { switch x { F::A => {} _ => {} } }" to "TYPE_MISMATCH",
        )) bad(source, code)
    }

    @Test fun `rejects invalid selectors and wildcard positions`() {
        bad("fn f(x: float) { switch x { _ => {} } }", "INVALID_SWITCH_TYPE")
        bad("fn g() {} fn f() { switch g() { _ => {} } }", "VOID_VALUE")
        bad("fn f(x: i32) { switch x { default => {} _ => {} } }", "UNKNOWN_NAME")
        bad("fn f(x: bool) { switch x { _ => {} true => {} } }", "INVALID_DEFAULT")
        bad("fn f(x: bool) { switch x { _ => {} _ => {} } }", "DUPLICATE_DEFAULT")
    }

    @Test fun `switch does not catch break or continue and scopes are independent`() {
        bad("fn f(x: bool) { switch x { true => { break; } false => {} } }", "BREAK_OUTSIDE_LOOP")
        bad("fn f(x: bool) { switch x { true => { continue; } false => {} } }", "CONTINUE_OUTSIDE_LOOP")
        bad("fn f(x: bool) { switch x { true => { let n: i32 = 1; } false => { n; } } }", "UNKNOWN_NAME")
        bad("fn f(x: bool) { switch x { true => { let n: i32 = 1; } false => {} } n; }", "UNKNOWN_NAME")
        bad("const N: i32 = 1; fn f(x: i32) { let N: i32 = 2; switch x { N => {} _ => {} } }", "NON_CONSTANT_CASE")
        ok("fn f(x: bool) { while true { switch x { true => { break; } false => { continue; } } } }")
    }

    @Test fun `return flow respects coverage constants redundant wildcard and outer loops`() {
        ok("fn f(x: bool) -> i32 { switch x { true => { return 1; } false => { return 0; } } }")
        ok("fn f(x: bool) -> i32 { switch x { true => { return 1; } false => { return 0; } _ => {} } }")
        ok("fn f() -> i32 { switch true { true => { return 1; } false => {} } }")
        bad("fn f(x: bool) -> i32 { switch x { true => { return 1; } false => {} } }", "MISSING_RETURN")
        bad("fn f(x: bool) -> i32 { while true { switch x { true => { break; } false => { continue; } } } }", "MISSING_RETURN")
        ok("fn f(x: bool) -> i32 { while true { switch x { true => { continue; } false => { continue; } _ => { break; } } } }")
        ok("fn f(x: bool) -> i32 { while true { switch x { true => { while true { break; } } false => {} } } }")
        bad("fn f() { switch true { true => {} false => { missing; } } }", "UNKNOWN_NAME")
    }
}
