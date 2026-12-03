grammar BusinessLogicDsl;

/*
 * Business Logic DSL, grammar v2.
 *
 * Backward compatible with v1 rule files:
 *     rule Name
 *     when #a == "X" and #b == true
 *     then bean.method(#a, "literal", 10)
 *
 * New in v2:
 *   - context schema:     context { amount: number, vip: boolean, title: string }
 *   - rule options:       rule Name priority 10 description "text"
 *   - real expression language (and/or/not, parentheses, arithmetic, in [...],
 *     null-safe property access and whitelisted method calls)
 *   - "stop" after actions: rule terminates evaluation of lower-priority rules
 *   - decisions: "then set #discount = 15" writes a value into the context
 *     (the calling service reads it after execution)
 *   - embedded executable specifications:
 *         test Name given amount = 1500, vip = true expect RuleA, RuleB with discount = 15
 *   - comments: // line and block comments
 */

ruleSet
    : contextDecl? (ruleDefinition | testDefinition)* EOF
    ;

// ---------------------------------------------------------------- context schema

contextDecl
    : CONTEXT LBRACE (fieldDecl (COMMA? fieldDecl)*)? RBRACE
    ;

fieldDecl
    : name COLON name
    ;

// ---------------------------------------------------------------- rules

ruleDefinition
    : RULE name ruleOption* WHEN expression thenClause+ STOP?
    ;

ruleOption
    : PRIORITY MINUS? NUMBER          # priorityOption
    | DESCRIPTION STRING              # descriptionOption
    ;

thenClause
    : THEN thenItem (COMMA? thenItem)*
    ;

thenItem
    : actionCall
    | assignAction
    ;

// decision: writes a value into the rule context, e.g.  set #blockMinutes = 5
assignAction
    : SET HASH? name ASSIGN expression
    ;

actionCall
    : name DOT name LPAREN arguments? RPAREN
    ;

arguments
    : expression (COMMA expression)*
    ;

// ---------------------------------------------------------------- tests

testDefinition
    : TEST name GIVEN assignment (COMMA assignment)* EXPECT expectation (WITH assignment (COMMA assignment)*)?
    ;

assignment
    : name ASSIGN MINUS? literal
    ;

expectation
    : NONE                            # expectNone
    | name (COMMA name)*              # expectRules
    ;

// ---------------------------------------------------------------- expressions
// Alternatives are listed from the highest to the lowest precedence.

expression
    : LPAREN expression RPAREN                                           # parenExpr
    | primary                                                            # primaryExpr
    | BANG expression                                                    # bangExpr
    | MINUS expression                                                   # negExpr
    | expression op=(STAR | SLASH | PERCENT) expression                  # mulExpr
    | expression op=(PLUS | MINUS) expression                            # addExpr
    | expression op=(GT | LT | GE | LE) expression                       # cmpExpr
    | expression op=(EQ | NEQ) expression                                # eqExpr
    | expression NOT? IN LBRACK (expression (COMMA expression)*)? RBRACK # inExpr
    | NOT expression                                                     # notExpr
    | expression (AND | ANDAND) expression                               # andExpr
    | expression (OR | OROR) expression                                  # orExpr
    ;

primary
    : primary DOT name LPAREN arguments? RPAREN   # methodCall
    | primary DOT name                            # propertyAccess
    | HASH name                                   # varRef
    | literal                                     # literalPrimary
    | IDENTIFIER                                  # symbolPrimary
    ;

literal
    : NUMBER
    | STRING
    | BOOLEAN
    | NULL
    ;

// Soft keywords may be used as variable, bean, method and field names.
name
    : IDENTIFIER
    | CONTEXT | TEST | GIVEN | EXPECT | NONE | PRIORITY | DESCRIPTION | STOP | IN | SET | WITH
    ;

// ---------------------------------------------------------------- lexer

RULE: 'rule';
WHEN: 'when';
THEN: 'then';
STOP: 'stop';
PRIORITY: 'priority';
DESCRIPTION: 'description';
CONTEXT: 'context';
TEST: 'test';
GIVEN: 'given';
EXPECT: 'expect';
NONE: 'none';
SET: 'set';
WITH: 'with';
AND: 'and';
OR: 'or';
NOT: 'not';
IN: 'in';
NULL: 'null';
BOOLEAN: 'true' | 'false';

IDENTIFIER: [a-zA-Z_] [a-zA-Z_0-9]*;
NUMBER: [0-9]+ ('.' [0-9]+)?;
STRING: '"' ( '\\' . | ~["\\] )* '"' | '\'' ( '\\' . | ~['\\] )* '\'';

ANDAND: '&&';
OROR: '||';
GE: '>=';
LE: '<=';
EQ: '==';
NEQ: '!=';
GT: '>';
LT: '<';
BANG: '!';
ASSIGN: '=';
PLUS: '+';
MINUS: '-';
STAR: '*';
SLASH: '/';
PERCENT: '%';
DOT: '.';
COMMA: ',';
COLON: ':';
LPAREN: '(';
RPAREN: ')';
LBRACK: '[';
RBRACK: ']';
LBRACE: '{';
RBRACE: '}';
HASH: '#';

LINE_COMMENT: '//' ~[\r\n]* -> skip;
BLOCK_COMMENT: '/*' .*? '*/' -> skip;
WS: [ \t\r\n]+ -> skip;
