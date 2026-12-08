package com.qint9.keyboard;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Diagnostic screen: lists every key event the window receives, newest first.
 * Used to find out whether the Qin F25 keypad reaches Android as normal key
 * codes at all. Nothing is typed into a field and nothing leaves the phone.
 */
public class KeyTestActivity extends Activity {

    private static final int MAX_LINES = 40;

    private TextView log;
    private final StringBuilder lines = new StringBuilder();
    private int count = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(12));
        root.setBackgroundColor(0xFF0F1620);

        TextView title = new TextView(this);
        title.setText("Key test");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText("Press keys on the physical keypad. Every press is listed below, newest "
                + "first, as the key code Android receives. Nothing is typed and nothing "
                + "leaves the phone.");
        hint.setTextColor(0xFF9FB3C8);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        root.addView(hint);

        log = new TextView(this);
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        log.setTextColor(0xFFE8B64C);
        log.setText("waiting for a key...");
        ScrollView scroll = new ScrollView(this);
        scroll.addView(log);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);

        Button clear = new Button(this);
        clear.setText("Clear");
        clear.setAllCaps(false);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                lines.setLength(0);
                count = 0;
                log.setText("waiting for a key...");
            }
        });
        buttons.addView(clear, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button close = new Button(this);
        close.setText("Close");
        close.setAllCaps(false);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        buttons.addView(close, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        root.addView(buttons);
        setContentView(root);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        append(event);
        // Let everything through: BACK still closes, D-pad still moves focus.
        return super.dispatchKeyEvent(event);
    }

    private void append(KeyEvent e) {
        if (log == null) return;
        String action = e.getAction() == KeyEvent.ACTION_DOWN ? "down" : "up  ";
        int uc = e.getUnicodeChar();
        String uni = uc > 0 ? "  unicode=" + uc + " '" + (char) uc + "'" : "";
        String line = action + "  " + KeyEvent.keyCodeToString(e.getKeyCode())
                + " (" + e.getKeyCode() + ")  scan=" + e.getScanCode()
                + "  repeat=" + e.getRepeatCount() + uni;
        count++;
        lines.insert(0, line + "\n");
        int cut = indexOfNth(lines, '\n', MAX_LINES);
        if (cut > 0) lines.setLength(cut);
        log.setText("#" + count + " events\n" + lines);
    }

    private static int indexOfNth(CharSequence s, char c, int n) {
        int seen = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == c && ++seen == n) return i;
        }
        return -1;
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
