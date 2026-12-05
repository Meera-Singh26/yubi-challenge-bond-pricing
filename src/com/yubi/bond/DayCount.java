package com.yubi.bond;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Day-count conventions. {@link #days} is the convention's day count between two dates,
 * {@link #yearFraction} is the accrual fraction (in years) of the interval [start, end),
 * given the notional coupon period [pStart, pEnd) that contains it (needed for ACT/ACT ICMA).
 * All arithmetic is integer/double with no platform-dependent math: bit-for-bit deterministic.
 */
public enum DayCount {
    THIRTY_360_US, THIRTY_E_360, ACT_360, ACT_365F, ACT_ACT_ISDA, ACT_ACT_ICMA;

    public boolean isThirty() { return this == THIRTY_360_US || this == THIRTY_E_360; }

    public long days(LocalDate a, LocalDate b) {
        switch (this) {
            case THIRTY_360_US: return days30360Us(a, b);
            case THIRTY_E_360: return days30E360(a, b);
            default: return ChronoUnit.DAYS.between(a, b);
        }
    }

    public double yearFraction(LocalDate start, LocalDate end, LocalDate pStart, LocalDate pEnd, Frequency f) {
        switch (this) {
            case THIRTY_360_US:
            case THIRTY_E_360:
                // A full regular period always pays exactly c/f (avoids Feb-EOM 88-day artefacts).
                if (f != Frequency.ZERO && start.equals(pStart) && end.equals(pEnd)) return 1.0 / f.perYear();
                return days(start, end) / 360.0;
            case ACT_360:
                return days(start, end) / 360.0;
            case ACT_365F:
                return days(start, end) / 365.0;
            case ACT_ACT_ISDA:
                return actActIsda(start, end);
            case ACT_ACT_ICMA:
                if (f == Frequency.ZERO) return actActIsda(start, end);
                return (double) days(start, end) / (f.perYear() * (double) days(pStart, pEnd));
            default: throw new AssertionError();
        }
    }

    static long days30360Us(LocalDate a, LocalDate b) {
        int d1 = a.getDayOfMonth(), d2 = b.getDayOfMonth();
        boolean aFeb = a.getMonthValue() == 2 && d1 == a.lengthOfMonth();
        boolean bFeb = b.getMonthValue() == 2 && d2 == b.lengthOfMonth();
        if (aFeb && bFeb) d2 = 30;
        if (aFeb) d1 = 30;
        if (d2 == 31 && d1 >= 30) d2 = 30;
        if (d1 == 31) d1 = 30;
        return 360L * (b.getYear() - a.getYear()) + 30L * (b.getMonthValue() - a.getMonthValue()) + (d2 - d1);
    }

    static long days30E360(LocalDate a, LocalDate b) {
        int d1 = Math.min(a.getDayOfMonth(), 30), d2 = Math.min(b.getDayOfMonth(), 30);
        return 360L * (b.getYear() - a.getYear()) + 30L * (b.getMonthValue() - a.getMonthValue()) + (d2 - d1);
    }

    static double actActIsda(LocalDate s, LocalDate e) {
        if (e.isBefore(s)) return -actActIsda(e, s);
        int y1 = s.getYear(), y2 = e.getYear();
        if (y1 == y2) return ChronoUnit.DAYS.between(s, e) / (double) s.lengthOfYear();
        double first = ChronoUnit.DAYS.between(s, LocalDate.of(y1 + 1, 1, 1)) / (double) s.lengthOfYear();
        double last = ChronoUnit.DAYS.between(LocalDate.of(y2, 1, 1), e) / (double) e.lengthOfYear();
        return first + (y2 - y1 - 1) + last;
    }
}
