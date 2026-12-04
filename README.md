# TenSeven Keyboard

[![Android](https://github.com/aimindseye/tenseven-keyboard/actions/workflows/android.yml/badge.svg)](https://github.com/aimindseye/tenseven-keyboard/actions/workflows/android.yml)
[![Checks](https://github.com/aimindseye/tenseven-keyboard/actions/workflows/checks.yml/badge.svg)](https://github.com/aimindseye/tenseven-keyboard/actions/workflows/checks.yml)
[![CodeQL](https://github.com/aimindseye/tenseven-keyboard/actions/workflows/codeql.yml/badge.svg)](https://github.com/aimindseye/tenseven-keyboard/actions/workflows/codeql.yml)
[![Security](https://github.com/aimindseye/tenseven-keyboard/actions/workflows/security.yml/badge.svg)](https://github.com/aimindseye/tenseven-keyboard/actions/workflows/security.yml)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=aimindseye_tenseven-keyboard&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=aimindseye_tenseven-keyboard)
[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
[![Platform: Android 14+](https://img.shields.io/badge/Platform-Android_14+-167C80.svg)](#status)
[![Offline: no internet permission](https://img.shields.io/badge/Offline-no_internet_permission-555.svg)](SECURITY.md)

A small input method for phones with a physical keyboard (built for the Unihertz Titan 2). It types straight from the
hardware keys and draws nothing on screen except a thin word bar. It has no internet permission.

## Install

Each version is a signed APK on the [releases page](https://github.com/aimindseye/tenseven-keyboard/releases). To get
every update without checking, install it with [Obtainium](https://github.com/ImranR98/Obtainium), which takes apps
straight from GitHub releases:

1. Install [Obtainium](https://github.com/ImranR98/Obtainium/releases).
2. In Obtainium, tap **Add App**, paste `https://github.com/aimindseye/tenseven-keyboard` as the source and tap
   **Add**.
3. Tap **Install**. Obtainium checks for new releases and offers each update.

Then open TenSeven Keyboard and follow the setup wizard to turn it on. Every release is signed with the same key, so
updates install over the top and keep your learned words.

## How it works

- **Type with the physical keys.** No on-screen QWERTY.
- **SYM** opens the symbol sheet (tap). Hold **SYM** and press a key to type that symbol without the sheet showing.
  In the sheet, **Space** switches to emoji, where typing letters searches.
- **Stealth.** In password, private/incognito fields the word bar is hidden and nothing is learned.
- **Email addresses, web addresses, search boxes** are typed exactly as pressed: no shortcuts, no double-space full
  stop, no learning. (The first prototype broke mail compose To: fields because it rewrote them.)
- **Settings is a wizard** (Enable, Choose, Typing, Shortcuts, Privacy and test).

## Words and emoji

- **Word bar.** Suggestions come from a 50,000-word English list (from AOSP's keyboard, Apache 2.0) plus the words
  you type. Apostrophes are optional: `dont` offers `don't`, `im` offers `I'm`. Typos still find the word: a
  neighbouring Titan 2 key, a missing, extra or swapped letter.
- **Spanish, French and German.** Pick word bar languages in the wizard's Typing step (30,000 words each, also from
  AOSP). There is no language switch: every chosen language suggests at once. Accents are optional, so `senor` offers
  `señor`, `fur` offers `für` and `ecole` offers `école`.
- **British spelling.** Turn it on under the languages in Typing and English uses AOSP's UK list, with `colour`,
  `organise` and `travelled` ranked above the US spellings.
- **Small fixes.** A lone `i` (and `i'm`, `i'll`, `i've`, `i'd`) becomes `I` when you type a space or punctuation, and
  the space after a picked word is removed when you type `.` `,` `!` or `?` (not `!` or `?` with French on, where
  the space is correct). Backspace right after the space puts the small `i` back. *Fix small slips* in Typing turns
  both off. Never in password, email, web address or terminal fields.
- **Word pairs.** The keyboard learns which word you usually type after another ("thank" then "you") and puts it first.
  It shows no bar between words for this. Learned words and pairs stay on the phone, are capped, and are erased by
  *Forget learned words*.
- **Emoji search** uses Unicode's search words, so `lol`, `love` and `lit` work. Emoji the phone's font can't draw are
  hidden. The quick row shows the emoji you use most.
- **Skin tone** for hands and people is set in the wizard's Typing step.
- **`:fire`.** Type a colon after a space, then a word, and the word bar offers matching emoji. Turn it off in Typing.

The lists are rebuilt from pinned sources with `tools/build-word-list.py` and `tools/build-emoji-list.py`.

## Status

Unit tests, Android Lint, detekt and ktlint pass in CI (see [Quality and CI](#quality-and-ci)). **Not yet tested on a
device.** Before calling it done, check on a Titan 2: Gmail and Yahoo Mail compose (To, Subject, body), a password
field, Chrome incognito, Termux, and the SYM / SYM+key / emoji flows.

## Terminal apps

A terminal app can ask for terminal behaviour by setting `EditorInfo.privateImeOptions` to a string containing
`io.github.aimindseye.tenseven.keyboard.terminal=1`. TenSeven Keyboard then types keys exactly as pressed (no word bar, learning,
shortcuts, capitals or full stops), passes Ctrl, Esc and Tab through, can auto-close brackets and quotes, and keeps no
keyboard window on screen. Without that option a terminal that reports a "visible password" input type is treated as a
password field. The SYM sheet still opens.

[TenSeven Terminal](https://github.com/aimindseye/tenseven-terminal) follows this contract. A terminal should use a
`TYPE_CLASS_TEXT | VISIBLE_PASSWORD | NO_SUGGESTIONS` field (never `TYPE_NULL`, which makes the keyboard step aside),
write committed text to the shell, turn `deleteSurroundingText` into DEL, and map the key events the keyboard passes
through: Ctrl combinations, Enter, Backspace, arrows, Tab (SYM+Space) and Esc (SYM+Backspace).

## Touchpad gestures (experimental, off by default)

The Titan keyboard's touch surface is a separate input device. Android delivers it to a keyboard that has a window on
screen, as `SOURCE_TOUCHPAD` generic-motion events, so no root, adb or accessibility service is needed. With
**Settings, Typing, Touchpad gestures** on:

- quick swipe up picks the word suggestion above that third of the surface (left, centre or right)
- quick swipe left deletes the previous word
- touches right after a key press are ignored (thumbs graze the surface while typing)

Turning it on keeps an invisible keyboard window on screen. Without it, the keyboard window exists only for the SYM
sheet and the word bar, and not at all in password or private fields. The last step of the wizard shows the last
touch sample the phone delivers, so you can see whether the surface reaches the app.

## Known to verify

- Alt layer now follows the device's own key map (`TitanKey-A71.kcm`) and the printed legends (Alt+U `-`, Alt+I `_`,
  Alt+A `@`, Alt+G `*`, Alt+H `#`, Alt+J `+`, Alt+O `/`, Alt+P `:`, Alt+B `.`, Alt+M `?`). Check a few against the keys.
- Whether the bottom bar is gone in stealth, and whether the touch surface reaches the keyboard window on the Titan 2,
  are unconfirmed until run on a device.
- `minSdk` is 34. A stock Titan 2 may run an older Android; lower it if so.

## Release (GitHub install, signed)

Same script usage as `tenseven-launcher`. Use the same release keystore (`~/tenseven-release-2.jks`, alias
`tenseven`) and never commit it.

```bash
bash tools/build-release.sh KEYSTORE ALIAS VERSION [VERSION_CODE]
# example: bash tools/build-release.sh ~/tenseven-release-2.jks tenseven 0.2.1
```

It asks for the keystore password (or reads `TENSEVEN_KEYSTORE_PASSWORD`), runs the tests and lint, builds the
signed release, checks the signature, package name, version and that it is not debuggable, then writes
`TenSeven-Keyboard-VERSION.apk`, `SHA256SUMS` and `SOURCE_COMMIT.txt` to
`~/Downloads/tenseven-keyboard-release/VERSION` (override with `TENSEVEN_RELEASE_DIR`) and prints the
`gh release create` command. VERSION_CODE defaults to MAJOR*10000 + MINOR*100 + PATCH. The repository must have no
uncommitted tracked changes.

You can also use a git-ignored `keystore.properties` or the `TENSEVEN_KEYSTORE*` environment variables.
Use the same key for every release: Android refuses to update an app signed with a different one.

## Quality and CI

| Workflow | What it checks |
| --- | --- |
| Android | Unit tests, debug and release builds, Android Lint, detekt, ktlint, Kover coverage, and that the release APK is not debuggable and has no INTERNET permission |
| Checks | `tests/run.sh`: shellcheck, XML, no tracked keys or `local.properties`, no INTERNET permission |
| CodeQL | GitHub code scanning for Kotlin (security-and-quality queries), weekly and on code changes |
| Security | Gitleaks over the whole history and a MobSF source scan, weekly and on every change |
| SonarCloud | Quality gate with Kover coverage and Lint, once `SONAR_TOKEN` is set |

Dependabot opens weekly updates for Gradle and GitHub Actions. Every action is pinned to a commit.
detekt uses SableOS's configuration unchanged; findings from the prototype are in `config/detekt-baseline.xml` and
new code may not add to it. Run the same gates locally:

```sh
bash tests/run.sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:detekt :app:ktlintCheck -Ptenseven.strictQuality=true
```

See [CONTRIBUTING.md](CONTRIBUTING.md) and [SECURITY.md](SECURITY.md). Licensed under the [Apache License 2.0](LICENSE).
