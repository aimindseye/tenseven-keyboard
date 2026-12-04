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

## Terminal apps

A terminal app can ask for terminal behaviour by setting `EditorInfo.privateImeOptions` to a string containing
`io.github.aimindseye.tenseven.keyboard.terminal=1`. TitanKey then types keys exactly as pressed (no word bar, learning,
shortcuts, capitals or full stops), passes Ctrl, Esc and Tab through, can auto-close brackets and quotes, and keeps no
keyboard window on screen. Without that option a terminal that reports a "visible password" input type is treated as a
password field. The SYM sheet still opens.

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
