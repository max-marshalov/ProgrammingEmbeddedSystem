package luch

import luch.backend.LlvmEmitter
import luch.checker.CheckResult
import luch.checker.Checker
import luch.frontend.Frontend
import luch.frontend.ParseResult
import luch.semantics.SourceSpan
import java.nio.file.Path

data class CompileDiagnostic(val code: String, val span: SourceSpan, val message: String)

sealed interface CompileResult {
    data class Success(val llvmIr: String) : CompileResult
    data class Failure(val diagnostics: List<CompileDiagnostic>) : CompileResult
}

/** Compile a source module and its reachable imports to one checked LLVM unit. */
object Compiler {
    fun compile(file: String, bytes: ByteArray): CompileResult = compile(file, bytes, CfgConfig.HOST)

    fun compile(file: String, bytes: ByteArray, config: CfgConfig): CompileResult =
        compileInternal(file, bytes, false, config)

    /** Проверяет контракт входа однопроходной программы перед компоновкой прошивки. */
    fun compileProgram(file: String, bytes: ByteArray): CompileResult = compileProgram(file, bytes, CfgConfig.HOST)

    fun compileProgram(file: String, bytes: ByteArray, config: CfgConfig): CompileResult =
        compileInternal(file, bytes, true, config)

    private fun compileInternal(file: String, bytes: ByteArray, programMode: Boolean, config: CfgConfig): CompileResult {
        if (programMode && Path.of(file).fileName.toString() != "main.luch") {
            return CompileResult.Failure(listOf(CompileDiagnostic(
                "INVALID_MAIN_MODULE", SourceSpan(file, 0, 0), "The program module must be named 'main.luch'"
            )))
        }
        val program = when (val parsed = Frontend.parse(file, bytes)) {
            is ParseResult.Failure -> return CompileResult.Failure(parsed.diagnostics.map {
                CompileDiagnostic(it.code.name, it.span, it.message)
            })
            is ParseResult.Success -> parsed.program
        }
        val cfged = CfgFilter.filter(program, config)
        if (cfged.diagnostics.isNotEmpty()) return CompileResult.Failure(cfged.diagnostics)
        val filtered = cfged.program
        if (programMode) {
            val entries = filtered.functions.filter { it.name == "main" }
            if (entries.size != 1) return CompileResult.Failure(listOf(CompileDiagnostic(
                "MISSING_MAIN", entries.firstOrNull()?.nameSpan ?: SourceSpan(file, 0, 0),
                "The program must contain exactly one 'main' function"
            )))
            val main = entries.single()
            if (main.parameters.isNotEmpty() || main.returnType != null)
                return CompileResult.Failure(listOf(CompileDiagnostic(
                    "INVALID_MAIN", main.nameSpan, "'main' must have no parameters and return void"
                )))
        }
        val modules = ModuleResolver.resolve(file, filtered, config)
        if (modules.diagnostics.isNotEmpty()) return CompileResult.Failure(modules.diagnostics)
        return when (val checked = Checker.check(modules.program, modules.irqAliases)) {
            is CheckResult.Failure -> CompileResult.Failure(checked.diagnostics.map {
                CompileDiagnostic(it.code.name, it.span, modules.describe(it.message))
            })
            is CheckResult.Success -> CompileResult.Success(LlvmEmitter.emit(checked.checked))
        }
    }
}
