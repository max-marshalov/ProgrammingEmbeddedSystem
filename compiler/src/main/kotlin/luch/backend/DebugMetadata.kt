package luch.backend

import luch.checker.CheckedProgram
import luch.frontend.DebugSources
import luch.frontend.FunctionDecl
import luch.frontend.StaticDecl
import luch.semantics.ScalarType
import luch.semantics.SourceSpan
import luch.semantics.byteAlignment
import luch.semantics.byteSize

/** Debug records share the checked program's types, source coordinates and ABI layout. */
internal class DebugMetadata(private val checked: CheckedProgram, private val sources: DebugSources) {
    private data class UnitInfo(val file: String, val id: String, val globals: MutableList<String>)
    private val nodes = mutableListOf<String>()
    private val units = linkedMapOf<String, UnitInfo>()
    private val types = mutableMapOf<ScalarType, String>()
    private val locations = mutableMapOf<Triple<String, Int, Int>, String>()
    private val structs = checked.program.structs.associateBy { it.name }
    private val enums = checked.program.enums.associateBy { it.name }

    init { unit(sources.rootFile) }

    private fun node(body: String): String {
        nodes.add(body)
        return "!${nodes.lastIndex}"
    }

    private fun define(id: String, body: String) {
        nodes[id.substring(1).toInt()] = body
    }

    private fun list(elements: List<String>) = node(elements.joinToString(", ", "!{", "}"))

    // LLVM metadata strings escape UTF-8 bytes, including quote, backslash and control bytes.
    private fun quoted(text: String): String = buildString {
        append('"')
        for (byte in text.toByteArray(Charsets.UTF_8)) {
            val value = byte.toInt() and 255
            if (value in 32..126 && value != 34 && value != 92) append(value.toChar())
            else {
                append('\\')
                append("0123456789ABCDEF"[value ushr 4])
                append("0123456789ABCDEF"[value and 15])
            }
        }
        append('"')
    }

    private fun unit(filename: String): UnitInfo = units.getOrPut(filename) {
        val path = sources.debugPath(filename)
        val name = if (path.isAbsolute) path.fileName.toString() else path.joinToString("/")
        val directory = if (path.isAbsolute) path.parent.toString() else "."
        val file = node("!DIFile(filename: ${quoted(name)}, directory: ${quoted(directory)})")
        UnitInfo(file, node(""), mutableListOf())
    }

    // ELF symbols carry the mangled ABI names; DWARF carries the Luch spellings.
    fun function(decl: FunctionDecl): String {
        val unit = unit(decl.span.file)
        val result = decl.returnType?.let(::type) ?: "null"
        val signature = list(listOf(result) + decl.parameters.map { type(it.type) })
        val subroutine = node("!DISubroutineType(types: $signature)")
        val line = sources.position(decl.nameSpan).first
        val bodyLine = sources.position(decl.body.span).first
        return node("distinct !DISubprogram(name: ${quoted(sources.sourceName(decl.name))}, " +
            "scope: ${unit.file}, file: ${unit.file}, line: $line, type: $subroutine, scopeLine: $bodyLine, " +
            "spFlags: DISPFlagDefinition, unit: ${unit.id})")
    }

    fun block(scope: String, start: SourceSpan): String {
        val (line, column) = sources.position(start)
        return node("distinct !DILexicalBlock(scope: $scope, file: ${unit(start.file).file}, line: $line, column: ${column(column)})")
    }

    private fun column(value: Int) = if (value in 1..65535) value else 0

    fun location(scope: String, span: SourceSpan): String {
        val (line, sourceColumn) = sources.position(span)
        val column = column(sourceColumn)
        return locations.getOrPut(Triple(scope, line, column)) {
            node("!DILocation(line: $line, column: $column, scope: $scope)")
        }
    }

    fun declare(name: String, declaredType: ScalarType, span: SourceSpan, scope: String, pointer: String, arg: Int? = null): String {
        val argument = if (arg == null) "" else "arg: $arg, "
        val variable = node("!DILocalVariable(name: ${quoted(name)}, ${argument}scope: $scope, file: ${unit(span.file).file}, " +
            "line: ${sources.position(span).first}, type: ${type(declaredType)})")
        return "  #dbg_declare(ptr $pointer, $variable, !DIExpression(), ${location(scope, span)})\n"
    }

    fun global(decl: StaticDecl): String {
        val unit = unit(decl.nameSpan.file)
        val variable = node("distinct !DIGlobalVariable(name: ${quoted(sources.sourceName(decl.name))}, " +
            "scope: ${unit.id}, file: ${unit.file}, line: ${sources.position(decl.nameSpan).first}, type: ${type(decl.type)}, " +
            "isLocal: true, isDefinition: true)")
        val expr = node("!DIGlobalVariableExpression(var: $variable, expr: !DIExpression())")
        unit.globals.add(expr)
        return ", !dbg $expr"
    }

    private fun type(syntax: ScalarType): String {
        val value = checked.resolvedTypes[syntax] ?: syntax
        types[value]?.let { return it }
        val id = node("")
        types[value] = id
        val body = when (value) {
            is ScalarType.Array -> {
                val range = node("!DISubrange(count: ${value.length})")
                "!DICompositeType(tag: DW_TAG_array_type, baseType: ${type(value.element)}, size: ${value.byteSize() * 8}, elements: ${list(listOf(range))})"
            }
            is ScalarType.Struct -> {
                val decl = structs.getValue(value.name)
                val file = unit(decl.nameSpan.file).file
                val fields = value.fields.mapIndexed { index, field ->
                    val line = sources.position(decl.fields[index].nameSpan).first
                    member(id, field.name, field.type, field.offset, ", file: $file, line: $line")
                }
                "distinct !DICompositeType(tag: DW_TAG_structure_type, name: ${quoted(sources.sourceName(value.name))}, file: $file, " +
                    "line: ${sources.position(decl.nameSpan).first}, size: ${value.size * 8}, align: ${value.alignment * 8}, elements: ${list(fields)})"
            }
            is ScalarType.Enum -> {
                val decl = enums[value.name]
                val origin = decl?.let { ", file: ${unit(it.span.file).file}, line: ${sources.position(it.span).first}" }.orEmpty()
                val variants = checked.enumVariants.getValue(value.name).map { (name, number) ->
                    node("!DIEnumerator(name: ${quoted(name)}, value: $number, isUnsigned: true)")
                }
                "!DICompositeType(tag: DW_TAG_enumeration_type, name: ${quoted(sources.sourceName(value.name))}$origin, " +
                    "baseType: ${type(ScalarType.U8)}, size: 8, elements: ${list(variants)})"
            }
            is ScalarType.Ref -> {
                val slice = value.target as? ScalarType.Slice
                if (slice == null) {
                    "!DIDerivedType(tag: DW_TAG_pointer_type, baseType: ${type(value.target)}, size: ${sources.pointerBits})"
                } else {
                    // The LLVM value is { ptr, i32 }; its tail is padded to pointer alignment.
                    val pointerBits = sources.pointerBits
                    val pointer = type(ScalarType.Ref(slice.element, value.mutable))
                    val data = node("!DIDerivedType(tag: DW_TAG_member, name: \"data\", scope: $id, baseType: $pointer, " +
                        "size: $pointerBits, align: $pointerBits)")
                    val length = member(id, "length", ScalarType.U32, (pointerBits / 8).toLong())
                    "!DICompositeType(tag: DW_TAG_structure_type, name: ${quoted(value.spelling)}, size: ${pointerBits * 2}, " +
                        "align: $pointerBits, elements: ${list(listOf(data, length))})"
                }
            }
            else -> {
                val encoding = when {
                    value == ScalarType.FLOAT -> "DW_ATE_float"
                    value == ScalarType.BOOL -> "DW_ATE_boolean"
                    value.signed -> "DW_ATE_signed"
                    else -> "DW_ATE_unsigned"
                }
                "!DIBasicType(name: ${quoted(value.spelling)}, size: ${value.bits}, encoding: $encoding)"
            }
        }
        define(id, body)
        return id
    }

    private fun member(scope: String, name: String, value: ScalarType, offset: Long, origin: String = ""): String =
        node("!DIDerivedType(tag: DW_TAG_member, name: ${quoted(name)}, scope: $scope$origin, baseType: ${type(value)}, " +
            "size: ${value.byteSize() * 8}, align: ${value.byteAlignment() * 8}, offset: ${offset * 8})")

    fun writeTo(output: StringBuilder) {
        for (unit in units.values) {
            val globals = if (unit.globals.isEmpty()) "" else ", globals: ${list(unit.globals)}"
            define(unit.id, "distinct !DICompileUnit(language: DW_LANG_C99, file: ${unit.file}, producer: \"Luch\", " +
                "isOptimized: false, runtimeVersion: 0, emissionKind: FullDebug$globals)")
        }
        output.append("!llvm.dbg.cu = !{").append(units.values.joinToString(", ") { it.id }).append("}\n")
        val version = node("!{i32 2, !\"Dwarf Version\", i32 4}")
        val info = node("!{i32 2, !\"Debug Info Version\", i32 3}")
        output.append("!llvm.module.flags = !{$version, $info}\n")
        nodes.forEachIndexed { index, body -> output.append("!$index = $body\n") }
    }
}
