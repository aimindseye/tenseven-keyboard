# Contributing

TenSeven Keyboard is small on purpose: a physical-keyboard input method for the Unihertz Titan 2 with few settings.
The most useful contributions are fixes found on a real device and tests for the field rules.

## Workflow

1. Branch from `main`; one change per pull request.
2. Before you push:
   - `bash tests/run.sh`
   - `./gradlew :app:testDebugUnitTest :app:lintDebug :app:detekt :app:ktlintCheck -Ptenseven.strictQuality=true`
3. The CI workflows run on the pull request (Android, Checks, CodeQL, Security, SonarCloud). Docs-only changes
   skip the build.
4. Keep decisions in pure Kotlin with a unit test (`FieldPolicy`, `PredictionEngine`, `TouchpadGestureRecognizer`,
   `SetupWizard`, `WordEdit`), and Android calls in the service and activity.

## Code style

- `.editorconfig` is authoritative: UTF-8, LF, 4-space Kotlin, `ktlint_official`. Composables are PascalCase.
- detekt uses SableOS's `config/detekt.yml` unchanged (provenance in `config/DETEKT_PROVENANCE.env`) plus
  `config/detekt-tenseven.yml`. Findings from before the gates are in `config/detekt-baseline.xml`. Never add to the
  baseline; remove entries as code is split up.
- Explicit imports, named constants instead of magic numbers, no blanket `@Suppress`.
- Format only the files you changed (`./gradlew :app:ktlintFormat` touches everything).

## Rules that do not bend

- No INTERNET permission, no analytics, no accessibility service.
- Password, incognito, email, URL and search fields are never rewritten or learned from.
- No keys, keystores, device identifiers or personal data in the repository. Releases are signed locally with
  `tools/build-release.sh`.
- Code from another project comes in only with a compatible licence and a line in `THIRD_PARTY_NOTICES.md`.
  TapFeet (LGPL-2.1) is a reference for techniques only; do not copy its code.
