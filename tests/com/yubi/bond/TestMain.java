package com.yubi.bond;

public final class TestMain {
    public static void main(String[] args) {
        System.out.println("DayCount & Schedule"); ConventionTests.run();
        System.out.println("Pricer parity & edge cases"); PricerTests.run();
        System.out.println("Invariants (property tests, fixed seed)"); InvariantTests.run();
        System.out.printf("%n%d passed, %d failed%n", Tester.passed, Tester.failed);
        if (Tester.failed > 0) System.exit(1);
    }
}
