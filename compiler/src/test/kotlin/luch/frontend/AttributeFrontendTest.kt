package luch.frontend

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AttributeFrontendTest {
    private fun parse(source: String): Program = assertInstanceOf(
        ParseResult.Success::class.java, Frontend.parse("test.luch", source.toByteArray()), source,
    ).program

    @Test fun `cfg parses on every declaration kind`() {
        val program = parse(
            """
            #[cfg(profile = "qemu")]
            import stdlib as std;
            #[cfg(profile = "qemu")]
            static S: u32 = 1;
            #[cfg(profile = "qemu")]
            const C: u32 = 2;
            #[cfg(profile = "qemu")]
            enum E { A }
            #[cfg(profile = "qemu")]
            struct P { x: u32 }
            fn main() {}
            """.trimIndent(),
        )
        val declarations = listOf(
            program.imports.single().attributes, program.statics.single().attributes,
            program.constants.single().attributes, program.enums.single().attributes,
            program.structs.single().attributes,
        )
        for (attributes in declarations) {
            val cfg = attributes.single()
            assertEquals("cfg", cfg.name)
            val argument = cfg.arguments.single()
            assertInstanceOf(AttributeArgument.KeyValue::class.java, argument)
            assertEquals("profile", (argument as AttributeArgument.KeyValue).key)
            assertEquals("qemu", argument.value)
        }
    }

    @Test fun `isr path and nested cfg expressions parse`() {
        val program = parse(
            """
            #[isr(stdlib.Irq::SysTick)]
            fn tick() {}
            #[cfg(any(profile = "qemu", feature = "x"))]
            fn main() {}
            """.trimIndent(),
        )
        val isr = program.functions.first().attributes.single()
        assertEquals(
            AttributeArgument.Path("stdlib", "Irq", "SysTick", isr.arguments.single().span),
            isr.arguments.single(),
        )
        val cfg = program.functions.last().attributes.single()
        val call = assertInstanceOf(AttributeArgument.Call::class.java, cfg.arguments.single())
        assertEquals("any", call.name)
        assertEquals(2, call.arguments.size)
        assertTrue(call.arguments.all { it is AttributeArgument.KeyValue })
    }

    @Test fun `string escapes decode`() {
        val program = parse("#[cfg(x = \"a\\\"b\\\\c\")] fn main() {}")
        val value = assertInstanceOf(
            AttributeArgument.KeyValue::class.java,
            program.functions.single().attributes.single().arguments.single(),
        ).value
        assertEquals("a\"b\\c", value)
    }

    @Test fun `attribute argument lists allow a trailing comma`() {
        val program = parse("#[cfg(any(profile = \"qemu\", feature = \"x\",))] fn main() {}")
        val call = assertInstanceOf(
            AttributeArgument.Call::class.java,
            program.functions.single().attributes.single().arguments.single(),
        )
        assertEquals(2, call.arguments.size)
    }

    @Test fun `empty attribute argument lists parse`() {
        val program = parse("#[cfg] fn a() {} #[cfg()] fn b() {} #[cfg(any())] fn c() {}")
        assertEquals(0, program.functions[0].attributes.single().arguments.size)
        assertEquals(0, program.functions[1].attributes.single().arguments.size)
        val nested = assertInstanceOf(
            AttributeArgument.Call::class.java,
            program.functions[2].attributes.single().arguments.single(),
        )
        assertEquals("any", nested.name)
        assertTrue(nested.arguments.isEmpty())
    }

    @Test fun `malformed attributes fail to parse`() {
        for (source in listOf(
            "#[cfg(profile = \"qemu\"] fn main() {}",
            "#[isr(stdlib.Irq::SysTick] fn tick() {}",
        )) assertInstanceOf(ParseResult.Failure::class.java, Frontend.parse("test.luch", source.toByteArray()), source)
    }
}