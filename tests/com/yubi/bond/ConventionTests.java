package com.yubi.bond;

import static com.yubi.bond.Tester.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

final class ConventionTests {
    static void run() {
        test("30/360 US: Jan-31 -> Feb-28 is 28 days", () ->
                eq(28L, DayCount.THIRTY_360_US.days(LocalDate.of(2007, 1, 31), LocalDate.of(2007, 2, 28)), "days"));
        test("30/360 US: Feb-EOM to Feb-EOM (leap) is 360", () ->
                eq(360L, DayCount.THIRTY_360_US.days(LocalDate.of(2007, 2, 28), LocalDate.of(2008, 2, 29)), "days"));
        test("30E/360: 31st clamps to 30 on both ends", () ->
                eq(60L, DayCount.THIRTY_E_360.days(LocalDate.of(2024, 1, 31), LocalDate.of(2024, 3, 31)), "days"));
        test("30/360 full regular period pays exactly c/f even from a Feb-EOM start", () ->
                near(0.25, DayCount.THIRTY_360_US.yearFraction(LocalDate.of(2033, 2, 28), LocalDate.of(2033, 5, 28), LocalDate.of(2033, 2, 28), LocalDate.of(2033, 5, 28), Frequency.QUARTERLY), 0, "yf"));
        test("ACT/ACT ISDA across leap boundary", () ->
                near(61 / 365.0 + 30 / 366.0, DayCount.ACT_ACT_ISDA.yearFraction(LocalDate.of(2007, 11, 1), LocalDate.of(2008, 1, 31), null, null, Frequency.SEMI_ANNUAL), 1e-12, "yf"));
        test("ACT/ACT ICMA regular period = 1/f exactly", () ->
                near(0.5, DayCount.ACT_ACT_ICMA.yearFraction(LocalDate.of(2024, 6, 15), LocalDate.of(2024, 12, 15), LocalDate.of(2024, 6, 15), LocalDate.of(2024, 12, 15), Frequency.SEMI_ANNUAL), 1e-15, "yf"));
        test("Schedule: backward generation, 20 semiannual periods, no stub", () -> {
            BondSpec b = BondSpec.simple("x", 0.05, Frequency.SEMI_ANNUAL, DayCount.THIRTY_360_US, LocalDate.of(2020, 5, 15), LocalDate.of(2030, 5, 15));
            List<Schedule.Period> p = Schedule.generate(b, HolidayCalendar.WEEKENDS_ONLY).periods();
            eq(20, p.size(), "periods"); eq(LocalDate.of(2020, 5, 15), p.get(0).accStart(), "first accrual start");
        });
        test("Schedule: short first stub accrues from issue, notional start earlier", () -> {
            BondSpec b = BondSpec.simple("x", 0.05, Frequency.SEMI_ANNUAL, DayCount.ACT_ACT_ICMA, LocalDate.of(2020, 3, 10), LocalDate.of(2025, 6, 15));
            Schedule.Period p0 = Schedule.generate(b, HolidayCalendar.WEEKENDS_ONLY).periods().get(0);
            eq(LocalDate.of(2019, 12, 15), p0.nStart(), "notional start"); eq(LocalDate.of(2020, 3, 10), p0.accStart(), "accrual start");
        });
        test("Schedule: end-of-month rule rolls Feb to 28/29, no day drift", () -> {
            BondSpec b = new BondSpec("x", 0.05, Frequency.SEMI_ANNUAL, DayCount.THIRTY_E_360, LocalDate.of(2020, 8, 31), LocalDate.of(2024, 8, 31), 100, true, BusinessDayConvention.NONE);
            List<Schedule.Period> p = Schedule.generate(b, HolidayCalendar.WEEKENDS_ONLY).periods();
            eq(LocalDate.of(2024, 2, 29), p.get(p.size() - 2).nEnd(), "Feb 2024"); eq(LocalDate.of(2023, 8, 31), p.get(p.size() - 3).nEnd(), "Aug 2023");
        });
        test("Without EOM, Aug-31 backward stays Feb-29 clamp but Aug-31 re-anchors (no drift)", () -> {
            BondSpec b = BondSpec.simple("x", 0.05, Frequency.SEMI_ANNUAL, DayCount.THIRTY_E_360, LocalDate.of(2020, 8, 31), LocalDate.of(2024, 8, 31));
            List<Schedule.Period> p = Schedule.generate(b, HolidayCalendar.WEEKENDS_ONLY).periods();
            eq(LocalDate.of(2023, 8, 31), p.get(p.size() - 3).nEnd(), "Aug 2023 not drifted to 28/29/30");
        });
        test("Business-day: Following moves Sat to Mon", () ->
                eq(LocalDate.of(2026, 12, 7), HolidayCalendar.WEEKENDS_ONLY.adjust(LocalDate.of(2026, 12, 5), BusinessDayConvention.FOLLOWING), "adj"));
        test("Business-day: Modified Following at month-end goes backward", () ->
                eq(LocalDate.of(2026, 5, 29), HolidayCalendar.WEEKENDS_ONLY.adjust(LocalDate.of(2026, 5, 31), BusinessDayConvention.MODIFIED_FOLLOWING), "adj"));
        test("Business-day: explicit holiday skipped", () -> {
            HolidayCalendar c = new HolidayCalendar(Set.of(LocalDate.of(2026, 12, 7)));
            eq(LocalDate.of(2026, 12, 8), c.adjust(LocalDate.of(2026, 12, 5), BusinessDayConvention.FOLLOWING), "adj");
        });
        test("BondSpec rejects maturity<=issue, bad coupon, zero-coupon with coupon", () -> {
            LocalDate d = LocalDate.of(2020, 1, 1);
            throwsIae(() -> BondSpec.simple("x", 0.05, Frequency.ANNUAL, DayCount.ACT_360, d, d), "maturity==issue");
            throwsIae(() -> BondSpec.simple("x", -0.01, Frequency.ANNUAL, DayCount.ACT_360, d, d.plusYears(1)), "neg coupon");
            throwsIae(() -> BondSpec.simple("x", 0.05, Frequency.ZERO, DayCount.ACT_360, d, d.plusYears(1)), "zero w/ coupon");
        });
    }
}
