#!/usr/bin/env python3
"""The emulator lab: plays sounds in an Android 10 Go emulator, records what comes out of it and measures the level.

Run by .github/workflows/lab.yml. Parts (comma list in PARTS): look, sound, sources, equalizer, clean, turn, off, keep, cost, restart.
Everything is written to out/: results.txt, results.json, pictures and short recordings.
"""
import json, math, os, re, subprocess, sys, threading, time
import numpy as np

OUT = 'out'
APP, LAB = 'com.tj.swell', 'com.tj.swell.lab'
RATE = 48000
os.makedirs(OUT, exist_ok=True)
lines, data, bad = [], {}, []


def say(s=''):
    print(s, flush=True)
    lines.append(s)
    open(f'{OUT}/results.txt', 'w').write('\n'.join(lines) + '\n')


def keep(k, v):
    data[k] = v
    json.dump(data, open(f'{OUT}/results.json', 'w'), indent=1)


def check(name, ok, detail=''):
    say(f"{'PASS' if ok else 'FAIL'}  {name}  {detail}")
    if not ok:
        bad.append(name)


def adb(*a, timeout=60):
    try:
        r = subprocess.run(['adb', *a], capture_output=True, timeout=timeout)
        return (r.stdout + r.stderr).decode('utf8', 'replace').replace('\r', '')
    except subprocess.TimeoutExpired:
        return 'TIMEOUT'


def sh(c, timeout=60):
    return adb('shell', c, timeout=timeout)


# ------------------------------------------------------------------------------------------------ sound

class Tape:
    """Records the emulator's sound from the runner's silent sound card."""

    def __init__(self):
        self.p = subprocess.Popen(['parec', '-d', 'lab.monitor', '--format=s16le', f'--rate={RATE}', '--channels=2',
                                   '--latency-msec=20'], stdout=subprocess.PIPE)
        self.buf = bytearray()
        self.lock = threading.Lock()
        threading.Thread(target=self.run, daemon=True).start()

    def run(self):
        while True:
            b = self.p.stdout.read(3840)
            if not b:
                return
            with self.lock:
                self.buf += b

    def mark(self):
        with self.lock:
            return len(self.buf)

    def take(self, seconds):
        a = self.mark()
        while self.mark() < a + int(seconds * RATE) * 4:
            time.sleep(0.02)
        return self.since(a)

    def since(self, a):
        with self.lock:
            b = bytes(self.buf[a:])
        b = b[:len(b) // 4 * 4]
        return np.frombuffer(b, '<i2').reshape(-1, 2).astype(float) / 32768


def tone_db(x, hz=1000):
    """Level of the tone in dB below full scale: the median over pieces of 50 ms, so that a skip of the emulator does not count."""
    n = RATE // 20; m = len(x) // n * n
    z = (x[:m, 0] * np.exp(-2j * np.pi * hz * np.arange(m) / RATE)).reshape(-1, n).mean(axis=1)
    return 20 * math.log10(max(2 * float(np.median(np.abs(z))), 1e-7))


def jumps(x, hz=1000):
    """The moments (ms) at which the tone skips or stops: pieces of sound that got lost, wherever that happened."""
    m = len(x) // 48 * 48
    z = x[:m, 0] * np.exp(-2j * np.pi * hz * np.arange(m) / RATE)
    z = 2 * z.reshape(-1, 48).mean(axis=1)
    ph = np.unwrap(np.angle(z)); j = np.abs(ph[6:] - ph[:-6]); at, i = [], 0
    while i < len(j):
        if j[i] > .15:
            at.append(int(i + 3)); i += 12
        else:
            i += 1
    return at


def rms_db(x):
    return 20 * math.log10(max(math.sqrt(np.mean(x[:, 0] ** 2)), 1e-7))


def play(source, db=-20, hz=1000, fx=False, extra=''):
    sh(f'am start-foreground-service -n {LAB}/.Player --es source {source} --ef db {db} --ei hz {hz} --ez fx {str(fx).lower()} {extra}')
    time.sleep(1.2)


def play_fx(on):
    """The app that plays switches its own equalizer on or off."""
    sh(f'am start-foreground-service -n {LAB}/.Player --es source equalizer --ez fx {str(on).lower()}')


def stop_play():
    sh(f'am start-foreground-service -n {LAB}/.Player --es source stop')
    time.sleep(.3)


# ------------------------------------------------------------------------------------------------ Swell, as its owner would set it

def pid(p=APP):
    return sh(f'pidof {p}').strip().split(' ')[0]


def prefs(on, level):
    sh(f'mkdir -p /data/data/{APP}/shared_prefs')
    xml = f"<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><boolean name=\\\"on\\\" value=\\\"{str(on).lower()}\\\" /><float name=\\\"level\\\" value=\\\"{level}\\\" /></map>"
    sh(f'echo "{xml}" > /data/data/{APP}/shared_prefs/swell.xml; chown $(stat -c %u:%g /data/data/{APP}) /data/data/{APP}/shared_prefs /data/data/{APP}/shared_prefs/swell.xml; restorecon -R /data/data/{APP}/shared_prefs; chmod 660 /data/data/{APP}/shared_prefs/swell.xml; chmod 771 /data/data/{APP}/shared_prefs')


def stop_app():
    sh(f'am force-stop {APP}')
    time.sleep(.3)


def android_volume(step, stream=3):
    sh(f'am start-foreground-service -n {LAB}/.Player --es source volume --ei stream {stream} --ei step {step}')


def plan_step(level):
    return 15 if level >= 100 else max(1, math.ceil(level * 15 / 100 - .005))


def set_level(level, wait=1.3):
    """Exactly this level, through the saved setting: stop, write, start. Swell only goes back to a saved level if Android's
    own volume still belongs to it, so that comes first."""
    stop_app()
    android_volume(plan_step(level))
    prefs(True, level)
    sh(f'am start-foreground-service -n {APP}/.SwellService')
    time.sleep(wait)


def service(action):
    sh(f'am start-foreground-service -n {APP}/.SwellService -a {action}')


def step():
    m = re.search(r'- STREAM_MUSIC:(.*?)\n- STREAM', sh('dumpsys audio'), re.S)
    m = re.search(r'Current:.*?(\d+)\s*\(speaker\)|streamVolume:(\d+)', m.group(1)) if m else None
    return next((int(g) for g in m.groups() if g), None) if m else None


def saved():
    return sh(f'cat /data/data/{APP}/shared_prefs/swell.xml')


def saved_level():
    m = re.search(r'name="level" value="([\d.E-]+)"', saved())
    return float(m.group(1)) if m else None


def open_app():
    sh(f'am start -W -n {APP}/.MainActivity')
    time.sleep(1.2)


def shot(name):
    with open(f'{OUT}/{name}.png', 'wb') as f:
        f.write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True, timeout=60).stdout)


# The panel on the tablet's screen: 600 wide, status bar 25; the drawing is 565 x 880 units.
class Panel:
    def __init__(self):
        b = re.findall(r'class="com\.tj\.swell\.KnobView|class="android\.widget\.SeekBar"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', ui())
        b = [x for x in b if x[0]]
        self.l, self.t, self.r, self.b = map(int, b[0])
        w, h = self.r - self.l, self.b - self.t
        self.wide = w > h
        dw, dh = (940, 486) if self.wide else (565, 880)
        self.u = min(w / dw, h / dh)
        left, top = (w - dw * self.u) / 2, (h - dh * self.u) / 2
        self.cx = self.l + left + (640 if self.wide else 268.5) * self.u
        self.cy = self.t + top + (238 if self.wide else 470) * self.u

    def at(self, p, r=110):
        a = math.radians(120 + 300 * p)
        return self.cx + r * self.u * math.cos(a), self.cy + r * self.u * math.sin(a)

    def turn(self, a, b, ms=None, r=110):
        """One finger on the knob from position a to b, as an arc."""
        n = max(2, int(abs(b - a) * 300 / 4))
        pts = [self.at(a + (b - a) * i / n, r) for i in range(n + 1)]
        c = [f'input motionevent DOWN {pts[0][0]:.0f} {pts[0][1]:.0f}']
        c += [f'input motionevent MOVE {x:.0f} {y:.0f}' for x, y in pts[1:]]
        c += [f'input motionevent UP {pts[-1][0]:.0f} {pts[-1][1]:.0f}']
        sh('; '.join(c), timeout=120)


    def swipe(self, right=True, ms=1200):
        """A quick stroke over the top half of the knob: about 125 degrees, at the full frame rate."""
        d = 120 * self.u if right else -120 * self.u
        y = self.cy - 62 * self.u
        sh(f'input swipe {self.cx - d:.0f} {y:.0f} {self.cx + d:.0f} {y:.0f} {ms}')


def ui():
    sh('uiautomator dump /sdcard/ui.xml')
    return sh('cat /sdcard/ui.xml')


def tap(desc):
    m = re.search(rf'content-desc="{desc}"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', ui())
    if not m:
        return False
    a, b, c, d = map(int, m.groups())
    sh(f'input tap {(a + c) // 2} {(b + d) // 2}')
    time.sleep(.8)
    return True


def words():
    m = re.search(r'content-desc="(Volume knob[^"]*)"', ui())
    return m.group(1) if m else None


def switch_on():
    """By hand, with the key on the screen: also tells Android to start Swell again after a restart."""
    open_app()
    if not tap('Turn on'):
        tap('Turn off'); tap('Turn on')


def service_runs():
    return f'{APP}/.SwellService' in sh(f'dumpsys activity services {APP}')


def press(key):
    """One step with the volume keys: Android's first press only shows its volume panel."""
    sh(f'input keyevent {key}'); time.sleep(.8); sh(f'input keyevent {key}'); time.sleep(1)


def threads(p):
    """Processor time (ns) and number of wake-ups of every thread, by name and id."""
    s = sh(f'for t in /proc/{p}/task/*; do echo "$(cat $t/comm | tr " " _)-${{t##*/}} $(cat $t/schedstat)"; done')
    return {l.split()[0]: (int(l.split()[1]), int(l.split()[3])) for l in s.splitlines() if len(l.split()) == 4 and l.split()[3].isdigit()}


def ticks(p):
    s = sh(f'cat /proc/{p}/stat').split(')')[-1].split()
    return int(s[11]) + int(s[12]) if len(s) > 12 else None


def memory():
    d = sh(f'dumpsys meminfo {APP}')
    part = {k: int(m.group(1)) // 1024 for k in ('Java Heap', 'Native Heap', 'Code', 'Stack', 'Graphics', 'Private Other', 'System') if (m := re.search(rf'{k}:\s+(\d+)', d))}
    return f'{pss():.1f} MB, of that ' + ', '.join(f'{k} {v}' for k, v in part.items())


def frames(d):
    """Where a frame's time goes: the app's own thread, the drawing thread, all of it."""
    rows = [list(map(int, l.strip(',').split(','))) for l in d.splitlines() if re.match(r'^0,\d{6,}', l)]
    if not rows:
        return 'no frames'
    f = np.array([(r[9] - r[5], r[11] - r[9], r[13] - r[11]) for r in rows if len(r) >= 14]) / 1e6
    return '; '.join(f'{n} {np.median(f[:, i]):.1f} / {np.percentile(f[:, i], 90):.1f}' for i, n in enumerate(('own thread', 'waiting and copying', 'drawing thread')))


def pss(p=APP):
    m = re.search(r'TOTAL\s+(\d+)', sh(f'dumpsys meminfo {p}'))
    return int(m.group(1)) / 1024 if m else None
