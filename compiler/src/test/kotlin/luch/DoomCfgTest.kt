package luch

import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DoomCfgTest {
    @Test fun `doom pilot selects one platform import per profile`() {
        val source = Path.of("examples/doom/src/cfg_pilot/main.luch").toAbsolutePath().normalize()
        val bytes = Files.readAllBytes(source)
        val qemu = assertInstanceOf(
            CompileResult.Success::class.java, Compiler.compile(source.toString(), bytes, CfgConfig.forProfile("qemu")),
        ).llvmIr
        assertTrue(qemu.contains("platform_qemu"), "qemu IR lacks platform_qemu")
        assertTrue(!qemu.contains("ssd1306_flush"), "qemu IR contains flash code")
        val flash = assertInstanceOf(
            CompileResult.Success::class.java, Compiler.compile(source.toString(), bytes, CfgConfig.forProfile("flash")),
        ).llvmIr
        assertTrue(flash.contains("ssd1306_flush"), "flash IR lacks flash code")
        assertTrue(!flash.contains("platform_qemu"), "flash IR contains qemu code")
    }
}