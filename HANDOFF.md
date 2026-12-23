# Handoff

**State (2026-12-23):** version 1.0 is released (`v1.0`), tested in the emulator lab and signed with its own key. `main` is what is released;
pushing a new version to `main` releases it (`docs/BUILD.md`).

- **Done:** the app, its unit tests, an independent review with its findings fixed, the Build, Lab and Release workflows, the measurements
  (`docs/MEASURED.md`), pictures, release notes.
- **Not proven:** anything on the real tablet. Ask the owner how it goes there: how loud the speaker gets at 250 %, whether the quiet
  part reaches low enough, whether the knob turns smoothly, whether every app follows.
- **In progress:** nothing.
- **Next, exactly:** wait for what the owner finds on the tablet. Do not add anything unasked (`CLAUDE.md`).
- **Files:** the sound part is `GainEffect`, `Volume`, `Scale`, `SwellService`, `RestartReceiver`; the screen is `MainActivity`, `KnobView`,
  `KeyView`, `Look`, `Words`; all in `app/src/main/java/com/tj/swell/`. The icon comes from `tools/make_icon.py`. The lab is in `lab/`.
- **How to resume:** read `CLAUDE.md`, then `git log`, then `docs/SOUND.md` before touching the sound part. Work on a `claude/...`
  branch: every push builds, and a commit that changes `lab/PARTS` (first line: the parts, a space starts another emulator) runs the lab
  and puts its results on branches `lab-results-<run>-<parts>`. Delete those when they have been read.
