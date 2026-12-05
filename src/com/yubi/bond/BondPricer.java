package com.yubi.bond;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Deterministic bond pricer (street convention).
 *
 *   Dirty(y) = sum_j CF_j * v^(w + j),   v = 1 / (1 + y/f),   j = 0..n-1
 *   w        = days(settle, nextCoupon) / days(prevCoupon, nextCoupon)   (convention day count)
 *   Accrued  = 100 * c * yf(accrualStart, settle)
 *   Clean    = Dirty - Accrued
 *
 * v^w is computed once with StrictMath.pow; later discount factors are built by repeated
 * multiplication by v: O(1) pow calls per bond, and bit-identical across JVMs/CPUs.
 */
public final class BondPricer {
    private BondPricer() {}

    public static CashFlows prepare(BondSpec b, LocalDate settle, HolidayCalendar cal) {
        if (settle.isBefore(b.issue())) throw new IllegalArgumentException("settlement before issue date");
        if (!settle.isBefore(b.maturity())) throw new IllegalArgumentException("settlement on/after maturity");
        Schedule sch = Schedule.generate(b, cal);
        List<Schedule.Period> ps = sch.periods();
        int cur = 0;
        while (!ps.get(cur).nEnd().isAfter(settle)) cur++;   // first period ending strictly after settle
        Schedule.Period p = ps.get(cur);
        DayCount dc = b.dayCount();
        Frequency f = b.frequency();
        int n = ps.size() - cur;
        double[] amt = new double[n];
        LocalDate[] pay = new LocalDate[n];
        for (int j = 0; j < n; j++) {
            Schedule.Period q = ps.get(cur + j);
            amt[j] = 100.0 * b.couponRate() * dc.yearFraction(q.accStart(), q.nEnd(), q.nStart(), q.nEnd(), f);
            pay[j] = q.payDate();
        }
        amt[n - 1] += b.redemption();
        double accrued, firstExp, comp;
        if (f == Frequency.ZERO) {
            DayCount zdc = dc == DayCount.ACT_ACT_ICMA ? DayCount.ACT_ACT_ISDA : dc;
            firstExp = zdc.yearFraction(settle, b.maturity(), settle, b.maturity(), f);
            comp = 1.0;
            accrued = 0.0;
        } else {
            if (dc.isThirty()) {   // Excel/Bloomberg: E = 360/f, DSC = E - A
                double e = 360.0 / f.perYear();
                firstExp = (e - dc.days(p.nStart(), settle)) / e;
            } else {
                firstExp = dc.days(settle, p.nEnd()) / (double) dc.days(p.nStart(), p.nEnd());
            }
            comp = f.perYear();
            LocalDate accStart = p.accStart().isAfter(settle) ? settle : p.accStart();
            accrued = 100.0 * b.couponRate() * dc.yearFraction(accStart, settle, p.nStart(), p.nEnd(), f);
        }
        return new CashFlows(amt, pay, firstExp, comp, accrued, b.couponRate(), settle);
    }

    public static Valuation fromYield(CashFlows cf, double y) {
        double r = 1.0 + y / cf.comp;
        if (!(r > 0)) throw new IllegalArgumentException("yield too low: 1 + y/f <= 0");
        double v = 1.0 / r;
        double df = StrictMath.pow(v, cf.firstExp);
        double pv = 0, pvT = 0, pvT2 = 0;
        double t = cf.firstExp;
        for (int k = 0; k < cf.amounts.length; k++) {
            double x = cf.amounts[k] * df;
            pv += x; pvT += x * t; pvT2 += x * t * (t + 1.0);
            df *= v; t += 1.0;
        }
        double mac = pvT / cf.comp / pv;
        double mod = mac / r;
        double conv = pvT2 / (cf.comp * cf.comp * r * r) / pv;
        double dv01 = mod * pv * 1e-4;
        return new Valuation(y, pv - cf.accrued, pv, cf.accrued, mac, mod, conv, dv01, -mod * y);
    }

    /** Solve yield from clean price: safeguarded Newton (bisection fallback), deterministic. */
    public static Valuation fromClean(CashFlows cf, double clean) {
        double target = clean + cf.accrued;
        if (!(target > 0)) throw new IllegalArgumentException("price must be positive");
        double lo = -0.99, hi = 10.0;
        if (fromYield(cf, lo).dirty() < target || fromYield(cf, hi).dirty() > target)
            throw new IllegalArgumentException("price outside solvable yield range");
        double y = Math.min(hi, Math.max(lo, cf.couponRate > 0 ? cf.couponRate : 0.05));
        Valuation v = fromYield(cf, y);
        for (int i = 0; i < 200; i++) {
            double fy = v.dirty() - target;
            if (Math.abs(fy) <= 1e-13 * Math.max(1.0, target)) break;
            if (fy > 0) lo = y; else hi = y;
            double ny = y - fy / (-v.dirty() * v.modifiedDuration());
            if (!(ny > lo && ny < hi)) ny = 0.5 * (lo + hi);
            if (ny == y) break;
            y = ny;
            v = fromYield(cf, y);
        }
        return v;
    }

    /** PV off a zero curve (+ parallel shift), discounting at ACT/365F from settlement. Dirty price per 100. */
    public static double curveDirty(CashFlows cf, ZeroCurve curve, double parallelShift) {
        double pv = 0;
        for (int k = 0; k < cf.amounts.length; k++) {
            double t = ChronoUnit.DAYS.between(cf.settle, cf.payDates[k]) / 365.0;
            pv += cf.amounts[k] * curve.discount(Math.max(t, 0.0), parallelShift);
        }
        return pv;
    }

    public static double curveClean(CashFlows cf, ZeroCurve curve, double parallelShift) {
        return curveDirty(cf, curve, parallelShift) - cf.accrued;
    }
}
