package luch.checker

import luch.Compiler
import luch.CompileResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class AddrOfCheckerTest {
    private fun ok(source: String) = assertInstanceOf(CompileResult.Success::class.java,
        Compiler.compile("addr.luch", source.toByteArray()), source).llvmIr
    private fun bad(source: String, code: String) {
        val result = assertInstanceOf(CompileResult.Failure::class.java,
            Compiler.compile("addr.luch", source.toByteArray()), source)
        assertTrue(result.diagnostics.any { it.code == code }, "$source: $result")
    }

    @Test fun `returns u32 for all representable object types without reading object`() {
        for (type in listOf("i8", "u8", "i16", "u16", "i32", "u32", "bool", "E", "S", "S[2]", "float")) {
            val ir = ok("enum E { A } struct S { x: i32 } fn f(x: $type) -> u32 { return @addr_of(x); }")
            assertTrue(ir.contains("ptrtoint ptr"), ir)
            assertFalse(ir.contains(" = load "), ir)
        }
        bad("fn f(x: i32) -> i32 { return @addr_of(x); }", "TYPE_MISMATCH")
        bad("fn f(x: i32) { let a: u8 = @addr_of(x); }", "TYPE_MISMATCH")
    }

    @Test fun `requires exactly one lvalue and rejects temporary or const roots`() {
        val prefix = "struct S { x: i32, a: u8[2] } const C: S = S { x: 1, a: [0; 2] }; fn make() -> S { return C; } "
        for (arg in listOf("1", "true", "[1, 2]", "S { x: 1, a: [0; 2] }", "make()", "make().x", "make().a[0]", "C", "C.x", "(C).a[0]"))
            bad(prefix + "fn f() { @addr_of($arg); }", "INVALID_LVALUE")
        bad("fn f() { @addr_of(); }", "WRONG_ARGUMENT_COUNT")
        bad("fn f(x: i32) { @addr_of(x, x); }", "WRONG_ARGUMENT_COUNT")
        bad("fn f() { @addr_of(missing); }", "UNKNOWN_NAME")
    }

    @Test fun `addresses nested fields indices static and shadowing`() {
        ok("""
            struct S { x: i32[2] } static DATA: S = S { x: [0; 2] };
            const C: i32 = 1;
            fn f(i: u8) -> u32 { let C: S = DATA; return @addr_of((C.x[i])); }
            fn g() -> u32 { return @addr_of(DATA.x[1]); }
        """.trimIndent())
        bad("fn f() { let a: i32[2] = [0; 2]; @addr_of(a[-1]); }", "INDEX_OUT_OF_BOUNDS")
        bad("fn f() { let a: i32[2] = [0; 2]; @addr_of(a[2]); }", "INDEX_OUT_OF_BOUNDS")
        bad("fn f() { let a: i32[2] = [0; 2]; @addr_of(a[true]); }", "INVALID_INDEX_TYPE")
    }

    @Test fun `address is not a constant expression in any constant context`() {
        val prefix = "static X: u32 = 0; "
        for ((tail, code) in listOf("const C: u32 = @addr_of(X);" to "NON_CONSTANT_INITIALIZER",
            "static C: u32 = @addr_of(X);" to "NON_CONSTANT_INITIALIZER",
            "fn f() { let a: u8[@addr_of(X)] = [0; 2]; }" to "INVALID_ARRAY_SIZE",
            "fn f(x: u32) { switch x { @addr_of(X) => {} _ => {} } }" to "NON_CONSTANT_CASE"))
            bad(prefix + tail, code)
    }

    @Test fun `reference storage is nonmoving and not a pointee read`() {
        ok("""
            fn f() {
                let x: i32 = 1; let m: mref i32 = mref x;
                @addr_of(m); @addr_of(*m); @addr_of(x); *m = 2;
                let r: ref i32 = ref *m;
                @addr_of(m); @addr_of(*r);
            }
        """.trimIndent())
        bad("fn f() { let x: i32 = 1; let m: mref i32 = mref x; let n: mref i32 = m; @addr_of(*m); }", "USE_AFTER_MOVE")
        // Storage still exists after move; taking its address does not read its value.
        ok("fn f() { let x: i32 = 1; let m: mref i32 = mref x; let n: mref i32 = m; @addr_of(m); *n = 2; }")
        bad("fn f() { let x: i32 = 1; let m: mref i32 = mref x; let r: ref i32 = ref *m; @addr_of(*m); }", "BORROW_BLOCKED")
    }

    @Test fun `slice descriptor and elements are objects but slice lvalues are not`() {
        ok("fn f(s: mref [i32]) -> u32 { @addr_of(s); @addr_of(s[0]); s[0] = 1; return @addr_of(s); }")
        ok("fn f(s: ref [i32]) -> u32 { return @addr_of(s[0]); }")
        bad("fn f(s: ref [i32]) { @addr_of(*s); }", "TYPE_MISMATCH")
        assertInstanceOf(CompileResult.Failure::class.java,
            Compiler.compile("addr.luch", "fn f(a: i32[2]) { @addr_of(a[..]); }".toByteArray()))
    }

    @Test fun `address evaluation still checks index reads moves and existing loans`() {
        bad("fn f() { let a: i32[2] = [0; 2]; let i: i32 = 0; let m: mref i32 = mref i; @addr_of(a[i]); }", "BORROW_CONFLICT")
        bad("fn f() { let x: i32 = 0; let m: mref i32 = mref x; @addr_of(x); x = 2; }", "BORROW_CONFLICT")
        bad("fn f() { let x: i32 = 0; let r: ref i32 = ref x; @addr_of(*r); *r = 2; }", "INVALID_LVALUE")
    }

    @Test fun `atomic address does not read atomic but index expressions still do`() {
        val ir = ok("static A: atomic_u32 = 0; fn f() -> u32 { return @addr_of(A); }")
        assertFalse(ir.contains("load atomic"), ir)
        bad("static A: atomic_u32 = 0; fn f(a: i32[2]) -> u32 { return @addr_of(a[A]); }", "ATOMIC_ACCESS")
    }
}
