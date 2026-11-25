package luch

import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DoomCfgTest {
    @Test fun `doom main selects one entry and platform per profile`() {
        val source = Path.of("examples/doom/src/main.luch").toAbsolutePath().normalize()
        val bytes = Files.readAllBytes(source)
        val qemu = assertInstanceOf(
            CompileResult.Success::class.java, Compiler.compile(source.toString(), bytes, CfgConfig.forProfile("qemu")),
        ).llvmIr
        assertTrue(qemu.contains("entry_qemu"), "qemu IR lacks entry_qemu")
        assertTrue(qemu.contains("platform_qemu"), "qemu IR lacks platform_qemu")
        assertTrue(!qemu.contains("ssd1306_flush"), "qemu IR contains flash code")
        val flash = assertInstanceOf(
            CompileResult.Success::class.java, Compiler.compile(source.toString(), bytes, CfgConfig.forProfile("flash")),
        ).llvmIr
        assertTrue(flash.contains("entry_flash"), "flash IR lacks entry_flash")
        assertTrue(flash.contains("ssd1306_flush"), "flash IR lacks flash code")
        assertTrue(!flash.contains("entry_qemu") && !flash.contains("platform_qemu"), "flash IR contains qemu code")
    }
}