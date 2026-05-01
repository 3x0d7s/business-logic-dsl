package dev.kyut.dsl.parser;

import dev.kyut.dsl.antlr.BusinessLogicDslBaseVisitor;
import dev.kyut.dsl.antlr.BusinessLogicDslParser;
import dev.kyut.dsl.ast.ActionNode;
import dev.kyut.dsl.ast.RuleNode;
import dev.kyut.dsl.ast.RuleSetNode;

import java.util.ArrayList;
import java.util.List;

public class RuleSetAstBuilder extends BusinessLogicDslBaseVisitor<RuleSetNode> {
    @Override
    public RuleSetNode visitRuleSet(BusinessLogicDslParser.RuleSetContext ctx) {
        List<RuleNode> rules = ctx.ruleDefinition().stream()
                .map(this::mapRule)
                .toList();
        return new RuleSetNode(rules);
    }

    private RuleNode mapRule(BusinessLogicDslParser.RuleDefinitionContext rule) {
        String name = rule.IDENTIFIER().getText();
        String conditionExpression = rule.condition().conditionToken().stream()
                .map(BusinessLogicDslParser.ConditionTokenContext::getText)
                .reduce("", String::concat);

        List<ActionNode> actions = new ArrayList<>();
        for (BusinessLogicDslParser.ActionCallContext actionCall : rule.actionCall()) {
            String bean = actionCall.IDENTIFIER(0).getText();
            String method = actionCall.IDENTIFIER(1).getText();
            List<String> args = actionCall.arguments() == null
                    ? List.of()
                    : actionCall.arguments().argument().stream().map(this::argumentText).toList();
            actions.add(new ActionNode(bean, method, args));
        }
        return new RuleNode(name, conditionExpression, actions);
    }

    private String argumentText(BusinessLogicDslParser.ArgumentContext ctx) {
        String raw = ctx.getText();
        if (raw.startsWith("\"") && raw.endsWith("\"") && raw.length() >= 2) {
            return raw.substring(1, raw.length() - 1);
        }
        return raw;
    }
}
