package dev.kyut.dsl.example;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Stand-in for a Spring service of the Travel Agency application ({@code @Component("pricing")}).
 * The DSL calls its public methods; the service keeps the actual business operations.
 */
public class PricingActions {
    public record Discount(int percent, String reason) {
    }

    private final List<Discount> discounts = new ArrayList<>();
    private final List<String> bonuses = new ArrayList<>();
    private BigDecimal flaggedPrice;

    public void applyDiscount(int percent, String reason) {
        discounts.add(new Discount(percent, reason));
    }

    public void addBonus(String bonus) {
        bonuses.add(bonus);
    }

    public void flagHighValue(BigDecimal price) {
        flaggedPrice = price;
    }

    public List<Discount> discounts() {
        return discounts;
    }

    public List<String> bonuses() {
        return bonuses;
    }

    public BigDecimal flaggedPrice() {
        return flaggedPrice;
    }

    public int totalDiscountPercent() {
        return discounts.stream().mapToInt(Discount::percent).sum();
    }
}
