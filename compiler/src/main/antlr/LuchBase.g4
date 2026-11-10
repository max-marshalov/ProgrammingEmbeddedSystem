grammar LuchBase;

// Подмножество для первого этапа. Семантические ограничения проверяются отдельно.
program : functionDecl* EOF ;
functionDecl : FN IDENT LPAREN parameters? RPAREN (ARROW resultType)? block ;
parameters : parameter (COMMA parameter)* ;
parameter : IDENT COLON scalarType ;
resultType : scalarType | VOID ;
scalarType : I8 | I16 | I32 | U8 | U16 | U32 | BOOL ;
block : LBRACE statement* RBRACE ;
statement
    : LET IDENT COLON scalarType ASSIGN expression SEMI
    | IDENT ASSIGN expression SEMI
    | RETURN expression? SEMI
    | BREAK SEMI
    | CONTINUE SEMI
    | IF expression block (ELSE (block | ifStatement))? SEMI?
    | WHILE expression block SEMI?
    | block SEMI?
    | expression SEMI
    ;
ifStatement : IF expression block (ELSE (block | ifStatement))? ;

expression : logicalOr ;
logicalOr : logicalAnd (OR_OR logicalAnd)* ;
logicalAnd : comparison (AND_AND comparison)* ;
comparison : additive ((EQ | NE | LT | LE | GT | GE) additive)* ;
additive : multiplicative ((PLUS | MINUS | BIT_OR | BIT_XOR | SAT_ADD | SAT_SUB) multiplicative)* ;
multiplicative : castExpr ((STAR | SLASH | PERCENT | SHL | SHR | BIT_AND) castExpr)* ;
castExpr : unary (AS scalarType)* ;
unary : (MINUS | BANG | BIT_NOT) unary | postfix ;
postfix : primary (LPAREN arguments? RPAREN)* ;
arguments : expression (COMMA expression)* ;
primary : INTEGER | TRUE | FALSE | IDENT | builtinCall | LPAREN expression RPAREN ;
builtinCall : BUILTIN_NAME LPAREN arguments? RPAREN ;

FN: 'fn'; LET: 'let'; IF: 'if'; ELSE: 'else'; WHILE: 'while'; RETURN: 'return';
BREAK: 'break'; CONTINUE: 'continue'; AS: 'as'; TRUE: 'true'; FALSE: 'false';
I8: 'i8'; I16: 'i16'; I32: 'i32'; U8: 'u8'; U16: 'u16'; U32: 'u32';
BOOL: 'bool'; VOID: 'void';
// Зарезервированные и пока неподдерживаемые слова не являются идентификаторами.
RESERVED: 'const' | 'static' | 'struct' | 'enum' | 'for' | 'switch' | 'ref' | 'mref'
        | 'str' | 'import' | 'pub' | 'match' | '_';
ARROW: '->'; SAT_ADD: '+|'; SAT_SUB: '-|'; OR_OR: '||'; AND_AND: '&&';
EQ: '=='; NE: '!='; LE: '<='; GE: '>='; SHL: '<<'; SHR: '>>';
ASSIGN: '='; LT: '<'; GT: '>'; PLUS: '+'; MINUS: '-'; STAR: '*';
SLASH: '/'; PERCENT: '%'; BIT_AND: '&'; BIT_OR: '|'; BIT_XOR: '^'; BANG: '!'; BIT_NOT: '~';
LPAREN: '('; RPAREN: ')'; LBRACE: '{'; RBRACE: '}'; COLON: ':'; SEMI: ';'; COMMA: ',';
INTEGER : (DECIMAL | '0x' HEXDIGIT ('_'? HEXDIGIT)* | '0b' BINDIGIT ('_'? BINDIGIT)*
          | '0o' OCTDIGIT ('_'? OCTDIGIT)*) ('i8' | 'i16' | 'i32' | 'u8' | 'u16' | 'u32')? ;
fragment DECIMAL : DIGIT ('_'? DIGIT)* ;
fragment DIGIT : [0-9] ;
fragment HEXDIGIT : [0-9a-fA-F] ;
fragment BINDIGIT : [01] ;
fragment OCTDIGIT : [0-7] ;
// Префикс и имя встроенной функции образуют единый токен.
BUILTIN_NAME : '@' [a-zA-Z_] [a-zA-Z_0-9]* ;
IDENT : [a-zA-Z_] [a-zA-Z_0-9]* ;
LINE_COMMENT : '//' ~[\r\n]* -> skip ;
BLOCK_COMMENT : '/*' .*? '*/' -> skip ;
WS : [ \t\r\n]+ -> skip ;
