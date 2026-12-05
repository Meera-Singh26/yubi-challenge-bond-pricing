package com.yubi.bond;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Price + risk, all per 100 face. elasticity = (dP/P)/(dy/y) = -ModDur * y. */
public record Valuation(double yield, double clean, double dirty, double accrued,
                        double macaulayDuration, double modifiedDuration, double convexity,
                        double dv01, double elasticity) {

    /** Presentation rounding only (HALF_UP); the engine never rounds internally. */
    public static double round(double v, int scale) {
        return BigDecimal.valueOf(v).setScale(scale, RoundingMode.HALF_UP).doubleValue();
    }
}
