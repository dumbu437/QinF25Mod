package com.qint9.keyboard;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Qin T9 Keypad - an Input Method for the Qin F25 physical keypad.
 *
 * Modes: multi-tap letters, predictive T9, numbers. Plus an on-screen toolbar
 * (cursor, copy/cut/paste, clipboard history, emoji, on-screen pad) and a
 * trackpad strip for moving the cursor.
 */
public class QinT9Service extends InputMethodService {

    public static final String PREFS = "qint9";
    public static final String PREF_PAD = "pad_visible";
    public static final String PREF_TOOLBAR = "toolbar_visible";
    public static final String PREF_TRACKPAD = "trackpad_visible";
    public static final String PREF_USER_WORDS = "user_words";

    private static final long LONG_PRESS_MS = 550;
    private static final long PUNCT_WINDOW_MS = 1200;
    private static final String PUNCT = ".,?!'\"-()@/:;";

    private static final String[] EMOJI = {
            "\uD83D\uDE00", "\uD83D\uDE01", "\uD83D\uDE02", "\uD83D\uDE42", "\uD83D\uDE09", "\uD83D\uDE0D",
            "\uD83D\uDE18", "\uD83D\uDE0E", "\uD83E\uDD14", "\uD83D\uDE05", "\uD83D\uDE22", "\uD83D\uDE2D",
            "\uD83D\uDE21", "\uD83D\uDC4D", "\uD83D\uDC4E", "\uD83D\uDC4F", "\uD83D\uDE4F", "\uD83D\uDCAA",
            "\uD83D\uDD25", "\u2B50", "\u2705", "\u274C", "\u2764\uFE0F", "\uD83D\uDC94",
            "\uD83C\uDF89", "\uD83C\uDF82", "\u2615", "\uD83C\uDF55", "\uD83D\uDE80", "\uD83D\uDCF1",
            "\uD83D\uDCBB", "\uD83D\uDCF7", "\uD83C\uDFB5", "\u23F0", "\uD83D\uDCB0", "\uD83D\uDED2",
            "\u2708\uFE0F", "\uD83C\uDFE0", "\uD83D\uDC36", "\uD83D\uDC31", "\uD83C\uDF27\uFE0F", "\u2600\uFE0F",
            "\uD83C\uDF19", "\uD83C\uDF93", "\uD83C\uDFC6", "\uD83D\uDCA1", "\uD83D\uDCCC", "\uD83D\uDD52"
    };

    private enum Mode { MULTI, PREDICT, NUM }

    private final TapEngine engine = new TapEngine();
    private final WordIndex index = new WordIndex();
    private final PredictEngine predict = new PredictEngine(index);

    private Mode mode = Mode.MULTI;
    private volatile boolean dictReady = false;
    private volatile String dictError = null;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable settleRunnable = new Runnable() {
        @Override public void run() { settleGroup(); }
    };
    private final Runnable clearFlashRunnable = new Runnable() {
        @Override public void run() { flash = null; refreshStatus(); }
    };

    private int longPressKey = -1;
    private boolean longPressFired = false;
    private final Runnable longPressRunnable = new Runnable() {
        @Override public void run() {
            longPressFired = true;
            doLongPress(longPressKey);
        }
    };

    private int punctIndex = 0;
    private char lastPunct = 0;
    private long lastPunctAt = 0;

    private final ArrayList<String> clipHistory = new ArrayList<>();

    private TextView statusMode;
    private TextView statusGroup;
    private LinearLayout panelHost;
    private String flash;

    private boolean padVisible = false;
    private boolean toolbarVisible = true;
    private boolean trackpadVisible = true;

    // ---------------------------------------------------------------- lifecycle

    @Override
    public void onCreate() {
        super.onCreate();
        readPrefs();
        loadUserWords();
        loadDictionary();
        getSharedPreferences(PREFS, MODE_PRIVATE)
                .registerOnSharedPreferenceChangeListener(new SharedPreferences.OnSharedPreferenceChangeListener() {
                    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
                        if (PREF_PAD.equals(key) || PREF_TOOLBAR.equals(key) || PREF_TRACKPAD.equals(key)) {
                            readPrefs();
                            setInputView(onCreateInputView());
                        }
                    }
                });
    }

    private void readPrefs() {
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        padVisible = p.getBoolean(PREF_PAD, false);
        toolbarVisible = p.getBoolean(PREF_TOOLBAR, true);
        trackpadVisible = p.getBoolean(PREF_TRACKPAD, true);
    }

    private void loadDictionary() {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    index.load(getAssets().open("en_words.txt"));
                    dictReady = true;
                } catch (Exception e) {
                    dictError = e.toString();
                }
                handler.post(new Runnable() {
                    @Override public void run() { refreshStatus(); }
                });
            }
        }, "qint9-dict").start();
    }

    private void loadUserWords() {
        String stored = getSharedPreferences(PREFS, MODE_PRIVATE).getString(PREF_USER_WORDS, "");
        if (stored == null || stored.length() == 0) return;
        for (String line : stored.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab <= 0) continue;
            try {
                index.addUserWord(line.substring(0, tab), Integer.parseInt(line.substring(tab + 1).trim()));
            } catch (NumberFormatException ignored) {
                // skip a damaged line rather than failing to start
            }
        }
    }

    private void saveUserWords() {
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, Integer> e : index.userCounts().entrySet()) {
            sb.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(PREF_USER_WORDS, sb.toString()).apply();
    }

    @Override
    public void onStartInput(EditorInfo attribute, boolean restarting) {
        super.onStartInput(attribute, restarting);
        resetState();
        int type = attribute == null ? InputType.TYPE_CLASS_TEXT : attribute.inputType;
        int cls = type & InputType.TYPE_MASK_CLASS;
        if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE) {
            mode = Mode.NUM;
        }
        rememberClipboard();
        refreshStatus();
    }

    @Override
    public void onFinishInput() {
        settleGroup();
        predict.clear();
        super.onFinishInput();
    }

    @Override
    public boolean onEvaluateInputViewShown() {
        // Always true: the strip and toolbar keep this IME active, so keypad
        // events are routed here instead of straight into the text field.
        return true;
    }

    private void resetState() {
        handler.removeCallbacks(settleRunnable);
        handler.removeCallbacks(longPressRunnable);
        handler.removeCallbacks(clearFlashRunnable);
        engine.clear();
        engine.setNumberMode(false);
        predict.clear();
        longPressKey = -1;
        longPressFired = false;
        punctIndex = 0;
        lastPunct = 0;
        flash = null;
        refreshStatus();
    }

    // ------------------------------------------------------------ key handling

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (event.getRepeatCount() > 0) {
            // Held key: only delete repeats.
            if (isDeleteKey(keyCode)) {
                handleDelete();
                return true;
            }
            if (isOurKey(keyCode)) return true;
            return super.onKeyDown(keyCode, event);
        }

        int digit = digitOf(keyCode);
        if (digit >= 0) {
            tapDigit(digit);
            return true;
        }

        switch (keyCode) {
            case KeyEvent.KEYCODE_DEL:
            case KeyEvent.KEYCODE_FORWARD_DEL:
            case KeyEvent.KEYCODE_CLEAR:
            case KeyEvent.KEYCODE_ESCAPE:
                handleDelete();
                return true;
            case KeyEvent.KEYCODE_BACK:
                // On a keypad phone the back/clear key is the delete key while
                // typing. With nothing to delete it falls through and hides the
                // keyboard as usual, so you can never get stuck.
                if (handleDelete()) {
                    scheduleLongPress(keyCode);
                    return true;
                }
                return super.onKeyDown(keyCode, event);
            case KeyEvent.KEYCODE_STAR:
            case KeyEvent.KEYCODE_POUND:
                scheduleLongPress(keyCode);
                return true;
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                doEnter();
                return true;
            case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_DPAD_CENTER:
                doAcceptOrSpace();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (mode == Mode.PREDICT && predict.previous()) {
                    pushPredictComposing();
                    refreshStatus();
                    return true;
                }
                return super.onKeyDown(keyCode, event);
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (mode == Mode.PREDICT && predict.next()) {
                    pushPredictComposing();
                    refreshStatus();
                    return true;
                }
                return super.onKeyDown(keyCode, event);
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == longPressKey) {
            handler.removeCallbacks(longPressRunnable);
            boolean fired = longPressFired;
            longPressKey = -1;
            longPressFired = false;
            if (!fired) {
                if (keyCode == KeyEvent.KEYCODE_STAR) {
                    toggleShift();
                } else if (keyCode == KeyEvent.KEYCODE_POUND) {
                    cycleMode();
                }
            }
            return true;
        }
        if (isOurKey(keyCode)) return true;
        return super.onKeyUp(keyCode, event);
    }

    private boolean isDeleteKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DEL
                || keyCode == KeyEvent.KEYCODE_FORWARD_DEL
                || keyCode == KeyEvent.KEYCODE_CLEAR
                || keyCode == KeyEvent.KEYCODE_ESCAPE;
    }

    private boolean isOurKey(int keyCode) {
        return digitOf(keyCode) >= 0
                || isDeleteKey(keyCode)
                || keyCode == KeyEvent.KEYCODE_BACK
                || keyCode == KeyEvent.KEYCODE_STAR
                || keyCode == KeyEvent.KEYCODE_POUND
                || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                || keyCode == KeyEvent.KEYCODE_SPACE
                || keyCode == KeyEvent.KEYCODE_DPAD_CENTER;
    }

    private int digitOf(int keyCode) {
        if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
            return keyCode - KeyEvent.KEYCODE_0;
        }
        if (keyCode >= KeyEvent.KEYCODE_NUMPAD_0 && keyCode <= KeyEvent.KEYCODE_NUMPAD_9) {
            return keyCode - KeyEvent.KEYCODE_NUMPAD_0;
        }
        return -1;
    }

    private void scheduleLongPress(int keyCode) {
        handler.removeCallbacks(longPressRunnable);
        longPressKey = keyCode;
        longPressFired = false;
        handler.postDelayed(longPressRunnable, LONG_PRESS_MS);
    }

    private void doLongPress(int keyCode) {
        if (keyCode == KeyEvent.KEYCODE_STAR) {
            toggleCapsLock();
        } else if (keyCode == KeyEvent.KEYCODE_POUND) {
            doEnter();
        } else if (keyCode == KeyEvent.KEYCODE_BACK) {
            requestHideSelf(0); // escape hatch: hold back to hide the keyboard
        }
    }

    // ------------------------------------------------------------ text engine

    private InputConnection ic() {
        return getCurrentInputConnection();
    }

    private void tapDigit(int digit) {
        hidePanel();
        if (mode == Mode.PREDICT) {
            predict.tap(digit);
            pushPredictComposing();
            refreshStatus();
            return;
        }
        if (digit == 1) {
            punctuation();
            return;
        }
        String text = engine.tap(digit, SystemClock.uptimeMillis());
        InputConnection ic = ic();
        if (ic != null && text.length() > 0) {
            ic.setComposingText(text, 1);
        }
        handler.removeCallbacks(settleRunnable);
        handler.postDelayed(settleRunnable, TapEngine.MULTI_TAP_TIMEOUT_MS);
        refreshStatus();
    }

    private void pushPredictComposing() {
        InputConnection ic = ic();
        if (ic == null) return;
        String text = predict.composingText();
        if (text.length() > 0) {
            ic.setComposingText(text, 1);
        } else {
            ic.finishComposingText();
        }
    }

    /** Cycle . , ? ! ... ; repeats within a second replace the previous mark. */
    private void punctuation() {
        InputConnection ic = ic();
        if (ic == null) return;
        if (mode == Mode.PREDICT) acceptPrediction(false);

        long now = SystemClock.uptimeMillis();
        boolean again = (now - lastPunctAt) < PUNCT_WINDOW_MS && lastPunct != 0;
        if (again) {
            CharSequence before = ic.getTextBeforeCursor(1, 0);
            if (before != null && before.length() == 1 && before.charAt(0) == lastPunct) {
                ic.deleteSurroundingText(1, 0);
            } else {
                punctIndex = 0;
            }
        } else {
            punctIndex = 0;
        }
        char c = PUNCT.charAt(punctIndex);
        punctIndex = (punctIndex + 1) % PUNCT.length();
        ic.commitText(String.valueOf(c), 1);
        lastPunct = c;
        lastPunctAt = now;
        refreshStatus();
    }

    /** Space, or D-pad centre: accept the prediction in T9 mode. */
    private void doAcceptOrSpace() {
        if (mode == Mode.PREDICT) {
            acceptPrediction(true);
            return;
        }
        settleGroup();
        InputConnection ic = ic();
        if (ic != null) ic.commitText(" ", 1);
        refreshStatus();
    }

    private void acceptPrediction(boolean addSpace) {
        InputConnection ic = ic();
        if (ic == null) return;
        String word = predict.acceptText();
        predict.clear();
        if (word == null || word.length() == 0) {
            refreshStatus();
            return;
        }
        ic.commitText(word, 1);
        if (addSpace) ic.commitText(" ", 1);
        refreshStatus();
    }

    private void settleGroup() {
        handler.removeCallbacks(settleRunnable);
        InputConnection ic = ic();
        String typed = engine.text();
        if (ic != null && typed.length() > 0) {
            ic.finishComposingText();
            if (typed.length() >= 2) learn(typed);
        }
        engine.clear();
        refreshStatus();
    }

    private void learn(String word) {
        if (word == null) return;
        String w = word.toLowerCase();
        if (w.length() < 2 || w.length() > 20) return;
        for (int i = 0; i < w.length(); i++) {
            if (!Character.isLetter(w.charAt(i))) return;
        }
        Integer c = index.userCounts().get(w);
        index.addUserWord(w, (c == null ? 0 : c) + 1);
        saveUserWords();
    }

    private void doEnter() {
        hidePanel();
        if (mode == Mode.PREDICT) acceptPrediction(false);
        settleGroup();
        InputConnection ic = ic();
        if (ic == null) return;
        EditorInfo ei = getCurrentInputEditorInfo();
        int action = ei == null ? EditorInfo.IME_ACTION_NONE
                : (ei.imeOptions & EditorInfo.IME_MASK_ACTION);
        boolean noEnterAction = ei != null
                && (ei.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0;
        if (action != EditorInfo.IME_ACTION_NONE
                && action != EditorInfo.IME_ACTION_UNSPECIFIED
                && !noEnterAction) {
            ic.performEditorAction(action);
        } else {
            ic.commitText("\n", 1);
        }
        refreshStatus();
    }

    /** Deletes one character. False when there was nothing to delete. */
    private boolean handleDelete() {
        InputConnection ic = ic();
        if (ic == null) return false;

        if (mode == Mode.PREDICT && predict.backspace()) {
            pushPredictComposing();
            refreshStatus();
            return true;
        }
        if (!engine.isEmpty()) {
            engine.deleteLast();
            if (engine.isEmpty()) {
                ic.finishComposingText();
            } else {
                ic.setComposingText(engine.text(), 1);
                handler.removeCallbacks(settleRunnable);
                handler.postDelayed(settleRunnable, TapEngine.MULTI_TAP_TIMEOUT_MS);
            }
            refreshStatus();
            return true;
        }

        CharSequence selected = ic.getSelectedText(0);
        if (selected != null && selected.length() > 0) {
            ic.commitText("", 1);
            refreshStatus();
            return true;
        }
        CharSequence before = ic.getTextBeforeCursor(1, 0);
        if (before != null && before.length() > 0) {
            ic.deleteSurroundingText(1, 0);
            refreshStatus();
            return true;
        }
        return false;
    }

    private void toggleShift() {
        if (mode == Mode.PREDICT) {
            flash("shift is for multi-tap");
            return;
        }
        settleGroup();
        engine.toggleShift();
        refreshStatus();
    }

    private void toggleCapsLock() {
        if (mode == Mode.PREDICT) {
            flash("caps is for multi-tap");
            return;
        }
        settleGroup();
        engine.toggleCapsLock();
        refreshStatus();
    }

    private void cycleMode() {
        settleGroup();
        acceptPrediction(false);
        if (mode == Mode.MULTI) {
            mode = Mode.PREDICT;
            engine.setNumberMode(false);
        } else if (mode == Mode.PREDICT) {
            mode = Mode.NUM;
            engine.setNumberMode(true);
        } else {
            mode = Mode.MULTI;
            engine.setNumberMode(false);
        }
        refreshStatus();
    }

    private void flash(String message) {
        flash = message;
        handler.removeCallbacks(clearFlashRunnable);
        handler.postDelayed(clearFlashRunnable, 1600);
        refreshStatus();
    }

    // --------------------------------------------------------------- clipboard

    private ClipboardManager clipboard() {
        return (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
    }

    private void rememberClipboard() {
        try {
            ClipboardManager cm = clipboard();
            if (cm == null || !cm.hasPrimaryClip()) return;
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return;
            CharSequence text = clip.getItemAt(0).coerceToText(this);
            if (text == null) return;
            String s = text.toString();
            if (s.length() == 0) return;
            clipHistory.remove(s);
            clipHistory.add(0, s);
            while (clipHistory.size() > 8) clipHistory.remove(clipHistory.size() - 1);
        } catch (Exception ignored) {
            // clipboard can be unavailable; not worth failing over
        }
    }

    private void doCopy(boolean cut) {
        InputConnection ic = ic();
        if (ic == null) return;
        CharSequence selected = ic.getSelectedText(0);
        if (selected == null || selected.length() == 0) {
            flash("select text first");
            return;
        }
        ClipboardManager cm = clipboard();
        if (cm == null) {
            flash("clipboard unavailable");
            return;
        }
        cm.setPrimaryClip(ClipData.newPlainText("qint9", selected));
        clipHistory.remove(selected.toString());
        clipHistory.add(0, selected.toString());
        if (cut) ic.commitText("", 1);
        flash(cut ? "cut" : "copied");
    }

    private void doPaste() {
        ClipboardManager cm = clipboard();
        if (cm == null || !cm.hasPrimaryClip()) {
            flash("clipboard empty");
            return;
        }
        ClipData clip = cm.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            flash("clipboard empty");
            return;
        }
        CharSequence text = clip.getItemAt(0).coerceToText(this);
        InputConnection ic = ic();
        if (text != null && ic != null) {
            ic.commitText(text, 1);
            rememberClipboard();
            flash("pasted");
        }
    }

    private void selectAll() {
        InputConnection ic = ic();
        if (ic == null) return;
        ic.performContextMenuAction(android.R.id.selectAll);
        flash("selected all");
    }

    private void hidePanel() {
        if (panelHost == null) return;
        panelHost.removeAllViews();
        panelHost.setVisibility(View.GONE);
    }

    private void showPanel(View content) {
        if (panelHost == null) return;
        panelHost.removeAllViews();
        panelHost.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ViewGroup.LayoutParams lp = panelHost.getLayoutParams();
        lp.height = dp(140);
        panelHost.setLayoutParams(lp);
        panelHost.setVisibility(View.VISIBLE);
    }

    private void showClipboard() {
        rememberClipboard();
        if (clipHistory.isEmpty()) {
            flash("clipboard empty");
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(6), dp(4), dp(6), dp(4));

        TextView title = new TextView(this);
        title.setText("Clipboard - tap to insert");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        title.setTextColor(0xFF9FB3C8);
        box.addView(title);

        for (int i = 0; i < clipHistory.size(); i++) {
            final String item = clipHistory.get(i);
            String one = item.replace('\n', ' ');
            TextView row = new TextView(this);
            row.setText(one.length() > 44 ? one.substring(0, 44) + "\u2026" : one);
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            row.setTextColor(0xFFF2F6FB);
            row.setPadding(dp(4), dp(7), dp(4), dp(7));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    InputConnection ic = ic();
                    if (ic != null) ic.commitText(item, 1);
                    hidePanel();
                }
            });
            box.addView(row);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        showPanel(scroll);
    }

    private void showEmoji() {
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(4), dp(2), dp(4), dp(2));

        LinearLayout row = null;
        for (int i = 0; i < EMOJI.length; i++) {
            if (i % 8 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                grid.addView(row);
            }
            final String emoji = EMOJI[i];
            TextView cell = new TextView(this);
            cell.setText(emoji);
            cell.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(dp(6), dp(2), dp(6), dp(2));
            cell.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    InputConnection ic = ic();
                    if (ic != null) ic.commitText(emoji, 1);
                    hidePanel();
                }
            });
            row.addView(cell);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.addView(grid);
        showPanel(scroll);
    }

    private void sendArrow(boolean right) {
        InputConnection ic = ic();
        if (ic == null) return;
        int code = right ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    // ------------------------------------------------------------------- views

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    public View onCreateInputView() {
        Context ctx = this;
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF101720);

        // 1. status strip
        LinearLayout strip = new LinearLayout(ctx);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setPadding(dp(8), 0, dp(8), 0);
        strip.setBackgroundColor(0xFF1B2735);

        statusMode = new TextView(ctx);
        statusMode.setTextColor(0xFFE8B64C);
        statusMode.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        statusMode.setSingleLine(true);

        statusGroup = new TextView(ctx);
        statusGroup.setTextColor(0xFFCFE0F5);
        statusGroup.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        statusGroup.setSingleLine(true);
        statusGroup.setGravity(Gravity.END);

        strip.addView(statusMode, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        strip.addView(statusGroup, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(strip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(22)));

        // 2. toolbar
        if (toolbarVisible) {
            root.addView(buildToolbar(ctx), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(34)));
        }

        // 3. trackpad strip
        if (trackpadVisible) {
            root.addView(buildTrackpad(ctx), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(30)));
        }

        // 4. inline panel for clipboard and emoji (no dialogs: a keyboard
        // service has no activity window token to hang a dialog on)
        panelHost = new LinearLayout(ctx);
        panelHost.setOrientation(LinearLayout.VERTICAL);
        panelHost.setBackgroundColor(0xFF0B1119);
        panelHost.setVisibility(View.GONE);
        root.addView(panelHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 5. on-screen pad
        if (padVisible) {
            root.addView(buildPad(ctx), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }

        refreshStatus();
        return root;
    }

    private View buildToolbar(Context ctx) {
        HorizontalScrollView hsv = new HorizontalScrollView(ctx);
        hsv.setBackgroundColor(0xFF1B2735);
        hsv.setHorizontalScrollBarEnabled(false);

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(2), dp(2), dp(2), dp(2));

        row.addView(tool(ctx, "\u25C0", new View.OnClickListener() {
            @Override public void onClick(View v) { sendArrow(false); }
        }));
        row.addView(tool(ctx, "\u25B6", new View.OnClickListener() {
            @Override public void onClick(View v) { sendArrow(true); }
        }));
        row.addView(tool(ctx, "Copy", new View.OnClickListener() {
            @Override public void onClick(View v) { doCopy(false); }
        }));
        row.addView(tool(ctx, "Cut", new View.OnClickListener() {
            @Override public void onClick(View v) { doCopy(true); }
        }));
        row.addView(tool(ctx, "Paste", new View.OnClickListener() {
            @Override public void onClick(View v) { doPaste(); }
        }));
        row.addView(tool(ctx, "All", new View.OnClickListener() {
            @Override public void onClick(View v) { selectAll(); }
        }));
        row.addView(tool(ctx, "Clip", new View.OnClickListener() {
            @Override public void onClick(View v) { showClipboard(); }
        }));
        row.addView(tool(ctx, "\u263A", new View.OnClickListener() {
            @Override public void onClick(View v) { showEmoji(); }
        }));
        row.addView(tool(ctx, "123", new View.OnClickListener() {
            @Override public void onClick(View v) { cycleMode(); }
        }));
        row.addView(tool(ctx, "Pad", new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = !getSharedPreferences(PREFS, MODE_PRIVATE)
                        .getBoolean(PREF_PAD, false);
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                        .putBoolean(PREF_PAD, on).apply();
            }
        }));
        row.addView(tool(ctx, "Hide", new View.OnClickListener() {
            @Override public void onClick(View v) { requestHideSelf(0); }
        }));

        hsv.addView(row);
        return hsv;
    }

    private Button tool(Context ctx, String label, View.OnClickListener l) {
        Button b = new Button(ctx);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        b.setPadding(dp(10), 0, dp(10), 0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinimumHeight(0);
        b.setBackgroundColor(0xFF26384F);
        b.setTextColor(0xFFF2F6FB);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
        lp.setMargins(dp(1), 0, dp(1), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private View buildTrackpad(Context ctx) {
        TextView pad = new TextView(ctx);
        pad.setText("\u25C0   drag here to move the cursor   \u25B6");
        pad.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        pad.setTextColor(0xFF9FB3C8);
        pad.setGravity(Gravity.CENTER);
        pad.setBackgroundColor(0xFF18222E);
        final float step = dp(6);
        pad.setOnTouchListener(new View.OnTouchListener() {
            private float lastX;
            private float startX;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        lastX = e.getX();
                        startX = e.getX();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getX() - lastX;
                        while (Math.abs(dx) >= step) {
                            boolean right = dx > 0;
                            sendArrow(right);
                            lastX += right ? step : -step;
                            dx = e.getX() - lastX;
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (Math.abs(e.getX() - startX) < step) {
                            // a tap does nothing; dragging is the point
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        return pad;
    }

    private View buildPad(Context ctx) {
        LinearLayout pad = new LinearLayout(ctx);
        pad.setOrientation(LinearLayout.VERTICAL);

        String[][] grid = {
                {"1\n.,?!", "2\nabc", "3\ndef", "DEL"},
                {"4\nghi", "5\njkl", "6\nmno", "SPACE"},
                {"7\npqrs", "8\ntuv", "9\nwxyz", "ENTER"},
                {"*\nshift", "0\nspace", "#\n" + modeLabel(), ""}
        };

        for (int r = 0; r < grid.length; r++) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < grid[r].length; c++) {
                String label = grid[r][c];
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                lp.setMargins(dp(2), dp(2), dp(2), dp(2));
                if (label.length() == 0) {
                    row.addView(new View(ctx), lp);
                    continue;
                }
                Button b = new Button(ctx);
                b.setText(label);
                b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
                b.setAllCaps(false);
                b.setPadding(0, 0, 0, 0);
                b.setBackgroundColor(0xFF26384F);
                b.setTextColor(0xFFF2F6FB);
                b.setOnClickListener(padListener(label));
                row.addView(b, lp);
            }
            pad.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        return pad;
    }

    private String modeLabel() {
        if (mode == Mode.PREDICT) return "T9";
        if (mode == Mode.NUM) return "abc";
        return "T9";
    }

    private View.OnClickListener padListener(final String label) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (label.equals("DEL")) {
                    handleDelete();
                } else if (label.equals("SPACE")) {
                    doAcceptOrSpace();
                } else if (label.equals("ENTER")) {
                    doEnter();
                } else if (label.startsWith("*")) {
                    toggleShift();
                } else if (label.startsWith("#")) {
                    cycleMode();
                } else {
                    tapDigit(label.charAt(0) - '0');
                }
            }
        };
    }

    private void refreshStatus() {
        if (statusMode == null) return;

        if (flash != null) {
            statusMode.setText(flash);
            statusGroup.setText("");
            return;
        }

        String modeText;
        if (mode == Mode.PREDICT) {
            modeText = dictReady ? "T9" : (dictError != null ? "T9 (no dictionary)" : "T9 loading\u2026");
            if (predict.isEmpty()) {
                modeText = modeText + " - type digits";
            } else {
                modeText = modeText + " " + predict.digits();
            }
        } else if (mode == Mode.NUM) {
            modeText = "123 numbers";
        } else if (engine.isCapsLock()) {
            modeText = "ABC multi-tap";
        } else if (engine.isShift()) {
            modeText = "Abc multi-tap";
        } else {
            modeText = "abc multi-tap";
        }
        statusMode.setText(modeText);

        if (mode == Mode.PREDICT) {
            List<String> cands = predict.candidates();
            if (cands.isEmpty()) {
                statusGroup.setText("");
            } else {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < cands.size(); i++) {
                    if (i > 0) sb.append(" \u00B7 ");
                    sb.append(i == predict.selectedIndex() ? "\u25B8" : "");
                    sb.append(cands.get(i));
                }
                statusGroup.setText(sb.toString());
            }
        } else {
            statusGroup.setText(engine.isEmpty() ? "" : "\u25B8 " + engine.text());
        }
    }
}
