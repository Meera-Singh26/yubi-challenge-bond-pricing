package com.yubi.bond;

/** Continuously-compounded zero curve (ACT/365F), linear in zero rate, flat extrapolation. */
public final class ZeroCurve {
    private final double[] t;
    private final double[] z;

    public ZeroCurve(double[] tenorsYears, double[] zeroRates) {
        if (tenorsYears.length == 0 || tenorsYears.length != zeroRates.length)
            throw new IllegalArgumentException("curve needs matching non-empty arrays");
        for (int i = 1; i < tenorsYears.length; i++)
            if (!(tenorsYears[i] > tenorsYears[i - 1])) throw new IllegalArgumentException("tenors must be strictly increasing");
        this.t = tenorsYears.clone();
        this.z = zeroRates.clone();
    }

    public double zero(double years) {
        if (years <= t[0]) return z[0];
        int n = t.length;
        if (years >= t[n - 1]) return z[n - 1];
        int lo = 0, hi = n - 1;
        while (hi - lo > 1) { int mid = (lo + hi) >>> 1; if (t[mid] <= years) lo = mid; else hi = mid; }
        double w = (years - t[lo]) / (t[hi] - t[lo]);
        return z[lo] + w * (z[hi] - z[lo]);
    }

    public double discount(double years, double parallelShift) {
        return StrictMath.exp(-(zero(years) + parallelShift) * years);
    }
}
