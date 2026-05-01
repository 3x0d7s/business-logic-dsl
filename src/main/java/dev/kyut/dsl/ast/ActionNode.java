package dev.kyut.dsl.ast;

import java.util.List;

public record ActionNode(String beanName, String methodName, List<String> arguments) {
    public ActionNode {
        arguments = List.copyOf(arguments);
    }
}
