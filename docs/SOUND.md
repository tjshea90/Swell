# How Swell changes the volume

What the sound part does, why it is built this way, and where that was read. "AOSP" is Android 10's own source, read as
`LineageOS/android_frameworks_av`, branch `lineage-17.1`. What was measured is in `MEASURED.md`.

## One knob, two tools

| Part of the knob | Android's own volume | The effect |
| - | - | - |
| Quiet: 0.1 to the lowest step (6.7 with 15 steps) | stays at step 1 | takes away up to 40 dB more |
| Normal: lowest step to 100 | the step at or just above the knob | takes away the rest, so there are levels between two steps |
| Boost: 100 to 250 | the last step | adds up to 7.96 dB, which is 2.5 times the amplitude |

The numbers are amplitudes: 250 is 2.5 times Android's maximum. To the ear that is a little under twice as loud.

**It fails quietly.** Below 100 the effect only ever takes sound away, and Android's volume is never higher than the next step.
If the app dies, the effect goes with it and the sound lands on one of Android's own steps, never above Android's maximum.
(The other way to build this, Android's volume at maximum and the effect doing everything, would blast at full volume.)
For the same reason a change downwards moves Android's step first and the effect 30 ms later, and a change upwards the other way round.

## Why DynamicsProcessing

An effect on audio session 0 sits on the output mix, behind every app that plays there. Android calls that deprecated, but it
works for any app with the ordinary `MODIFY_AUDIO_SETTINGS` permission (AOSP `AudioFlinger::createEffect`).

- When any app switches on an effect of its own (many players bring an equalizer), Android suspends the effects on session 0.
  `DynamicsProcessing` is left alone from late 2019 on (AOSP change "Fix for untimely suspension of Dynamics Processing", in
  `EffectChain::isEffectEligibleForSuspend`), but tablets with an earlier Android 10 suspend it too. The next section says what
  Swell does about it. `LoudnessEnhancer` and `Equalizer`, which most booster apps use, are suspended on every version.
- It takes any gain, up and down, in fractions of a dB, and cross-fades from one 10 ms piece to the next: no clicks.
- It brings a limiter.
- While it exists, Android gives no new player the low-latency path that goes around effects (AOSP
  `EffectChain::checkOutputFlagCompatibility`), so sounds started after Swell was switched on are reached as well.

`LoudnessEnhancer` is the fallback for a tablet without `DynamicsProcessing`.

### When Android puts the effect to sleep

The owner of a suspended effect is not told: its `getEnabled()` goes on saying yes. Everybody else who holds the same effect is
told (AOSP `EffectModule::setEnabled_l`). So `GainEffect` holds its effect twice, and the second hold is only there to hear that.

Android remembers one suspended effect per kind (`EffectChain::checkSuspendOnEffectEnabled`). Swell switches the sleeping one off,
releases it and makes a new one, which Android then leaves alone. That only works while the output mix is never without an effect,
since Android starts its list anew with an empty one; an idle `LoudnessEnhancer` keeps the place for that moment. It takes
a few hundredths of a second, once each time an app switches its equalizer on, and nothing in between.

## The limiter

Sound cannot go over full scale. Without a limiter a boost of 8 dB cuts the tops off everything loud, which sounds harsh. The
effect's limiter works on the average level of 20 ms pieces, so its threshold is a compromise between loudness and distortion.
It was chosen with a copy of Android's algorithm in numpy, on speech and on eight pieces of music (all at +7.96 dB):

| Threshold | Speech gains | Ordinary music gains | Already very loud music gains | Worst share of cut-off samples |
| - | - | - | - | - |
| none | 7.4 to 7.9 dB | 7.2 to 7.6 | 5.7 to 5.9 | 48 % |
| -2 dB (Android's default) | 7.4 to 7.9 | 7.0 to 7.5 | 4.4 to 5.2 | 25 % |
| **-5 dB (used)** | **7.3 to 7.8** | **6.0 to 7.1** | **2.4 to 3.4** | **4 %** |
| -8 dB | 6.4 to 7.5 | 4.2 to 6.0 | -0.2 to 0.9 | 0.4 % |

With 1 ms attack, 60 ms release and 10:1 every one of them still gets louder over the whole boost part of the knob. Music that is
already mastered to the limit has no room left; it gains less, on any device, with any app.

The pieces are 20 ms, not Android's default of 10: the effect holds four pieces, and an output that hands over more than that at
once loses the rest and breaks up (AOSP `DPFrequency.cpp`, `SHCircularBuffer.h`). Four times 20 ms covers the large buffers that
some tablets use for music. It delays the sound by about 20 ms, which nobody can see in a video.

## What it cannot reach

- One output at a time: Android keeps session 0 on the output that plays media. If a tablet sends other sounds through a
  second output at the same moment, those play at Android's own level.
- A game that was already running on the low-latency path when Swell was switched on is reached after it is started again.
- Sound that never passes Android's mixer: phone calls, and apps in exclusive mode (AAudio MMAP).
- The hardware. A small speaker may simply not get louder near its end.

- If Android's sound service crashes while an app goes on playing, the gain is back when any app next starts or stops
  playing, or when the knob moves.

**Alarms too.** The effect sits behind every sound, so the quiet part of the knob also turns down alarms and notifications, on top of
their own volume. Switch Swell off, or turn it up to the lowest step, if the tablet has to wake you.

## Swiped away from the recent apps

The owner's wish (December 2026): swiping Swell away closes it and puts it to sleep. It ends like the power key, and the process ends too.

Android's call for that, `onTaskRemoved`, also comes when Android tidies the list by itself. The Go edition keeps nine cards (AOSP
`RecentTasks.trimInactiveRecentTasks`, `config_maxNumVisibleRecentTasks_lowRam`), so opening the tenth other app takes Swell's card
away. Switching off then would look like Swell failing by itself. `Card.byHand` tells the two apart: it was a swipe if the list
was opened within the last two minutes and nobody has pressed Home since (a second is allowed for a card that is still flying off), or if Swell's screen was in front less than a minute ago.
The two keys reach apps as `ACTION_CLOSE_SYSTEM_DIALOGS`, with the reason `recentapps` (sent by Android's launcher, which holds the
list, whatever the home app is) or `homekey`.

A process that ends together with the card is told only after Android has brought the service back: by `onTaskRemoved` in the new
process, or not at all, and then the card is simply missing (`Card.goneUnseen`). Either way the service closes again. And if a process has ended while Swell was on, for example by "Force stop", Swell is off when it is opened
again, so that opening it never makes anything louder. After a restart of the tablet or an update it goes on, as before.

## Headphones

Android keeps a volume per output. When headphones are plugged in, Swell takes the effect off at once and starts from the volume
Android has for them. The speaker's level, boost included, comes back when they are unplugged.
