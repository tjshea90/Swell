# Swell: working agreement

Swell is a volume app made for one Android 10 (Go edition) tablet: a single knob that takes every sound from far below Android's lowest step up to 250 %.
Read this file and `HANDOFF.md` before any work. `docs/SOUND.md` says how the sound part works and why.

## Saving work (the owner's rule, for every Claude account)
"before work starts, read CLAUDE.md and HANDOFF.md. During work, commit and push to a work branch after every finished step (never only at the end), and keep HANDOFF.md current with: what's done, what's in progress, exact next step, files touched, and how to resume. Assume the session can be cut off at any moment by usage limits, and that a different Claude account will pick up from GitHub alone."

## Changes
- "do not make up improvements if there are none or if they are likely to cause regressions." Saying that nothing is worth building is a good answer. A change has to be legitimate, worth building, and unlikely to break something, slow the app down or waste battery.
- Off means off: no service, no effect, no receiver, no timer. On means idle until the knob, the volume keys or the sound output changes. Nothing polls, nothing animates by itself.
- Swiping Swell away from the recent apps means off, and the process ends (the owner's wish, December 2026). Leaving it with Home or for another app does not, and neither does Android tidying its list (`docs/SOUND.md`).
- The app has no dependencies in the APK, and it stays that way: the tablet has 2 GB of memory and four slow cores.
- Never let a lost effect or a crash make sound louder: Android's own volume always sits at or just above what the knob asks for, and the effect only takes away or adds the rest.

## The tablet
MediaTek MT8168, 4 x Cortex-A53, 32-bit (armeabi-v7a), 2 GB, Android 10 Go (API 29), 600 x 1024 at 170 dpi, font size 1.2, no Google services. Go does not let apps draw over other apps.

## This repository is public
Swell's own signing key (`signing/swell.p12`) is in it by the owner's choice (23 December 2026): do not replace or remove it, updates would stop installing.
Never commit or publish any other key or password, an email address, anything from the owner's private repositories, personal details.

## Building
GitHub Actions builds and tests everything (`.github/workflows`). `docs/BUILD.md` has the details, the lab and the signing.
