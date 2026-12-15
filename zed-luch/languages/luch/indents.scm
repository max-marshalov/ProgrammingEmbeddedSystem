(block
  "{" @start
  "}" @end) @indent

(struct_declaration
  "{" @start
  "}" @end) @indent

(enum_declaration
  "{" @start
  "}" @end) @indent

(switch_statement
  "{" @start
  "}" @end) @indent

(struct_literal
  "{" @start
  "}" @end) @indent

(array_literal
  "[" @start
  "]" @end) @indent

(switch_statement
  (switch_arm) @outdent)
