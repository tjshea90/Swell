# Handoff

**State (2026-12-23):** version 1.0 is written, builds on Actions, and is being measured on the emulator. Not released yet.

- **Done:** sound engine (`Scale`, `GainEffect`, `Volume`, `SwellService`, `RestartReceiver`), screen (`KnobView`, `KeyView`,
  `MainActivity`, `Look`, `Words`), icons (`tools/make_icon.py`), unit tests, an independent review with its six findings fixed,
  the Build workflow, the emulator lab with sound recorded from the emulator's output.
- **In progress:** lab parts `sound`, `sources`, `turn` (run 4 is the first that can hear anything: the emulator needs a window,
  under Xvfb, because its headless build has no PulseAudio). Then `off`, `keep`, `cost`, `restart`.
- **Next, exactly:** read the newest `lab-results-<n>` branch (`results.txt` first), fix what fails, put three screenshots
  (`docs/quiet.png`, `normal.png`, `boost.png`) and `docs/MEASURED.md` in place (the README already links them), then the release.
- **Waiting on Tj:** where the signing key is kept (in this repository, or as repository secrets). `docs/BUILD.md` describes the
  secrets way. The key exists outside the repository; its certificate is `docs/CERTIFICATE.txt`. Do not make a second key.
- **After the answer:** write `.github/workflows/release.yml` (build, sign, check the certificate, publish the APK as release
  `v1.0`), merge `claude/build-v1` into `main`.
- **How to resume:** read `CLAUDE.md`, then `git log` on `claude/build-v1` (the work branch), then the newest runs under Actions.
  Start a lab run by changing `lab/PARTS` (first line: the parts) on a `claude/...` branch.
