package luch.checker

import luch.Compiler
import luch.CompileResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ReferenceCheckerTest {
    private fun ok(s: String) = assertInstanceOf(CompileResult.Success::class.java, Compiler.compile("r.luch", s.toByteArray()), s).llvmIr
    private fun bad(s: String, code: String) {
        val result = assertInstanceOf(CompileResult.Failure::class.java, Compiler.compile("r.luch", s.toByteArray()), s)
        assertTrue(result.diagnostics.any { it.code == code }, "$s: $result")
    }
    @Test fun `shared copies and mutable access with explicit moves and reinitialization`() {
        ok("fn f() { let x: i32 = 1; let y: i32 = 2; let z: i32 = 3; let r: ref i32 = ref x; let copy: ref i32 = r; let n: i32 = *copy; let m: mref i32 = mref y; *m = *m + n; let q: mref i32 = m; m = mref z; }")
    }
    @Test fun `rejects shared writes conflicting aliases and direct mutable access`() {
        bad("fn f() { let x: i32 = 1; let r: ref i32 = ref x; *r = 2; }", "INVALID_LVALUE")
        bad("fn f() { let x: i32 = 1; let r: ref i32 = ref x; x = 2; }", "BORROW_CONFLICT")
        bad("fn f() { let x: i32 = 1; let m: mref i32 = mref x; let y: i32 = x; }", "BORROW_CONFLICT")
        bad("fn f() { let x: i32 = 1; let m: mref i32 = mref x; let r: ref i32 = ref x; }", "BORROW_CONFLICT")
        bad("fn f() { let x: i32 = 1; let r: ref i32 = ref x; let m: mref i32 = mref x; }", "BORROW_CONFLICT")
    }
    @Test fun `reference rebinding releases old loan while copies keep their loans`() {
        ok("fn f() { let x: i32 = 1; let y: i32 = 2; let r: ref i32 = ref x; r = ref y; x = 3; }")
        bad("fn f() { let x: i32 = 1; let y: i32 = 2; let r: ref i32 = ref x; let copy: ref i32 = r; r = ref y; x = 3; }", "BORROW_CONFLICT")
        bad("fn f() { let x: i32 = 1; let r: ref i32 = ref x; let r: ref i32 = ref x; x = 3; }", "BORROW_CONFLICT")
        ok("fn f() { let x: i32 = 1; { let r: ref i32 = ref x; } x = 3; let r: ref i32 = ref x; let x: i32 = 4; x = 5; }")
    }
    @Test fun `move transfers ownership and blocked or uninitialized moves fail`() {
        ok("fn f() { let x: i32 = 1; let y: i32 = 2; let m: mref i32 = mref x; let n: mref i32 = m; m = mref y; m = m; *m = 3; *n = 4; }")
        bad("fn f() { let x: i32 = 1; let m: mref i32 = mref x; let n: mref i32 = m; *m; }", "USE_AFTER_MOVE")
        bad("fn f() { let x: i32 = 1; let m: mref i32 = mref x; let r: ref i32 = ref *m; let n: mref i32 = m; }", "BORROW_BLOCKED")
        bad("fn f() { let x: i32 = 1; let m: mref i32 = mref x; m = mref *m; }", "SELF_REBORROW")
        ok("fn f() { let x: i32 = 1; let m: mref i32 = mref x; m = mref x; *m = 2; }")
    }
    @Test fun `struct fields are independent but all array indices share a region`() {
        val p = "struct P { x: i32, y: i32 } "
        ok(p + "fn f(p: P) { let x: mref i32 = mref p.x; let y: mref i32 = mref p.y; *x = 3; *y = 4; }")
        bad(p + "fn f(p: P) { let x: ref i32 = ref p.x; p = P { x: 1, y: 2 }; }", "BORROW_CONFLICT")
        bad("fn f(a: i32[2]) { let x: ref i32 = ref a[0]; a[1] = 3; }", "BORROW_CONFLICT")
        bad("struct P { x: i32, y: i32 } fn f(a: P[2]) { let x: ref i32 = ref a[0].x; let y: mref i32 = mref a[1].y; }", "BORROW_CONFLICT")
    }
    @Test fun `partial reborrow blocks only its part and survives parent rebinding`() {
        val p = "struct P { x: i32, y: i32 } "
        ok(p + "fn f(p: P) { let m: mref P = mref p; let r: ref i32 = ref m.x; m.y = 3; let v: i32 = *r; }")
        bad(p + "fn f(p: P) { let m: mref P = mref p; let r: ref i32 = ref m.x; m.x; }", "BORROW_BLOCKED")
        bad("fn f(x: i32) { let m: mref i32 = mref x; let r: ref i32 = ref *m; let again: ref i32 = ref *m; }", "BORROW_BLOCKED")
        ok("fn f(x: i32, y: i32) { let m: mref i32 = mref x; let r: ref i32 = ref *m; m = mref y; *m = 4; let v: i32 = *r; }")
        bad("fn f(x: i32, y: i32) { let m: mref i32 = mref x; let r: ref i32 = ref *m; m = mref y; x = 4; }", "BORROW_CONFLICT")
        bad("fn f(x: i32) { let m: mref i32 = mref x; let q: mref i32 = mref *m; let n: mref i32 = q; *m = 2; }", "BORROW_BLOCKED")
    }
    @Test fun `reference returns retain parameter origin including partial and recursive calls`() {
        ok("struct P { x: i32, y: i32 } fn get(p: ref P) -> ref i32 { return ref p.x; } fn f(p: P) { let r: ref i32 = get(ref p); p.y = 4; let n: i32 = *r; }")
        ok("fn id(p: mref i32) -> mref i32 { return p; } fn f(x: i32) { let m: mref i32 = id(mref x); *m = 2; }")
        ok("fn rec(p: ref i32, n: i32) -> ref i32 { if n == 0 { return p; } return rec(p, n - 1); } fn f(x: i32) { let r: ref i32 = rec(ref x, 2); }")
        bad("fn bad(p: ref i32) -> ref i32 { let x: i32 = 1; return ref x; }", "INVALID_REFERENCE_RETURN")
        bad("fn bad(p: i32, r: ref i32) -> ref i32 { return ref p; }", "INVALID_REFERENCE_RETURN")
        bad("fn bad() -> ref i32 { let x: i32 = 1; return ref x; }", "INVALID_REFERENCE_RETURN")
        bad("fn bad(a: ref i32, b: ref i32) -> ref i32 { return a; }", "INVALID_REFERENCE_RETURN")
        bad("fn bad(a: ref i32) -> mref i32 { return mref *a; }", "INVALID_REFERENCE_RETURN")
    }
    @Test fun `returned reborrows extend parent blocking and prevent local escape`() {
        val id = "fn shared(p: mref i32) -> ref i32 { return ref *p; } "
        bad(id + "fn f(x: i32) { let m: mref i32 = mref x; let r: ref i32 = shared(mref *m); *m = 3; }", "BORROW_BLOCKED")
        ok(id + "fn f(x: i32) { let m: mref i32 = mref x; { let r: ref i32 = shared(mref *m); let n: i32 = *r; } *m = 3; }")
        bad("fn f(x: i32) { let r: ref i32 = ref x; { let local: i32 = 2; r = ref local; } }", "DANGLING_REFERENCE")
        bad(id + "fn f(x: i32) { let r: ref i32 = ref x; { let local: i32 = 2; r = shared(mref local); } }", "DANGLING_REFERENCE")
    }
    @Test fun `joins and loop backedges track moves reinitialization and control exits`() {
        val consume = "fn consume(p: mref i32) { *p = 1; } "
        bad(consume + "fn f(x: i32, b: bool) { let m: mref i32 = mref x; if b { consume(m); } *m = 2; }", "USE_AFTER_MOVE")
        bad(consume + "fn f(x: i32, b: bool) { let m: mref i32 = mref x; while b { consume(m); } }", "USE_AFTER_MOVE")
        ok(consume + "fn f(x: i32, b: bool) { let m: mref i32 = mref x; while b { consume(m); m = mref x; } *m = 2; }")
        ok("fn f(x: i32, b: bool) { while b { { let r: ref i32 = ref x; if b { continue; } } x = 3; break; } x = 4; }")
        bad(consume + "fn f(x: i32, b: bool) { let m: mref i32 = mref x; for (; b; consume(m)) { continue; } }", "USE_AFTER_MOVE")
    }
    @Test fun `temporary loans end per statement and per clarified header component`() {
        val test = "fn test(p: mref i32) -> bool { *p = *p + 1; return *p < 3; } "
        ok(test + "fn f(x: i32) { test(mref x); x = 1; while test(mref x) { x = 2; } if test(mref x) { x = 3; } switch test(mref x) { _ => { x = 4; } } }")
        bad("fn two(a: ref i32, b: mref i32) {} fn f(x: i32) { two(ref x, mref x); }", "BORROW_CONFLICT")
        bad("fn two(a: mref i32, b: mref i32) {} fn f(x: i32) { let m: mref i32 = mref x; two(m, m); }", "USE_AFTER_MOVE")
    }
    @Test fun `slices reborrow move size len and mathematical bounds`() {
        ok("fn tail(s: mref [i32]) -> mref [i32] { return mref s[1..]; } fn f(a: i32[3]) { let m: mref [i32] = mref a[..]; { let t: mref [i32] = tail(mref *m); t[0] = 7; } m[0] = 3; let n: u32 = @len(m); let size: u32 = @size_of(m); }")
        ok("fn f(a: i32[3]) { let s: ref [i32] = ref a[3..3]; let empty: u32 = @len(s); }")
        bad("fn f(a: i32[3]) { let s: ref [i32] = ref a[-1..2]; }", "INDEX_OUT_OF_BOUNDS")
        bad("fn f(a: i32[3]) { let s: ref [i32] = ref a[2..1]; }", "INDEX_OUT_OF_BOUNDS")
        bad("fn f(a: i32[3]) { let s: ref [i32] = ref a[0..4]; }", "INDEX_OUT_OF_BOUNDS")
        bad("fn f(a: i32[3]) { a[..]; }", "RANGE_OUTSIDE_BORROW")
        bad("fn f(s: ref [i32]) { @size_of(*s); }", "TYPE_MISMATCH")
        bad("fn f(s: ref [i32]) { s[0] = 2; }", "INVALID_LVALUE")
        bad("fn f(a: i32[3]) { let s: ref [i32] = ref a[..]; a[0] = 3; }", "BORROW_CONFLICT")
    }
    @Test fun `rejects references to references aggregate fields and static storage`() {
        bad("struct S { x: ref i32 }", "INVALID_REFERENCE_TYPE")
        bad("static R: ref i32 = ref X; static X: i32 = 0;", "INVALID_REFERENCE_TYPE")
        bad("fn f(x: ref ref i32) {}", "INVALID_REFERENCE_TYPE")
        bad("fn f(x: ref i32) { let r: ref ref i32 = ref x; }", "INVALID_REFERENCE_TYPE")
        bad("static X: i32 = 0; fn f() { let r: ref i32 = ref X; }", "BORROW_STATIC")
        bad("struct S { x: i32 } static P: S = S { x: 0 }; fn f() { ref P.x; }", "BORROW_STATIC")
        bad("fn f(x: i32) { let a: i32[1] = [ref x]; }", "TYPE_MISMATCH")
        bad("fn f(x: i32) { [ref x]; }", "INVALID_REFERENCE_TYPE")
        bad("fn f(s: ref [i32]) { [*s]; }", "INVALID_REFERENCE_TYPE")
        bad("fn f(x: ref i32) { x as u32; }", "INVALID_OPERATOR")
    }

    @Test fun `unreachable arms and returning paths do not poison ownership joins`() {
        val consume = "fn consume(x: mref i32) {} "
        ok(consume + "fn f(x: i32, b: bool) { let m: mref i32 = mref x; switch b { true => {} false => {} _ => { consume(m); *m = 1; } } *m = 2; }")
        ok(consume + "fn f(x: i32, b: bool) { let m: mref i32 = mref x; if b { consume(m); return; } *m = 2; }")
        bad(consume + "fn f(x: i32, b: bool) { let m: mref i32 = mref x; switch b { true => { consume(m); } false => {} } *m = 2; }", "USE_AFTER_MOVE")
    }

    @Test fun `reference identity survives shadowing copying and parent rebind on loop backedges`() {
        bad("fn f(x: i32, y: i32) { let m: mref i32 = mref x; let child: ref i32 = ref *m; let copy: ref i32 = child; child = ref y; *m = 3; }", "BORROW_BLOCKED")
        bad("fn f(x: i32) { let m: mref i32 = mref x; let child: ref i32 = ref *m; let child: ref i32 = ref *child; *m = 3; }", "BORROW_BLOCKED")
        bad("fn f(x: i32, y: i32, b: bool) { let m: mref i32 = mref x; let r: ref i32 = ref y; while b { r = ref *m; m = mref x; } }", "BORROW_CONFLICT")
        ok("fn f(x: i32, y: i32, b: bool) { let m: mref i32 = mref x; while b { { let child: ref i32 = ref *m; let copy: ref i32 = child; } m = mref y; } *m = 3; }")
    }

    @Test fun `reference parameter rebinding has local value semantics and accurate return origin`() {
        ok("fn f(p: ref i32) { let local: i32 = 1; p = ref local; let value: i32 = *p; }")
        bad("fn f(p: ref i32) -> ref i32 { let local: i32 = 1; p = ref local; return p; }", "INVALID_REFERENCE_RETURN")
        bad("fn f(x: i32) { let r: ref i32 = ref x; for (let i: i32 = 0; i < 1; i = i + 1) { let local: i32 = 1; r = ref local; } }", "DANGLING_REFERENCE")
        ok("struct P { x: i32, y: i32 } fn getter(p: ref P, n: i32) -> ref i32 { if n == 0 { return ref p.x; } return getter(p, n - 1); } fn f(p: P) { let r: ref i32 = getter(ref p, 3); p.y = 2; }")
    }
}
