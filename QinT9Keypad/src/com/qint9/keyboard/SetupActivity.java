package com.qint9.keyboard;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Setup and instructions screen. No AndroidX, so it builds with plain SDK tools. */
public class SetupActivity extends Activity {

    public static final String BUILD_STAMP = "2.0 (2026-12-08)";

    private TextView status;
    private EditText testBox;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(0xFFF7F9FC);
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("Qin T9 Keypad");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        title.setTextColor(0xFF14213D);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Types letters with the physical keypad of the Qin F25, multi-tap style, "
                + "plus an optional on-screen T9 pad.");
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        sub.setTextColor(0xFF44546A);
        root.addView(sub, marginTop(dp(4)));

        status = new TextView(this);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        root.addView(status, marginTop(dp(14)));

        Button enable = new Button(this);
        enable.setText("1. Enable Qin T9 Keypad in settings");
        enable.setAllCaps(false);
        enable.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
                } catch (Exception e) {
                    startActivity(new Intent(Settings.ACTION_SETTINGS));
                }
            }
        });
        root.addView(enable, marginTop(dp(10)));

        Button pick = new Button(this);
        pick.setText("2. Choose Qin T9 Keypad as the keyboard");
        pick.setAllCaps(false);
        pick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                InputMethodManager imm =
                        (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showInputMethodPicker();
            }
        });
        root.addView(pick, marginTop(dp(6)));

        CheckBox padBox = new CheckBox(this);
        padBox.setText("Show the on-screen T9 pad (fallback)");
        padBox.setChecked(prefs().getBoolean(QinT9Service.PREF_PAD, false));
        padBox.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean checked) {
                prefs().edit().putBoolean(QinT9Service.PREF_PAD, checked).apply();
            }
        });
        root.addView(padBox, marginTop(dp(14)));

        addToggle(root, "Show the toolbar row (cursor, copy/paste, clipboard, emoji)",
                QinT9Service.PREF_TOOLBAR, true);
        addToggle(root, "Show the trackpad strip (drag to move the cursor)",
                QinT9Service.PREF_TRACKPAD, true);

        TextView padNote = new TextView(this);
        padNote.setText("Leave the touch pad off to type only on the physical keypad. Turn it on "
                + "if the keypad ever stops reaching the keyboard: you then get a touch pad to "
                + "type on. The toolbar and trackpad can be switched off to give the text field "
                + "more room.");
        padNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        padNote.setTextColor(0xFF5A6B80);
        root.addView(padNote, marginTop(dp(2)));

        testBox = new EditText(this);
        testBox.setHint("Test here");
        testBox.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        testBox.setMinLines(2);
        testBox.setGravity(Gravity.TOP | Gravity.START);
        testBox.setBackgroundColor(Color.WHITE);
        testBox.setPadding(dp(10), dp(10), dp(10), dp(10));
        root.addView(testBox, marginTop(dp(14)));

        Button focus = new Button(this);
        focus.setText("Focus the test box");
        focus.setAllCaps(false);
        focus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                testBox.requestFocus();
                InputMethodManager imm =
                        (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(testBox, InputMethodManager.SHOW_IMPLICIT);
            }
        });
        root.addView(focus, marginTop(dp(6)));

        Button keyTest = new Button(this);
        keyTest.setText("Key test: see what the keypad sends");
        keyTest.setAllCaps(false);
        keyTest.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(SetupActivity.this, KeyTestActivity.class));
            }
        });
        root.addView(keyTest, marginTop(dp(10)));

        TextView keys = new TextView(this);
        keys.setText("Key map\n"
                + "2 abc · 3 def · 4 ghi · 5 jkl · 6 mno · 7 pqrs · 8 tuv · 9 wxyz\n"
                + "Modes, press # to cycle: abc multi-tap -> T9 predict -> 123 numbers\n"
                + "multi-tap: tap again quickly to cycle a, b, c, 2; for two letters from one key "
                + "in a row (ll, oo) pause about a second\n"
                + "T9: press each letter's key once, then pick the word\n"
                + "  D-pad left/right = previous/next word\n"
                + "  space or D-pad centre = accept the word\n"
                + "0 = space · 1 = . , ? ! ' \" - ( ) @ / : ; (tap again to move on)\n"
                + "* = shift, hold * = caps lock (multi-tap mode)\n"
                + "hold # = Enter\n"
                + "delete: DEL key, back/clear key, or hold back to hide the keyboard\n"
                + "D-pad left/right moves the cursor when T9 has no word to pick");
        keys.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        keys.setTextColor(0xFF44546A);
        root.addView(keys, marginTop(dp(16)));

        TextView stamp = new TextView(this);
        stamp.setText("Build " + BUILD_STAMP);
        stamp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        stamp.setTextColor(0xFF8A99AC);
        root.addView(stamp, marginTop(dp(18)));

        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private void refreshStatus() {
        boolean enabled = false;
        boolean selected = false;
        String enabledName = "";
        InputMethodManager imm =
                (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            for (InputMethodInfo info : imm.getEnabledInputMethodList()) {
                if (getPackageName().equals(info.getPackageName())) {
                    enabled = true;
                    enabledName = info.loadLabel(getPackageManager()).toString();
                }
            }
        }
        String current = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.DEFAULT_INPUT_METHOD);
        selected = current != null && current.startsWith(getPackageName());

        if (selected) {
            status.setText("Active: " + (enabledName.isEmpty() ? "Qin T9 Keypad" : enabledName)
                    + " is your current keyboard. Tap the test box below and type on the keypad.");
            status.setTextColor(0xFF1B7A3D);
        } else if (enabled) {
            status.setText("Enabled, but not selected yet. Do step 2 to switch to it.");
            status.setTextColor(0xFFB4761A);
        } else {
            status.setText("Not enabled yet. Do step 1, then step 2.");
            status.setTextColor(0xFFA8322D);
        }
    }

    private void addToggle(LinearLayout root, String label, final String key, boolean def) {
        CheckBox box = new CheckBox(this);
        box.setText(label);
        box.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        box.setChecked(prefs().getBoolean(key, def));
        box.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean checked) {
                prefs().edit().putBoolean(key, checked).apply();
            }
        });
        root.addView(box, marginTop(dp(4)));
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(QinT9Service.PREFS, MODE_PRIVATE);
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private LinearLayout.LayoutParams marginTop(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = top;
        return lp;
    }
}
