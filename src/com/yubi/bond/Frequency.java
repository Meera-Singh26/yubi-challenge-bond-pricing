package com.yubi.bond;

/** Coupon frequency. ZERO means a single payment at maturity (no coupons). */
public enum Frequency {
    ZERO(0), ANNUAL(1), SEMI_ANNUAL(2), QUARTERLY(4), MONTHLY(12);

    private final int perYear;

    Frequency(int perYear) { this.perYear = perYear; }

    public int perYear() { return perYear; }

    public int monthsPerPeriod() {
        if (perYear == 0) throw new IllegalStateException("Zero-coupon has no period");
        return 12 / perYear;
    }

    public static Frequency fromPerYear(int n) {
        for (Frequency f : values()) if (f.perYear == n) return f;
        throw new IllegalArgumentException("Unsupported frequency: " + n);
    }
}
