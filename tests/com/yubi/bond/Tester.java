package com.yubi.bond;

/** Minimal zero-dependency test harness (keeps the build reproducible with only a JDK). */
final class Tester {
    interface Body { void run() throws Exception; }
    static int passed, failed;

    static void test(String name, Body b) {
        try { b.run(); passed++; System.out.println("  PASS " + name); }
        catch (Throwable t) { failed++; System.out.println("  FAIL " + name + " -> " + t); }
    }
    static void near(double exp, double act, double tol, String msg) {
        if (!(Math.abs(exp - act) <= tol)) throw new AssertionError(msg + ": expected " + exp + " got " + act + " (tol " + tol + ")");
    }
    static void isTrue(boolean c, String msg) { if (!c) throw new AssertionError(msg); }
    static void eq(Object a, Object b, String msg) {
        if (!a.equals(b)) throw new AssertionError(msg + ": expected " + a + " got " + b);
    }
    static void throwsIae(Body b, String msg) {
        try { b.run(); } catch (IllegalArgumentException e) { return; } catch (Exception e) { throw new AssertionError(msg + ": wrong exception " + e); }
        throw new AssertionError(msg + ": no exception");
    }
}
