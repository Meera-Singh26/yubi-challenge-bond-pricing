package com.yubi.bond;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** CLI: prices the sample CSV, checks yield round-trips, prices off a curve, then benchmarks. */
public final class Main {

    public static void main(String[] args) throws IOException {
        String csv = args.length > 0 ? args[0] : "data/sample_bonds.csv";
        int benchN = args.length > 1 ? Integer.parseInt(args[1]) : 200_000;
        HolidayCalendar cal = HolidayCalendar.WEEKENDS_ONLY;

        System.out.println("== Sample portfolio (per 100 face) ==");
        System.out.printf(Locale.ROOT, "%-10s %10s %10s %9s %8s %9s %8s %10s%n",
                "id", "clean", "dirty", "accrued", "modDur", "convex", "dv01", "yld(from px)");
        List<BatchPricer.PriceRequest> reqs = load(Path.of(csv));
        BatchPricer.Result[] res = BatchPricer.priceAll(reqs, cal, false);
        for (int i = 0; i < res.length; i++) {
            BondSpec b = reqs.get(i).spec();
            if (!res[i].ok()) { System.out.printf("%-10s REJECTED: %s%n", b.id(), res[i].error()); continue; }
            Valuation v = res[i].valuation();
            CashFlows cf = BondPricer.prepare(b, reqs.get(i).settle(), cal);
            Valuation back = BondPricer.fromClean(cf, v.clean());
            System.out.printf(Locale.ROOT, "%-10s %10.6f %10.6f %9.6f %8.4f %9.4f %8.5f %9.6f%%%n", b.id(),
                    Valuation.round(v.clean(), 6), Valuation.round(v.dirty(), 6), Valuation.round(v.accrued(), 6),
                    v.modifiedDuration(), v.convexity(), v.dv01(), back.yield() * 100);
        }

        System.out.println("\n== Curve pricing (flat 5% -> 5.5% zero curve, +/-100bp) ==");
        ZeroCurve curve = new ZeroCurve(new double[]{0.25, 1, 5, 10, 30}, new double[]{0.05, 0.0505, 0.052, 0.054, 0.055});
        for (int i = 0; i < Math.min(2, reqs.size()); i++) {
            CashFlows cf = BondPricer.prepare(reqs.get(i).spec(), reqs.get(i).settle(), cal);
            System.out.printf(Locale.ROOT, "%-10s clean: -100bp %.4f | base %.4f | +100bp %.4f%n", reqs.get(i).spec().id(),
                    BondPricer.curveClean(cf, curve, -0.01), BondPricer.curveClean(cf, curve, 0), BondPricer.curveClean(cf, curve, 0.01));
        }
        benchmark(benchN, cal);
    }

    static List<BatchPricer.PriceRequest> load(Path p) throws IOException {
        List<BatchPricer.PriceRequest> out = new ArrayList<>();
        for (String line : Files.readAllLines(p)) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("id,")) continue;
            String[] c = line.split(",");
            BondSpec b = new BondSpec(c[0], Double.parseDouble(c[1]), Frequency.fromPerYear(Integer.parseInt(c[2])),
                    DayCount.valueOf(c[3]), LocalDate.parse(c[4]), LocalDate.parse(c[5]), 100.0, false,
                    BusinessDayConvention.NONE);
            out.add(new BatchPricer.PriceRequest(b, LocalDate.parse(c[6]), Double.parseDouble(c[7])));
        }
        return out;
    }

    static List<BatchPricer.PriceRequest> synthetic(int n, long seed) {
        Random rnd = new Random(seed);
        Frequency[] fs = {Frequency.ANNUAL, Frequency.SEMI_ANNUAL, Frequency.QUARTERLY, Frequency.MONTHLY};
        DayCount[] dcs = DayCount.values();
        List<BatchPricer.PriceRequest> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            LocalDate issue = LocalDate.of(2015, 1, 1).plusDays(rnd.nextInt(3000));
            LocalDate mat = issue.plusDays(365L * (1 + rnd.nextInt(20)) + rnd.nextInt(365));
            LocalDate settle = issue.plusDays(rnd.nextInt((int) (mat.toEpochDay() - issue.toEpochDay() - 1)));
            BondSpec b = new BondSpec("B" + i, 0.02 + rnd.nextDouble() * 0.10, fs[rnd.nextInt(fs.length)],
                    dcs[rnd.nextInt(dcs.length)], issue, mat, 100.0, rnd.nextBoolean(), BusinessDayConvention.MODIFIED_FOLLOWING);
            out.add(new BatchPricer.PriceRequest(b, settle, 0.01 + rnd.nextDouble() * 0.12));
        }
        return out;
    }

    static void benchmark(int n, HolidayCalendar cal) {
        System.out.println("\n== Benchmark (" + n + " synthetic bonds, seed=42; cores=" + Runtime.getRuntime().availableProcessors()
                + "; " + System.getProperty("java.vm.name") + " " + System.getProperty("java.version") + ") ==");
        List<BatchPricer.PriceRequest> reqs = synthetic(n, 42);
        for (int i = 0; i < 3; i++) { BatchPricer.priceAll(reqs, cal, false); BatchPricer.priceAll(reqs, cal, true); } // warm-up
        long t0 = System.nanoTime(); BatchPricer.Result[] a = BatchPricer.priceAll(reqs, cal, false); long seq = System.nanoTime() - t0;
        t0 = System.nanoTime(); BatchPricer.Result[] b = BatchPricer.priceAll(reqs, cal, true); long par = System.nanoTime() - t0;
        boolean same = true;
        for (int i = 0; i < n && same; i++)
            same = Double.doubleToLongBits(a[i].valuation().clean()) == Double.doubleToLongBits(b[i].valuation().clean());
        System.out.printf(Locale.ROOT, "full pricing (schedule+price+risk): sequential %.0f bonds/s | parallel %.0f bonds/s | speedup %.2fx | parallel==sequential bitwise: %s%n",
                n / (seq / 1e9), n / (par / 1e9), (double) seq / par, same);

        int m = Math.min(n, 50_000);
        long[] lat = new long[m];
        for (int i = 0; i < m; i++) { long s = System.nanoTime(); BatchPricer.one(reqs.get(i), cal); lat[i] = System.nanoTime() - s; }
        java.util.Arrays.sort(lat);
        System.out.printf(Locale.ROOT, "single-bond latency (us): p50 %.2f | p99 %.2f | p99.9 %.2f (nanoTime overhead included)%n",
                lat[m / 2] / 1e3, lat[(int) (m * 0.99)] / 1e3, lat[(int) (m * 0.999)] / 1e3);

        CashFlows cf = BondPricer.prepare(reqs.get(0).spec(), reqs.get(0).settle(), cal);
        int reps = 2_000_000; double sink = 0;
        for (int i = 0; i < 200_000; i++) sink += BondPricer.fromYield(cf, 0.03 + i * 1e-9).clean();
        t0 = System.nanoTime();
        for (int i = 0; i < reps; i++) sink += BondPricer.fromYield(cf, 0.03 + i * 1e-9).clean();
        double hot = reps / ((System.nanoTime() - t0) / 1e9);
        double[] px = new double[10_000];
        for (int i = 0; i < px.length; i++) px[i] = BondPricer.fromYield(cf, 0.01 + i * 1e-5).clean();
        t0 = System.nanoTime();
        for (double p : px) sink += BondPricer.fromClean(cf, p).yield();
        double solves = px.length / ((System.nanoTime() - t0) / 1e9);
        System.out.printf(Locale.ROOT, "hot path (prepared cash flows): %.0f yield->price/s | %.0f price->yield solves/s (sink=%.3f)%n", hot, solves, sink);
    }
}
