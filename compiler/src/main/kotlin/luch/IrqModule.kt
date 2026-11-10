package luch

import luch.frontend.Frontend
import luch.frontend.ParseResult
import luch.frontend.Program
import java.math.BigInteger
import java.nio.file.Files
import java.nio.file.Path

/** Ограниченный реальный импорт stdlib.luch для разрешения публичного enum Irq. */
internal object IrqModule {
    data class Resolution(val aliases: Map<String, Map<String, Int>>, val diagnostics: List<CompileDiagnostic>)

    // Имена и индексы совместимого подмножества подтверждены обоими CMSIS headers;
    // принимать неизвестное имя только по допустимому числу небезопасно.
    private val canonical = mapOf(
        "SysTick" to 15, "EXTI0" to 22, "EXTI1" to 23, "EXTI2" to 24, "EXTI3" to 25, "EXTI4" to 26,
        "DMA1_Stream0" to 27, "DMA1_Stream1" to 28, "DMA1_Stream2" to 29, "DMA1_Stream3" to 30,
        "DMA1_Stream4" to 31, "DMA1_Stream5" to 32, "DMA1_Stream6" to 33, "EXTI9_5" to 39,
        "TIM2" to 44, "TIM3" to 45, "TIM4" to 46, "I2C1_EV" to 47, "I2C1_ER" to 48,
        "I2C2_EV" to 49, "I2C2_ER" to 50, "SPI1" to 51, "SPI2" to 52, "USART1" to 53,
        "USART2" to 54, "USART3" to 55, "EXTI15_10" to 56, "DMA1_Stream7" to 63,
        "TIM5" to 66, "SPI3" to 67, "UART4" to 68, "UART5" to 69, "TIM6_DAC" to 70,
        "TIM7" to 71, "DMA2_Stream0" to 72, "DMA2_Stream1" to 73, "DMA2_Stream2" to 74,
        "DMA2_Stream3" to 75, "DMA2_Stream4" to 76, "DMA2_Stream5" to 84, "DMA2_Stream6" to 85,
        "DMA2_Stream7" to 86, "USART6" to 87, "I2C3_EV" to 88, "I2C3_ER" to 89,
        "FPU" to 97,
        // Примеры целеспецифичных векторов распознаются, но проверка ISR их отклонит.
        "UART7" to 98, "UART8" to 99, "SPI4" to 100, "SPI5" to 101, "SPI6" to 102,
        "SAI1" to 103, "DMA2D" to 106,
    )

    fun resolve(file: String, program: Program): Resolution {
        val errors = mutableListOf<CompileDiagnostic>()
        val aliases = linkedMapOf<String, Map<String, Int>>()
        if (program.enums.isNotEmpty()) {
            for (enum in program.enums) errors.add(CompileDiagnostic(
                "UNSUPPORTED_ENUM", enum.span, "Enum values are currently supported only in imported stdlib.Irq attributes"
            ))
        }
        var variants: Map<String, Int>? = null
        for (import in program.imports) {
            if (import.module != "stdlib") {
                errors.add(CompileDiagnostic("UNSUPPORTED_IMPORT", import.span, "Only import stdlib is currently supported"))
                continue
            }
            if (aliases.containsKey(import.alias) || program.functions.any { it.name == import.alias || it.name == import.module } ||
                program.statics.any { it.name == import.alias || it.name == import.module }) {
                errors.add(CompileDiagnostic("DUPLICATE_MODULE_NAME", import.span, "Duplicate module alias '${import.alias}'"))
                continue
            }
            if (variants == null) {
                val path = Path.of(file).toAbsolutePath().parent.resolve("stdlib.luch")
                val bytes = try { Files.readAllBytes(path) } catch (_: java.io.IOException) {
                    errors.add(CompileDiagnostic("MISSING_MODULE", import.span, "Cannot read imported module '$path'"))
                    continue
                }
                val module = when (val parsed = Frontend.parse(path.toString(), bytes)) {
                    is ParseResult.Failure -> {
                        errors.addAll(parsed.diagnostics.map { CompileDiagnostic(it.code.name, it.span, it.message) })
                        continue
                    }
                    is ParseResult.Success -> parsed.program
                }
                val decl = module.enums.singleOrNull { it.name == "Irq" && it.public }
                if (decl == null || module.enums.size != 1 || module.functions.isNotEmpty() ||
                    module.statics.isNotEmpty() || module.imports.isNotEmpty()) {
                    errors.add(CompileDiagnostic("INVALID_IRQ_MODULE", import.span,
                        "stdlib.luch must currently contain one public enum Irq"))
                    continue
                }
                val names = linkedMapOf<String, Int>()
                val usedValues = mutableSetOf<Int>()
                var previous = -1
                var valid = true
                for (variant in decl.variants) {
                    val value = variant.literal?.let(::literalU8) ?: if (variant.literal == null) previous + 1 else -1
                    if (value !in 0..255 || names.containsKey(variant.name) || !usedValues.add(value) ||
                        canonical[variant.name] != value) {
                        errors.add(CompileDiagnostic("INVALID_IRQ_ENUM", variant.span,
                            "Irq variant must have its unique canonical target index"))
                        valid = false
                    } else names[variant.name] = value
                    previous = value
                }
                if (!valid) continue
                variants = names
            }
            aliases[import.alias] = checkNotNull(variants)
        }
        return Resolution(aliases, errors)
    }

    private fun literalU8(text: String): Int? {
        val clean = text.replace("_", "")
        val bare = if (clean.endsWith("u8")) clean.dropLast(2) else clean
        val radix = when {
            bare.startsWith("0x") -> 16
            bare.startsWith("0b") -> 2
            bare.startsWith("0o") -> 8
            else -> 10
        }
        val digits = if (radix == 10) bare else bare.drop(2)
        return runCatching { BigInteger(digits, radix) }.getOrNull()
            ?.takeIf { it.signum() >= 0 && it <= BigInteger.valueOf(255) }?.toInt()
    }
}
