grammar SelectBaseline;

statement: statementBody EOF;

statementBody
    : WITH cte (COMMA cte)* queryExpression
    | queryExpression
    | insertStatement
    | updateStatement
    | deleteStatement
    ;

insertStatement
    : INSERT INTO identifier alias? insertColumns? insertSource returningClause?
    ;

insertColumns: LEFT_PAREN identifier (COMMA identifier)* RIGHT_PAREN;

insertSource
    : VALUES insertValuesRow (COMMA insertValuesRow)*
    | queryTerm
    ;

insertValuesRow: LEFT_PAREN expression (COMMA expression)* RIGHT_PAREN;

updateStatement
    : UPDATE identifier alias? SET updateAssignment (COMMA updateAssignment)*
      whereClause? updateTail
    ;

updateAssignment: identifier EQ expression;

inList: IN LEFT_PAREN expression (COMMA expression)* RIGHT_PAREN;

updateTail
    : updateLimit returningClause?
    | returningClause
    ;

updateLimit: LIMIT expression;

deleteStatement
    : DELETE FROM identifier alias? whereClause? deleteTail
    ;

deleteTail
    : deleteLimit returningClause?
    | returningClause
    ;

deleteLimit: LIMIT expression;

returningClause: RETURNING expression (COMMA expression)*;

cte: identifier AS LEFT_PAREN statementBody RIGHT_PAREN;

queryExpression: queryTerm (setOperator queryTerm)*;

setOperator
    : UNION setQuantifier?
    | INTERSECT setQuantifier?
    | EXCEPT setQuantifier?
    ;

setQuantifier: ALL | DISTINCT;

queryTerm
    : SELECT DISTINCT? selectItem (COMMA selectItem)*
      fromClause?
      whereClause?
      groupByClause?
      havingClause?
      orderClause?
      limitClause?
    ;

fromClause: FROM relationExpression;
whereClause: WHERE expression;
groupByClause: GROUP BY expression (COMMA expression)*;
havingClause: HAVING expression;

relationExpression
    : primaryRelation (joinClause)*
    ;

joinClause
    : COMMA primaryRelation
    | joinType primaryRelation (ON expression)?
    ;

joinType
    : JOIN
    | CROSS JOIN
    | INNER JOIN
    | (LEFT | RIGHT | FULL) OUTER? JOIN
    ;

primaryRelation
    : LEFT_PAREN statementBody RIGHT_PAREN alias?
    | identifier alias?
    ;

alias: AS? identifier;

selectItem
    : STAR
    | qualifiedName DOT STAR
    | expression alias?
    ;

expression
    : booleanExpression
    ;

booleanExpression: orExpression;

orExpression: andExpression (OR andExpression)*;

andExpression: notExpression (AND notExpression)*;

notExpression: NOT notExpression | predicateExpression;

predicateExpression: additiveExpression (comparisonOperator additiveExpression)?;

additiveExpression: multiplicativeExpression ((PLUS | MINUS) multiplicativeExpression)*;

multiplicativeExpression: unaryExpression ((STAR | SLASH | PERCENT) unaryExpression)*;

unaryExpression: MINUS unaryExpression | primaryExpression;

primaryExpression
    : LEFT_PAREN subqueryExpression RIGHT_PAREN
    | LEFT_PAREN expression RIGHT_PAREN
    | functionCall
    | castExpression
    | caseExpression
    | literal
    | qualifiedName inList?
    ;

subqueryExpression
    : SELECT DISTINCT? selectItem (COMMA selectItem)*
      fromClause?
      whereClause?
      orderClause?
    ;

comparisonOperator: EQ | NOT_EQ | LESS_EQ | GREATER_EQ | LESS | GREATER;

functionCall
    : qualifiedName LEFT_PAREN (STAR | expression (COMMA expression)*)? RIGHT_PAREN
      (OVER (identifier | LEFT_PAREN windowDefinition RIGHT_PAREN))?
    ;

windowDefinition
    : PARTITION BY expression (COMMA expression)* orderClause?
    | orderClause
    ;

orderClause: ORDER BY orderItem (COMMA orderItem)*;

limitClause
    : LIMIT expression OFFSET expression
    | LIMIT expression COMMA expression
    | LIMIT expression
    ;

castExpression: CAST LEFT_PAREN expression AS identifier RIGHT_PAREN;

caseExpression
    : CASE (WHEN expression THEN expression)+ (ELSE expression)? END
    ;

literal
    : NUMBER
    | STRING
    | DOUBLE_QUOTED_STRING
    | TRUE
    | FALSE
    | NULL
    ;

orderItem: expression (ASC | DESC)?;

qualifiedName: identifier (DOT identifier)*;

identifier
    : IDENTIFIER
    | DOUBLE_QUOTED_IDENTIFIER
    | BACKTICK_QUOTED_IDENTIFIER
    | ASC
    | CASE
    | CAST
    | ELSE
    | END
    | FALSE
    | FROM
    | FULL
    | GROUP
    | HAVING
    | AND
    | OR
    | NOT
    | INNER
    | JOIN
    | LEFT
    | NULL
    | ON
    | ORDER
    | RIGHT
    | SELECT
    | THEN
    | TRUE
    | WINDOW
    ;

SELECT: S E L E C T;
DISTINCT: D I S T I N C T;
FROM: F R O M;
WHERE: W H E R E;
GROUP: G R O U P;
HAVING: H A V I N G;
ORDER: O R D E R;
BY: B Y;
UNION: U N I O N;
INTERSECT: I N T E R S E C T;
EXCEPT: E X C E P T;
ALL: A L L;
AS: A S;
ON: O N;
JOIN: J O I N;
INNER: I N N E R;
LEFT: L E F T;
RIGHT: R I G H T;
FULL: F U L L;
CROSS: C R O S S;
OUTER: O U T E R;
OVER: O V E R;
PARTITION: P A R T I T I O N;
ASC: A S C;
DESC: D E S C;
NULLS: N U L L S;
FIRST: F I R S T;
LAST: L A S T;
LIMIT: L I M I T;
OFFSET: O F F S E T;
CASE: C A S E;
WHEN: W H E N;
THEN: T H E N;
ELSE: E L S E;
END: E N D;
CAST: C A S T;
IN: I N;
NULL: N U L L;
TRUE: T R U E;
FALSE: F A L S E;
WITH: W I T H;
OR: O R;
AND: A N D;
NOT: N O T;
WINDOW: W I N D O W;
INSERT: I N S E R T;
INTO: I N T O;
VALUES: V A L U E S;
UPDATE: U P D A T E;
SET: S E T;
DELETE: D E L E T E;
RETURNING: R E T U R N I N G;

EQ: '=';
NOT_EQ: '<>' | '!=';
LESS_EQ: '<=';
GREATER_EQ: '>=';
LESS: '<';
GREATER: '>';
CONCAT: '||';
PLUS: '+';
MINUS: '-';
STAR: '*';
SLASH: '/';
PERCENT: '%';
LEFT_PAREN: '(';
RIGHT_PAREN: ')';
COMMA: ',';
DOT: '.';

NUMBER: [0-9]+ ('.' [0-9]+)?;
STRING: '\'' ('\\' . | ~['\\])* '\'';
DOUBLE_QUOTED_STRING: '"' ('\\' . | ~["\\])* '"';
DOUBLE_QUOTED_IDENTIFIER: '"' ~'"'* '"';
BACKTICK_QUOTED_IDENTIFIER: '`' ~'`'* '`';
IDENTIFIER: [A-Za-z_] [A-Za-z_0-9]*;
WS: [ \t\r\n]+ -> skip;

fragment A: [Aa];
fragment B: [Bb];
fragment C: [Cc];
fragment D: [Dd];
fragment E: [Ee];
fragment F: [Ff];
fragment G: [Gg];
fragment H: [Hh];
fragment I: [Ii];
fragment J: [Jj];
fragment K: [Kk];
fragment L: [Ll];
fragment M: [Mm];
fragment N: [Nn];
fragment O: [Oo];
fragment P: [Pp];
fragment Q: [Qq];
fragment R: [Rr];
fragment S: [Ss];
fragment T: [Tt];
fragment U: [Uu];
fragment V: [Vv];
fragment W: [Ww];
fragment X: [Xx];
fragment Y: [Yy];
fragment Z: [Zz];
