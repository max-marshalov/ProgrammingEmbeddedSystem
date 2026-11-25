grammar LuchBase;

// Подмножество для первого этапа. Семантические ограничения проверяются отдельно.
program : importDecl* (functionDecl | staticDecl | constDecl | enumDecl | structDecl)* EOF ;
importDecl : attribute* IMPORT modulePath (AS IDENT)? SEMI ;
modulePath : IDENT (DOT IDENT)* ;
functionDecl : attribute* PUB? FN IDENT LPAREN parameters? RPAREN (ARROW resultType)? block ;
attribute : HASH LBRACKET IDENT (LPAREN attributeArgs? RPAREN)? RBRACKET ;
attributeArgs : attributeArg (COMMA attributeArg)* COMMA? ;
attributeArg
    : IDENT LPAREN attributeArgs? RPAREN
    | IDENT ASSIGN STRING
    | IDENT DOT IDENT DOUBLE_COLON IDENT
    | STRING
    | IDENT
    ;
structDecl : attribute* PUB? STRUCT IDENT LBRACE structFields? RBRACE SEMI? ;
structFields : structField (COMMA structField)* | (structField SEMI)+ ;
structField : IDENT COLON scalarType ;
structLiteral : IDENT (DOT IDENT)? LBRACE (fieldInitializer (COMMA fieldInitializer)*)? RBRACE ;
fieldInitializer : IDENT COLON expression ;
enumDecl : attribute* PUB? ENUM IDENT LBRACE enumVariant (COMMA enumVariant)* COMMA? RBRACE SEMI? ;
enumVariant : IDENT (ASSIGN INTEGER)? ;
staticDecl : attribute* PUB? STATIC IDENT COLON (scalarType | ATOMIC_U32) ASSIGN expression SEMI ;
constDecl : attribute* PUB? CONST IDENT COLON scalarType ASSIGN expression SEMI ;
parameters : parameter (COMMA parameter)* ;
parameter : IDENT COLON scalarType ;
resultType : scalarType | VOID ;
scalarType : referenceType | baseType (LBRACKET expression RBRACKET)* ;
referenceType : (REF | MREF) (scalarType | LBRACKET scalarType RBRACKET) ;
baseType : I8 | I16 | I32 | U8 | U16 | U32 | BOOL | FLOAT | IDENT (DOT IDENT)? ;
block : LBRACE statement* RBRACE ;
statement
    : LET IDENT COLON scalarType ASSIGN expression SEMI
    | unary ASSIGN expression SEMI
    | RETURN expression? SEMI
    | BREAK SEMI
    | CONTINUE SEMI
    | IF expression block (ELSE (block | ifStatement))? SEMI?
    | WHILE expression block SEMI?
    | FOR LPAREN forInit? SEMI expression? SEMI forStep? RPAREN block SEMI?
    | SWITCH expression LBRACE switchArm* RBRACE SEMI?
    | CRITICAL block SEMI?
    | block SEMI?
    | expression SEMI
    ;
ifStatement : IF expression block (ELSE (block | ifStatement))? ;
forInit : LET IDENT COLON scalarType ASSIGN expression | forStep ;
forStep : unary ASSIGN expression | expression ;
switchArm : (UNDERSCORE | switchLabel (BIT_OR switchLabel)*) FAT_ARROW block ;
// Верхнеуровневый | разделяет метки; скобки в primary сохраняют обычное выражение.
switchLabel : labelLogicalOr ;
labelLogicalOr : labelLogicalAnd (OR_OR labelLogicalAnd)* ;
labelLogicalAnd : labelComparison (AND_AND labelComparison)* ;
labelComparison : labelAdditive ((EQ | NE | LT | LE | GT | GE) labelAdditive)* ;
labelAdditive : multiplicative ((PLUS | MINUS | BIT_XOR | SAT_ADD | SAT_SUB) multiplicative)* ;

expression : logicalOr ;
logicalOr : logicalAnd (OR_OR logicalAnd)* ;
logicalAnd : comparison (AND_AND comparison)* ;
comparison : additive ((EQ | NE | LT | LE | GT | GE) additive)* ;
additive : multiplicative ((PLUS | MINUS | BIT_OR | BIT_XOR | SAT_ADD | SAT_SUB) multiplicative)* ;
multiplicative : castExpr ((STAR | SLASH | PERCENT | SHL | SHR | BIT_AND) castExpr)* ;
castExpr : unary (AS scalarType)* ;
unary : (MINUS | BANG | BIT_NOT | STAR | REF | MREF) unary | postfix ;
postfix : primary postfixSuffix* ;
arguments : expression (COMMA expression)* ;
postfixSuffix
    : LPAREN arguments? RPAREN
    | LBRACKET subscript RBRACKET
    | DOT IDENT
    ;

subscript : expression? DOT_DOT expression? | expression ;

arrayLiteral
    : LBRACKET (expression (SEMI expression | (COMMA expression)*))? RBRACKET
    ;

primary
    : structLiteral
    | arrayLiteral
    | FLOAT_LITERAL | INTEGER | TRUE | FALSE | enumValue | IDENT | builtinCall | LPAREN expression RPAREN ;
enumValue : IDENT (DOT IDENT)? DOUBLE_COLON IDENT ;
builtinCall : BUILTIN_NAME LPAREN arguments? RPAREN ;

FN: 'fn'; LET: 'let'; STATIC: 'static'; CONST: 'const'; IMPORT: 'import'; PUB: 'pub'; ENUM: 'enum'; STRUCT: 'struct'; IF: 'if'; ELSE: 'else'; WHILE: 'while'; FOR: 'for'; RETURN: 'return';
CRITICAL: '@critical';
SWITCH: 'switch'; UNDERSCORE: '_'; FAT_ARROW: '=>';
BREAK: 'break'; CONTINUE: 'continue'; AS: 'as'; TRUE: 'true'; FALSE: 'false';
I8: 'i8'; I16: 'i16'; I32: 'i32'; U8: 'u8'; U16: 'u16'; U32: 'u32';
BOOL: 'bool'; FLOAT: 'float'; VOID: 'void';
ATOMIC_U32: 'atomic_u32';
// Зарезервированные и пока неподдерживаемые слова не являются идентификаторами.
REF: 'ref'; MREF: 'mref'; DOT_DOT: '..';
RESERVED: 'str' | 'match' | 'double';
ARROW: '->'; SAT_ADD: '+|'; SAT_SUB: '-|'; OR_OR: '||'; AND_AND: '&&';
EQ: '=='; NE: '!='; LE: '<='; GE: '>='; SHL: '<<'; SHR: '>>';
ASSIGN: '='; LT: '<'; GT: '>'; PLUS: '+'; MINUS: '-'; STAR: '*';
SLASH: '/'; PERCENT: '%'; BIT_AND: '&'; BIT_OR: '|'; BIT_XOR: '^'; BANG: '!'; BIT_NOT: '~';
LPAREN: '('; RPAREN: ')'; LBRACE: '{'; RBRACE: '}'; LBRACKET: '['; RBRACKET: ']';
HASH: '#'; DOT: '.'; DOUBLE_COLON: '::'; COLON: ':'; SEMI: ';'; COMMA: ',';
FLOAT_LITERAL : DECIMAL ('.' DECIMAL EXPONENT? | EXPONENT) ;
INTEGER : (DECIMAL | '0x' HEXDIGIT ('_'? HEXDIGIT)* | '0b' BINDIGIT ('_'? BINDIGIT)*
          | '0o' OCTDIGIT ('_'? OCTDIGIT)*) ('i8' | 'i16' | 'i32' | 'u8' | 'u16' | 'u32')? ;
fragment EXPONENT : [eE] [+-]? DECIMAL ;
fragment DECIMAL : DIGIT ('_'? DIGIT)* ;
fragment DIGIT : [0-9] ;
fragment HEXDIGIT : [0-9a-fA-F] ;
fragment BINDIGIT : [01] ;
fragment OCTDIGIT : [0-7] ;
// Префикс и имя встроенной функции образуют единый токен.
BUILTIN_NAME : '@' [a-zA-Z_] [a-zA-Z_0-9]* ;
STRING : '"' ( '\\' ["\\] | ~["\\\r\n] )* '"' ;
IDENT : [a-zA-Z_] [a-zA-Z_0-9]* ;
LINE_COMMENT : '//' ~[\r\n]* -> skip ;
BLOCK_COMMENT : '/*' .*? '*/' -> skip ;
WS : [ \t\r\n]+ -> skip ;
