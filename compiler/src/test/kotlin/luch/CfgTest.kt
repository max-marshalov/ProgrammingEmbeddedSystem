package luch

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import java.nio.file.Files
import org.junit.jupiter.api.Test
import luch.frontend.Frontend
import luch.frontend.ParseResult

class CfgTest {
    private fun parse(source: String) = assertInstanceOf(
        ParseResult.Success::class.java, Frontend.parse("test.luch", source.toByteArray()), source,
    ).program

    @Test fun `inactive declarations and imports are removed`() {
        val program = parse(
            """
            #[cfg(profile = "qemu")]
            import missing;
            #[cfg(profile = "flash")]
            fn flash_only() {}
            #[cfg(profile = "qemu")]
            fn qemu_only() {}
            fn main() {}
            """.trimIndent(),
        )
        val host = CfgFilter.filter(program, CfgConfig.HOST)
        assertTrue(host.diagnostics.isEmpty())
        assertEquals(listOf("main"), host.program.functions.map { it.name })
        assertTrue(host.program.imports.isEmpty())
        val qemu = CfgFilter.filter(program, CfgConfig.forProfile("qemu"))
        assertEquals(listOf("qemu_only", "main"), qemu.program.functions.map { it.name })
        assertEquals(1, qemu.program.imports.size)
        val flash = CfgFilter.filter(program, CfgConfig.forProfile("flash"))
        assertEquals(listOf("flash_only", "main"), flash.program.functions.map { it.name })
    }

    @Test fun `cfg keeps other attributes and supports all any not features`() {
        val program = parse(
            """
            #[cfg(all(profile = "event", feature = "x"))]
            #[isr(stdlib.Irq::SysTick)]
            fn tick() {}
            #[cfg(not(profile = "host"))]
            fn event_only() {}
            fn main() {}
            """.trimIndent(),
        )
        val config = CfgConfig("event", "host", setOf("x"))
        val result = CfgFilter.filter(program, config)
        assertTrue(result.diagnostics.isEmpty())
        assertEquals(listOf("tick", "event_only", "main"), result.program.functions.map { it.name })
        assertEquals(listOf("isr"), result.program.functions.first().attributes.map { it.name })
        assertEquals(listOf("main"), CfgFilter.filter(program, CfgConfig.HOST).program.functions.map { it.name })
    }

    @Test fun `invalid predicates are reported`() {
        for ((source, code) in listOf(
            "#[cfg] fn main() {}" to "INVALID_CFG",
            "#[cfg(color = \"red\")] fn main() {}" to "UNKNOWN_CFG_KEY",
            "#[cfg(nope(profile = \"host\"))] fn main() {}" to "UNKNOWN_CFG_KEY",
            "#[cfg(not())] fn main() {}" to "INVALID_CFG",
            "#[cfg(profile)] fn main() {}" to "INVALID_CFG_ARGUMENT",
            "#[cfg(profile = \"host\", feature = \"x\")] fn main() {}" to "INVALID_CFG",
            "#[cfg(not(profile = \"host\", feature = \"x\"))] fn main() {}" to "INVALID_CFG",
            "#[cfg(stdlib.Irq::SysTick)] fn main() {}" to "INVALID_CFG_ARGUMENT",
        )) {
            val result = CfgFilter.filter(parse(source), CfgConfig.HOST)
            assertTrue(result.diagnostics.any { it.code == code }, "$source: ${result.diagnostics}")
        }
    }

    @Test fun `cfg reports invalid predicates in combinators even when another predicate decides`() {
        for (source in listOf(
            "#[cfg(all(profile = \"qemu\", color = \"red\"))] fn main() {}",
            "#[cfg(any(profile = \"host\", color = \"red\"))] fn main() {}",
            "#[cfg(profile = \"host\")] #[cfg(color = \"red\")] fn main() {}",
            "#[cfg(not(color = \"red\"))] fn main() {}",
        )) {
            val result = CfgFilter.filter(parse(source), CfgConfig.HOST)
            assertTrue(result.diagnostics.any { it.code == "UNKNOWN_CFG_KEY" }, source)
            assertTrue(result.program.functions.isEmpty(), source)
        }
    }

    @Test fun `cfg all and any use empty identities and target follows the profile`() {
        val program = parse(
            """
            #[cfg(all())]
            fn all_empty() {}
            #[cfg(any())]
            fn any_empty() {}
            #[cfg(target = "f405")]
            fn f405() {}
            #[cfg(target = "f427")]
            fn f427() {}
            fn main() {}
            """.trimIndent(),
        )
        assertEquals(listOf("all_empty", "f405", "main"),
            CfgFilter.filter(program, CfgConfig.forProfile("qemu")).program.functions.map { it.name })
        assertEquals(listOf("all_empty", "f427", "main"),
            CfgFilter.filter(program, CfgConfig.forProfile("flash")).program.functions.map { it.name })
    }

    @Test fun `cfg filters every supported top-level declaration kind`() {
        val program = parse(
            """
            #[cfg(profile = "qemu")]
            static S: u8 = 1;
            #[cfg(profile = "qemu")]
            const C: u8 = 2;
            #[cfg(profile = "qemu")]
            struct T { x: u8 }
            #[cfg(profile = "qemu")]
            enum E { A }
            fn main() {}
            """.trimIndent(),
        )
        val host = CfgFilter.filter(program, CfgConfig.HOST)
        assertTrue(host.program.statics.isEmpty())
        assertTrue(host.program.constants.isEmpty())
        assertTrue(host.program.structs.isEmpty())
        assertTrue(host.program.enums.isEmpty())
    }

    @Test fun `cfg argument diagnostics use the argument span`() {
        val program = parse("#[cfg(profile)] fn main() {}")
        val argument = program.functions.single().attributes.single().arguments.single()
        val diagnostic = CfgFilter.filter(program, CfgConfig.HOST).diagnostics.single()
        assertEquals("INVALID_CFG_ARGUMENT", diagnostic.code)
        assertEquals(argument.span, diagnostic.span)
    }

    @Test fun `cli selects profile and features for ir`() {
        val dir = Files.createTempDirectory("cfg-cli")
        val source = dir.resolve("main.luch")
        Files.writeString(source, """
            #[cfg(profile = "qemu")]
            fn qemu_only() {}
            #[cfg(feature = "extra")]
            fn feature_only() {}
            fn main() {}
        """.trimIndent())
        val output = dir.resolve("out.ll")
        assertEquals(0, Main.run(arrayOf(source.toString(), "--profile", "qemu", "--feature", "extra", "-o", output.toString())))
        val ir = Files.readString(output)
        assertTrue(ir.contains("qemu_only"), ir)
        assertTrue(ir.contains("feature_only"), ir)
        val hostOutput = dir.resolve("host.ll")
        assertEquals(0, Main.run(arrayOf(source.toString(), "-o", hostOutput.toString())))
        val hostIr = Files.readString(hostOutput)
        assertTrue(!hostIr.contains("qemu_only"), hostIr)
        assertTrue(!hostIr.contains("feature_only"), hostIr)
        assertEquals(2, Main.run(arrayOf(source.toString(), "--feature", "--profile", "-o", output.toString())))
        assertEquals(2, Main.run(arrayOf(source.toString(), "--feature", "", "-o", output.toString())))
        val dotted = dir.resolve("dotted.luch")
        Files.writeString(dotted, """
            #[cfg(feature = "extra.value")]
            fn dotted_only() {}
            fn main() {}
        """.trimIndent())
        val dottedOutput = dir.resolve("dotted.ll")
        assertEquals(0, Main.run(arrayOf(dotted.toString(), "--feature", "extra.value", "-o", dottedOutput.toString())))
        assertTrue(Files.readString(dottedOutput).contains("dotted_only"))
    }

    @Test fun `imported modules filter their own cfg imports`() {
        val dir = Files.createTempDirectory("cfg-module")
        fun source(name: String, text: String) = Files.writeString(dir.resolve(name), text.trimIndent())
        source("platform_qemu.luch", """
            pub fn ping() { qemu_marker(); }
            fn qemu_marker() {}
        """)
        source("platform_flash.luch", """
            pub fn ping() { flash_marker(); }
            fn flash_marker() {}
        """)
        source("engine.luch", """
            #[cfg(profile = "qemu")]
            import platform_qemu as platform;
            #[cfg(profile = "flash")]
            import platform_flash as platform;
            pub fn run() { platform.ping(); }
        """)
        val main = source("main.luch", """
            import engine;
            fn main() { engine.run(); }
        """)
        val qemu = assertInstanceOf(CompileResult.Success::class.java,
            Compiler.compile(main.toString(), Files.readAllBytes(main), CfgConfig.forProfile("qemu")))
        assertTrue(qemu.llvmIr.contains("qemu_marker"), qemu.llvmIr)
        assertTrue(!qemu.llvmIr.contains("flash_marker"), qemu.llvmIr)
        val flash = assertInstanceOf(CompileResult.Success::class.java,
            Compiler.compile(main.toString(), Files.readAllBytes(main), CfgConfig.forProfile("flash")))
        assertTrue(flash.llvmIr.contains("flash_marker"), flash.llvmIr)
        assertTrue(!flash.llvmIr.contains("qemu_marker"), flash.llvmIr)
    }

    @Test fun `unselected cfg import does not require its file`() {
        val dir = Files.createTempDirectory("cfg-module-missing")
        Files.writeString(dir.resolve("flash_platform.luch"), "pub fn ping() {}")
        Files.writeString(dir.resolve("engine.luch"), """
            #[cfg(profile = "qemu")]
            import qemu_platform as platform;
            #[cfg(profile = "flash")]
            import flash_platform as platform;
            pub fn run() { platform.ping(); }
        """.trimIndent())
        val main = Files.writeString(dir.resolve("main.luch"), """
            import engine;
            fn main() { engine.run(); }
        """.trimIndent())
        assertInstanceOf(CompileResult.Success::class.java,
            Compiler.compile(main.toString(), Files.readAllBytes(main), CfgConfig.forProfile("flash")))
        val qemu = assertInstanceOf(CompileResult.Failure::class.java,
            Compiler.compile(main.toString(), Files.readAllBytes(main), CfgConfig.forProfile("qemu")))
        assertTrue(qemu.diagnostics.any { it.code == "MISSING_MODULE" }, qemu.diagnostics.toString())
    }

    @Test fun `cfg-removed main reports missing entry`() {
        val result = assertInstanceOf(CompileResult.Failure::class.java, Compiler.compileProgram(
            "main.luch",
            """
            #[cfg(profile = "qemu")]
            fn main() {}
            """.trimIndent().toByteArray(),
            CfgConfig.HOST,
        ))
        assertTrue(result.diagnostics.any { it.code == "MISSING_MAIN" }, result.diagnostics.toString())
    }

    @Test fun `unknown profile target and feature values are silently false`() {
        val program = parse(
            """
            #[cfg(profile = "event")]
            fn profile_only() {}
            #[cfg(target = "unknown")]
            fn target_only() {}
            #[cfg(feature = "missing")]
            fn feature_only() {}
            fn main() {}
            """.trimIndent(),
        )
        val result = CfgFilter.filter(program, CfgConfig.HOST)
        assertTrue(result.diagnostics.isEmpty(), result.diagnostics.toString())
        assertEquals(listOf("main"), result.program.functions.map { it.name })
    }

    @Test fun `invalid cfg in an imported module reports its path`() {
        val dir = Files.createTempDirectory("cfg-module-error")
        Files.writeString(dir.resolve("engine.luch"), """
            #[cfg(color = "red")]
            import platform_qemu;
            pub fn run() {}
        """.trimIndent())
        val main = Files.writeString(dir.resolve("main.luch"), """
            import engine;
            fn main() { engine.run(); }
        """.trimIndent())
        val result = assertInstanceOf(CompileResult.Failure::class.java,
            Compiler.compile(main.toString(), Files.readAllBytes(main), CfgConfig.HOST))
        val diagnostic = result.diagnostics.single { it.code == "UNKNOWN_CFG_KEY" }
        assertTrue(diagnostic.span.file.endsWith("engine.luch"), diagnostic.span.file)
    }

    @Test fun `inactive imports are not resolved by the compiler`() {
        val source = """
            #[cfg(profile = "qemu")]
            import missing;
            fn main() {}
        """.trimIndent().toByteArray()
        assertInstanceOf(CompileResult.Success::class.java, Compiler.compile("test.luch", source, CfgConfig.HOST))
        val qemu = assertInstanceOf(CompileResult.Failure::class.java, Compiler.compile("test.luch", source, CfgConfig.forProfile("qemu")))
        assertTrue(qemu.diagnostics.any { it.code == "MISSING_MODULE" }, qemu.diagnostics.toString())
    }

    @Test fun `inactive declarations do not resolve their types`() {
        val source = """
            #[cfg(profile = "qemu")]
            static X: DoesNotExist = 1;
            fn main() {}
        """.trimIndent().toByteArray()
        assertInstanceOf(CompileResult.Success::class.java, Compiler.compile("test.luch", source, CfgConfig.HOST))
        val qemu = assertInstanceOf(CompileResult.Failure::class.java, Compiler.compile("test.luch", source, CfgConfig.forProfile("qemu")))
        assertTrue(qemu.diagnostics.any { it.code == "UNKNOWN_TYPE" }, qemu.diagnostics.toString())
    }
}
