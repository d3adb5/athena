#!/usr/bin/env bash
# Writes a 24 dp vector drawable of Athena's icon in one color with a microphone badge (Retroid Tools' Quick Panel
# switch: app/src/main/res/drawable/ic_quick_athena_mic.xml there). Needs python3, rsvg-convert, magick and potrace.
set -euo pipefail
out=${1:?usage: $0 OUT.xml}
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
# Material's mic (Apache 2.0), 24 units; drawn at 0.55 centered on (19.5, 18.6).
mic="M12,14c1.66,0 2.99,-1.34 2.99,-3L15,5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3zM17.3,11c0,3 \
-2.54,5.1 -5.3,5.1S6.7,14 6.7,11H5c0,3.41 2.72,6.23 6,6.72V21h2v-3.28c3.28,-0.48 6,-3.3 6,-6.72h-1.7z"
# store-assets/athena-icon.svg's shapes, all one color, cuts thicker to read at 24 dp, the badge's outline cleared.
python3 - "$tmp/head.svg" "$mic" <<'PY'
import sys
s = 22 / 272; tx = 12 - 216 * s; ty = 1 - 82 * s
mic = sys.argv[2]; badge = '19.5 18.6'
cut = 'fill="none" stroke="#000" stroke-width="9" stroke-linecap="round"'
open(sys.argv[1], 'w').write(f'''<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink"
 viewBox="0 0 24 24" width="1024" height="1024"><defs><g id="half-cuts">
<path d="M168 242 Q186 226 207 241 Q187 255 168 242 Z" fill="#000"/>
<path d="M167 228 Q188 216 208 228 Q210 248 208 266" {cut}/><path d="M146 196 Q172 156 216 154" {cut}/>
<path d="M146 226 Q132 250 146 272 Q156 290 146 312" {cut}/></g>
<mask id="cuts" maskUnits="userSpaceOnUse" x="0" y="0" width="432" height="432">
<rect width="432" height="432" fill="#fff"/><use xlink:href="#half-cuts"/>
<use xlink:href="#half-cuts" transform="translate(432) scale(-1 1)"/><path d="M216 90 L216 110" {cut}/>
<path d="M198 291 Q209 284 216 287 Q223 284 234 291 Q216 304 198 291 Z" fill="#000"/>
<path d="M216 124 L227 142 L216 158 L205 142 Z" fill="#000"/></mask>
<path id="half-hair" d="M152 206 Q120 240 130 284 Q134 310 150 330 Q168 342 182 332 Q190 318 178 300 Q154 264 164 220 Z"/>
</defs><rect width="24" height="24" fill="#fff"/><g transform="translate({tx} {ty}) scale({s})">
<g mask="url(#cuts)" fill="#000"><path d="M190 316 L188 345 Q216 352 244 345 L242 316 Q216 336 190 316 Z"/>
<use xlink:href="#half-hair"/><use xlink:href="#half-hair" transform="translate(432) scale(-1 1)"/>
<path d="M216 180 Q262 182 268 226 Q270 262 248 298 Q232 319 216 320 Q200 319 184 298 Q162 262 164 226 Q170 182 216 180 Z"/>
<path d="M216 84 Q248 86 268 124 Q244 113 216 113 Q188 113 164 124 Q184 86 216 84 Z"/>
<path d="M216 120 Q288 122 298 218 L270 214 Q262 176 216 174 Q170 176 162 214 L134 218 Q144 122 216 120 Z"/>
</g></g><g transform="translate({badge}) scale(0.55) translate(-12 -11.5)">
<path d="{mic}" fill="#fff" stroke="#fff" stroke-width="4.4" stroke-linejoin="round"/></g></svg>''')
PY
rsvg-convert "$tmp/head.svg" -o "$tmp/head.png"
magick "$tmp/head.png" -colorspace gray -threshold 50% "$tmp/head.pbm"
potrace -s --alphamax 1.0 --opttolerance 0.4 -t 4 -u 10 "$tmp/head.pbm" -o "$tmp/head-traced.svg"
python3 - "$tmp/head-traced.svg" "$out" "$mic" <<'PY'
import re, sys
d = ' '.join(' '.join(p.split()) for p in re.findall(r'<path d="([^"]+)"', open(sys.argv[1]).read()))
mic = sys.argv[3]
s = 24 / 1024 * 0.1  # potrace: tenths of a pixel, y up
open(sys.argv[2], 'w').write(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Athena's icon in one color (athena/store-assets/athena-icon.svg, traced) with a microphone badge (Material, Apache 2.0). -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:tint="?android:attr/colorControlNormal"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <group
        android:scaleX="{s:.8f}"
        android:scaleY="-{s:.8f}"
        android:translateY="24">
        <path
            android:fillColor="@android:color/white"
            android:pathData="{d}" />
    </group>
    <group
        android:scaleX="0.55"
        android:scaleY="0.55"
        android:translateX="{19.5 - 12 * 0.55:.3f}"
        android:translateY="{18.6 - 11.5 * 0.55:.3f}">
        <path
            android:fillColor="@android:color/white"
            android:pathData="{mic}" />
    </group>
</vector>
''')
PY
