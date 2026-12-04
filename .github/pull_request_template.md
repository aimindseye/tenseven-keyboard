## What and why

## Checklist

- [ ] `bash tests/run.sh` passes
- [ ] `./gradlew :app:testDebugUnitTest :app:lintDebug :app:detekt :app:ktlintCheck -Ptenseven.strictQuality=true` passes
- [ ] No new entries in `config/detekt-baseline.xml`
- [ ] Still no INTERNET permission; nothing typed leaves the phone
- [ ] Anything copied from another project keeps its licence and a line in `THIRD_PARTY_NOTICES.md`
- [ ] No keys, keystores, device identifiers or personal data
- [ ] README updated if behaviour, permissions or the build changed
- [ ] Device check on a Titan 2 noted (or "not device-tested")
