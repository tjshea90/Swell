# Swell: working agreement

**Before any work: read every standing rule in this file first** ("Standing rules for all work" below and all the others; the owner, 2026-12-26).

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

## Standing rules for all work (the owner, 2026-12-26, permanent)

Added on top of every other rule in this file; it changes and removes none of them. Where another rule here is stricter (a limit on subagents or on releases, for example), that one stands.
**Every session, on any account, reads all the standing rules by itself before any work starts: this section, the save rule, the rule on changes and the rest of this file.** The owner should never have to ask for it. Copy them into the brief of every worker, thread and subagent. Rules 1 to 3 are in the owner's words:

**1. Tools, skills and plugins**

> for any app changes or builds or updates, claude may use any tool, skill, or plugin which can help claude complete the task in any way, such as by improving build quality, speed, efficient claude usage, gui improvements, android coding knowledge and efficiency, or anything else that can improve claude's ability to complete the task and any part of the task. For this, claude may review all current plugins and skills, and also request or make a card for additional plugins and skills not already connected which I can approve. If claude can automatically use plugins and skills without my approval, do so.

**2. A saving system before any work, and frequent checkpoints**

> ALWAYS, for any medium or large task, frequently save progress and data and checkpoint. Claude may save progress, data, checkpoints, and handoffs to the github repo [...]. Always assume that claude usage can run out at any time and interrupt claude in the middle of any task. A fresh claude account and session with zero context should be able to pick up and continue what claude was working on when it was interrupted by usage limits. Ensure that claude sets up and uses a frequent checkpoint, data and progress and note saving system BEFORE beginning any work. Ensure that claude is made aware that it can be stopped abruptly by usage limits at any time and it must frequently save notes, findings, data, and checkpoint all progress for future claude accounts and sessions to resume work without loss of progress or data. This includes, but is not limited to, all findings and reports and research and emulator logs and findings, notes, code changes, code changes in progress, checkpoints, what is done and what needs to be done, etc.

**3. No harm before any release**

> For all future prompts in which I ask for any changes, updates, builds, reviews which result in new builds, our anything else resulting in a new app build and release for any of my apps, before the update is released, ensure that any changes, updates, or new features in the app do not cause regression, slow down the app or any features unnecessarily, break or slow down any features in the app, cause the app to use more battery cpu or ram than necessary (look for battery leaks and races), or otherwise negatively affect the app in any way. Updates to my apps should be positive only and never negatively affect the app. It is claude's discretion whether to thoroughly test the full app comprehensively to satisfy this requirement (such as after any major or important updates which could affect multiple parts of the app), or a small-scale quick test (light testing or targeted testing after small app changes unlikely to cause problems). Make sure that claude automatically sees this standing rule and the other standing rules on every session immediately before any work is started on any project. Make sure claude abides these standing rules and the prior standing rules set before starting any code session or build or change to any of my projects, apps, or github repos. Claude should read all of the rules automatically without any input from me.

**4. Models and effort** (the owner, 2026-12-19, the model updated 2026-12-21): "claude code workers should be deployed at Opus 5.6 at Their maximum Effort level. Agents and subagents should be opus 5.6 max". This holds wherever a model or an effort can be chosen; a session that can't choose its own carries on with the one it has. The best code quality comes before time and usage.

**5. Big Java jobs** (the owner, 2026-12-20): for a large job in Java code (many files, or a big round of changes), install the Java language server (jdtls) at the start of the session, so that the jdtls-lsp plugin catches errors while editing. Small jobs skip it, because the GitHub Actions build still catches compile errors.

**6. Review findings** (the owner, 2026-12-12): "Do not assume correctness". Check every finding in the code before you fix it.

**A new repository** gets all of these rules in its `CLAUDE.md`, and a `HANDOFF.md`, with its first commit.

## The tablet
MediaTek MT8168, 4 x Cortex-A53, 32-bit (armeabi-v7a), 2 GB, Android 10 Go (API 29), 600 x 1024 at 170 dpi, font size 1.2, no Google services. Go does not let apps draw over other apps.

## This repository is public
Swell's own signing key (`signing/swell.p12`) is in it by the owner's choice (23 December 2026): do not replace or remove it, updates would stop installing.
Never commit or publish any other key or password, an email address, anything from the owner's private repositories, personal details.

## Building
GitHub Actions builds and tests everything (`.github/workflows`). `docs/BUILD.md` has the details, the lab and the signing.
