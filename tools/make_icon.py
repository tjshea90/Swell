#!/usr/bin/env python3
"""Draws the launcher icon from the same ring of dots as the screen: python3 tools/make_icon.py"""
import math, os
RES = os.path.join(os.path.dirname(__file__), '..', 'app', 'src', 'main', 'res')
AT = [0, .30, .42, .60, .70, .85, 1]
LIGHT = ['7CCBF2', 'D3ECF2', 'F4EAD2', 'FFD27A', 'FFA53C', 'FF6A2B', 'FF3B1F']


def color(t):
    for i in range(1, len(AT)):
        if t <= AT[i]:
            f = (t - AT[i - 1]) / (AT[i] - AT[i - 1])
            a, b = [[int(h[k:k + 2], 16) for k in (0, 2, 4)] for h in (LIGHT[i - 1], LIGHT[i])]
            return ''.join('%02X' % round(x + (y - x) * f) for x, y in zip(a, b))
    return LIGHT[-1]


def dot(x, y, r):
    return f'M{x - r:.2f},{y:.2f}a{r:.2f},{r:.2f} 0 1,0 {2 * r:.2f},0a{r:.2f},{r:.2f} 0 1,0 {-2 * r:.2f},0'


def ring(cx, cy, r0, columns, gap, size, grow):
    out = []
    for i in range(columns):
        t = i / (columns - 1)
        a = math.radians(120 + 300 * t)
        edge = grow * t ** 1.3
        r = 0
        while r <= edge:
            out.append((t, dot(cx + (r0 + r) * math.cos(a), cy + (r0 + r) * math.sin(a), size(t))))
            r += gap
    return out


HEAD = '<?xml version="1.0" encoding="utf-8"?>\n<!-- Made by tools/make_icon.py -->\n'
NS = 'xmlns:android="http://schemas.android.com/apk/res/android"'

cx, cy, k = 53.0, 54.0, 17.0
p = [f'    <path android:fillColor="#{color(t)}" android:pathData="{d}" />' for t, d in ring(cx, cy, 22.2, 27, 4.5, lambda t: .95 + 1.05 * t, 9.4)]
a = math.radians(120 + 300 * .80)
x1, y1, x2, y2 = [v for r in (8.2, 13.2) for v in (cx + r * math.cos(a), cy + r * math.sin(a))]
fg = f'''{HEAD}<vector {NS} xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
{chr(10).join(p)}
    <path android:pathData="{dot(cx, cy, k + 1)}" android:fillColor="#0A0B0C" />
    <path android:pathData="{dot(cx, cy, k)}">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="{cx - 8}" android:startY="{cy - k}" android:endX="{cx + 7}" android:endY="{cy + k}">
                <item android:offset="0" android:color="#E4E7EA" />
                <item android:offset="0.4" android:color="#6C7075" />
                <item android:offset="0.75" android:color="#2B2D31" />
                <item android:offset="1" android:color="#83878D" />
            </gradient>
        </aapt:attr>
    </path>
    <path android:pathData="{dot(cx, cy, k - 1.1)}">
        <aapt:attr name="android:fillColor">
            <gradient android:type="sweep" android:centerX="{cx}" android:centerY="{cy}">
                <item android:offset="0" android:color="#2C2E32" />
                <item android:offset="0.14" android:color="#55585D" />
                <item android:offset="0.27" android:color="#2A2C30" />
                <item android:offset="0.5" android:color="#24262A" />
                <item android:offset="0.68" android:color="#74787D" />
                <item android:offset="0.84" android:color="#33363A" />
                <item android:offset="1" android:color="#2C2E32" />
            </gradient>
        </aapt:attr>
    </path>
    <path android:pathData="M{x1:.2f},{y1:.2f}L{x2:.2f},{y2:.2f}" android:strokeColor="#FFB08A" android:strokeWidth="2.4" android:strokeLineCap="round" />
</vector>
'''
bg = f'''{HEAD}<vector {NS} xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="radial" android:centerX="{cx + 12}" android:centerY="{cy}" android:gradientRadius="62">
                <item android:offset="0" android:color="#4A2314" />
                <item android:offset="0.55" android:color="#1F1513" />
                <item android:offset="1" android:color="#101214" />
            </gradient>
        </aapt:attr>
    </path>
</vector>
'''
mono = ''.join(d for t, d in ring(cx, cy, 22.2, 27, 4.5, lambda t: .95 + 1.05 * t, 9.4)) + dot(cx, cy, k)
one = f'''{HEAD}<vector {NS}
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="#FFFFFF" android:pathData="{mono}" />
</vector>
'''
icon = f'''{HEAD}<adaptive-icon {NS}>
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
'''
st = ''.join(d for t, d in ring(12, 12, 9.1, 13, 99, lambda t: .55 + .95 * t, 0)) + dot(12, 12, 5.4)
status = f'''{HEAD}<vector {NS}
    android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">
    <path android:fillColor="#FFFFFF" android:pathData="{st}" />
</vector>
'''


def small(path):
    return f'''{HEAD}<vector {NS}
    android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">
    <path android:strokeColor="#FFFFFF" android:strokeWidth="2" android:strokeLineCap="round" android:pathData="{path}" />
</vector>
'''


for name, body in {
    'drawable/ic_launcher_foreground.xml': fg, 'drawable/ic_launcher_background.xml': bg, 'drawable/ic_launcher_monochrome.xml': one,
    'mipmap-anydpi-v26/ic_launcher.xml': icon, 'drawable/ic_status.xml': status, 'drawable/ic_quieter.xml': small('M6,12h12'),
    'drawable/ic_louder.xml': small('M6,12h12M12,6v12'), 'drawable/ic_off.xml': small('M12,4v7M7.5,6.8a7,7 0 1,0 9,0'),
}.items():
    with open(os.path.join(RES, name), 'w') as f:
        f.write(body)
