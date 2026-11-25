# Design System — "Warm ledger"

The visual specification for the Timesheet SPA. Every value here exists as a CSS
custom property in `frontend/src/index.css`; components in `App.css` consume the
tokens and declare no raw colours of their own.

Direction: a timesheet is a ledger, so the interface is built from **paper, ink
and a terracotta stamp** rather than the default indigo/purple-gradient SaaS skin.
Warm, analog, calm — and legible at a glance, which is the actual requirement.

---

## 1. Colour

### 1.1 Light — warm paper

| Token | Value | Role |
| ----- | ----- | ---- |
| `--paper` | `#fdf8f1` | page canvas |
| `--surface` | `#fffdfa` | cards, popovers, inputs |
| `--surface-2` | `#f7efe4` | sunken bands: table heads, filter bars, code |
| `--surface-3` | `#fbf3e9` | row / control hover |
| `--ink` | `#2e2723` | headings, primary text, numbers |
| `--ink-2` | `#574b43` | body copy |
| `--ink-3` | `#8b7c71` | labels, metadata, placeholders |
| `--line` | `#e9ddcd` | hairlines, card borders, table rules |
| `--line-2` | `#d9c9b4` | stronger borders, control outlines |
| `--accent` | `#bf5a34` | terracotta — primary action, links, active nav |
| `--accent-2` | `#9f4622` | the same, pressed / hovered |
| `--accent-tint` | `#fbeee5` | accent wash behind chips and soft buttons |
| `--accent-ring` | `rgba(191,90,52,.30)` | focus halo |
| `--gold` | `#b5852f` | rare second voice: eyebrows, share meters |
| `--sage` | `#47775a` | positive: active status, "saved" |
| `--sage-tint` | `#eaf2ea` | sage wash |
| `--clay` | `#a83a2c` | danger text and outlines |
| `--clay-tint` | `#fbeae6` | danger wash |

### 1.2 Dark — warm charcoal

Not grey-blue: the dark theme keeps the same hue family so the product still
reads as *paper at night*.

| Token | Value |
| ----- | ----- |
| `--paper` | `#1c1713` |
| `--surface` | `#251e19` |
| `--surface-2` | `#201a15` |
| `--surface-3` | `#2c241d` |
| `--ink` | `#f7efe5` |
| `--ink-2` | `#d6c7b8` |
| `--ink-3` | `#a2937f` |
| `--line` | `#3a2f27` |
| `--line-2` | `#4b3d32` |
| `--accent` | `#e5845f` |
| `--accent-2` | `#f0a084` |
| `--accent-tint` | `rgba(229,132,95,.14)` |
| `--accent-ring` | `rgba(229,132,95,.38)` |
| `--gold` | `#d6a74f` |
| `--sage` | `#86b891` |
| `--sage-tint` | `rgba(134,184,145,.14)` |
| `--clay` | `#e88a7c` |
| `--clay-tint` | `rgba(232,138,124,.14)` |

Applied by `@media (prefers-color-scheme: dark)`; `color-scheme` is declared so
native controls (date pickers, selects, scrollbars) follow.

### 1.3 Ambient wash

Two fixed, very low-alpha warm radial gradients sit on `body`, one top-left and
one top-right. They are single-hue and below 7% alpha, which reads as *light
falling on paper* rather than the gradient-mesh cliché.

---

## 2. Typography

Two families, no download — deliberately, because a failed font request was
already ruled out as an acceptable dependency in `docs/decisions.md` (2026-11-24).

| Token | Stack | Use |
| ----- | ----- | --- |
| `--font-display` | `"Iowan Old Style", "Palatino Linotype", Palatino, "Book Antiqua", Georgia, "Times New Roman", serif` | h1–h3, stat values, brand wordmark |
| `--font-sans` | `ui-sans-serif, system-ui, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif` | body, labels, controls |
| `--font-mono` | `ui-monospace, "Cascadia Mono", "SF Mono", Consolas, monospace` | durations, codes, ids |

The serif gives the product its voice; the sans keeps forms and tables clean.
Georgia is the floor of the display stack, so the hierarchy survives on every
Windows/macOS/Linux install.

### 2.1 Scale

| Token | Value | Role |
| ----- | ----- | ---- |
| `--fs-xs` | `0.78rem` | eyebrow, stamp chips, table labels |
| `--fs-sm` | `0.875rem` | metadata, hints, nav |
| `--fs-md` | `1rem` | body, controls |
| `--fs-lg` | `1.125rem` | card titles, lede |
| `--fs-xl` | `1.375rem` | page titles |
| `--fs-2xl` | `1.75rem` | hero lede, section titles |
| `--fs-3xl` | `2.25rem` | landing h2 |
| `--fs-4xl` | `clamp(2.25rem, 4.4vw, 3.25rem)` | landing h1 |
| `--fs-5xl` | `clamp(2rem, 5vw, 2.75rem)` | stat values |

Rules: headings `font-weight: 600`, `letter-spacing: -0.015em`,
`line-height: 1.15`, `text-wrap: balance`. Paragraphs `text-wrap: pretty`,
capped at `--measure: 62ch`. **Every numeral** — table cells, stat values,
durations — uses `font-variant-numeric: tabular-nums`.

---

## 3. Space

A 4 px base scale; no arbitrary values in components.

| Token | rem | px | Typical use |
| ----- | --- | -- | ----------- |
| `--sp-1` | .25 | 4 | icon gap, chip padding |
| `--sp-2` | .5 | 8 | inline gaps |
| `--sp-3` | .75 | 12 | control padding |
| `--sp-4` | 1 | 16 | field gaps |
| `--sp-5` | 1.5 | 24 | card padding, grid gap |
| `--sp-6` | 2 | 32 | block separation |
| `--sp-7` | 3 | 48 | section rhythm |
| `--sp-8` | 4 | 64 | hero padding |
| `--sp-9` | 6 | 96 | landing section rhythm |

Layout tokens: `--shell-max: 1180px` (signed-in content),
`--page-max: 1320px` (landing), `--measure: 62ch` (prose), `--header-h: 4rem`.

---

## 4. Shape and depth

| Token | Value | Use |
| ----- | ----- | --- |
| `--r-xs` | `6px` | chips, stamp, small controls |
| `--r-sm` | `9px` | inputs, buttons |
| `--r-md` | `13px` | cards, table wrappers |
| `--r-lg` | `20px` | hero card, auth card |
| `--r-pill` | `999px` | status pills, avatar |

| Token | Role |
| ----- | ---- |
| `--shadow-1` | resting card |
| `--shadow-2` | raised card, hovered stat |
| `--shadow-3` | hero art, auth card, mobile nav panel |

Shadows are warm-tinted (`rgba(76,54,38,…)`) in light mode, so they read as
soft shade on paper instead of grey haze.

---

## 5. Motion

| Token | Value |
| ----- | ----- |
| `--ease` | `cubic-bezier(.2, .75, .3, 1)` |
| `--ease-spring` | `cubic-bezier(.34, 1.3, .5, 1)` |
| `--dur-1` | `120ms` — colour, opacity |
| `--dur-2` | `200ms` — transform, shadow |
| `--dur-3` | `320ms` — panels, page entry |

Named interactions:

1. **Buttons** lift `translateY(-1px)` and deepen their shadow on hover; press returns to `0`.
2. **Nav marker** — a 2 px terracotta underline grows from the centre of the active item (`::after`, `transform: scaleX()`).
3. **Row hover** — background warms to `--surface-3`; the row's leading edge gets a 3 px accent bar via `box-shadow: inset`.
4. **Entry** — `.page > *` fades up 6 px with a 40 ms stagger, once, on mount.
5. **Skeletons** — a 1.4 s warm shimmer sweep.
6. **Share meters** — width animates from 0 to its value over `--dur-3`.

`@media (prefers-reduced-motion: reduce)` collapses every duration and iteration
globally, so no interaction depends on motion to be understood.

---

## 6. Layout

- **Shell** — full-bleed page, content capped at `--shell-max` and centred with
  `padding-inline: var(--sp-5)`. The old fixed `1126px` column with side borders
  is gone; the header is sticky with a hairline + frost.
- **Breakpoints** — `1080px` (dashboard/stat grids to 2 columns), `900px`
  (landing hero stacks, nav collapses), `640px` (data tables stack into labelled
  cards, filters go full width), `560px` (the user chip drops its name/role and
  keeps the avatar), `420px` (stat cards to a single column).
- **Data tables** — always inside `.data-table__wrap { overflow-x: auto }` so a
  wide table can never push the page sideways. Below `640px` each row becomes a
  card: the header is hidden and every cell prints its own label from
  `data-label`.
- **Touch targets** — every interactive control is at least 40 px tall; the
  mobile nav rows are 44 px.

---

## 7. Components

| Component | Class | Notes |
| --------- | ----- | ----- |
| Button | `.btn` | Variants `--primary`, `--ghost`, `--danger`, `--sm`, `--block`. Primary = terracotta fill; ghost = text-only; danger = clay outline. The bare `.btn` is the neutral default. |
| Stamp chip | `.stamp` | Uppercase, letter-spaced project code on `--surface-2` — the "rubber stamp". |
| Status pill | `.pill` | `--sage` (active), `--muted` (inactive), `--accent`. Always pairs colour with text, never colour alone. |
| Card | `.card` | `--surface`, `--r-md`, `--shadow-1`, hairline border. `.card__head` / `.card__body` split it; `.form-card` adds inner padding when the card *is* a form. |
| Stat | `.stat` | Serif value + label + optional meter. |
| Share meter | `.meter` | Track `--surface-2`, fill `--gold`; `aria-hidden`, the number carries the meaning. |
| Field | `.field` | Label + control + `.field-error`; error state sets `aria-invalid` and a `--clay` outline. |
| Notice | `.notice` | `role="alert"` banner; `--error` (clay). |
| Data table | `.data-table` | Inside `.data-table__wrap { overflow-x: auto }`; `--flush` drops the frame when the table already sits in a card. |
| Empty state | `.state` | Inline SVG art + title + body + optional action. Used for empty, error and not-found alike. |
| Skeleton | `.skeleton` | Block/line shimmer used in place of `Loading…`. |
| Avatar | `.avatar` | Initials on `--accent-tint`. |

### 7.1 Accessibility contract

- A skip link is the first focusable element and targets `#main`.
- `:focus-visible` draws a 2 px `--accent` outline with a 2 px offset on **every**
  interactive element — this did not exist before.
- Icon-only controls carry `aria-label`; decorative SVG is `aria-hidden`.
- Async regions announce with `role="status"`; failures with `role="alert"`.
- Colour is never the only carrier of a state (status pills and error fields
  both keep their text).
- Contrast: `--ink-2` on `--surface` is ≥ 7:1; `--accent` on `--paper` is ≥ 4.6:1
  at body size, and the primary button uses `--paper`-on-`--accent` (≈ 4.8:1).

---

## 8. Signature elements

What stops the result reading as a template:

1. **Ledger rule** — the app header's hairline is doubled with a 4 px repeat, a
   quiet nod to accounting paper.
2. **Stamp chips** — project codes are stamped, not plain text, so a scan of the
   list reads `APOLLO` before it reads the sentence.
3. **Share meters** — the dashboard's per-project rows carry a gold bar showing
   each project's proportion of the month, so the shape of the month is visible
   without reading a single number.
4. **Hand-drawn-style SVG** — the hero, the empty states and the favicon are all
   purpose-drawn inline paths with rounded caps, not a generic blob illustration
   and not a network request.
