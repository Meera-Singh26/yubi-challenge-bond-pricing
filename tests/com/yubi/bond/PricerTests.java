package com.yubi.bond;

import static com.yubi.bond.Tester.*;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;

final class PricerTests {
    static final HolidayCalendar CAL = HolidayCalendar.WEEKENDS_ONLY;
    static final MathContext MC = new MathContext(60);

    static void run() {
        test("Excel PRICE() reference: 94.63436162", () -> {
            BondSpec b = BondSpec.simple("x", 0.0575, Frequency.SEMI_ANNUAL, DayCount.THIRTY_360_US, LocalDate.of(2007, 11, 15), LocalDate.of(2017, 11, 15));
            Valuation v = BondPricer.fromYield(BondPricer.prepare(b, LocalDate.of(2008, 2, 15), CAL), 0.065);
            near(94.63436162, v.clean(), 5e-9, "clean"); near(1.4375, v.accrued(), 1e-12, "accrued");
        });
        test("Excel YIELD() reference: price 95.04287 -> 6.5%", () -> {
            BondSpec b = BondSpec.simple("x", 0.0575, Frequency.SEMI_ANNUAL, DayCount.THIRTY_360_US, LocalDate.of(2006, 11, 15), LocalDate.of(2016, 11, 15));
            near(0.065, BondPricer.fromClean(BondPricer.prepare(b, LocalDate.of(2008, 2, 15), CAL), 95.04287).yield(), 1e-7, "yield");
        });
        test("Par bond on a coupon date prices at exactly 100 clean, 0 accrued", () -> {
            BondSpec b = BondSpec.simple("x", 0.06, Frequency.SEMI_ANNUAL, DayCount.THIRTY_360_US, LocalDate.of(2020, 6, 15), LocalDate.of(2030, 6, 15));
            Valuation v = BondPricer.fromYield(BondPricer.prepare(b, LocalDate.of(2026, 6, 15), CAL), 0.06);
            near(100.0, v.clean(), 1e-10, "clean"); near(0.0, v.accrued(), 0, "accrued");
        });
        test("Exact parity vs BigDecimal(60 digits) reference when settle on coupon date", () -> {
            BondSpec b = BondSpec.simple("x", 0.0725, Frequency.QUARTERLY, DayCount.ACT_ACT_ICMA, LocalDate.of(2019, 3, 31), LocalDate.of(2034, 3, 31));
            CashFlows cf = BondPricer.prepare(b, LocalDate.of(2026, 6, 30), CAL);
            double y = 0.0833;
            BigDecimal v = BigDecimal.ONE.divide(BigDecimal.ONE.add(BigDecimal.valueOf(y).divide(BigDecimal.valueOf(4), MC), MC), MC);
            BigDecimal pv = BigDecimal.ZERO, df = v;                   // w == 1 exactly -> integer powers only
            near(1.0, cf.firstExponent(), 0, "w");
            for (int k = 0; k < cf.size(); k++) { pv = pv.add(BigDecimal.valueOf(cf.amount(k)).multiply(df, MC), MC); df = df.multiply(v, MC); }
            near(pv.doubleValue(), BondPricer.fromYield(cf, y).dirty(), 1e-11, "dirty parity");
        });
        test("Recurrence discounting == direct StrictMath.pow per flow (fractional w)", () -> {
            BondSpec b = BondSpec.simple("x", 0.081, Frequency.MONTHLY, DayCount.ACT_365F, LocalDate.of(2015, 1, 20), LocalDate.of(2040, 1, 20));
            CashFlows cf = BondPricer.prepare(b, LocalDate.of(2026, 12, 3), CAL);
            double y = 0.0612, naive = 0;
            for (int k = 0; k < cf.size(); k++) naive += cf.amount(k) * StrictMath.pow(1 + y / 12, -(cf.firstExponent() + k));
            near(naive, BondPricer.fromYield(cf, y).dirty(), 1e-9, "dirty");
        });
        test("Zero-coupon: P = 100/(1+y)^t, accrued 0, Mac duration = t", () -> {
            BondSpec b = BondSpec.simple("z", 0, Frequency.ZERO, DayCount.ACT_365F, LocalDate.of(2024, 1, 15), LocalDate.of(2029, 1, 15));
            CashFlows cf = BondPricer.prepare(b, LocalDate.of(2026, 12, 3), CAL);
            double t = LocalDate.of(2026, 12, 3).until(LocalDate.of(2029, 1, 15), java.time.temporal.ChronoUnit.DAYS) / 365.0;
            Valuation v = BondPricer.fromYield(cf, 0.07);
            near(100 / StrictMath.pow(1.07, t), v.clean(), 1e-10, "price"); near(t, v.macaulayDuration(), 1e-12, "mac");
        });
        test("Settlement exactly on a coupon date excludes that coupon (accrued 0)", () -> {
            BondSpec b = BondSpec.simple("x", 0.05, Frequency.ANNUAL, DayCount.THIRTY_360_US, LocalDate.of(2020, 1, 1), LocalDate.of(2030, 1, 1));
            CashFlows cf = BondPricer.prepare(b, LocalDate.of(2025, 1, 1), CAL);
            eq(5, cf.size(), "remaining flows"); near(0, cf.accrued(), 0, "accrued");
        });
        test("Day before maturity: single flow, price ~ redemption + last coupon", () -> {
            BondSpec b = BondSpec.simple("x", 0.05, Frequency.SEMI_ANNUAL, DayCount.THIRTY_360_US, LocalDate.of(2020, 1, 1), LocalDate.of(2030, 1, 1));
            CashFlows cf = BondPricer.prepare(b, LocalDate.of(2029, 12, 30), CAL);
            eq(1, cf.size(), "flows"); near(102.5 * Math.pow(1.025, -1.0 / 180), BondPricer.fromYield(cf, 0.05).dirty(), 1e-9, "dirty");
        });
        test("Negative yield is priced; yield <= -f is rejected", () -> {
            BondSpec b = BondSpec.simple("x", 0.01, Frequency.SEMI_ANNUAL, DayCount.THIRTY_360_US, LocalDate.of(2020, 1, 1), LocalDate.of(2030, 1, 1));
            CashFlows cf = BondPricer.prepare(b, LocalDate.of(2026, 1, 1), CAL);
            isTrue(BondPricer.fromYield(cf, -0.01).clean() > BondPricer.fromYield(cf, 0.0).clean(), "negative yield raises price");
            throwsIae(() -> BondPricer.fromYield(cf, -2.0), "y<=-f");
        });
        test("Invalid inputs: settle<issue, settle>=maturity, price<=0, unreachable price", () -> {
            BondSpec b = BondSpec.simple("x", 0.05, Frequency.SEMI_ANNUAL, DayCount.THIRTY_360_US, LocalDate.of(2020, 1, 1), LocalDate.of(2030, 1, 1));
            throwsIae(() -> BondPricer.prepare(b, LocalDate.of(2019, 12, 31), CAL), "before issue");
            throwsIae(() -> BondPricer.prepare(b, LocalDate.of(2030, 1, 1), CAL), "at maturity");
            CashFlows cf = BondPricer.prepare(b, LocalDate.of(2026, 1, 1), CAL);
            throwsIae(() -> BondPricer.fromClean(cf, -5), "neg price"); throwsIae(() -> BondPricer.fromClean(cf, 1e9), "unreachable");
        });
        test("Batch: a bad row is isolated, others priced", () -> {
            BondSpec ok = BondSpec.simple("ok", 0.05, Frequency.ANNUAL, DayCount.ACT_360, LocalDate.of(2020, 1, 1), LocalDate.of(2030, 1, 1));
            BondSpec bad = BondSpec.simple("bad", 0.05, Frequency.ANNUAL, DayCount.ACT_360, LocalDate.of(2020, 1, 1), LocalDate.of(2021, 1, 1));
            LocalDate s = LocalDate.of(2026, 1, 1);
            var r = BatchPricer.priceAll(java.util.List.of(new BatchPricer.PriceRequest(ok, s, .05), new BatchPricer.PriceRequest(bad, s, .05)), CAL, true);
            isTrue(r[0].ok() && !r[1].ok(), "isolation");
        });
        test("Curve: flat 5% cont. zero-coupon PV = 100*exp(-0.05 t); +1bp lowers price", () -> {
            BondSpec b = BondSpec.simple("z", 0, Frequency.ZERO, DayCount.ACT_365F, LocalDate.of(2024, 1, 15), LocalDate.of(2029, 1, 15));
            CashFlows cf = BondPricer.prepare(b, LocalDate.of(2026, 12, 3), CAL);
            ZeroCurve c = new ZeroCurve(new double[]{1, 10}, new double[]{0.05, 0.05});
            double t = LocalDate.of(2026, 12, 3).until(LocalDate.of(2029, 1, 15), java.time.temporal.ChronoUnit.DAYS) / 365.0;
            near(100 * StrictMath.exp(-0.05 * t), BondPricer.curveDirty(cf, c, 0), 1e-10, "pv");
            isTrue(BondPricer.curveDirty(cf, c, 1e-4) < BondPricer.curveDirty(cf, c, 0), "monotone in shift");
        });
        test("Curve: rejects non-increasing tenors", () ->
                throwsIae(() -> new ZeroCurve(new double[]{2, 1}, new double[]{.01, .02}), "tenors"));
    }
}
