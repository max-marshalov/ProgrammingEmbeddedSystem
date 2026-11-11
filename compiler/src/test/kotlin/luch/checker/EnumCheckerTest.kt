package luch.checker

import luch.Compiler
import luch.CompileResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class EnumCheckerTest {
    @TempDir lateinit var temp: Path
    private fun ok(source: String) = assertInstanceOf(CompileResult.Success::class.java,
        Compiler.compile("test.luch", source.toByteArray()), source).llvmIr
    private fun bad(source: String, code: String) {
        val result = assertInstanceOf(CompileResult.Failure::class.java,
            Compiler.compile("test.luch", source.toByteArray()), source)
        assertTrue(result.diagnostics.any { it.code == code }, "$source: $result")
    }

    @Test fun `enum supports explicit implicit values storage calls and integer casts`() {
        val ir = ok("""
            const C: E = E::C;
            static S: E = C;
            fn id(x: E) -> E { return x; }
            fn value() -> u32 { S = id(E::C); return S as u32; }
            fn folded() -> u32 { return C as u32; }
            enum E { A, B = 5u8, C, D = 2, F, High = 255u8 };
        """.trimIndent())
        assertTrue(ir.contains("@luch.static.S = internal global i8 6"), ir)
        assertTrue(ir.contains("ret i32 6"), ir)
        assertTrue(ir.contains("define i8 @luch_id(i8"), ir)
    }

    @Test fun `rejects malformed enum definitions types variants and collisions`() {
        for ((source, code) in listOf(
            "enum E { A = 255, B }" to "INVALID_ENUM_VALUE",
            "enum E { A = 256 }" to "INVALID_ENUM_VALUE",
            "enum E { A = 1i32 }" to "INVALID_ENUM_VALUE",
            "enum E { A, A }" to "DUPLICATE_ENUM_VARIANT",
            "enum E { A, B = 0 }" to "INVALID_ENUM_VALUE",
            "enum E { A } enum E { B }" to "DUPLICATE_MODULE_NAME",
            "enum E { A } const E: u8 = 1;" to "DUPLICATE_MODULE_NAME",
            "enum E { A } fn E() {}" to "DUPLICATE_MODULE_NAME",
            "fn f(x: Missing) {}" to "UNKNOWN_TYPE",
            "enum E { A } const X: E = E::Missing;" to "UNKNOWN_ENUM_VARIANT",
            "const X: i32 = Missing::A;" to "UNKNOWN_TYPE",
            "enum E { A } enum F { A } fn f(x: E) { let y: F = x; }" to "TYPE_MISMATCH",
        )) bad(source, code)
    }

    @Test fun `only equality and enum to integer conversions are allowed`() {
        ok("enum E { A, B } const EQ: bool = E::A != E::B; fn f(x: E) -> bool { return x == E::A && EQ; }")
        for (expr in listOf("E::A + E::B", "E::A | E::B", "E::A < E::B", "~E::A", "-E::A", "1u8 as E", "true as E", "E::A as E"))
            bad("enum E { A, B } fn f() { $expr; }", "INVALID_OPERATOR")
    }

    @Test fun `existing IRQ aliases share nominal type but original module name is not an alias`() {
        Files.writeString(temp.resolve("stdlib.luch"), "pub enum Irq { SysTick = 15u8 };")
        fun compile(source: String) = Compiler.compile(temp.resolve("main.luch").toString(), source.toByteArray())
        assertInstanceOf(CompileResult.Success::class.java, compile("""
            import stdlib as a; import stdlib as b;
            fn id(x: a.Irq) -> b.Irq { return x; }
            fn f() -> i32 { switch id(a.Irq::SysTick) { b.Irq::SysTick => { return 15; } } }
        """.trimIndent()))
        for (source in listOf(
            "import stdlib as a; fn f(x: stdlib.Irq) {}",
            "import stdlib as a; const X: a.Irq = stdlib.Irq::SysTick;",
        )) {
            val failure = assertInstanceOf(CompileResult.Failure::class.java, compile(source))
            assertTrue(failure.diagnostics.any { it.code == "UNKNOWN_MODULE" }, failure.toString())
        }
    }
}
