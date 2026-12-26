# Handoff

**State (2026-12-26):** version 1.1 is released (`v1.1`), tested in the emulator lab and signed with the same key as 1.0. New in 1.1: swiping
Swell away from the recent apps closes it and ends its process, as the owner asked on 25 December (`docs/SOUND.md`, "Swiped away").
`main` is what is released; pushing a new version to `main` releases it (`docs/BUILD.md`).

- **Done:** the app, its unit tests, an independent review with its findings fixed, the Build, Lab and Release workflows, the measurements
  (`docs/MEASURED.md`), pictures, release notes.
- **Not proven:** anything on the real tablet. Ask the owner how it goes there: how loud the speaker gets at 250 %, whether the quiet
  part reaches low enough, whether the knob turns smoothly, whether every app follows, and whether a swipe closes Swell in the tablet's own list
  of recent apps (MediaTek may have changed it).
- **In progress:** nothing.
- **Next, exactly:** wait for what the owner finds on the tablet. Do not add anything unasked (`CLAUDE.md`).
- **Files:** the sound part is `GainEffect`, `Volume`, `Scale`, `SwellService`, `RestartReceiver`, and `Card` for the swipe; the screen is
  `MainActivity`, `KnobView`, `KeyView`, `Look`, `Words`; all in `app/src/main/java/com/tj/swell/`. The icon comes from `tools/make_icon.py`. The lab is in `lab/`.
- **How to resume:** read `CLAUDE.md`, then `git log`, then `docs/SOUND.md` before touching the sound part. Work on a `claude/...`
  branch: every push builds, and a commit that changes `lab/PARTS` (first line: the parts, a space starts another emulator) runs the lab
  and puts its results on branches `lab-results-<run>-<parts>`. Delete those when they have been read.
