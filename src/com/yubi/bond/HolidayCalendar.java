package com.yubi.bond;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;

/** Weekend + explicit-holiday calendar. Used only to adjust payment dates. */
public record HolidayCalendar(Set<LocalDate> holidays) {
    public static final HolidayCalendar WEEKENDS_ONLY = new HolidayCalendar(Set.of());

    public HolidayCalendar { holidays = Set.copyOf(holidays); }

    public boolean isBusinessDay(LocalDate d) {
        DayOfWeek w = d.getDayOfWeek();
        return w != DayOfWeek.SATURDAY && w != DayOfWeek.SUNDAY && !holidays.contains(d);
    }

    public LocalDate adjust(LocalDate d, BusinessDayConvention c) {
        switch (c) {
            case NONE: return d;
            case FOLLOWING: return roll(d, 1);
            case PRECEDING: return roll(d, -1);
            case MODIFIED_FOLLOWING: {
                LocalDate f = roll(d, 1);
                return f.getMonth() == d.getMonth() ? f : roll(d, -1);
            }
            default: throw new AssertionError();
        }
    }

    private LocalDate roll(LocalDate d, int step) {
        LocalDate x = d;
        while (!isBusinessDay(x)) x = x.plusDays(step);
        return x;
    }
}
