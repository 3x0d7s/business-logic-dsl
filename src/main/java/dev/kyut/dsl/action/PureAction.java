package dev.kyut.dsl.action;

/**
 * Marker for actions without external side effects (they only change the rule context).
 * Such actions are executed even in dry-run mode, so simulations and embedded tests see the decisions.
 */
public interface PureAction {
}
