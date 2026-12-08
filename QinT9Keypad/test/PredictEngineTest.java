import com.qint9.keyboard.PredictEngine;
import com.qint9.keyboard.WordIndex;

import java.util.Arrays;
import java.util.List;

/** Plain-JVM checks for the T9 dictionary and prediction engine. Run: ./test.sh */
public class PredictEngineTest {

    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, Object expected, Object actual) {
        if (String.valueOf(expected).equals(String.valueOf(actual))) {
            passed++;
            System.out.println("  ok   " + name + " -> " + actual);
        } else {
            failed++;
            System.out.println("  FAIL " + name + " -> expected " + expected + " but got " + actual);
        }
    }

    private static WordIndex indexOf(String... words) {
        WordIndex index = new WordIndex();
        for (String w : words) index.addBaseWord(w);
        return index;
    }

    public static void main(String[] args) {
        System.out.println("T9 dictionary checks");

        check("signature hello", "43556", WordIndex.signature("hello"));
        check("signature help", "4357", WordIndex.signature("help"));
        check("signature with apostrophe", "3668", WordIndex.signature("don't"));
        check("digit for a", 2, WordIndex.digitFor('a'));
        check("digit for z", 9, WordIndex.digitFor('z'));
        check("digit for s", 7, WordIndex.digitFor('s'));
        check("digit for space", -1, WordIndex.digitFor(' '));

        // frequency order is kept, duplicates ignored
        WordIndex idx = indexOf("hello", "hello", "help", "hell");
        check("dedupe size", 3, idx.baseSize());
        check("lookup 43556", "[hello]", idx.lookup("43556", 5));
        check("lookup 4355 order", "[hell]", idx.lookup("4355", 5));
        check("lookup nothing", "[]", idx.lookup("999999", 5));
        check("lookup empty digits", "[]", idx.lookup("", 5));
        check("cap at max", 1, idx.lookup("4355", 2).size());

        // user words come first
        idx.addUserWord("hell", 3);
        check("user word first", "[hell]", idx.lookup("4355", 5));

        // prediction: one key per letter
        WordIndex words = indexOf("hello", "help", "hell", "a", "i");
        PredictEngine p = new PredictEngine(words);
        check("first tap composing", "a", p.tap(2).equals("a") ? "a" : p.composingText());
        p.clear();
        check("digit 4 gives i", "i", p.tap(4).equals("i") ? "i" : p.composingText());
        check("no candidate returns null", null, p.tap(4) == null ? null : "word");

        p.clear();
        String composed = "";
        for (int d : new int[]{4, 3, 5, 5, 6}) composed = p.tap(d);
        check("hello from digits", "hello", composed);
        check("digits kept", "43556", p.digits());
        check("candidate list", "[hello]", p.candidates());
        check("accept text", "hello", p.acceptText());

        // cycling candidates with D-pad
        p.clear();
        for (int d : new int[]{4, 3, 5, 5}) p.tap(d);
        check("four digits", "4355", p.digits());
        check("one candidate", 1, p.candidates().size());
        check("next with one candidate", false, p.next());

        // good, home and gone all spell 4663
        WordIndex many = indexOf("good", "home", "gone");
        PredictEngine q = new PredictEngine(many);
        for (int d : new int[]{4, 6, 6, 3}) q.tap(d);
        check("three candidates", 3, q.candidates().size());
        check("first selected", "good", q.current());
        q.next();
        check("next selected", "home", q.current());
        q.next();
        check("third selected", "gone", q.current());
        q.next();
        check("wrap to first", "good", q.current());
        q.previous();
        check("previous wraps back", "gone", q.current());

        // backspace walks back through the digits
        check("backspace works", true, q.backspace());
        check("digits after backspace", "466", q.digits());
        q.clear();
        check("backspace on empty", false, q.backspace());

        // no candidate: the digits are what gets inserted
        PredictEngine none = new PredictEngine(indexOf("hello"));
        none.tap(9);
        none.tap(9);
        check("no candidate", 0, none.candidates().size());
        check("digits as text", "99", none.acceptText());
        check("composing shows digits", "99", none.composingText());

        // two letter words
        PredictEngine two = new PredictEngine(indexOf("hi", "go"));
        two.tap(4);
        check("two letter word", "hi", two.tap(4));
        two.clear();
        two.tap(4);
        check("other two letter", "go", two.tap(6));

        // user words win over the dictionary in prediction
        WordIndex mixed = indexOf("hello", "help");
        mixed.addUserWord("hell", 9);
        PredictEngine u = new PredictEngine(mixed);
        for (int d : new int[]{4, 3, 5, 5}) u.tap(d);
        List<String> cands = u.candidates();
        check("user word first", "hell", cands.isEmpty() ? "" : cands.get(0));
        check("only that signature", 1, cands.size());
        u.clear();
        for (int d : new int[]{4, 3, 5, 7}) u.tap(d);
        check("dictionary reachable", "help", u.current());

        // sanity: the real shipped word list loads and finds common words
        try {
            WordIndex real = new WordIndex();
            real.load(new java.io.FileInputStream("assets/en_words.txt"));
            check("real list loaded", true, real.baseSize() > 15000);
            check("hello found", true, real.lookup("43556", 5).contains("hello"));
            check("you found", true, real.lookup("968", 5).contains("you"));
            check("the found", true, real.lookup("843", 5).contains("the"));
            check("i found", true, real.lookup("4", 5).contains("i"));
            List<String> cands2 = real.lookup("43556", 5);
            System.out.println("      43556 -> " + cands2);
            System.out.println("      968   -> " + real.lookup("968", 5));
            System.out.println("      843   -> " + real.lookup("843", 5));
        } catch (Exception e) {
            failed++;
            System.out.println("  FAIL real word list -> " + e);
        }

        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
