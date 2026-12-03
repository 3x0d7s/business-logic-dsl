package dev.kyut.dsl.parser;

import dev.kyut.dsl.antlr.BusinessLogicDslParser;
import dev.kyut.dsl.antlr.BusinessLogicDslParser.*;
import dev.kyut.dsl.ast.ActionNode;
import dev.kyut.dsl.ast.ContextSchema;
import dev.kyut.dsl.ast.RuleNode;
import dev.kyut.dsl.ast.RuleSetNode;
import dev.kyut.dsl.ast.SourcePosition;
import dev.kyut.dsl.ast.TestCaseNode;
import dev.kyut.dsl.expr.Expr;
import dev.kyut.dsl.expr.Expr.BinaryOp;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Converts the ANTLR parse tree into the typed AST ({@link RuleSetNode}, {@link Expr}). */
public class RuleSetAstBuilder {

    public RuleSetNode build(RuleSetContext ctx) {
        ContextSchema schema = ctx.contextDecl() == null ? ContextSchema.none() : schema(ctx.contextDecl());
        List<RuleNode> rules = ctx.ruleDefinition().stream().map(this::rule).toList();
        List<TestCaseNode> tests = ctx.testDefinition().stream().map(this::test).toList();
        return new RuleSetNode(schema, rules, tests);
    }

    // ------------------------------------------------------------------ declarations

    private ContextSchema schema(ContextDeclContext ctx) {
        List<ContextSchema.Field> fields = ctx.fieldDecl().stream()
                .map(f -> new ContextSchema.Field(f.name(0).getText(), f.name(1).getText(), pos(f)))
                .toList();
        return new ContextSchema(fields, pos(ctx));
    }

    private RuleNode rule(RuleDefinitionContext ctx) {
        int priority = 0;
        String description = null;
        for (RuleOptionContext option : ctx.ruleOption()) {
            if (option instanceof PriorityOptionContext p) {
                priority = Integer.parseInt(p.NUMBER().getText()) * (p.MINUS() != null ? -1 : 1);
            } else if (option instanceof DescriptionOptionContext d) {
                description = unquote(d.STRING().getText());
            }
        }
        List<ActionNode> actions = new ArrayList<>();
        for (ThenClauseContext then : ctx.thenClause()) {
            for (ThenItemContext item : then.thenItem()) {
                if (item.assignAction() != null) {
                    AssignActionContext set = item.assignAction();
                    actions.add(ActionNode.assign(set.name().getText(), expr(set.expression()), pos(set)));
                    continue;
                }
                ActionCallContext call = item.actionCall();
                List<Expr> args = call.arguments() == null ? List.of()
                        : call.arguments().expression().stream().map(this::expr).toList();
                actions.add(new ActionNode(call.name(0).getText(), call.name(1).getText(), args, pos(call)));
            }
        }
        return new RuleNode(ctx.name().getText(), priority, description, expr(ctx.expression()),
                actions, ctx.STOP() != null, pos(ctx));
    }

    private TestCaseNode test(TestDefinitionContext ctx) {
        // assignments before EXPECT are the given context, after WITH the expected decisions
        int expectIndex = ctx.EXPECT().getSymbol().getTokenIndex();
        Map<String, Object> given = new LinkedHashMap<>();
        Map<String, Object> expectedValues = new LinkedHashMap<>();
        for (AssignmentContext a : ctx.assignment()) {
            Object value = literal(a.literal());
            if (a.MINUS() != null && value instanceof Number n) {
                value = dev.kyut.dsl.expr.ExpressionEvaluator.normalize(
                        dev.kyut.dsl.expr.ExpressionEvaluator.toDecimal(n).negate());
            }
            (a.getStart().getTokenIndex() < expectIndex ? given : expectedValues).put(a.name().getText(), value);
        }
        List<String> expected = ctx.expectation() instanceof ExpectRulesContext rules
                ? rules.name().stream().map(ParserRuleContext::getText).toList()
                : List.of();
        return new TestCaseNode(ctx.name().getText(), given, expected, expectedValues, pos(ctx));
    }

    // ------------------------------------------------------------------ expressions

    Expr expr(ExpressionContext ctx) {
        if (ctx instanceof ParenExprContext c) return expr(c.expression());
        if (ctx instanceof PrimaryExprContext c) return primary(c.primary());
        if (ctx instanceof BangExprContext c) return new Expr.Unary(Expr.UnaryOp.NOT, expr(c.expression()));
        if (ctx instanceof NotExprContext c) return new Expr.Unary(Expr.UnaryOp.NOT, expr(c.expression()));
        if (ctx instanceof NegExprContext c) return negate(expr(c.expression()));
        if (ctx instanceof MulExprContext c) return binary(c.op, c.expression(0), c.expression(1));
        if (ctx instanceof AddExprContext c) return binary(c.op, c.expression(0), c.expression(1));
        if (ctx instanceof CmpExprContext c) return binary(c.op, c.expression(0), c.expression(1));
        if (ctx instanceof EqExprContext c) return binary(c.op, c.expression(0), c.expression(1));
        if (ctx instanceof AndExprContext c) {
            return new Expr.Binary(BinaryOp.AND, expr(c.expression(0)), expr(c.expression(1)));
        }
        if (ctx instanceof OrExprContext c) {
            return new Expr.Binary(BinaryOp.OR, expr(c.expression(0)), expr(c.expression(1)));
        }
        if (ctx instanceof InExprContext c) {
            List<ExpressionContext> all = c.expression();
            return new Expr.In(expr(all.get(0)),
                    all.subList(1, all.size()).stream().map(this::expr).toList(),
                    c.NOT() != null);
        }
        throw new IllegalStateException("Unsupported expression: " + ctx.getText());
    }

    private Expr negate(Expr operand) {
        if (operand instanceof Expr.Literal l && l.value() instanceof Number n) {
            return Expr.literal(dev.kyut.dsl.expr.ExpressionEvaluator.normalize(
                    dev.kyut.dsl.expr.ExpressionEvaluator.toDecimal(n).negate()));
        }
        return new Expr.Unary(Expr.UnaryOp.NEG, operand);
    }

    private Expr binary(Token op, ExpressionContext left, ExpressionContext right) {
        BinaryOp operator = switch (op.getText()) {
            case "*" -> BinaryOp.MUL;
            case "/" -> BinaryOp.DIV;
            case "%" -> BinaryOp.MOD;
            case "+" -> BinaryOp.ADD;
            case "-" -> BinaryOp.SUB;
            case ">" -> BinaryOp.GT;
            case ">=" -> BinaryOp.GE;
            case "<" -> BinaryOp.LT;
            case "<=" -> BinaryOp.LE;
            case "==" -> BinaryOp.EQ;
            case "!=" -> BinaryOp.NEQ;
            default -> throw new IllegalStateException("Unknown operator " + op.getText());
        };
        return new Expr.Binary(operator, expr(left), expr(right));
    }

    private Expr primary(PrimaryContext ctx) {
        if (ctx instanceof VarRefContext c) return Expr.var(c.name().getText());
        if (ctx instanceof LiteralPrimaryContext c) return Expr.literal(literal(c.literal()));
        // v1 compatibility: a bare identifier is a symbolic string constant (e.g. ACTIVE)
        if (ctx instanceof SymbolPrimaryContext c) return Expr.literal(c.IDENTIFIER().getText());
        if (ctx instanceof PropertyAccessContext c) {
            return new Expr.Property(primary(c.primary()), c.name().getText());
        }
        if (ctx instanceof MethodCallContext c) {
            return new Expr.MethodCall(primary(c.primary()), c.name().getText(),
                    c.arguments() == null ? List.of() : c.arguments().expression().stream().map(this::expr).toList());
        }
        throw new IllegalStateException("Unsupported primary: " + ctx.getText());
    }

    private Object literal(LiteralContext ctx) {
        if (ctx.NULL() != null) return null;
        if (ctx.BOOLEAN() != null) return Boolean.parseBoolean(ctx.BOOLEAN().getText());
        if (ctx.STRING() != null) return unquote(ctx.STRING().getText());
        String number = ctx.NUMBER().getText();
        return number.contains(".") ? new BigDecimal(number) : (Object) Long.parseLong(number);
    }

    private static String unquote(String raw) {
        String body = raw.substring(1, raw.length() - 1);
        StringBuilder sb = new StringBuilder(body.length());
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c == '\\' && i + 1 < body.length()) {
                char next = body.charAt(++i);
                sb.append(switch (next) {
                    case 'n' -> '\n';
                    case 't' -> '\t';
                    default -> next;
                });
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static SourcePosition pos(ParserRuleContext ctx) {
        return new SourcePosition(ctx.getStart().getLine(), ctx.getStart().getCharPositionInLine());
    }
}
