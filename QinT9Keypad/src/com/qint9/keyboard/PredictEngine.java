package com.qint9.keyboard;

import java.util.Collections;
import java.util.List;

/**
 * Predictive T9 state: a digit sequence plus the candidate words for it.
 * Plain Java, no Android imports, so it is unit tested on a JVM.
 */
public class PredictEngine {

    public static final int MAX_CANDIDATES = 5;

    private final WordIndex index;
    private final StringBuilder digits = new StringBuilder();
    private List<String> candidates = Collections.emptyList();
    private int selected = 0;

    public PredictEngine(WordIndex index) {
        this.index = index;
    }

    /** One tap on a letter key (2-9). Returns the selected candidate, or null. */
    public String tap(int digit) {
        if (digit < 2 || digit > 9) return current();
        digits.append((char) ('0' + digit));
        refresh();
        return current();
    }

    /** Removes the last digit. False when there was nothing to remove. */
    public boolean backspace() {
        if (digits.length() == 0) return false;
        digits.deleteCharAt(digits.length() - 1);
        refresh();
        return true;
    }

    private void refresh() {
        candidates = index.lookup(digits.toString(), MAX_CANDIDATES);
        selected = 0;
    }

    public void clear() {
        digits.setLength(0);
        candidates = Collections.emptyList();
        selected = 0;
    }

    public boolean isEmpty() {
        return digits.length() == 0;
    }

    public String digits() {
        return digits.toString();
    }

    public List<String> candidates() {
        return candidates;
    }

    public int selectedIndex() {
        return selected;
    }

    public String current() {
        if (candidates.isEmpty()) return null;
        if (selected < 0 || selected >= candidates.size()) return null;
        return candidates.get(selected);
    }

    public boolean next() {
        if (candidates.size() < 2) return false;
        selected = (selected + 1) % candidates.size();
        return true;
    }

    public boolean previous() {
        if (candidates.size() < 2) return false;
        selected = (selected - 1 + candidates.size()) % candidates.size();
        return true;
    }

    /** What to insert: the selected word, or the raw digits when nothing matches. */
    public String acceptText() {
        String word = current();
        if (word != null) return word;
        return digits.length() > 0 ? digits.toString() : null;
    }

    /** Text to show while composing: the candidate, or the digits typed so far. */
    public String composingText() {
        String word = current();
        if (word != null) return word;
        return digits.toString();
    }
}
