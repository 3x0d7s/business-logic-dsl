grammar BusinessLogicDsl;

ruleSet
    : ruleDefinition* EOF
    ;

ruleDefinition
    : RULE IDENTIFIER WHEN condition THEN actionCall+
    ;

condition
    : conditionToken+
    ;

actionCall
    : IDENTIFIER DOT IDENTIFIER LPAREN arguments? RPAREN
    ;

arguments
    : argument (COMMA argument)*
    ;

argument
    : STRING
    | NUMBER
    | BOOLEAN
    | HASH IDENTIFIER
    | IDENTIFIER
    ;

conditionToken
    : IDENTIFIER
    | NUMBER
    | STRING
    | BOOLEAN
    | DOT
    | GT
    | LT
    | GE
    | LE
    | EQ
    | NEQ
    | HASH
    ;

RULE: 'rule';
WHEN: 'when';
THEN: 'then';
BOOLEAN: 'true' | 'false';
IDENTIFIER: [a-zA-Z_] [a-zA-Z_0-9]*;
NUMBER: '-'? [0-9]+ ('.' [0-9]+)?;
STRING: '"' ( '\\' . | ~["\\] )* '"';
DOT: '.';
COMMA: ',';
LPAREN: '(';
RPAREN: ')';
GT: '>';
LT: '<';
GE: '>=';
LE: '<=';
EQ: '==';
NEQ: '!=';
HASH: '#';
WS: [ \t\r\n]+ -> skip;
