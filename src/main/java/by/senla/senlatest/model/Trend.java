package by.senla.senlatest.model;

import java.math.BigDecimal;

public enum Trend {
    UPWARD,
    DOWNWARD,
    FLAT;

    public static Trend between(BigDecimal firstPrice, BigDecimal lastPrice) {
        int change = lastPrice.compareTo(firstPrice);
        if (change == 0) {
            return FLAT;
        }
        return change > 0 ? UPWARD : DOWNWARD;
    }
}
