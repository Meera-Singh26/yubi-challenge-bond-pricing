package com.yubi.bond;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Coupon schedule generated BACKWARD from maturity (market standard), so a short first stub
 * falls out naturally. Dates are computed as maturity - k*m months (never iteratively), so
 * the day-of-month never drifts after a short month.
 */
public final class Schedule {

    /** Notional period [nStart,nEnd); accrual starts at accStart (= issue for a short first stub). */
    public record Period(LocalDate nStart, LocalDate nEnd, LocalDate accStart, LocalDate payDate) {}

    private final List<Period> periods;

    private Schedule(List<Period> p) { this.periods = List.copyOf(p); }

    public List<Period> periods() { return periods; }

    public static Schedule generate(BondSpec b, HolidayCalendar cal) {
        List<Period> out = new ArrayList<>();
        if (b.frequency() == Frequency.ZERO) {
            out.add(new Period(b.issue(), b.maturity(), b.issue(), cal.adjust(b.maturity(), b.bdc())));
            return new Schedule(out);
        }
        int m = b.frequency().monthsPerPeriod();
        boolean eom = b.endOfMonth() && b.maturity().getDayOfMonth() == b.maturity().lengthOfMonth();
        List<LocalDate> d = new ArrayList<>();
        for (long k = 0; ; k++) {
            LocalDate x = b.maturity().minusMonths(k * m);
            if (eom) x = x.withDayOfMonth(x.lengthOfMonth());
            d.add(x);
            if (!x.isAfter(b.issue())) break;
        }
        Collections.reverse(d);
        for (int i = 1; i < d.size(); i++) {
            LocalDate s = d.get(i - 1), e = d.get(i);
            LocalDate acc = (i == 1 && b.issue().isAfter(s)) ? b.issue() : s;
            out.add(new Period(s, e, acc, cal.adjust(e, b.bdc())));
        }
        return new Schedule(out);
    }
}
