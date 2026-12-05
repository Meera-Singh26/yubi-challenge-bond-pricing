package com.yubi.bond;

import static com.yubi.bond.Tester.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Random;

final class InvariantTests {
    static final HolidayCalendar CAL = HolidayCalendar.WEEKENDS_ONLY;

    static void run() {
        List<BatchPricer.PriceRequest> reqs = Main.synthetic(4000, 7);

        test("price strictly decreasing in yield; convexity > 0; clean+accrued==dirty; 0<=accrued<coupon+eps", () -> {
            for (BatchPricer.PriceRequest r : reqs) {
                CashFlows cf = BondPricer.prepare(r.spec(), r.settle(), CAL);
                Valuation a = BondPricer.fromYield(cf, r.yield()), b = BondPricer.fromYield(cf, r.yield() + 1e-4);
                isTrue(b.dirty() < a.dirty(), "monotone " + r.spec().id());
                isTrue(a.convexity() > 0 && a.modifiedDuration() > 0, "convexity/duration " + r.spec().id());
                near(a.dirty(), a.clean() + a.accrued(), 1e-12, "clean+accrued");
                isTrue(a.accrued() >= 0 && a.accrued() <= 100 * r.spec().couponRate() * 1.1 + 1e-9, "accrued bound " + r.spec().id());
            }
        });
        test("yield round-trip |y' - y| < 1e-10 on 4000 random bonds", () -> {
            for (BatchPricer.PriceRequest r : reqs) {
                CashFlows cf = BondPricer.prepare(r.spec(), r.settle(), CAL);
                Valuation v = BondPricer.fromYield(cf, r.yield());
                near(r.yield(), BondPricer.fromClean(cf, v.clean()).yield(), 1e-10, "roundtrip " + r.spec().id());
            }
        });
        test("analytic modified duration & convexity match central finite differences", () -> {
            for (int i = 0; i < 500; i++) {
                BatchPricer.PriceRequest r = reqs.get(i);
                CashFlows cf = BondPricer.prepare(r.spec(), r.settle(), CAL);
                double h = 1e-5, y = r.yield();
                Valuation m = BondPricer.fromYield(cf, y), up = BondPricer.fromYield(cf, y + h), dn = BondPricer.fromYield(cf, y - h);
                near(m.modifiedDuration(), -(up.dirty() - dn.dirty()) / (2 * h) / m.dirty(), 1e-6 * m.modifiedDuration() + 1e-8, "dur " + r.spec().id());
                near(m.convexity(), (up.dirty() - 2 * m.dirty() + dn.dirty()) / (h * h) / m.dirty(), 2e-3 * m.convexity() + 1e-4, "convexity " + r.spec().id());
            }
        });
        test("independent Excel-formula oracle (30/360, semiannual/annual/quarterly) agrees on 2000 random cases", () -> {
            Random rnd = new Random(99);
            Frequency[] fs = {Frequency.ANNUAL, Frequency.SEMI_ANNUAL, Frequency.QUARTERLY};
            for (int i = 0; i < 2000; i++) {
                Frequency f = fs[rnd.nextInt(3)]; int m = f.monthsPerPeriod(), fq = f.perYear();
                LocalDate mat = LocalDate.of(2030 + rnd.nextInt(10), 1 + rnd.nextInt(12), 1 + rnd.nextInt(28));
                LocalDate issue = mat.minusYears(10);
                LocalDate settle = issue.plusDays(rnd.nextInt((int) ChronoUnit.DAYS.between(issue, mat) - 1));
                double c = 0.01 + rnd.nextDouble() * 0.1, y = 0.005 + rnd.nextDouble() * 0.15;
                int k = 0; while (mat.minusMonths((long) k * m).isAfter(settle)) k++;
                LocalDate prev = mat.minusMonths((long) k * m);
                double A = DayCount.THIRTY_360_US.days(prev, settle), E = 360.0 / fq, dsc = E - A, cpn = 100 * c / fq, r = 1 + y / fq;
                double px = 100 / Math.pow(r, k - 1 + dsc / E);
                for (int j = 1; j <= k; j++) px += cpn / Math.pow(r, j - 1 + dsc / E);
                px -= cpn * A / E;
                BondSpec b = BondSpec.simple("o", c, f, DayCount.THIRTY_360_US, issue, mat);
                near(px, BondPricer.fromYield(BondPricer.prepare(b, settle, CAL), y).clean(), 1e-8, "oracle " + mat + " " + settle + " " + f);
            }
        });
        test("determinism: parallel == sequential == repeated run, bitwise (all fields)", () -> {
            BatchPricer.Result[] s = BatchPricer.priceAll(reqs, CAL, false), p = BatchPricer.priceAll(reqs, CAL, true), s2 = BatchPricer.priceAll(reqs, CAL, false);
            for (int i = 0; i < s.length; i++) {
                Valuation a = s[i].valuation(), b = p[i].valuation(), c = s2[i].valuation();
                isTrue(bits(a).equals(bits(b)) && bits(a).equals(bits(c)), "bitwise " + i);
            }
        });
        test("scalability invariant: 360-flow (30y monthly) bond prices and solves", () -> {
            BondSpec b = BondSpec.simple("long", 0.07, Frequency.MONTHLY, DayCount.ACT_360, LocalDate.of(2026, 1, 1), LocalDate.of(2056, 1, 1));
            CashFlows cf = BondPricer.prepare(b, LocalDate.of(2026, 12, 3), CAL);
            Valuation v = BondPricer.fromYield(cf, 0.07);
            near(0.07, BondPricer.fromClean(cf, v.clean()).yield(), 1e-11, "long roundtrip");
        });
    }

    static String bits(Valuation v) {
        return Double.doubleToLongBits(v.clean()) + ":" + Double.doubleToLongBits(v.dirty()) + ":" + Double.doubleToLongBits(v.modifiedDuration())
                + ":" + Double.doubleToLongBits(v.convexity()) + ":" + Double.doubleToLongBits(v.dv01());
    }
}
