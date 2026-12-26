#!/usr/bin/env python3
"""The lab's parts; see lab.py. PARTS=sound,sources python3 lab/run.py"""
import os, sys, time, traceback, wave
sys.path.insert(0, os.path.dirname(__file__))
from lab import *

tape = Tape()
LOW = 100 / 15


def record(name, x):
    with wave.open(f'{OUT}/{name}.wav', 'wb') as w:
        w.setnchannels(2); w.setsampwidth(2); w.setframerate(RATE)
        w.writeframes((np.clip(x, -1, 1) * 32767).astype('<i2').tobytes())


def expected(level, curve):
    """What the level should measure against Android's maximum, in dB."""
    if level >= 100:
        return 20 * math.log10(level / 100)
    if level < LOW - .01:
        return curve[1] - 40 * (1 - level / LOW)
    at = level * 15 / 100
    lo = int(at + 1e-6)
    return curve[lo] + (curve[min(15, lo + 1)] - curve[lo]) * (at - lo)


def device():
    say('--- the emulator')
    for p in ('ro.build.version.release', 'ro.config.low_ram', 'ro.product.cpu.abi', 'ro.build.fingerprint'):
        say(f"{p} = {sh('getprop ' + p).strip()}")
    say(sh('grep MemTotal /proc/meminfo').strip() + ' | ' + sh('wm size').strip().replace('\n', ' ') + ' | ' + sh('wm density').strip().replace('\n', ' '))
    say(sh(f'dumpsys package {APP} | grep -E "versionName|versionCode"').strip())


def look():
    say('--- look')
    stop_app(); sh(f'pm clear {APP}'); android_volume(7)
    t = sh(f'am start -W -n {APP}/.MainActivity'); say('cold start: ' + ' '.join(re.findall(r'(?:TotalTime|WaitTime): \d+', t)))
    time.sleep(2); shot('1-off'); say(f'off: {words()}')
    p = Panel()
    p.turn((7 / 15 * 100 - LOW) / (100 - LOW) * .36 + .30, .55); time.sleep(1); shot('2-turned-on'); say(f'turned on by the knob: {words()}')
    for name, level in (('3-quiet', 2.4), ('4-normal', 64), ('5-maximum', 100), ('6-boost', 188), ('7-full', 250)):
        set_level(level); open_app(); shot(name); say(f'{name}: {words()}')
    sh('input keyevent HOME'); time.sleep(1); sh('cmd statusbar expand-notifications'); time.sleep(1.5); shot('8-notification')
    sh('cmd statusbar collapse'); time.sleep(.5)
    sh('settings put system accelerometer_rotation 0; settings put system user_rotation 1'); open_app(); time.sleep(1.5); shot('9-sideways'); say(f'sideways: {words()}')
    sh('settings put system user_rotation 0'); time.sleep(1)
    sh('am start -a android.intent.action.MAIN -c android.intent.category.HOME'); time.sleep(1)
    sh('input swipe 300 850 300 200 300'); time.sleep(2); shot('10-app-drawer')
    log = sh('logcat -d -b crash'); check('no crash', 'com.tj.swell' not in log, log[-400:] if 'com.tj.swell' in log else '')


def sound():
    say('--- sound: a 1000 Hz tone, measured at the emulator\'s output')
    stop_app(); prefs(False, 100)
    play('track', -20); curve = {}
    for i in (1, 2, 3, 4, 5, 8, 10, 12, 14, 15):
        android_volume(i); time.sleep(.5); curve[i] = tone_db(tape.take(.7))
    top = curve[15]
    say('Android alone, dB against its maximum: ' + '  '.join(f'{i}:{curve[i] - top:.1f}' for i in curve)); keep('android', curve)
    # the full curve comes from Android itself
    c = [None] + [None] * 15
    m = re.findall(r'(-?\d+\.\d+)', ''); at = [(1, -58), (20, -40), (60, -17), (100, 0)]
    for i in range(1, 16):
        x = max(1, 100 * i / 15)
        for (a, da), (b, dbb) in zip(at, at[1:]):
            if a <= x <= b:
                c[i] = da + (dbb - da) * (x - a) / (b - a)
    # Loud enough to be heard under the lowest step, soft enough not to reach the limiter above the maximum.
    rows = []
    for db, levels in ((-1, (0.5, 1, 2, 3, 4, 5, 6, 6.5, LOW, 7, 9, 13.4, 20)), (-20, (25, 33.4, 40, 47, 50, 60, 70, 75, 83, 90, 95, 99, 100, 101, 110, 125, 150, 175, 200, 225, 250))):
        play('track', db)
        for L in levels:
            set_level(L, 1.0); got = tone_db(tape.take(1.0)) - (top - (-20) + db)
            want = expected(L, c); rows.append((L, want, got, step()))
    say('  level   wanted   measured    off   Android step')
    for L, w, g, s in rows:
        say(f'{L:7.1f} {w:8.2f} {g:9.2f} {g - w:7.2f}   {s}')
    keep('levels', rows)
    audible = [r for r in rows if r[1] > -78]
    check('every level within 1 dB of what the knob says', all(abs(g - w) < 1 for L, w, g, s in audible), f'worst {max(abs(g - w) for L, w, g, s in audible):.2f} dB over {len(audible)} levels')
    q = [g for L, w, g, s in rows if L <= LOW]
    check('quiet part keeps falling', all(b > a for a, b in zip(q, q[1:])), ' '.join(f'{v:.1f}' for v in q))
    b = [g for L, w, g, s in rows if L == 250][0]
    check('250 is 2.5 times the amplitude', abs(b - 7.96) < .5, f'{10 ** (b / 20):.2f} times')


def sources():
    say('--- sources: which sounds the effect reaches (each at 100 and at 200: +6.0 dB is right)')
    for s in ('track', 'media', 'pool', 'fast', 'alarm', 'notification'):
        set_level(100); android_volume(7, 4); android_volume(7, 5)
        play(s, -26); a = tone_db(tape.take(.8)); set_level(200); b = tone_db(tape.take(.8))
        play(s, -26); x = tape.take(.8); b2 = tone_db(x)
        check(s, abs(b2 - a - 6.02) < .7 and abs(b - a - 6.02) < .7, f'at 100: {a:.2f} dB, already playing {b - a:+.2f} dB, started afterwards {b2 - a:+.2f} dB, skips {len(jumps(x))}')
        keep(f'source {s}', (a, b - a, b2 - a))
    stop_play()


def equalizer():
    say('--- equalizer: the playing app switches on an equalizer of its own')
    def effects():
        d = sh('dumpsys media.audio_flinger'); return '\n'.join(l for l in d.splitlines() if re.search(r'Effect ID|Session:|Status Engine|^\s+\d+\s+\d+\s+\d|- name|Suspended|suspended|type ', l))[:1800]
    for s in ('track', 'media'):
        set_level(100); play(s, -26, fx=True); a = tone_db(tape.take(.8)); set_level(200); b = tone_db(tape.take(.8))
        play(s, -26, fx=True); time.sleep(.5); b2 = tone_db(tape.take(.8))
        check(f'{s} that already has its equalizer on', abs(b - a - 6.02) < .7 and abs(b2 - a - 6.02) < .7, f'already playing {b - a:+.2f} dB, started afterwards {b2 - a:+.2f} dB')
    say(effects())
    for level in (200, 2):
        # What the app's equalizer does by itself: Android's takes the sound down a little when the volume is up.
        db = -26 if level > 100 else -3
        set_level(plan_step(level) * 100 / 15); play('track', db); time.sleep(.5); own = tone_db(tape.take(.7)); play_fx(True); time.sleep(.6); own = tone_db(tape.take(.7)) - own
        set_level(level); play('track', db); time.sleep(.5); ref = tone_db(tape.take(.7)); say(f'at {level}: the app\'s equalizer by itself {own:+.2f} dB')
        for n in range(3):
            m = tape.mark(); play_fx(True); time.sleep(1); x = tape.since(m); record(f'equalizer-{level}-{n}', x)
            g = tone_db(tape.take(.7)) - own; e = pops(x) - own; was = ref + own - (20 * math.log10(level / 100) if level > 100 else -40 * (1 - level / LOW)); gone = [v for v in pops(x) if abs(v - was) < 1.5]
            check(f'at {level}, its equalizer goes on, time {n + 1}', abs(g - ref) < .7, f'{g - ref:+.2f} dB afterwards; sound without Swell for {len(gone) * 5} ms, skips {len(jumps(x))}')
            play_fx(False); time.sleep(.6); g = tone_db(tape.take(.5)); check(f'   and off again', abs(g - ref) < .7, f'{g - ref:+.2f} dB')
    set_level(200); play('track', -26); ref = tone_db(tape.take(.7)); play_fx(True); time.sleep(.6)
    open_app(); p = Panel(); p.turn(.8867, .655); time.sleep(1.2); lo = tone_db(tape.take(.5)); w = words(); p.turn(.66, .8867); time.sleep(1); hi = tone_db(tape.take(.5)); L = saved_level()
    check('knob down to 100, rested, and up again while the equalizer is on', L and L > 100 and abs(hi - lo - 20 * math.log10(L / 100)) < .7, f'{w} -> {L}: {hi - lo:+.2f} dB')
    stop_play()


def clean():
    say('--- clean: how often the sound skips, 10 s each. Skips that are there without Swell are the emulator\'s own')
    stop_app(); prefs(False, 100); android_volume(15); play('track', -20); time.sleep(2)
    def count(name, act=None, sec=10):
        m = tape.mark(); t = time.time()
        while time.time() - t < sec:
            act() if act else time.sleep(.2)
        x = tape.since(m); j = jumps(x); e = pops(x); say(f'{name}: {len(j)} skips {j[:12]}, longest silence {5 * longest(e < e.max() - 30)} ms'); keep('clean ' + name, len(j)); return len(j)
    count('Android alone')
    sh('am start -n com.android.settings/.Settings'); time.sleep(2)
    count('Android alone, scrolling its settings', lambda: sh('input swipe 300 800 300 300 300; input swipe 300 300 300 800 300'))
    set_level(100); count('Swell at 100, resting')
    set_level(101); time.sleep(2); count('Swell at 101')
    set_level(200); time.sleep(2); count('Swell at 200'); count('Swell at 200, scrolling settings', lambda: sh('input swipe 300 800 300 300 300; input swipe 300 300 300 800 300'))
    def tick():
        service('louder'); time.sleep(.7); service('quieter'); time.sleep(.7)
    set_level(180); time.sleep(2); count('Swell between 180 and 185, from the notification', tick)
    def onoff():
        service('louder'); time.sleep(1); service('quieter'); time.sleep(4)
    set_level(100); time.sleep(4); service('louder'); time.sleep(1); service('quieter'); time.sleep(4)
    count('Swell between 100 and 105, resting at 100 each time (twice on, twice off)', onoff)
    say('buffers: ' + ' '.join(re.findall(r'(?:HAL frame count|Normal frame count|Sample rate): \d+', sh('dumpsys media.audio_flinger'))[:3]))
    stop_play()


def longest(flags):
    n = best = 0
    for f in flags:
        n = n + 1 if f else 0; best = max(best, n)
    return best


def pops(x, hz=1000):
    """The envelope of the tone in 5 ms pieces, and the biggest sudden sound that is not the tone."""
    n = 240; m = x[:len(x) // n * n, 0]
    t = np.arange(len(m)); z = m * np.exp(-2j * np.pi * hz * t / RATE)
    env = 2 * np.abs(z.reshape(-1, n).mean(axis=1))
    return 20 * np.log10(np.maximum(env, 1e-6))


def turn():
    say('--- turn: the knob is turned while the tone plays')
    set_level(100); open_app(); p = Panel(); play('track', -20)
    for name, a, b in (('up', .66, .98), ('back', .98, .66), ('down', .66, .34), ('up2', .34, .66)):
        m = tape.mark(); p.turn(a, b); time.sleep(.5); x = tape.since(m); e = pops(x); record(f'turn-{name}', x)
        d = np.diff(e); say(f'{name}: {e[:20].mean():.1f} -> {e[-20:].mean():.1f} dB in {len(e) * 5} ms; biggest step in 5 ms {d.max():+.1f} / {d.min():+.1f} dB; {words()}')
        if name in ('up', 'up2'):
            dip = max((e[:i + 1].max() - e[i]) for i in range(1, len(e))); say(f'   deepest dip on the way up {dip:.1f} dB')
        else:
            rise = max((e[i] - e[:i + 1].min()) for i in range(1, len(e))); say(f'   highest rise on the way down {rise:.1f} dB')
        np.savetxt(f'{OUT}/turn-{name}.txt', e, fmt='%.2f')
    stop_play()


def off():
    say('--- off')
    switch_on(); set_level(200); open_app(); play('track', -20); a = tone_db(tape.take(.7)); tap('Turn off'); time.sleep(.5); b = tone_db(tape.take(.7))
    check('off takes the boost away', abs(a - b - 6.02) < .5, f'{b - a:+.2f} dB'); shot('11-turned-off')
    sh('input keyevent HOME'); time.sleep(3)
    check('no service left', not service_runs())
    check('no effect left in the mixer', effects() == 0)
    say('will be started after a restart? ' + str('RestartReceiver' in sh(f'dumpsys package {APP} | grep -A3 disabledComponents')) + ' (True = no, switched off)')
    time.sleep(12)
    p = pid(); a = threads(p); time.sleep(60); same = pid() == p; b = threads(p) if same else {}
    busy = {n: (round((b[n][0] - a.get(n, (0, 0))[0]) / 1e6, 2), b[n][1] - a.get(n, (0, 0))[1]) for n in b if b[n] != a.get(n)}
    check('off: less than a thousandth of a second of processor time in a minute', sum(v[0] for v in busy.values()) < 1, f'process still kept by Android: {bool(p and same)}; ms of processor time and wake-ups by thread: {busy}')
    say('wakelocks/alarms/jobs naming it: ' + str(sh(f'dumpsys power | grep -c {APP}').strip()) + ' / ' + sh(f'dumpsys alarm | grep -c {APP}').strip() + ' / ' + sh(f'dumpsys jobscheduler | grep -c "{APP}/"').strip())
    stop_play()


def keep_on():
    say('--- keep: other apps, volume keys, losing things')
    set_level(180); play('track', -20); ref = tone_db(tape.take(.7))
    for a in ('com.android.settings/.Settings', 'com.android.calculator2/.Calculator', 'com.android.deskclock/.DeskClock'):
        sh(f'am start -n {a}'); time.sleep(1.5)
    check('the boost stays while other apps are in front', abs(tone_db(tape.take(.7)) - ref) < .3)
    press('VOLUME_DOWN'); a = tone_db(tape.take(.7)); s1 = step(); L = saved_level()
    check('volume down in another app: one of Android\'s own steps, no boost', s1 == 14 and L is not None and abs(L - 1400 / 15) < .1, f'step {s1}, knob {L}, {a - ref:+.1f} dB')
    service('louder'); time.sleep(.8); say(f'Louder in the notification: {saved_level()}')
    set_level(3); press('VOLUME_UP'); check('volume up while quiet: the next step', step() == 2 and abs(saved_level() - 200 / 15) < .1, f'step {step()}, knob {saved_level()}')
    # Android's sound service falls over
    set_level(200); play('track', -20); ref = tone_db(tape.take(.7)); sh('kill -9 $(pidof audioserver)'); time.sleep(6)
    play('track', -20); time.sleep(1); g = tone_db(tape.take(.7)); check('sound service restarted: the boost is back', abs(g - ref) < .7, f'{g - ref:+.2f} dB')
    # the process is killed
    set_level(200); time.sleep(.5); ref = tone_db(tape.take(.7)); p = pid(); sh(f'kill -9 {p}'); time.sleep(.6); lost = tone_db(tape.take(.4)); t = time.time()
    while time.time() - t < 60 and not (pid() and abs(tone_db(tape.take(.3)) - ref) < .5):
        time.sleep(.5)
    check('killed: never louder, and back by itself', lost < ref + .3 and time.time() - t < 59, f'meanwhile {lost - ref:+.1f} dB, back after {time.time() - t:.0f} s')
    # Android's volume was moved while Swell's process was gone: it must not go back to the old boost
    set_level(200); stop_app(); android_volume(3); sh(f'am start-foreground-service -n {APP}/.SwellService'); time.sleep(1.5)
    check('volume lowered while Swell was gone: it stays low', step() == 3, f'step {step()}')
    set_level(200); android_volume(0); time.sleep(1); check('muted: stays muted', step() == 0, f'step {step()}'); press('VOLUME_UP')
    check('and comes back at Android\'s step', step() == 1 and abs(saved_level() - LOW) < .1, f'step {step()}, knob {saved_level()}')
    stop_play()


def shown():
    """Swell's notification is there now (Android's list also has a part for old ones)."""
    d = sh('dumpsys notification'); d = d[d.find('Notification List:'):]; d = d[:re.search(r'\n  m[A-Z]\w+[=:]', d).start()] if re.search(r'\n  m[A-Z]\w+[=:]', d) else d
    return bool(re.search(rf'NotificationRecord\(\S+ pkg={re.escape(APP)} ', d))


def effects():
    """The effects of Swell's kind that Android's mixer holds now."""
    d = sh('dumpsys media.audio_flinger'); open(f'{OUT}/audio_flinger.txt', 'w').write(d)
    return len(re.findall(r'Effect ID \d+:(?:(?!Effect ID \d+:)[\s\S])*?- name: Dynamics Processing', d))


def asleep(what, plain):
    """Nothing of Swell is left, and the tone is at Android's own level."""
    time.sleep(3); left = []
    if pid(): left.append('process ' + pid())
    if service_runs(): left.append('service')
    if shown(): left.append('notification')
    if effects(): left.append('effect')
    if 'RestartReceiver' not in sh(f'dumpsys package {APP} | grep -A3 disabledComponents'): left.append('restart receiver')
    if 'name="on" value="false"' not in saved(): left.append('switch still on')
    g = tone_db(tape.take(.7)); check(what, not left and abs(g - plain) < .5, f'left: {", ".join(left) or "nothing"}; sound {g - plain:+.2f} dB against Android alone')


def by_hand(level):
    """Swell is opened from the launcher's icon and switched on with its power key, at the level it had last."""
    sh('input keyevent HOME'); time.sleep(1); stop_app(); prefs(False, level); android_volume(15)   # started over an open list, the launcher shows old cards
    sh(f'am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n {APP}/.MainActivity'); time.sleep(1.2); tap('Turn on'); time.sleep(.5)


def card():
    """Swell's card, as Android's own list has it."""
    m = re.search(rf'Recent #\d+: TaskRecord\{{\S+ #(\d+) A=\S*{re.escape(APP)} ', sh('dumpsys activity recents')); return m.group(1) if m else None


def recents(name=None):
    sh('input keyevent APP_SWITCH'); time.sleep(2.5)
    if name: shot(name)


def swipe_card(then=''):
    """The card in the middle of the recent apps, thrown upwards with a finger."""
    had = card(); shot(f'swiping-{int(time.time())}')
    for i in range(3):
        sh('input swipe 300 450 300 40 180' + then); time.sleep(1.5)
        if card() != had: break
        shot(f'swipe-missed-{int(time.time())}'); say(f'   the launcher did not take the card away (try {i + 1})'); sh('input keyevent HOME'); time.sleep(1); recents(f'swipe-again-{int(time.time())}')


def others(n):
    """Opens n other apps, each from the home screen."""
    apps = [l.strip() for l in sh('cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER').splitlines() if '/' in l and APP not in l]
    opened = []
    for a in apps:
        if len(opened) == n: break
        sh('input keyevent HOME'); time.sleep(.6); sh(f'am start -W -n {a}'); time.sleep(.8); opened.append(a.split('/')[0].split('.')[-1])
    sh('input keyevent HOME'); time.sleep(1); return opened


def swipe():
    say('--- swipe: Swell is swiped away from the recent apps')
    say('Go rules: ' + ' '.join(re.findall(r'm(?:Min|Max|Global)[A-Za-z]*(?:Tasks)=-?\d+', sh('dumpsys activity recents'))) + ' low_ram ' + sh('getprop ro.config.low_ram').strip())
    stop_app(); prefs(False, 100); android_volume(15); play('track', -20); time.sleep(.5); plain = tone_db(tape.take(.7)); boosted = plain + 20 * math.log10(2)
    near = lambda want: abs(tone_db(tape.take(.7)) - want) < .5
    by_hand(200); check('on at 200, by hand', near(boosted), words()); check('its notification and its effect are there', shown() and effects() == 1, f'{shown()} {effects()}')
    sh('input keyevent HOME'); time.sleep(1); check('Home: goes on', near(boosted) and service_runs())
    others(1); sh('input keyevent BACK'); time.sleep(1); check('another app: goes on', near(boosted) and service_runs())
    recents(); sh('input keyevent BACK'); time.sleep(1); check('recent apps opened and left again: goes on', near(boosted) and service_runs())
    open_app(); sh('input keyevent HOME'); time.sleep(1); recents('20-recents'); before = card(); swipe_card(); shot('21-after-swipe'); after = card()
    check('the card is gone', bool(before) and not after, f'{before} -> {after}'); asleep('swiped away: closed and asleep', plain)
    time.sleep(20); check('and it stays that way', not pid() and near(plain), f'pid {pid()!r}')
    say(f'   {adb("install", "-r", "/tmp/swell.apk").strip().splitlines()[-1]}'); time.sleep(6); check('an update after the swipe does not start it', not pid() and near(plain), f'pid {pid()!r}')
    sh('input keyevent HOME'); open_app(); w = words(); shot('22-opened-again'); check('opened again: off, at Android\'s volume, nothing louder', w and '100%' in w and 'Off' in w and near(plain) and not service_runs(), w)
    sh('input keyevent HOME'); time.sleep(1); recents(); swipe_card(); time.sleep(3); check('swiped away while off: gone as well', not pid() and not card(), f'pid {pid()!r}, card {card()}')
    # straight from the screen, and left with Back
    by_hand(3); quiet = tone_db(tape.take(.7)); recents(); swipe_card(); asleep('swiped away straight from its screen, while quiet: closed and asleep', plain - 53.3); say(f'   quiet before {quiet - plain:.1f} dB, step {step()}'); android_volume(15)
    by_hand(200); sh('input keyevent BACK'); time.sleep(1); check('left with Back: goes on', near(boosted) and service_runs()); recents(); swipe_card(); check('its card is gone', not card()); asleep('swiped away after Back: closed and asleep', plain)
    # the everyday case: Swell was opened a while ago, and only the list tells it from Android tidying up
    by_hand(200); sh('input keyevent HOME'); time.sleep(66); recents(); swipe_card(); check('a minute later: its card is gone', not card()); asleep('swiped away more than a minute later: closed and asleep', plain)
    by_hand(200); sh('input keyevent HOME'); time.sleep(66); recents(); swipe_card('; input keyevent HOME'); check('Home at once after the flick: its card is gone', not card()); asleep('swiped away, then Home at once: closed and asleep', plain)
    # all cards at once
    by_hand(200); sh('input keyevent HOME'); time.sleep(1); recents(); done = False
    for i in range(8):
        m = re.search(r'text="(?i:clear all)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', ui())
        if m:
            a, b, c, d = map(int, m.groups()); sh(f'input tap {(a + c) // 2} {(b + d) // 2}'); time.sleep(2); done = True; break
        sh('input swipe 120 450 560 450 200'); time.sleep(1.2)
    if done: asleep('Clear all: closed and asleep', plain)
    else: shot('23-no-clear-all'); check('found Clear all', False)
    # the process is killed together with the card, and nobody tells Swell
    by_hand(200); sh('input keyevent HOME'); time.sleep(1); m = re.search(rf'Stack id=(\d+)(?:(?!Stack id=)[\s\S])*?{re.escape(APP)}/', sh('am stack list')); sh(f'kill -9 {pid()}; am stack remove {m.group(1) if m else 0}'); time.sleep(12); check('the card had gone too', not card()); asleep('killed together with its card: does not come back', plain)
    # only killed: comes back (as before); forced to stop: stays off, and opening it makes nothing louder
    by_hand(200); sh('input keyevent HOME'); time.sleep(1); sh(f'kill -9 {pid()}'); time.sleep(8); check('only its process killed: back again', near(boosted) and service_runs())
    stop_app(); time.sleep(1); open_app(); w = words(); check('forced to stop, then opened: off, nothing louder', w and 'Off' in w and near(plain) and not service_runs(), w)
    # updated while on
    by_hand(200); sh('input keyevent HOME'); adb('install', '-r', '/tmp/swell.apk'); time.sleep(8); check('updated while on: goes on', near(boosted) and service_runs())
    sh(f'logcat -d -v time Swell:V *:S > /sdcard/l.txt'); say(sh('tail -12 /sdcard/l.txt').strip()); stop_play()


def tidy():
    say('--- tidy: Android clears the recent apps by itself')
    stop_app(); prefs(False, 100); android_volume(15); play('track', -20); time.sleep(.5); plain = tone_db(tape.take(.7))
    by_hand(200); sh('input keyevent HOME'); time.sleep(65); before = card(); sh('logcat -c'); o = others(12); after = card()
    say(f'other apps opened: {", ".join(o)}; Swell\'s card {before} -> {after}'); check('Android has taken the card away by itself', bool(before) and not after)
    g = tone_db(tape.take(.7)); check('and Swell goes on', abs(g - plain - 6.02) < .5 and service_runs(), f'{g - plain:+.2f} dB; ' + ' '.join(re.findall(r'Swell *\(.*', sh('logcat -d -v brief Swell:V *:S'))[-3:]))
    p = pid(); sh(f'kill -9 {p}'); time.sleep(8); g = tone_db(tape.take(.7)); check('killed without a card since: back again', abs(g - plain - 6.02) < .5 and service_runs(), f'{g - plain:+.2f} dB')
    open_app(); w = words(); check('opened again: still on', w and '200%' in w, w); sh('input keyevent HOME'); time.sleep(1); recents(); swipe_card(); asleep('and a swipe closes it', plain); stop_play()


def front():
    """Not about Swell: with every app, this launcher can miss a swipe, most of all after a card that had been left with Back."""
    say('--- front: what the recent apps do when they are opened straight from an app')
    def tasks(): return re.findall(r'Recent #\d+: TaskRecord\{\S+ #(\d+) A=\S*?([\w.]+) ', sh('dumpsys activity recents'))
    def step(what):
        say(f'  {what}: {tasks()} in front: {" ".join(re.findall(r"mResumedActivity.*? ([\w.]+/[\w.]+)", sh("dumpsys activity activities"))[:1])}')
    other = 'com.android.contacts'
    def start(p):
        if p == APP: by_hand(200)
        else: sh('input keyevent HOME'); time.sleep(1); sh(f'am start -W $(cmd package resolve-activity --brief {p} | tail -1)'); time.sleep(2)
    others(1)
    for p in (other, APP):
        for i, home in enumerate((False, 'back', False, False)):   # the third follows a card that was left with Back
            start(p); step(f'{p.split(".")[-1]} {i}, {"left with Back" if home else "straight from it"}')
            if home: sh('input keyevent BACK'); time.sleep(1)
            had = [t for t, a in tasks() if a.split('.')[-1] == p.split('.')[-1]]; sh('logcat -c -b all'); recents(f'front-{p.split(".")[-1]}-{i}-a'); step('list open')
            if i == 3: time.sleep(3); shot(f'front-{p.split(".")[-1]}-{i}-b')
            sh('input swipe 300 450 300 40 180'); time.sleep(2); shot(f'front-{p.split(".")[-1]}-{i}-c'); step('swiped')
            check(f'{p} {i}: its card is gone', not [t for t, a in tasks() if t in had])
            open(f'{OUT}/front-{p.split(".")[-1]}-{i}.log', 'w').write(sh('logcat -d -b events,main,system -v time | grep -vE "APM_|audio|Audio" | tail -400'))


def cost():
    say('--- cost')
    def cpu(sec, label):
        a = pid('audioserver'), pid('android.hardware.audio.service') or pid('android.hardware.audio@2.0-service'), pid()
        t0 = [ticks(p) if p else 0 for p in a]; time.sleep(sec); t1 = [ticks(p) if p else 0 for p in a]
        d = [(y or 0) - (x or 0) for x, y in zip(t0, t1)]
        say(f'{label}: sound service {d[0] / sec:.2f} %, sound driver {d[1] / sec:.2f} %, Swell {d[2] / sec:.2f} % of one core'); return d
    stop_app(); prefs(False, 100); android_volume(15); play('track', -20); time.sleep(1)
    r = {}
    r['android alone, playing'] = cpu(30, 'Android alone, sound playing')
    set_level(150); time.sleep(12); a = threads(pid()); r['boost, playing'] = cpu(30, 'Swell at 150, sound playing'); b = threads(pid())
    say('   Swell\'s threads in that time, ms and wake-ups: ' + str({n: (round((b[n][0] - a.get(n, (0, 0))[0]) / 1e6, 2), b[n][1] - a.get(n, (0, 0))[1]) for n in b if b[n] != a.get(n)}))
    say(f'memory while on, screen never opened: {memory()}')
    set_level(100); time.sleep(5); r['at 100, playing'] = cpu(30, 'Swell at 100 (effect resting), sound playing')
    set_level(150); stop_play(); time.sleep(4); r['boost, silent'] = cpu(30, 'Swell at 150, nothing playing')
    check('on, nothing touched: Swell itself takes no processor time', r['boost, playing'][2] <= 1 and r['boost, silent'][2] == 0, str(r))
    keep('cost', r)
    open_app(); say(f'memory with the screen open: {memory()}'); p = Panel()
    sh(f'dumpsys gfxinfo {APP} reset'); [p.swipe(i % 2 == 0) for i in range(6)]; g = sh(f'dumpsys gfxinfo {APP}')
    say('turning: ' + ', '.join(re.findall(r'(?:Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile): [^\n]+', g)))
    say('   of a frame, median and 90 % in ms: ' + frames(sh(f'dumpsys gfxinfo {APP} framestats')))
    time.sleep(2); sh(f'dumpsys gfxinfo {APP} reset'); time.sleep(10); g = sh(f'dumpsys gfxinfo {APP}')
    f = re.search(r'Total frames rendered: (\d+)', g); check('open but untouched: draws nothing', f and int(f.group(1)) <= 1, f.group(0) if f else '')
    sh('input keyevent HOME'); time.sleep(8); say(f'memory after leaving the screen, still on: {memory()}')
    def starts(app, screen):
        ts = []
        for i in range(5):
            sh(f'am force-stop {app}'); time.sleep(1); ts += re.findall(r'TotalTime: (\d+)', sh(f'am start -W -n {app}/{screen}')); time.sleep(1)
        return ' '.join(ts)
    say('cold starts, ms: ' + starts(APP, '.MainActivity'))
    say('   for comparison, Android\'s settings: ' + starts('com.android.settings', '.Settings'))
    sh(f'cmd package compile -m speed -f {APP}'); say('   Swell fully compiled: ' + starts(APP, '.MainActivity')); sh(f'cmd package compile --reset {APP}')


def ram():
    say('--- ram: what stays after leaving the screen')
    def stage(name):
        d = sh(f'dumpsys meminfo {APP}'); open(f'{OUT}/meminfo-{name}.txt', 'w').write(d); say(f'{name}: {memory()}')
    set_level(150); time.sleep(5); stage('service only')
    open_app(); p = Panel(); p.swipe(True); p.swipe(False); stage('screen open'); sh('input keyevent HOME'); time.sleep(10); stage('left with home')
    sh(f'am send-trim-memory {APP} RUNNING_CRITICAL'); time.sleep(3); stage('asked to trim'); sh(f'am send-trim-memory {APP} COMPLETE'); time.sleep(3); stage('asked to trim all')
    open_app(); stage('open again'); sh('input keyevent BACK'); time.sleep(10); stage('left with back')
    sh(f'kill -10 {pid()}'); time.sleep(3); stage('after a garbage collection')


def start():
    say('--- start: from not running to the first picture, next to Android\'s settings (always half awake) and an empty app')
    stop_app(); prefs(False, 100); sh('logcat -c')
    for app, screen in ((APP, '.MainActivity'), ('com.android.settings', '.Settings'), (LAB, '.Empty')):
        ts = []
        for i in range(5):
            sh(f'am force-stop {app}'); time.sleep(1); ts += re.findall(r'TotalTime: (\d+)', sh(f'am start -W -n {app}/{screen}')); time.sleep(1.5)
        say(f'{app}: {" ".join(ts)} ms')


def reboot():
    """An orderly restart, as from the power menu. Returns once Android says it has started."""
    up = lambda: float((re.findall(r'^([\d.]+) ', sh('cat /proc/uptime', timeout=10)) or ['1e9'])[0])
    before = up(); sh('svc power reboot', timeout=20); t = time.time()
    while time.time() - t < 200:
        time.sleep(3)
        if up() < before and sh('getprop sys.boot_completed', timeout=10).strip() == '1':
            break
    adb('root'); time.sleep(3); adb('wait-for-device')


def restart():
    say('--- restart of the tablet')
    switch_on(); set_level(170); a = step(); reboot(); t = time.time()
    while time.time() - t < 80 and not service_runs():
        time.sleep(2)
    say(f'running {time.time() - t:.0f} s after Android says it has started'); time.sleep(3)
    check('on before, on after a restart', bool(pid()) and service_runs(), f'level {saved_level()}, step {a} -> {step()}')
    play('track', -20); b = tone_db(tape.take(.7)); open_app(); tap('Turn off'); time.sleep(1); c = tone_db(tape.take(.7)); check('and boosting', abs(b - c - 20 * math.log10(1.7)) < .6, f'{b - c:+.2f} dB'); stop_play()
    reboot(); time.sleep(45)
    check('off before: not even started after a restart', not pid(), f'pid {pid()!r}')
    by_hand(200); sh('input keyevent HOME'); time.sleep(1); recents(); swipe_card(); check('swiped away', not pid() and not card()); reboot(); time.sleep(45)
    check('swiped away before: not even started after a restart', not pid(), f'pid {pid()!r}')


PARTS = {'look': look, 'sound': sound, 'sources': sources, 'equalizer': equalizer, 'clean': clean, 'turn': turn, 'off': off, 'keep': keep_on, 'swipe': swipe, 'tidy': tidy, 'front': front, 'cost': cost, 'ram': ram, 'start': start, 'restart': restart}
if __name__ == '__main__':
    device()
    for part in [p for p in os.environ.get('PARTS', 'look,sound').split(',') if p]:
        t = time.time()
        try:
            PARTS[part]()
        except Exception:
            say('BROKEN ' + part + '\n' + traceback.format_exc()); bad.append(part)
        say(f'({part}: {time.time() - t:.0f} s)')
    log = sh('logcat -d -b crash')
    check('no crash in the whole run', APP + ',' not in log and f'Process: {APP}\n' not in log, log[-1500:] if APP in log else '')
    open(f'{OUT}/logcat.txt', 'w').write(sh('logcat -d -v time Swell:V SwellLab:V AudioEffect:V AudioFlinger:W APM_AudioPolicyManager:W AndroidRuntime:E *:S'))
    say('FAILED: ' + ', '.join(bad) if bad else 'ALL PASSED')
    sys.exit(1 if bad else 0)
