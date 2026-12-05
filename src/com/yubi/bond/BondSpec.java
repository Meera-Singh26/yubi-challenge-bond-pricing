package com.yubi.bond;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Term sheet. All prices/amounts in the engine are per 100 of face value.
 * @param couponRate annual coupon as a decimal (0.0575 = 5.75%)
 * @param redemption redemption per 100 face (100 = par)
 * @param endOfMonth if true and maturity is a month-end, all coupon dates roll to month-end
 */
public record BondSpec(String id, double couponRate, Frequency frequency, DayCount dayCount,
                       LocalDate issue, LocalDate maturity, double redemption,
                       boolean endOfMonth, BusinessDayConvention bdc) {

    public BondSpec {
        Objects.requireNonNull(id); Objects.requireNonNull(frequency); Objects.requireNonNull(dayCount);
        Objects.requireNonNull(issue); Objects.requireNonNull(maturity); Objects.requireNonNull(bdc);
        if (!(couponRate >= 0 && couponRate <= 1)) throw new IllegalArgumentException("couponRate must be in [0,1]: " + couponRate);
        if (!(redemption > 0)) throw new IllegalArgumentException("redemption must be > 0");
        if (!maturity.isAfter(issue)) throw new IllegalArgumentException("maturity must be after issue");
        if (frequency == Frequency.ZERO && couponRate != 0) throw new IllegalArgumentException("zero-coupon bond must have couponRate 0");
    }

    public static BondSpec simple(String id, double coupon, Frequency f, DayCount dc, LocalDate issue, LocalDate maturity) {
        return new BondSpec(id, coupon, f, dc, issue, maturity, 100.0, false, BusinessDayConvention.NONE);
    }
}
