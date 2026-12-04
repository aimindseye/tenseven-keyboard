# Security

Please report a vulnerability privately through GitHub: **Security > Report a vulnerability** on
https://github.com/aimindseye/tenseven-keyboard (private vulnerability reporting must be switched on under
Settings > Code security). Do not open a public issue for it.

TenSeven Keyboard is an input method, so it sees everything you type. Its design limits what it can do with that:

- **No network.** The app requests no INTERNET permission (checked in CI on the release APK), so it cannot send
  anything anywhere.
- **Password and private fields.** In password fields, and in fields that ask for no personalised learning (for
  example incognito tabs), nothing is shown, predicted or learned. Email, web address and search fields are typed
  verbatim.
- **Learned words** stay in the app's private storage, are capped, and can be cleared in Settings. Cloud backup and
  device-to-device transfer are both off.
- **No accessibility service, no root, no adb daemon.**

In scope: anything that could leak typed text or learned words, intents or components other apps can reach, the
privateImeOptions terminal contract, and the build, signing and CI configuration. Out of scope: bugs in Android or
in other apps.
