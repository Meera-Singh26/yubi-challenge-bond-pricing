package com.yubi.bond;

import java.time.LocalDate;

/**
 * Immutable, pre-computed remaining cash flows of a bond for a given settlement date.
 * Built once (schedule + day-count work), then re-used for every yield/curve evaluation,
 * which is what makes yield solving and bulk repricing cheap.
 *
 * Yield-pricing exponents are firstExp, firstExp+1, ... (in coupon periods); compounding
 * is {@code comp} times per year.
 */
public final class CashFlows {
    final double[] amounts;        // per 100 face, coupon (+ redemption on last)
    final LocalDate[] payDates;    // business-day adjusted, for curve discounting
    final double firstExp;         // fractional period count to first remaining flow
    final double comp;             // compounding periods per year
    final double accrued;
    final double couponRate;
    final LocalDate settle;

    CashFlows(double[] amounts, LocalDate[] payDates, double firstExp, double comp,
              double accrued, double couponRate, LocalDate settle) {
        this.amounts = amounts; this.payDates = payDates; this.firstExp = firstExp;
        this.comp = comp; this.accrued = accrued; this.couponRate = couponRate; this.settle = settle;
    }

    public double accrued() { return accrued; }
    public int size() { return amounts.length; }
    public double amount(int i) { return amounts[i]; }
    public LocalDate payDate(int i) { return payDates[i]; }
    public double firstExponent() { return firstExp; }
    public double compounding() { return comp; }
    public LocalDate settlement() { return settle; }
}
