# Shared Design Tokens (`Lingnan A`)

`tokens.json` (version 2) defines the single designed **Lingnan A** palette (light and dark) across Web, Android, iOS, and WeChat Mini Program:

- `colors`: 29 light/dark roles: surfaces (`bg`, `surface`, `surface-sunken`, `surface-elevated`, `border`, `divider`), text (`text-1..3`), primary (`primary`, `primary-hover`, `primary-soft`, `primary-ink`, `on-primary`, `band`, `on-band`, `on-band-muted`), Lingnan accent/motif (`illustration`, `kapok`, `kapok-ink`), and status (`danger`, `warning`, `success`, each with `-ink` and `-soft`). Fills, badges, and stripes use the plain role; any text uses the `-ink` role (WCAG AA on both its `-soft` tint and `surface`). `illustration` is intended for motifs at 50–60% opacity.
- `course`: eight muted timetable/category pairs tuned for warm paper and dark ink. `course-N-bg` and `course-N-ink` are the fill and its AA text; `course-N-stripe` is the 4px stripe (hue in light, ink in dark).
- `font` & `fontFamily`: 6 reference font sizes (`28/22/17/15/14/12`), a display-only serif stack (`--font-display`: `"Songti SC","Noto Serif CJK SC","Source Han Serif SC",serif`), `10`-unit card radius, and `16`-unit page spacing.

Run `node design/generate-tokens.mjs` from any working directory to regenerate:

- `frontend/src/styles/design-tokens.generated.css` (CSS custom properties: colours, `rem` type sizes, `--font-display`, `px` radius and spacing)
- `design/generated/GeneratedDesignTokens.kt` (Compose `sp` / `dp` object)
- `design/generated/GeneratedDesignTokens.swift` (SwiftUI `CGFloat` / RGB constants)
- `design/generated/design-tokens.wxss` (`2 rpx` per reference unit for WeChat Mini Program)

Run `node design/generate-tokens.mjs --check` to verify parity without rewriting files. Frontend CI enforces this check on every pull request.

The generated `light` palette models warm Lingnan paper: `#FBF4EC` canvas, `#F1E7DE` card surface, `#FFFDF9` elevated surface, `#2F6B4F` banyan primary and `#C8553D` kapok highlight.

The `dark` palette models nocturnal ink: `#15130F` canvas, `#211E19` card surface, `#2A2620` elevated surface, `#7DBF9E` jade primary and `#E07A5F` kapok highlight.

There is one designed palette (light and dark); selectable accent themes are intentionally absent. Clients layer native Dynamic Type / font scaling on top of these shared roles without hand-editing any generated file.
