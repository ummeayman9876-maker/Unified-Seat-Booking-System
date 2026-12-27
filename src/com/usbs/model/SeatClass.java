package com.usbs.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Travel class of a seat. The multiplier is applied to the trip's base fare. */
public enum SeatClass {
    STANDARD("Standard", "1.00"),
    PREMIUM("Premium", "1.25"),
    SLEEPER("Sleeper", "1.00"),
    AC("AC", "1.80"),
    ECONOMY("Economy", "1.00"),
    BUSINESS("Business", "2.50");

    private final String label;
    private final BigDecimal multiplier;

    SeatClass(String label, String multiplier) {
        this.label = label;
        this.multiplier = new BigDecimal(multiplier);
    }

    public BigDecimal fareFor(BigDecimal baseFare) {
        return baseFare.multiply(multiplier).setScale(2, RoundingMode.HALF_UP);
    }

    @Override public String toString() { return label; }
}
