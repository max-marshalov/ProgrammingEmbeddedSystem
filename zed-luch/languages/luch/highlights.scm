[
  "import"
  "as"
  "pub"
  "fn"
  "struct"
  "enum"
  "const"
  "static"
  "let"
  "if"
  "else"
  "while"
  "for"
  "switch"
  "break"
  "continue"
  "return"
  "ref"
  "mref"
  "@critical"
] @keyword

[
  "i8"
  "i16"
  "i32"
  "u8"
  "u16"
  "u32"
  "atomic_u32"
  "bool"
  "str"
  "void"
  "float"
] @type.builtin

(boolean_literal) @boolean
(integer_literal) @number
(float_literal) @number
(string_literal) @string

(line_comment) @comment
(block_comment) @comment

(identifier) @variable

(attribute_name
  (identifier) @attribute)
(builtin_identifier) @function @function.builtin

(type (base_type (identifier) @type))
(reference_type ["ref" "mref"] @keyword)

(function_declaration name: (identifier) @function)
(parameter name: (identifier) @variable.parameter)
(let_declaration name: (identifier) @variable)
(const_declaration name: (identifier) @constant)
(static_declaration name: (identifier) @constant)
(struct_declaration name: (identifier) @type)
(enum_declaration name: (identifier) @type)

(call_expression
  function: (expression
    (primary_expression
      (identifier) @function @function.call)))
(builtin_call name: (builtin_identifier) @function @function.builtin)
(field_expression field: (identifier) @property)
(field_initializer field: (identifier) @property)
(struct_field name: (identifier) @property)

(enum_variant type: (identifier) @type)
(enum_variant name: (identifier) @variant)
(enum_variant_declaration name: (identifier) @variant)
(type (base_type (path (identifier) @type)))
(struct_literal type: (identifier) @type)
(struct_literal type: (path (identifier) @type))

[
  "+"
  "-"
  "*"
  "/"
  "%"
  "+|"
  "-|"
  "<<"
  ">>"
  "&"
  "|"
  "^"
  "~"
  "!"
  "&&"
  "||"
  "=="
  "!="
  "<"
  "<="
  ">"
  ">="
  "="
  "->"
  "=>"
] @operator

[
  "("
  ")"
  "["
  "]"
  "{"
  "}"
] @punctuation.bracket

[
  ","
  ";"
  "."
  ":"
  "::"
  ".."
] @punctuation.delimiter
