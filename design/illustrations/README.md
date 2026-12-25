# Shared Lingnan Illustrations

This directory holds the nine traced line drawings shared across Web, Android, iOS, and WeChat Mini Program. They are the only source: never edit a coloured copy.

Paths inherit `currentColor`, so a client can tint a drawing with its theme tokens. Only `skyline.svg` keeps `var(--kapok, #C8553D)` on its kapok sprig.

## Files and Usage

- `rams.svg` — Five Rams sculpture: far landmark, delivery header, study empty states.
- `qilou.svg` — Lingnan arcade: the street of the main scenery, marketplace header, campus life empty states.
- `frangipani.svg` — Frangipani blossom: secrets header, community empty states.
- `tower.svg` — Canton Tower: far landmark, topics header, message empty states.
- `chenjiaci.svg` — Chen Clan Ancestral Hall: centre of the main scenery, photo header, no-result states.
- `diaolou.svg` — Kaiping diaolou: lost and found header, load failures.
- `lion.svg` — Lingnan lion: dating header, default avatar, completed states.
- `kapok.svg` — Kapok sprig: confession wall header, spring accent from 1 Feb to 31 Mar.
- `skyline.svg` — Skyline composite for clients that do not draw the layered scenery.

## Rules

- Scenery belongs to page headers, the login page and empty states. Function entries use plain line icons and must not use landmarks.
- Each module header has its own landmark; do not repeat one across modules.
- Text never sits on a drawing. Keep copy in the sky or on a plain surface.
- The Web colours the drawings with `design/generate-illustrations.mjs`; see `design/README.md`.
