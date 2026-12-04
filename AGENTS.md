# TenSeven Keyboard — instructions for coding agents

Read this, `CONTRIBUTING.md`, `.editorconfig`, `config/detekt*.yml` and the workflows under `.github/workflows/`
before every task. CI is authoritative; if a rule here conflicts with a check, report it instead of weakening either.

1. Check `git status` first and preserve existing work. Do not reset, stash, rebase or force-push without approval.
2. New or changed Kotlin must pass `-Ptenseven.strictQuality=true` (detekt, ktlint, Lint) with no new baseline entries.
3. Put behaviour in pure, unit-tested Kotlin; keep `InputMethodService` code thin.
4. Never add INTERNET, accessibility, or other permissions without explicit approval and a SECURITY.md update.
5. Never touch signing keys or publish a release; `tools/build-release.sh` is run by the maintainer.
6. Terminal contract: the `privateImeOptions` string in `FieldPolicy.TERMINAL_OPTION` is public API used by
   TenSeven Terminal. Change it only with a matching change there.
7. Say what was verified on a device and what was not.
