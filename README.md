# TenSeven Keyboard

A small input method for phones with a physical keyboard (built for the Unihertz Titan 2). It types straight from the
hardware keys and draws nothing on screen except a thin word bar. It has no internet permission.

## How it works

- **Type with the physical keys.** No on-screen QWERTY.
- **SYM** opens the symbol sheet (tap). Hold **SYM** and press a key to type that symbol without the sheet showing.
  In the sheet, **Space** switches to emoji, where typing letters searches.
- **Stealth.** In password, private/incognito fields the word bar is hidden and nothing is learned.
- **Email addresses, web addresses, search boxes** are typed exactly as pressed: no shortcuts, no double-space full
  stop, no learning. (The first prototype broke mail compose To: fields because it rewrote them.)
- **Settings is a wizard** (Enable, Choose, Typing, Shortcuts, Privacy and test).

## Status

Unit tests and the debug build pass (`./gradlew :app:testDebugUnitTest :app:assembleDebug`). **Not yet tested on a
device.** Before calling it done, check on a Titan 2: Gmail and Yahoo Mail compose (To, Subject, body), a password
field, Chrome incognito, Termux, and the SYM / SYM+key / emoji flows.

## Not in this version

The capacitive touchpad gestures (flick to pick a word, swipe to delete) were dropped. The adb-started daemon the
prototype used could not talk to the keyboard under Android's SELinux rules. See the project thread for the options.
A later "Scroll Assistant" (accessibility service) is a separate feature.

## Known to verify

- Alt layer: the prototype maps Alt+U to `_` and Alt+I to `-`; the Sable keyboard's owner-confirmed legends say the
  opposite. Check against the printed keys.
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
