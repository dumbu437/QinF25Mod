# Qin T9 Keypad

An Android input method (IME) that lets the **Qin / Duoqin F25 physical keypad type letters**,
multi-tap style, like an old feature phone. English only. Also works on any Android 8+ phone
with a numeric keypad.

The F25 keypad only sends digits to Android, so without an IME like this, text fields receive
numbers and nothing else.

## Install on the phone

1. Copy `QinT9Keypad.apk` to the phone (USB, Bluetooth, or a download link).
2. Tap it in the Files app. If Android asks, allow "install unknown apps" for the Files app.
3. Open **Qin T9 Keypad** from the app drawer.
4. Tap **1. Enable Qin T9 Keypad in settings** and switch it on.
5. Tap **2. Choose Qin T9 Keypad as the keyboard** and pick it from the list.
6. Tap the test box in the app and type on the physical keypad.

The app screen shows "Active" in green when the keyboard is selected.

## Does the physical keypad reach the keyboard?

An app can only turn keypad presses into letters if Android passes those presses to the
keyboard app. That depends on the phone's firmware, not on this app.

1. Open the app and tap **Key test: see what the keypad sends**.
2. Press a few keys: 2, 5, then the D-pad centre and the call key.
3. Read the list.

| What you see | What it means |
| --- | --- |
| `down KEYCODE_2 (9) scan=... unicode=50 '2'` | Good. The keypad sends normal key codes, so the keyboard can turn them into letters. |
| `down KEYCODE_DPAD_DOWN` only, or `KEYCODE_UNKNOWN (0)` | The keypad sends navigation or unknown codes, so letters cannot be built from it. Use the on-screen pad. |
| Nothing at all | The firmware does not pass keypad presses to apps. Use the on-screen pad. |

The second check is the real one: enable the keyboard, tap the test box in the app and press 2
three times quickly. If `c` appears in the box, physical typing works.

## Modes - press # to cycle

| Mode | What it does |
| --- | --- |
| `abc multi-tap` | one key per letter, tapping again cycles `a, b, c, 2` |
| `T9 predict` | one key per letter, the keyboard guesses the word |
| `123 numbers` | every key types its digit (OTP, phone numbers) |

Fields that Android marks as numeric (phone number, OTP, amount) start in `123 numbers`.

## Key map

| Key | Action |
| --- | --- |
| 2 abc / 3 def / 4 ghi / 5 jkl / 6 mno / 7 pqrs / 8 tuv / 9 wxyz | multi-tap: tap again quickly to cycle `a, b, c, 2` · T9: press once per letter |
| 0 | space; in T9 it accepts the word first |
| 1 | `. , ? ! ' " - ( ) @ / : ;` - tap again to move on |
| * | shift for the next letter · hold for caps lock (multi-tap) |
| # | cycle mode: multi-tap -> T9 -> numbers · hold for Enter |
| delete | DEL key, back/clear key, or the `DEL` button; holding repeats |
| D-pad centre | space, or accept the word in T9 |
| D-pad left/right | T9: previous/next word · otherwise moves the cursor |
| hold back | hides the keyboard (escape hatch if you want it out of the way) |

Two letters from the same key in a row (`ll`, `oo`, `ss`) need a pause of about a second in
multi-tap mode. In T9 mode you never need to pause: one press per letter.

## T9 prediction

Type the digits of a word - `43556` for "hello" - and the strip shows the candidates, the
selected one marked `▸`. D-pad left/right picks a different word, space or D-pad centre accepts
it and adds a space. Words you type in multi-tap mode are learned and appear first next time;
they are kept on the phone only, in the app's own preferences.

The dictionary is 20,000 common English words, shipped inside the APK (`assets/en_words.txt`).
No network access is used or requested.

## Toolbar and trackpad

The row above the keyboard (switch it off in the app if you want the space back):

| Button | Action |
| --- | --- |
| ◀ ▶ | move the cursor one character |
| Copy / Cut / Paste | normal clipboard actions on the selection |
| All | select everything |
| Clip | clipboard history, tap an entry to insert it |
| ☺ | emoji panel, tap to insert |
| 123 | cycle input mode |
| Pad | toggle the on-screen T9 pad |
| Hide | hide the keyboard |

The strip below the toolbar is a trackpad: drag left or right on it to move the cursor through
the text, which is much quicker than arrow presses for long words.

## If the keypad still types only numbers

Some F25 units and firmware builds do not pass keypad presses to the keyboard app. Open the app
and tick **Show the on-screen T9 pad**: a touch T9 pad then appears above the screen bottom, with
the same multi-tap behaviour, plus DEL / SPACE / ENTER. Leave it unticked to type only on the
physical keypad.

## Build from source

### Plain SDK build (this is how the shipped APK was made)

Needs JDK 17, Android SDK build-tools 34.0.0 and platform 34.

```bash
export ANDROID_HOME=/path/to/android-sdk
./build.sh          # writes QinT9Keypad.apk
./test.sh           # multi-tap engine checks on a plain JVM
```

`build.sh` compiles resources with `aapt2`, compiles Java against `android.jar`, dexes with `d8`,
aligns with `zipalign` and signs with `apksigner` using a generated `debug.keystore`.
No Gradle, no AndroidX, no network.

### Android Studio

Open the folder as a project (AGP 8.5.2, `namespace` set in `build.gradle.kts`, Gradle manifest in
`src/main/AndroidManifest.xml`). The Gradle path was not run while building this APK; `build.sh`
is the verified one.

## Layout

```
AndroidManifest.xml              manifest for build.sh (keeps the package attribute)
src/main/AndroidManifest.xml     same manifest for Gradle (no package attribute)
src/com/qint9/keyboard/QinT9Service.java    the IME: key routing, composing text, views
src/com/qint9/keyboard/TapEngine.java       multi-tap engine, no Android imports
src/com/qint9/keyboard/WordIndex.java       T9 word index, no Android imports
src/com/qint9/keyboard/PredictEngine.java   T9 candidate state, no Android imports
src/com/qint9/keyboard/SetupActivity.java   setup screen, status, toggles
src/com/qint9/keyboard/KeyTestActivity.java key event diagnostic screen
assets/en_words.txt              20,000 word dictionary, frequency order
test/TapEngineTest.java          multi-tap checks
test/PredictEngineTest.java      dictionary and prediction checks
res/                             icon, strings, input-method subtype
```

## Limits

- English letters only, no dictionary or word prediction.
- Version 2.0 adds T9 prediction, the toolbar, trackpad, clipboard history, emoji and the
  delete-key fix. Version 1.1 added the key test screen.
- Multi-tap, not predictive T9: one key press per letter.
- Digits and `*`/`#` are consumed by the keyboard while a text field has focus; the dialer is
  unaffected because no text field is focused there.
