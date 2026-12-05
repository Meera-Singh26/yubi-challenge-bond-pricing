package com.yubi.bond;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

/** Bulk pricing. Each item is independent and results are index-addressed: parallel == sequential, bitwise. */
public final class BatchPricer {
    private BatchPricer() {}

    public record PriceRequest(BondSpec spec, LocalDate settle, double yield) {}
    public record Result(Valuation valuation, String error) {
        public boolean ok() { return error == null; }
    }

    public static Result[] priceAll(List<PriceRequest> reqs, HolidayCalendar cal, boolean parallel) {
        Result[] out = new Result[reqs.size()];
        IntStream s = IntStream.range(0, out.length);
        if (parallel) s = s.parallel();
        s.forEach(i -> out[i] = one(reqs.get(i), cal));
        return out;
    }

    static Result one(PriceRequest r, HolidayCalendar cal) {
        try {
            return new Result(BondPricer.fromYield(BondPricer.prepare(r.spec(), r.settle(), cal), r.yield()), null);
        } catch (RuntimeException e) {          // a bad row must never poison the batch
            return new Result(null, e.getMessage());
        }
    }
}
