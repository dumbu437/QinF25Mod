package com.qint9.keyboard;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Word index for predictive T9: maps a digit signature ("43556") to the words
 * that spell it. Plain Java, no Android imports, so it is unit tested on a JVM.
 */
public class WordIndex {

    public static final int MAX_PER_SIGNATURE = 8;

    private final Map<String, ArrayList<String>> base = new HashMap<>();
    private final Map<String, ArrayList<String>> user = new HashMap<>();
    private final Map<String, Integer> userCounts = new HashMap<>();
    private int baseSize = 0;

    /** Digit signature of a word: letters only, "hello" -> "43556". */
    public static String signature(String word) {
        if (word == null) return "";
        StringBuilder sb = new StringBuilder(word.length());
        for (int i = 0; i < word.length(); i++) {
            int d = digitFor(word.charAt(i));
            if (d > 0) sb.append((char) ('0' + d));
        }
        return sb.toString();
    }

    public static int digitFor(char c) {
        char l = Character.toLowerCase(c);
        switch (l) {
            case 'a': case 'b': case 'c': return 2;
            case 'd': case 'e': case 'f': return 3;
            case 'g': case 'h': case 'i': return 4;
            case 'j': case 'k': case 'l': return 5;
            case 'm': case 'n': case 'o': return 6;
            case 'p': case 'q': case 'r': case 's': return 7;
            case 't': case 'u': case 'v': return 8;
            case 'w': case 'x': case 'y': case 'z': return 9;
            default: return -1;
        }
    }

    /** Loads one word per line, in frequency order. */
    public void load(InputStream in) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                addBaseWord(line.trim());
            }
        } finally {
            reader.close();
        }
    }

    public void addBaseWord(String word) {
        if (word == null || word.length() < 1) return;
        String sig = signature(word);
        if (sig.length() < 1) return;
        ArrayList<String> list = base.get(sig);
        if (list == null) {
            list = new ArrayList<>(2);
            base.put(sig, list);
        }
        if (list.size() < MAX_PER_SIGNATURE && !list.contains(word)) {
            list.add(word);
            baseSize++;
        }
    }

    /** A word the user has typed; shown before dictionary words. */
    public void addUserWord(String word, int count) {
        if (word == null || word.length() < 1) return;
        String sig = signature(word);
        if (sig.length() < 1) return;
        userCounts.put(word, count);
        ArrayList<String> list = user.get(sig);
        if (list == null) {
            list = new ArrayList<>(2);
            user.put(sig, list);
        }
        if (!list.contains(word)) list.add(0, word);
    }

    /** Candidates for a digit sequence: user words first, then the dictionary. */
    public List<String> lookup(String digits, int max) {
        if (digits == null || digits.length() == 0) return Collections.emptyList();
        LinkedHashSet<String> merged = new LinkedHashSet<>();

        ArrayList<String> mine = user.get(digits);
        if (mine != null && !mine.isEmpty()) {
            ArrayList<String> sorted = new ArrayList<>(mine);
            Collections.sort(sorted, new Comparator<String>() {
                @Override public int compare(String a, String b) {
                    Integer ca = userCounts.get(a);
                    Integer cb = userCounts.get(b);
                    int va = ca == null ? 0 : ca;
                    int vb = cb == null ? 0 : cb;
                    return Integer.compare(vb, va);
                }
            });
            merged.addAll(sorted);
        }

        ArrayList<String> words = base.get(digits);
        if (words != null) merged.addAll(words);

        ArrayList<String> out = new ArrayList<>(merged);
        if (out.size() > max) out = new ArrayList<>(out.subList(0, max));
        return out;
    }

    public int baseSize() { return baseSize; }

    public Map<String, Integer> userCounts() { return userCounts; }
}
