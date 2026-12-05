# Problem 1 – High-Precision Bond Pricing Engine
**Candidate Name:** Meera Singh
**Institution & Roll Identifier:** VIT Bhopal | 23BAI11317
**GitHub Repository Link:** https://github.com/Meera-Singh26/yubi-challenge-bond-pricing
**Target Commit Hash:** REPLACE_WITH_SHA
 
## 1. Problem Definition
Price fixed-income instruments deterministically and at high throughput from term sheet + market data: day-count fractions, coupon schedules (stubs, end-of-month, business-day rolls), clean/dirty/accrued, yield solving, and price sensitivity. "Price elasticity" is interpreted as price-yield elasticity, (dP/P)/(dy/y) = −ModDur·y, since the statement gives no demand model.
 
## 2. Solution Approach with use case
1. Trader/ops supplies a term sheet (CSV or `BondSpec`), settlement date, and a yield, a clean price, or a zero curve.
2. Engine generates the schedule, builds immutable `CashFlows` once, then returns clean, dirty, accrued, Macaulay/modified duration, convexity, DV01, elasticity.
3. Price→yield solves reuse the same `CashFlows`; curve pricing supports parallel shocks (±bp).
4. Bad rows are rejected with a message; the batch continues.
 
Trade-offs: *double + StrictMath* over BigDecimal (BigDecimal has no fractional power; tests use a 60-digit BigDecimal oracle instead). Street (periodic-compounding) yield over continuous, to match market quotes. Unadjusted dates for accrual/yield, adjusted dates for curve discounting.
 
## 3. User Interface Design
CLI table report (`make run`). No GUI: the evaluated surface is correctness and throughput.
 
## 4. System Architecture & Technical Approach
Dirty(y) = Σ CFⱼ·vʷ⁺ʲ, v = 1/(1+y/f). w = days(settle,next)/days(prev,next) (30/360: (E−A)/E with E = 360/f, matching Excel/Bloomberg). Accrued = 100·c·yf(accrualStart, settle). Clean = Dirty − Accrued.
- Schedule is generated *backward from maturity*, each date as maturity − k·m months (no drift after short months); short first stub falls out naturally; full regular 30/360 periods pay exactly c/f.
- vʷ costs one `StrictMath.pow`; later discount factors are repeated multiplications, so O(1) pow per bond and bit-identical on any JVM/CPU.
- Analytic duration/convexity in the same pass (no bumping).
- Yield solver: Newton with bracket [−0.99, 10] and bisection fallback; terminates, never diverges.
- Day counts: 30/360 US (incl. Feb-EOM), 30E/360, ACT/360, ACT/365F, ACT/ACT ISDA, ACT/ACT ICMA.
 
## 5. Invariants, Concurrency & Edge Conditions
Invariants (tested on 4,000 random bonds, fixed seed): price strictly decreasing in yield; convexity > 0; clean + accrued = dirty; accrued ≥ 0 and at most ~1.1× the period coupon; yield round-trip error < 1e-10; analytic duration/convexity match finite differences; **parallel == sequential == repeat run, bitwise**. No shared mutable state; results are index-addressed.
Edge cases: par bond = 100 exactly; settle on coupon date (coupon excluded, accrued 0); day before maturity; zero-coupon; negative yields; y ≤ −f rejected; settle < issue or ≥ maturity; unreachable/negative price; Feb-EOM; leap years; stubs; holidays; 30-year monthly (360 flows).
Oracles: Excel `PRICE` (94.63436162) and `YIELD` references, an independent Excel closed-form on 2,000 random cases (tol 1e-8), and a BigDecimal (60-digit) parity test (tol 1e-11).
 
## 6. Empirical Benchmarks & Performance Metrics
Environment: Windows laptop, 8 logical cores, OpenJDK 21.0.13, 20,000 synthetic bonds (seed 42; mixed frequencies, day counts, stubs, EOM, 1-20y), after warm-up.
- Full pricing (schedule + price + risk): ~159k bonds/s sequential, ~515k bonds/s parallel (3.25x speedup). Parallel output is bitwise identical to sequential.
- Single bond latency: p50 3.30 µs, p99 38.3 µs, p99.9 171.7 µs (includes `nanoTime` overhead).
- Prepared-cash-flow hot path: ~8.9M yield→price/s; ~429k price→yield solves/s.
- Reproduce with `make run`. Numbers vary by hardware.
 
## 7. Trade-Off Analysis & Scalability Limits
`StrictMath` is slower than `Math.pow` (~one call per bond) but removes cross-platform drift. Pre-built `CashFlows` trade memory (8 B × flows) for speed. At 10× scale the bottleneck is `LocalDate`/schedule allocation (GC pressure), not the math. Remedy: cache schedules per (term sheet, settle-month), use epoch-day `int` arrays instead of `LocalDate`, partition batches by instrument across workers, and expose a Kafka/gRPC front end. No credit/option features (callables, floaters) yet; these would need a lattice or OAS layer.
 
## 8. AI Assistance Audit Log
Tools: Claude (Anthropic) for code generation, test design, and drafting; JDK `javac` for verification.
Flaw found: the first version computed every coupon as 100·c·days/360 and the first-period exponent as days(settle,next)/days(prev,next). For 30/360 US this made periods starting on a Feb month-end 88 days (not 90), producing irregular coupons; my independent Excel-formula oracle failed (103.0455 vs 102.9583 on a quarterly bond). Diagnosis: the Feb-EOM adjustment in the day-count is correct for accrued interest, but wrong for regular coupon amounts and for E in the exponent. Fix: full regular 30/360 periods return exactly 1/f, and w = (360/f − A)/(360/f). A regression test pins it