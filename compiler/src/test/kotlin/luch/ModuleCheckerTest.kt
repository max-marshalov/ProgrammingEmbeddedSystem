package luch

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ModuleCheckerTest {
    @TempDir lateinit var temp: Path
    private fun file(name: String, source: String) {
        val path = temp.resolve(name); Files.createDirectories(path.parent); Files.writeString(path, source)
    }
    private fun compile(source: String, program: Boolean = false): CompileResult =
        if (program) Compiler.compileProgram(temp.resolve("main.luch").toString(), source.toByteArray())
        else Compiler.compile(temp.resolve("main.luch").toString(), source.toByteArray())
    private fun ok(source: String): String {
        val result = compile(source)
        return assertInstanceOf(CompileResult.Success::class.java, result, "$source: $result").llvmIr
    }
    private fun bad(source: String, code: String): CompileResult.Failure {
        val result = assertInstanceOf(CompileResult.Failure::class.java, compile(source), source)
        assertTrue(result.diagnostics.any { it.code == code }, "$source: $result")
        return result
    }

    @Test fun `imports functions constants statics and nominal types with multiple aliases`() {
        file("math/data.luch", """
            pub const N: u32 = LATER;
            const LATER: u32 = 2;
            pub struct S { values: u16[N], tag: E }
            pub enum E { A, B }
            pub static STATE: S = S { values: [0; N], tag: E::A };
            pub fn id(x: S) -> S { return x; }
            pub fn same(x: E) -> E { return x; }
        """.trimIndent())
        val ir = ok("""
            import math.data; import math.data as d;
            const N: u32 = d.N;
            fn f() -> u32 {
                let v: data.S = d.S { values: [1; N], tag: d.E::B };
                let w: d.S = data.id(v);
                data.STATE = w; d.STATE.values[0] = 3;
                switch d.same(data.E::B) { d.E::A => {} data.E::B => {} }
                return @addr_of(data.STATE.values[1]);
            }
        """.trimIndent())
        assertEquals(1, Regex("(?m)^@luch.static.*STATE =").findAll(ir).count(), ir)
        assertEquals(1, Regex("(?m)^%luch.struct.*S = type").findAll(ir).count(), ir)
    }

    @Test fun `diamond dependencies load once and module functions remain recursive`() {
        file("shared.luch", "pub static COUNT: u32 = 0; pub fn inc() { COUNT = COUNT + 1; }")
        file("a.luch", "import shared; pub fn run() { shared.inc(); } fn odd(n: u32) -> bool { if n == 0 { return false; } return even(n - 1); } fn even(n: u32) -> bool { if n == 0 { return true; } return odd(n - 1); }")
        file("b.luch", "import shared; pub fn run() { shared.inc(); }")
        val ir = ok("import a; import b; import shared; fn f() -> u32 { a.run(); b.run(); return shared.COUNT; }")
        assertEquals(1, Regex("(?m)^@luch.static.*COUNT =").findAll(ir).count(), ir)
    }

    @Test fun `private members cannot be reached through aliases in any supported position`() {
        file("data.luch", "const C: u8 = 1; static X: u8 = 0; fn f() {} struct S { x: u8 } enum E { A }")
        for (body in listOf("d.f();", "let x: u8 = d.C;", "d.X = 1;", "let x: d.S = d.S { x: 0 };", "let x: d.E = d.E::A;"))
            bad("import data as d; fn f() { $body }", "PRIVATE_MEMBER")
    }

    @Test fun `public declarations cannot expose private types recursively`() {
        for (declaration in listOf("pub fn f(x: Secret) {}", "pub fn f(x: ref Secret) {}",
            "pub fn f(x: mref [Secret]) {}", "pub fn f() -> Secret { return Secret { x: 0 }; }",
            "pub const C: Secret[1] = [Secret { x: 0 }; 1];", "pub static X: Secret = Secret { x: 0 };")) {
            file("data.luch", "struct Secret { x: u8 } $declaration")
            bad("import data;", "PRIVATE_TYPE")
        }
        file("data.luch", "enum Secret { A } pub struct S { field: Secret[2] }")
        bad("import data;", "PRIVATE_FIELD_TYPE")
        file("data.luch", "pub struct S { x: u8 } pub fn f(x: ref S) -> ref S { return ref *x; }")
        ok("import data; pub fn f(x: ref data.S) -> ref data.S { return data.f(x); }")
    }

    @Test fun `unqualified names never leak between defining modules`() {
        file("data.luch", "pub fn f() -> u32 { return secret(); }")
        val missing = bad("import data; fn secret() -> u32 { return 7; }", "UNKNOWN_FUNCTION")
        assertTrue(missing.diagnostics.any { "data.secret" in it.message }, missing.toString())
        file("data.luch", "pub const N: u32 = ROOT;")
        bad("import data; const ROOT: u32 = 7;", "UNKNOWN_NAME")
        file("data.luch", "pub fn f(x: RootType) {}")
        bad("import data; pub struct RootType { x: u8 }", "UNKNOWN_TYPE")
        file("data.luch", "pub fn f() -> u32 { let secret: u32 = 0; return secret(); }")
        bad("import data; fn secret() -> u32 { return 7; }", "INVALID_CALLEE")
    }

    @Test fun `imports are not transitive and original path cannot substitute for renamed alias`() {
        file("inner.luch", "pub const C: u8 = 1;")
        file("outer.luch", "import inner; pub const C: u8 = inner.C;")
        bad("import outer; fn f() { let x: u8 = outer.inner.C; }", "UNKNOWN_MODULE_MEMBER")
        bad("import outer; fn f() { let x: u8 = inner.C; }", "UNKNOWN_NAME")
        bad("import outer as renamed; fn f() { let x: u8 = outer.C; }", "UNKNOWN_NAME")
        ok("import outer as renamed; const C: u8 = renamed.C;")
    }

    @Test fun `aliases cannot be values types or shadowed by lexical declarations`() {
        file("data.luch", "pub const C: u32 = 1;")
        bad("import data as d; fn f(d: u8) {}", "SHADOWED_MODULE")
        bad("import data as d; fn f() { let d: u8 = 0; }", "SHADOWED_MODULE")
        bad("import data as d; fn f() { for (let d: u32 = 0; d < 1; d = d + 1) {} }", "SHADOWED_MODULE")
        bad("import data as d; fn f() { let n: u8 = d; }", "INVALID_MODULE_USE")
        bad("import data as d; fn f(x: d) {}", "INVALID_MODULE_USE")
        ok("import data as d; struct S { d: u8 } fn f() { let n: u32 = d.C; { let n: u8 = 2; } }")
    }

    @Test fun `duplicate aliases module names and members are rejected but aliases may share a module`() {
        file("data.luch", "pub const C: u8 = 1;")
        bad("import data; import data;", "DUPLICATE_MODULE_NAME")
        bad("import data as d; import data as d;", "DUPLICATE_MODULE_NAME")
        for (decl in listOf("fn data() {}", "struct d { x: u8 }", "const d: u8 = 0;", "static data: u8 = 0;", "enum d { A }"))
            bad("import data as d; $decl", "DUPLICATE_MODULE_NAME")
        ok("import data as d; import data as other; const C: u8 = d.C + other.C;")
        file("data.luch", "pub fn f() {} fn f() {}")
        bad("import data;", "DUPLICATE_FUNCTION")
        file("data.luch", "const C: u8 = 0; const C: u8 = 1;")
        bad("import data;", "DUPLICATE_CONSTANT")
    }

    @Test fun `direct and indirect cycles report the closing import in its source file`() {
        bad("import main;", "CYCLIC_IMPORT")
        file("a.luch", "import b;")
        file("b.luch", "import a;")
        val result = bad("import a;", "CYCLIC_IMPORT")
        assertEquals(temp.resolve("b.luch").toString(), result.diagnostics.first { it.code == "CYCLIC_IMPORT" }.span.file)
        file("b.luch", "import main;")
        bad("import a;", "CYCLIC_IMPORT")
    }

    @Test fun `imports fall back to the root when the importer directory has no file`() {
        file("shared.luch", "pub const C: u8 = 1;")
        file("pkg/one.luch", "import shared; pub const D: u8 = shared.C;")
        ok("import pkg.one; const X: u8 = one.D;")
    }

    @Test fun `a directory named like a module does not shadow the root fallback`() {
        file("two.luch", "pub fn use_it() {}")
        Files.createDirectories(temp.resolve("pkg/two.luch"))
        file("pkg/one.luch", "import two; pub fn one() { two.use_it(); }")
        ok("import pkg.one; fn main() { one.one(); }")
    }

    @Test fun `same file under different names is reused`() {
        file("pkg/shared.luch", "pub const C: u8 = 1;")
        file("pkg/one.luch", "import shared; pub const D: u8 = shared.C;")
        ok("import pkg.shared as shared; import pkg.one as one; const X: u8 = shared.C + one.D;")
    }

    @Test fun `a module name cannot later resolve to a different file`() {
        file("pkg/shared.luch", "pub const C: u8 = 1;")
        file("pkg/one.luch", "import shared; pub const D: u8 = shared.C;")
        file("shared.luch", "pub const C: u8 = 2;")
        val result = bad("import pkg.one; import shared;", "DUPLICATE_MODULE_NAME")
        val nestedModule = Path.of("pkg", "shared.luch").toString()
        assertTrue(result.diagnostics.any { nestedModule in it.message }, result.toString())
    }

    @Test fun `import attributes other than cfg are rejected`() {
        file("data.luch", "pub const C: u8 = 1;")
        bad("#[foo] import data; fn main() {}", "UNKNOWN_ATTRIBUTE")
        bad("#[isr] import data; fn main() {}", "INVALID_ATTRIBUTE_TARGET")
    }

    @Test fun `missing parse and semantic errors retain imported file and UTF8 byte spans`() {
        val missing = bad("import missing;", "MISSING_MODULE").diagnostics.first()
        assertEquals(temp.resolve("main.luch").toString(), missing.span.file)
        file("bad.luch", "// луч 😀\r\npub fn f( {}")
        val parsed = assertInstanceOf(CompileResult.Failure::class.java, compile("import bad;"))
        assertTrue(parsed.diagnostics.all { it.span.file == temp.resolve("bad.luch").toString() })
        val source = "\uFEFF// луч 😀\r\npub fn f() -> u8 { return 256u8; }"
        file("bad.luch", source)
        val diagnostic = bad("import bad;", "LITERAL_OUT_OF_RANGE").diagnostics.first { it.code == "LITERAL_OUT_OF_RANGE" }
        assertEquals(temp.resolve("bad.luch").toString(), diagnostic.span.file)
        assertEquals("256u8", String(source.toByteArray().copyOfRange(diagnostic.span.start, diagnostic.span.end)))
    }

    @Test fun `constants array dimensions and dependency cycles are checked inside imported modules`() {
        file("leaf.luch", "pub const N: u32 = 3; pub struct S { data: u8[N] }")
        file("mid.luch", "import leaf; pub const N: u32 = leaf.N; pub const V: leaf.S = leaf.S { data: [1; N] };")
        ok("import mid; const X: u8[mid.N] = mid.V.data; fn f() -> u32 { let a: u8[mid.N] = X; return @size_of(a); }")
        file("mid.luch", "pub const A: u32 = B; const B: u32 = A;")
        val result = bad("import mid;", "CYCLIC_CONSTANT")
        assertTrue(result.diagnostics.all { it.span.file == temp.resolve("mid.luch").toString() })
    }

    @Test fun `nominal identity belongs to defining module and alias renaming preserves identity`() {
        file("a.luch", "pub struct S { x: u8 } pub enum E { A }")
        file("b.luch", "pub struct S { x: u8 } pub enum E { A }")
        bad("import a; import b; fn f(x: a.S) -> b.S { return x; }", "TYPE_MISMATCH")
        bad("import a; import b; fn f(x: a.E) -> b.E { return x; }", "TYPE_MISMATCH")
        ok("import a; import a as renamed; fn f(x: a.S) -> renamed.S { return x; } fn g(x: renamed.E) -> a.E { return x; }")
    }

    @Test fun `qualified static stays writable and constant stays rvalue with normal borrow rules`() {
        file("data.luch", "pub static X: u32[2] = [0; 2]; pub const C: u32[2] = [1; 2];")
        ok("import data; fn f() { data.X[0] = data.C[0]; @addr_of(data.X); }")
        bad("import data; fn f() { data.C = [0; 2]; }", "ASSIGN_TO_CONSTANT")
        bad("import data; fn f() { data.C[0] = 0; }", "INVALID_LVALUE")
        bad("import data; fn f() { @addr_of(data.C[0]); }", "INVALID_LVALUE")
        bad("import data; fn f() { let r: ref u32[2] = ref data.X; }", "BORROW_STATIC")
    }

    @Test fun `borrow summaries and dangling diagnostics cross module boundaries`() {
        file("refs.luch", "pub fn id(p: mref i32) -> mref i32 { return mref *p; }")
        ok("import refs; fn f() { let x: i32 = 0; { let r: mref i32 = refs.id(mref x); *r = 2; } x = 3; }")
        bad("import refs; fn f() { let x: i32 = 0; let r: mref i32 = refs.id(mref x); x = 3; }", "BORROW_CONFLICT")
        file("refs.luch", "pub fn bad(p: ref i32) -> ref i32 { let x: i32 = 0; return ref x; }")
        val result = bad("import refs;", "INVALID_REFERENCE_RETURN")
        assertTrue(result.diagnostics.all { it.span.file == temp.resolve("refs.luch").toString() })
    }

    @Test fun `entry validation rejects main functions declared in imported modules`() {
        file("data.luch", "pub fn main() {}")
        val result = assertInstanceOf(CompileResult.Failure::class.java, compile("import data; fn main() {}", true))
        assertTrue(result.diagnostics.any { it.code == "INVALID_MAIN_MODULE" && it.span.file == temp.resolve("data.luch").toString() })
        assertInstanceOf(CompileResult.Failure::class.java, compile("fn f() {}", true))
        assertInstanceOf(CompileResult.Failure::class.java, Compiler.compileProgram(temp.resolve("other.luch").toString(), "fn main() {}".toByteArray()))
    }

    @Test fun `stdlib accepts ordinary members and ISR handlers in nested modules retain canonical validation`() {
        file("stdlib.luch", "pub enum Irq { SysTick = 15, EXTI0 = 22 } pub const N: u32 = 2; pub fn value() -> u32 { return N; }")
        file("hal/events.luch", "import stdlib as irq; #[isr(irq.Irq::SysTick)] pub fn tick() {} pub fn f() -> u32 { return irq.value(); }")
        ok("import hal.events; import stdlib as s; fn main() { let n: u32 = events.f() + s.N; }")
        bad("import hal.events; fn main() { events.tick(); }", "DIRECT_ISR_CALL")
        bad("import hal.events; import stdlib; #[isr(stdlib.Irq::SysTick)] fn another() {}", "DUPLICATE_ISR")
        file("stdlib.luch", "pub enum Irq { SysTick = 56 }")
        bad("import hal.events;", "INVALID_IRQ_ENUM")
    }

    @Test fun `imports resolve relative to the importing module`() {
        file("pkg/two.luch", "pub const N: u8 = 7;")
        file("pkg/one.luch", "import two; pub const N: u8 = two.N;")
        // A root-level two.luch would win under the old root-relative resolver.
        file("two.luch", "pub fn unrelated() {}")
        ok("import pkg.one; fn f() -> u8 { return one.N; }")
    }

    @Test fun `the same module name from different directories is rejected`() {
        file("pkg/two.luch", "pub const N: u8 = 1;")
        file("pkg/one.luch", "import two; pub const N: u8 = two.N;")
        file("two.luch", "pub const N: u8 = 2;")
        val result = bad(
            "import pkg.one; import two; fn f() -> u8 { return one.N + two.N; }",
            "DUPLICATE_MODULE_NAME",
        )
        assertTrue(result.diagnostics.any { "resolves to both" in it.message }, result.toString())
    }

    @Test fun `a broken cfg module reports its diagnostics once in a diamond`() {
        file("broken.luch", "#[cfg(color = \"red\")] fn f() {}")
        file("a.luch", "import broken;")
        file("b.luch", "import broken;")
        val result = assertInstanceOf(CompileResult.Failure::class.java,
            compile("import a; import b; fn main() {}"))
        assertEquals(1, result.diagnostics.count { it.code == "UNKNOWN_CFG_KEY" }, result.toString())
    }

    @Test fun `filesystem module identity preserves single storage and IRQ validation on Windows case aliases`() {
        file("stdlib.luch", "pub enum Irq { SysTick = 15 } pub static WORD: u32 = 0;")
        // Case-sensitive hosts use two ordinary aliases; Windows also exercises the
        // alternate source path spelling for the same file. No test is skipped.
        val first = if (Files.exists(temp.resolve("STDLIB.luch"))) "STDLIB" else "stdlib"
        val ir = ok("import $first as a; import stdlib as b; #[isr(b.Irq::SysTick)] fn tick() {} fn f() { a.WORD = b.WORD; }")
        assertEquals(1, Regex("(?m)^@luch.static.*WORD =").findAll(ir).count(), ir)
        assertTrue(ir.contains("@__luch_irq_15()"), ir)
        file("stdlib.luch", "pub enum Irq { SysTick = 56 }")
        bad("import $first as a; import stdlib as b;", "INVALID_IRQ_ENUM")
    }
}
