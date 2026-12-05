# Yubi Challenge: Problem 1, High-Precision Bond Pricing Engine

Deterministic Java 21 bond pricer with **zero third-party dependencies** (JDK only), so the build cannot drift.

## Run (one command, ~10 s)
```bash
make run                                   # compile -> 33 tests (fail-fast) -> price sample CSV -> benchmark
# or
docker build -t yubi-bond . && docker run --rm yubi-bond
```
Requires JDK 21 + make. `make bench` runs the benchmark on 1M bonds.

## Layout
```
src/com/yubi/bond/   DayCount, Frequency, BusinessDayConvention, HolidayCalendar  (conventions)
                     BondSpec, Schedule, CashFlows                                (term sheet -> flows)
                     BondPricer, ZeroCurve, Valuation, BatchPricer                (math + bulk)
                     Main                                                         (CLI + benchmark)
tests/               unit, edge-case, property/invariant tests (own mini harness, no JUnit)
data/sample_bonds.csv
```

## Execution flow
`BondSpec --Schedule.generate (backward from maturity)--> periods --BondPricer.prepare(settle)--> CashFlows (immutable)`
then any number of `fromYield / fromClean / curveDirty` calls reuse the same `CashFlows`.

## CSV input
`id,coupon,freq,daycount,issue,maturity,settle,yield` (freq: 0,1,2,4,12; daycount: any `DayCount` name).
Invalid rows are rejected individually and never affect other rows.
