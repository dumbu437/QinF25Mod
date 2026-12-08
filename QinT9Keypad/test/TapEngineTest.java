import com.qint9.keyboard.TapEngine;

/** Plain-JVM checks for the multi-tap engine. Run: ./test.sh */
public class TapEngineTest {

    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, String expected, String actual) {
        if (expected.equals(actual)) {
            passed++;
            System.out.println("  ok   " + name + " -> \"" + actual + "\"");
        } else {
            failed++;
            System.out.println("  FAIL " + name + " -> expected \"" + expected
                    + "\" but got \"" + actual + "\"");
        }
    }

    /** Types a digit sequence, pausing past the multi-tap window before the given index. */
    private static String typeWithPause(TapEngine e, long start, int pauseAfter, int... digits) {
        long t = start;
        String last = e.text();
        for (int i = 0; i < digits.length; i++) {
            if (i == pauseAfter) t += TapEngine.MULTI_TAP_TIMEOUT_MS + 50;
            last = e.tap(digits[i], t);
            t += 100;
        }
        return last;
    }

    /** Types a digit sequence with 100 ms between taps, returns the group text. */
    private static String type(TapEngine e, long start, int... digits) {
        long t = start;
        String last = e.text();
        for (int d : digits) {
            last = e.tap(d, t);
            t += 100;
        }
        return last;
    }

    public static void main(String[] args) {
        System.out.println("TapEngine checks");

        // "hello" = h(44) e(33) l(555) l(555) o(666); the two l's need a pause
        TapEngine e = new TapEngine();
        String s = typeWithPause(e, 0, 7, 4, 4, 3, 3, 5, 5, 5, 5, 5, 5, 6, 6, 6);
        check("hello", "hello", s);

        // without the pause, tapping one key six times keeps cycling
        e = new TapEngine();
        check("no pause cycles", "k", type(e, 0, 5, 5, 5, 5, 5, 5));

        // the digit itself is the last tap on a letter key
        e = new TapEngine();
        check("digit 2 by four taps", "2", type(e, 0, 2, 2, 2, 2));

        // a fifth tap wraps back to the first letter
        e = new TapEngine();
        check("wrap after 4 taps", "a", type(e, 0, 2, 2, 2, 2, 2));

        // same key, slower than the window, starts a new letter
        e = new TapEngine();
        e.tap(2, 0);
        check("timeout makes a new letter", "aa", e.tap(2, TapEngine.MULTI_TAP_TIMEOUT_MS + 1));

        // different key continues the same group
        e = new TapEngine();
        check("two letters", "ad", type(e, 0, 2, 3));

        // shift applies to the next character only
        e = new TapEngine();
        e.tap(4, 0);
        e.toggleShift();
        String shifted = e.tap(2, 100);
        String after = e.tap(3, 200);
        check("shift one letter", "gAd", after);
        check("shift consumed", "gA", shifted);

        // caps lock keeps going
        e = new TapEngine();
        e.toggleCapsLock();
        check("caps lock", "AD", type(e, 0, 2, 3));

        // shift clears caps lock and the other way round
        e = new TapEngine();
        e.toggleCapsLock();
        e.toggleShift();
        check("shift clears caps", "Ad", type(e, 0, 2, 3));

        // number mode types digits, including repeats
        e = new TapEngine();
        e.toggleNumberMode();
        check("number mode", "77", type(e, 0, 7, 7));
        check("number mode mixed", "7702", type(e, 300, 0, 2));
        // the service settles the group before a mode switch, so do the same here
        e.clear();
        e.toggleNumberMode();
        check("back to letters", "p", type(e, 2000, 7));

        // punctuation cycle on 1: . , ?
        e = new TapEngine();
        check("punctuation", "?", type(e, 0, 1, 1, 1));

        // 0 is space, a second tap turns it into the digit
        e = new TapEngine();
        check("space", " ", type(e, 0, 0));
        e = new TapEngine();
        check("space then digit", "0", type(e, 0, 0, 0));

        // deleting walks back inside the group
        e = new TapEngine();
        type(e, 0, 4, 4, 3, 3);
        check("typed he", "he", e.text());
        e.deleteLast();
        check("delete one char", "h", e.text());
        e.deleteLast();
        e.deleteLast();
        check("delete past the start", "", e.text());

        // clear resets everything
        e = new TapEngine();
        type(e, 0, 4, 4);
        e.clear();
        check("clear empties group", "", e.text());

        // a digit typed after a settle starts a new group, not a cycle
        e = new TapEngine();
        type(e, 0, 2, 2);
        e.clear();
        check("new word after settle", "a", e.tap(2, 5000));

        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
