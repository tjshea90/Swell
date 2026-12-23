# Building, testing, releasing

- **Build** (`.github/workflows/build.yml`): every push runs the unit tests, lint and the release build.
- **Lab** (`.github/workflows/lab.yml`): an Android 10 emulator set up like the tablet plays sounds; the runner records what comes
  out and `lab/run.py` measures it. Start it under Actions, or by a commit on a `claude/...` branch that changes `lab/PARTS`
  (a comma list of parts). Results, pictures and recordings land on a branch `lab-results-<run number>`.
  The emulator's processor is far faster than the tablet's: levels and proportions carry over, milliseconds do not.
- **Signing**: updates only install over each other when they carry the same key. The key is not in this repository. The release
  workflow signs when the repository has the secrets `SWELL_KEYSTORE_BASE64` and `SWELL_KEYSTORE_PASSWORD`. Without them it leaves the
  APK unsigned, and whoever holds the key signs it with `apksigner`. The certificate's SHA-256 is in `docs/CERTIFICATE.txt`; the
  release checks against it, so a wrong key cannot slip through.
- **Version**: raise `versionCode` and `versionName` in `app/build.gradle`.
