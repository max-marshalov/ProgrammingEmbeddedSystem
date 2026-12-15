module.exports = grammar({
  name: 'luch',

  extras: $ => [
    /\s/,
    $.line_comment,
    $.block_comment,
  ],

  word: $ => $.identifier,

  conflicts: $ => [
    [$.path, $.primary_expression],
    [$.primary_expression, $.struct_literal],
    [$.path, $.base_type],
    [$.type, $.array_type],
    [$.reference_type, $.array_type],
  ],

  rules: {
    source_file: $ => seq(
      repeat($.import_declaration),
      repeat($._declaration),
    ),

    import_declaration: $ => seq(
      repeat($.attribute),
      'import',
      field('module', choice($.identifier, $.path)),
      optional(seq('as', field('alias', $.identifier))),
      ';',
    ),

    _declaration: $ => choice(
      $.function_declaration,
      $.struct_declaration,
      $.enum_declaration,
      $.const_declaration,
      $.static_declaration,
    ),

    function_declaration: $ => seq(
      repeat($.attribute),
      optional('pub'),
      'fn',
      field('name', $.identifier),
      field('parameters', $.parameter_list),
      optional(seq('->', field('return_type', $.type))),
      field('body', $.block),
    ),

    parameter_list: $ => seq(
      '(',
      optional(seq(
        $.parameter,
        repeat(seq(',', $.parameter)),
        optional(','),
      )),
      ')',
    ),

    parameter: $ => seq(
      field('name', $.identifier),
      ':',
      field('type', $.type),
    ),

    struct_declaration: $ => seq(
      repeat($.attribute),
      optional('pub'),
      'struct',
      field('name', $.identifier),
      '{',
      optional(field('fields', $.struct_field_list)),
      '}',
      optional(';'),
    ),

    struct_field_list: $ => seq(
      $.struct_field,
      repeat(seq(choice(',', ';'), $.struct_field)),
      optional(choice(',', ';')),
    ),

    struct_field: $ => seq(
      field('name', $.identifier),
      ':',
      field('type', $.type),
    ),

    enum_declaration: $ => seq(
      repeat($.attribute),
      optional('pub'),
      'enum',
      field('name', $.identifier),
      '{',
      optional(field('variants', $.enum_variant_list)),
      '}',
      optional(';'),
    ),

    enum_variant_list: $ => seq(
      $.enum_variant_declaration,
      repeat(seq(',', $.enum_variant_declaration)),
      optional(','),
    ),

    enum_variant_declaration: $ => seq(
      field('name', $.identifier),
      optional(seq('=', field('value', $.integer_literal))),
    ),

    enum_variant: $ => seq(
      field('type', choice($.identifier, $.path)),
      '::',
      field('name', $.identifier),
    ),

    const_declaration: $ => seq(
      repeat($.attribute),
      optional('pub'),
      'const',
      field('name', $.identifier),
      ':',
      field('type', $.type),
      '=',
      field('value', $.expression),
      ';',
    ),

    static_declaration: $ => seq(
      repeat($.attribute),
      optional('pub'),
      'static',
      field('name', $.identifier),
      ':',
      field('type', $.type),
      '=',
      field('value', $.expression),
      ';',
    ),

    attribute: $ => seq(
      '#',
      '[',
      field('name', $.attribute_name),
      optional(field('arguments', $.attribute_arguments)),
      ']',
    ),

    attribute_name: $ => $.identifier,

    attribute_arguments: $ => seq(
      '(',
      optional($.attribute_argument_list),
      ')',
    ),

    attribute_argument_list: $ => seq(
      $._attribute_value,
      repeat(seq(',', $._attribute_value)),
      optional(','),
    ),

    _attribute_value: $ => choice(
      $.attribute_call,
      $.attribute_assignment,
      $.enum_variant,
      $.path,
      $.string_literal,
      $.integer_literal,
      $.boolean_literal,
      $.identifier,
    ),

    attribute_call: $ => seq(
      $.identifier,
      $.attribute_arguments,
    ),

    attribute_assignment: $ => seq(
      $.identifier,
      '=',
      $._attribute_value,
    ),

    path: $ => prec.right(seq(
      $.identifier,
      repeat1(seq('.', $.identifier)),
    )),

    type: $ => choice(
      $.base_type,
      $.reference_type,
      $.array_type,
    ),

    base_type: $ => choice(
      'i8',
      'i16',
      'i32',
      'u8',
      'u16',
      'u32',
      'atomic_u32',
      'bool',
      'str',
      'void',
      'float',
      $.path,
      $.identifier,
    ),

    reference_type: $ => seq(
      choice('ref', 'mref'),
      choice($.base_type, $.array_type, $.slice_type),
    ),

    slice_type: $ => seq(
      '[',
      $.type,
      ']',
    ),

    array_type: $ => prec.right(seq(
      $.base_type,
      repeat1($.array_suffix),
    )),

    array_suffix: $ => seq(
      '[',
      $.expression,
      ']',
    ),

    block: $ => seq(
      '{',
      repeat($._statement),
      '}',
    ),

    _statement: $ => choice(
      $.let_declaration,
      $.assignment_statement,
      $.return_statement,
      $.break_statement,
      $.continue_statement,
      $.if_statement,
      $.while_statement,
      $.for_statement,
      $.switch_statement,
      $.critical_statement,
      $.block,
      $.expression_statement,
    ),

    let_declaration: $ => seq(
      'let',
      field('name', $.identifier),
      ':',
      field('type', $.type),
      '=',
      field('value', $.expression),
      ';',
    ),

    let_declaration_bare: $ => seq(
      'let',
      field('name', $.identifier),
      ':',
      field('type', $.type),
      '=',
      field('value', $.expression),
    ),

    assignment_statement: $ => seq(
      $.expression,
      '=',
      $.expression,
      ';',
    ),

    assignment_expression: $ => prec.right(1, seq(
      $.expression,
      '=',
      $.expression,
    )),

    expression_statement: $ => seq(
      $.expression,
      ';',
    ),

    return_statement: $ => seq(
      'return',
      optional($.expression),
      ';',
    ),

    break_statement: $ => seq('break', ';'),

    continue_statement: $ => seq('continue', ';'),

    if_statement: $ => seq(
      'if',
      field('condition', $.expression),
      field('body', $.block),
      optional(seq('else', choice($.block, $.if_statement))),
    ),

    while_statement: $ => seq(
      'while',
      field('condition', $.expression),
      field('body', $.block),
      optional(';'),
    ),

    for_statement: $ => seq(
      'for',
      '(',
      optional($.for_init),
      ';',
      optional($.expression),
      ';',
      optional($.for_step),
      ')',
      field('body', $.block),
      optional(';'),
    ),

    for_init: $ => choice(
      $.let_declaration_bare,
      $.assignment_expression,
      $.expression,
    ),

    for_step: $ => choice(
      $.assignment_expression,
      $.expression,
    ),

    switch_statement: $ => seq(
      'switch',
      field('value', $.expression),
      '{',
      repeat($.switch_arm),
      '}',
      optional(';'),
    ),

    switch_arm: $ => seq(
      choice('_', $.switch_label),
      repeat(seq('|', $.switch_label)),
      '=>',
      $.block,
    ),

    switch_label: $ => choice(
      $.boolean_literal,
      $.integer_literal,
      $.enum_variant,
      $.path,
      $.identifier,
      $.unary_expression,
    ),

    critical_statement: $ => seq(
      '@critical',
      $.block,
      optional(';'),
    ),

    expression: $ => choice(
      $.binary_expression,
      $.cast_expression,
      $.unary_expression,
      $.call_expression,
      $.index_expression,
      $.slice_expression,
      $.field_expression,
      $.primary_expression,
    ),

    binary_expression: $ => choice(
      prec.left(1, seq($.expression, '||', $.expression)),
      prec.left(2, seq($.expression, '&&', $.expression)),
      prec.left(3, seq($.expression, choice('==', '!=', '<', '<=', '>', '>='), $.expression)),
      prec.left(4, seq($.expression, choice('|', '^'), $.expression)),
      prec.left(5, seq($.expression, '&', $.expression)),
      prec.left(6, seq($.expression, choice('<<', '>>'), $.expression)),
      prec.left(7, seq($.expression, choice('+|', '-|', '+', '-'), $.expression)),
      prec.left(8, seq($.expression, choice('*', '/', '%'), $.expression)),
    ),

    cast_expression: $ => prec.left(9, seq(
      $.expression,
      'as',
      $.type,
    )),

    unary_expression: $ => prec(10, seq(
      choice('-', '!', '~', '*', 'ref', 'mref'),
      $.expression,
    )),

    call_expression: $ => prec(11, seq(
      field('function', $.expression),
      '(',
      optional($.argument_list),
      ')',
    )),

    argument_list: $ => seq(
      $.expression,
      repeat(seq(',', $.expression)),
      optional(','),
    ),

    index_expression: $ => prec(11, seq(
      field('object', $.expression),
      '[',
      field('index', $.expression),
      ']',
    )),

    slice_expression: $ => prec(11, seq(
      field('object', $.expression),
      '[',
      optional(field('start', $.expression)),
      '..',
      optional(field('end', $.expression)),
      ']',
    )),

    field_expression: $ => prec(11, seq(
      field('object', $.expression),
      '.',
      field('field', $.identifier),
    )),

    primary_expression: $ => choice(
      $.identifier,
      $.integer_literal,
      $.float_literal,
      $.boolean_literal,
      $.string_literal,
      $.parenthesized_expression,
      $.array_literal,
      $.struct_literal,
      $.enum_variant,
      $.builtin_call,
    ),

    parenthesized_expression: $ => seq(
      '(',
      $.expression,
      ')',
    ),

    array_literal: $ => seq(
      '[',
      optional(choice(
        seq($.expression, ';', $.expression),
        seq($.expression, repeat(seq(',', $.expression)), optional(',')),
      )),
      ']',
    ),

    struct_literal: $ => seq(
      field('type', $.identifier),
      '{',
      optional($.field_initializer_list),
      '}',
    ),

    field_initializer_list: $ => seq(
      $.field_initializer,
      repeat(seq(',', $.field_initializer)),
      optional(','),
    ),

    field_initializer: $ => seq(
      field('field', $.identifier),
      ':',
      field('value', $.expression),
    ),

    builtin_call: $ => seq(
      field('name', $.builtin_identifier),
      '(',
      optional($.argument_list),
      ')',
    ),

    builtin_identifier: $ => /@[A-Za-z_][A-Za-z0-9_]*/,

    boolean_literal: $ => choice('true', 'false'),

    integer_literal: $ => token(seq(
      choice(
        /0[xX][0-9a-fA-F]+(_[0-9a-fA-F]+)*/,
        /0[bB][01]+(_[01]+)*/,
        /0[oO][0-7]+(_[0-7]+)*/,
        /[0-9][0-9_]*/,
      ),
      optional(choice('i8', 'i16', 'i32', 'u8', 'u16', 'u32')),
    )),

    float_literal: $ => token(prec(1, seq(
      /[0-9][0-9_]*/,
      '.',
      /[0-9][0-9_]*/,
      optional(/[eE][+-]?[0-9][0-9_]*/),
    ))),

    string_literal: $ => token(seq(
      '"',
      repeat(choice(/[^"\\\r\n]/, /\\./)),
      '"',
    )),

    identifier: $ => /[A-Za-z_][A-Za-z0-9_]*/,

    line_comment: $ => token(seq('//', /.*/)),

    block_comment: $ => token(seq(
      '/*',
      /[^*]*\*+([^/*][^*]*\*+)*/,
      '/',
    )),
  },
});
