# Shared Lingnan Illustrations

This directory holds the nine traced line-art SVGs shared across Web, Android, iOS, and WeChat Mini Program.

Paths inherit `currentColor` so each client tints motifs with its theme tokens (`--c-illustration` or `--c-kapok`). Only `skyline.svg` keeps `var(--kapok, #C8553D)` on its kapok sprig.

## Files and Usage

- `rams.svg` — Study empty states (`category="study"`, Five Rams sculpture).
- `qilou.svg` — Campus life empty states (`category="life"`, Lingnan arcade).
- `frangipani.svg` — Community empty states (`category="community"`, frangipani blossom).
- `tower.svg` — Messages, notices, and news empty states (`category="messages"`, Canton Tower).
- `chenjiaci.svg` — Search and lookup with no results (`category="no-results"`, Chen Clan Ancestral Hall).
- `diaolou.svg` — Load and network failure states (`category="error"`, Kaiping diaolou).
- `lion.svg` — Completed actions and done states (`category="done"`, Lingnan lion).
- `kapok.svg` — Seasonal spring accent (1 Feb to 31 Mar, kapok sprig).
- `skyline.svg` — Login background skyline (360x88 composite with kapok accent).

Keep motifs faint and restrained. Function icons remain standard UI icons and must not be replaced by landmarks.

Web bundles byte-identical copies from `frontend/src/assets/illustrations/` so Docker builds scoped to `frontend/` stay self-contained; unit tests verify parity with this directory.
