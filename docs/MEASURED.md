# What was measured

Version 1.0, on 23 December 2026, by the lab in this repository (`docs/BUILD.md`): Google's Android 10 emulator set up like the tablet
(32-bit, 2 GB, four cores, `low_ram`, 600 x 1024). A test app plays a 1000 Hz tone, the runner records what the emulator sends to its
sound card, and the level is read from that recording.

**Not measured: the tablet itself.** Levels, proportions and memory carry over. Milliseconds and percentages of a processor do not:
the emulator runs on a much faster processor, and draws its screen without a graphics chip. How loud the tablet's own small
speaker gets at 250 % can only be heard on the tablet.

## Levels

dB against Android's own maximum. "Wanted" is what the knob's scale says, worked out from Android's volume curve.

| Knob | Wanted | Measured | | Knob | Wanted | Measured |
| -: | -: | -: | - | -: | -: | -: |
| 0.5 | -89.6 | -88.8 | | 50 | -22.8 | -23.0 |
| 1 | -86.6 | -87.9 | | 75 | -10.6 | -10.7 |
| 2 | -80.6 | -81.6 | | 100 | 0.0 | 0.0 |
| 3 | -74.6 | -75.2 | | 101 | +0.09 | +0.08 |
| 4 | -68.6 | -69.2 | | 125 | +1.94 | +1.93 |
| 5 | -62.6 | -63.3 | | 150 | +3.52 | +3.51 |
| 6 | -56.6 | -57.3 | | 200 | +6.02 | +6.01 |
| 6.7 (Android's lowest step) | -52.6 | -53.3 | | 250 | +7.96 | +7.95 (2.50 times) |

34 levels in all; the farthest is 1.3 dB off, down at 1 %, where the emulator's 16-bit sound has hardly any digits left.
From 3 % up none is more than 0.65 dB off.

## Which sounds it reaches

A tone played at 100 and at 200: right is +6.0 dB. Both while it was already playing and started afterwards.

| Played as | Louder by |
| - | - |
| Music and video (`AudioTrack`, `MediaPlayer`) | 6.0 dB |
| Games (`SoundPool`, low-latency `AudioTrack`) | 6.0 dB |
| Alarm, notification | 6.0 dB |
| An app with its own equalizer switched on | 6.0 dB |

When an app switches its equalizer on in the middle of a sound, Android takes Swell's effect away; Swell has it back after 20 to
90 ms (six tries). This Android 10 is one that does that, see `SOUND.md`.

## Turning

From 100 to 236 and back, and from 100 to 20 and back, in four to five seconds each: the level follows the knob without a jump. Where the knob
crosses one of Android's own steps the level is up to 0.9 dB off for less than 0.15 s.

Skips in the sound (moments where a piece of the tone is missing), in ten seconds each: none with Swell at 100, 101 or 200, while the
emulator by itself had between 8 and 15. When the effect starts for the first time, or anew, the sound skips for about a third
of a second (about 15 gaps of under a millisecond): Android's effect fills its buffer that way when the size of the output's buffer is
not a multiple of 512 frames. The emulator's is 1056. With 1024 or 2048 there is no gap, with 960 a single one of 9 ms (worked out from Android's source, not measured).

## What it costs

| | Sound service and driver | Swell itself |
| - | - | - |
| Android alone, sound playing | 3.3 % and 6.4 % of one core (two runs) | - |
| Swell at 150, sound playing | 5.2 % and 5.8 % | 0, and not woken once in 30 s |
| Swell at 150, nothing playing | 0 | 0 |
| Switched off, for a minute | - | 0, and not woken once |

The effect's own work is lost in the noise between two runs. It is done only while something plays.

- Memory: 8 MB while Swell is on and its screen has not been opened since the start, 21 MB once it has been.
- The APK is 65 KB.
- Open and not touched, the screen draws nothing: 0 frames in 10 s.
- From not running to the first picture: 1.1 to 1.2 s. An empty app needs 0.8 s on this emulator. Compiling Swell in advance changed nothing, so
  it has no speed profile.

## Staying on, and letting go

All of these were checked on the emulator:

- The level stays while other apps are in front, after Home, and with the list of recent apps opened and left again.
- Swell's card swiped away (straight from its screen, after Home, more than a minute later, after leaving Swell with Back, with Home pressed
  right after the flick), and "Clear all": no process, no service, no notification, no effect in the mixer, the sound at Android's own level
  within half a decibel. Still so 20 s later, after an update and after a restart of the tablet. Opened again: off, 100 %.
- Twelve other apps opened, so that Android took Swell's card away by itself: the boost goes on.
- The emulator's launcher sometimes misses a swipe, most reliably the next one after a card that had been left with Back. It does so with
  Contacts as well (lab part `front`): the card stays in Android's list, no app is told, and the next swipe takes it.
- The volume keys in another app go to Android's next step, and the knob with them.
- Swell's process killed: the sound falls back to Android's own step (never louder) and the boost is back after 1 to 2 s.
- Android's sound service restarted: the boost is back.
- Android's volume lowered while Swell was gone: it stays low, the old boost does not come back.
- Muted stays muted.
- Restart of the tablet: on before, on afterwards, at the same level; off before, not even started afterwards.
- Switched off: no service, no effect in Android's mixer, no alarm, no job, no wake lock.
