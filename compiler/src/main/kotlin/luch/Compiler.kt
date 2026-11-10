package luch

import luch.backend.LlvmEmitter
import luch.checker.CheckResult
import luch.checker.Checker
import luch.frontend.Frontend
import luch.frontend.ParseResult
import luch.semantics.SourceSpan

data class CompileDiagnostic(val code: String, val span: SourceSpan, val message: String)

sealed interface CompileResult {
    data class Success(val llvmIr: String) : CompileResult
    data class Failure(val diagnostics: List<CompileDiagnostic>) : CompileResult
}

/** Компиляция одного модуля скалярного подмножества в LLVM IR. */
object Compiler {
    fun compile(file: String, bytes: ByteArray): CompileResult {
        val program = when (val parsed = Frontend.parse(file, bytes)) {
            is ParseResult.Failure -> return CompileResult.Failure(parsed.diagnostics.map {
                CompileDiagnostic(it.code.name, it.span, it.message)
            })
            is ParseResult.Success -> parsed.program
        }
        return when (val checked = Checker.check(program)) {
            is CheckResult.Failure -> CompileResult.Failure(checked.diagnostics.map {
                CompileDiagnostic(it.code.name, it.span, it.message)
            })
            is CheckResult.Success -> CompileResult.Success(LlvmEmitter.emit(checked.checked))
        }
    }
}
