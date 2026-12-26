# Building, testing, releasing

- **Build** (`.github/workflows/build.yml`): every push runs the unit tests, lint and the release build.
- **Lab** (`.github/workflows/lab.yml`): an Android 10 emulator set up like the tablet plays sounds; the runner records what comes
  out and `lab/run.py` measures it. Start it under Actions, or by a commit on a `claude/...` branch that changes `lab/PARTS`
  (a comma list of parts). Results, pictures and recordings land on a branch `lab-results-<run number>`.
  The emulator's processor is far faster than the tablet's: levels and proportions carry over, milliseconds do not.
- **Signing**: updates only install over each other when they carry the same key. Swell's key is in this repository
  (`signing/swell.p12`), by its owner's choice, so any checkout builds an APK that installs over the released one. It signs Swell and
  nothing else. The other side of that: anyone can sign an APK that Android takes for a Swell update. Only install Swell from this
  repository's releases. Never replace the key: installed copies would refuse every later update. Its certificate's SHA-256 is in
  `docs/CERTIFICATE.txt`, and the release workflow checks against it.
- **Release check first, every time (the owner, 2026-12-26; rule 3 of "Standing rules for all work" in `CLAUDE.md`):** before a new version goes to `main`, compare with the last released version. Nothing that worked may be broken, slower or gone, and no more battery, CPU or RAM than needed (look for battery leaks and races). Write what was tested, and what was not, into the handoff.
- **Release** (`.github/workflows/release.yml`): raise `versionCode` and `versionName` in `app/build.gradle`, write
  `docs/release-notes.md` anew, and bring both to `main`. Every push to `main` whose version has no release yet is tested, built, checked and
  published as `v<versionName>` with `Swell-<versionName>.apk`. A version that is already out is left alone.
