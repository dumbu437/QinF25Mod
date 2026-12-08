package com.qint9.keyboard;

/**
 * Multi-tap text engine. Deliberately free of Android imports so it can be unit
 * tested on a plain JVM (see test/TapEngineTest.java).
 */
public class TapEngine {

    public static final int MULTI_TAP_TIMEOUT_MS = 800;

    /** Multi-tap tables: index 0..9 is the keypad digit. */
    private static final String[] LETTERS = {
            " 0",                 // 0: space, tap twice for the digit 0
            ".,?!'\"-()@/:;",     // 1: punctuation cycle
            "abc2", "def3", "ghi4", "jkl5", "mno6",
            "pqrs7", "tuv8", "wxyz9"
    };

    private final StringBuilder group = new StringBuilder();
    private int lastKey = -1;
    private int tapIndex = 0;
    private long lastTapAt = 0;
    private boolean lastUpper = false;

    private boolean shift = false;
    private boolean capsLock = false;
    private boolean numberMode = false;

    public static String tableFor(int digit, boolean numberMode) {
        if (digit < 0 || digit > 9) return "";
        if (numberMode) return String.valueOf((char) ('0' + digit));
        return LETTERS[digit];
    }

    /** One tap on a digit key. Returns the composing text after the tap. */
    public String tap(int digit, long now) {
        if (digit < 0 || digit > 9) return group.toString();
        String table = tableFor(digit, numberMode);
        // A one-character table (number mode) must never cycle: each tap adds
        // another digit, so 7,7 gives "77" and not a replaced "7".
        boolean sameKey = digit == lastKey
                && group.length() > 0
                && table.length() > 1
                && (now - lastTapAt) < MULTI_TAP_TIMEOUT_MS;

        if (sameKey) {
            tapIndex = (tapIndex + 1) % table.length();
            char c = table.charAt(tapIndex);
            if (lastUpper) c = Character.toUpperCase(c);
            group.setCharAt(group.length() - 1, c);
        } else {
            tapIndex = 0;
            boolean upper = (capsLock || shift) && !numberMode;
            char c = table.charAt(0);
            if (upper) c = Character.toUpperCase(c);
            lastUpper = upper;
            group.append(c);
            if (shift) shift = false; // shift applies to one character
        }

        lastKey = digit;
        lastTapAt = now;
        return group.toString();
    }

    /** True when the last tap is older than the multi-tap window. */
    public boolean isStale(long now) {
        return group.length() > 0 && (now - lastTapAt) >= MULTI_TAP_TIMEOUT_MS;
    }

    public String text() {
        return group.toString();
    }

    public boolean isEmpty() {
        return group.length() == 0;
    }

    public void deleteLast() {
        if (group.length() > 0) group.deleteCharAt(group.length() - 1);
        lastKey = -1;
        tapIndex = 0;
    }

    public void clear() {
        group.setLength(0);
        lastKey = -1;
        tapIndex = 0;
        lastUpper = false;
    }

    public boolean toggleShift() {
        shift = !shift;
        capsLock = false;
        return shift;
    }

    public boolean toggleCapsLock() {
        capsLock = !capsLock;
        shift = false;
        return capsLock;
    }

    public boolean toggleNumberMode() {
        numberMode = !numberMode;
        return numberMode;
    }

    public boolean isShift() { return shift; }

    public boolean isCapsLock() { return capsLock; }

    public boolean isNumberMode() { return numberMode; }

    public void setNumberMode(boolean on) { numberMode = on; }
}
