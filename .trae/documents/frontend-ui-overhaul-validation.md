# Frontend UI/UX Overhaul — Validation Report

Status: **complete**
Date: 2026-11-25
Scope: `frontend/` only. No backend, API-contract, PRD-behaviour or routing change.
Companion documents: [`frontend-ui-overhaul-plan.md`](./frontend-ui-overhaul-plan.md) (the plan),
[`../../docs/design-system.md`](../../docs/design-system.md) (the specification).

---

## 1. Audit findings → resolution

The audit that opened the work (§1 of the plan) found eight defects. Each is now closed:

| # | Finding | Resolution |
| - | ------- | ---------- |
| A1 | Accent was `#aa3bff`, the default "AI purple", with no semantic palette | Replaced with the "warm ledger" palette: terracotta `#bf5a34` accent, gold `#b5852f` second voice, sage/clay semantics. `index.css` §1. |
| A2 | `#root` was a hard `1126px` centre column with side borders and `text-align: center` | `#root` is now a full-height flex column; content is capped by `--shell-max`/`--page-max` inside `.app-main`. |
| A3 | One system font, no type scale, no display face | Three stacks (`--font-display`/`--font-sans`/`--font-mono`) and a nine-step scale (`--fs-xs`…`--fs-5xl`), no download. |
| A4 | **No `:focus-visible` rule existed anywhere** | A global ring: `:where(a, button, input, select, textarea, summary, [tabindex]):focus-visible { outline: 2px solid var(--accent); outline-offset: 2px }`. |
| A5 | Loading/empty/error states were bare sentences | Every async branch now renders a skeleton (`role="status" aria-busy`), an `EmptyState`, or a `.notice--error` (`role="alert"`). |
| A6 | Six-column tables overflowed on phones; the nav had no small-screen mode | `.data-table__wrap` scrolls horizontally, and below 640 px each row becomes a labelled card via `data-label`. The nav collapses into an `inert` drawer below 900 px. |
| A7 | Five table/button/form blocks were re-declared in CSS | One component layer in `App.css`; the duplicated blocks are gone. |
| A8 | Unreferenced template leftovers shipped (`assets/hero.png`, `assets/{react,vite}.svg`, `public/icons.svg`) | Deleted. Their unreferenced status was confirmed by search before removal. The purple Vite-bolt favicon was replaced with the warm brand mark. |

---

## 2. Files changed

**New**
- `frontend/src/components/Logo.tsx`, `frontend/src/components/EmptyState.tsx`
- `docs/design-system.md`, `.trae/documents/frontend-ui-overhaul-plan.md`, this report

**Rewritten**
- `frontend/src/index.css` — tokens, reset, base type, focus ring, motion guard, utilities
- `frontend/src/App.css` — the single component layer
- `frontend/index.html` — description, `color-scheme`, `theme-color` (light + dark), `viewport-fit=cover`
- `frontend/public/favicon.svg` — warm brand mark

**Restructured (markup only)**
- `components/AppShell.tsx`; `features/{auth,landing,home,timesheets,reports,users}/*`; `features/projects/ProjectSelect.tsx`

**Deleted**
- `frontend/src/assets/hero.png`, `frontend/src/assets/react.svg`, `frontend/src/assets/vite.svg`, `frontend/public/icons.svg`

`frontend/src/router.tsx` and `frontend/package.json` are **unchanged** — no new dependency, no route-table change.
(The plan anticipated a router wrapper element for the skip-link target; `AppShell`'s own `<main id="main">` already provides it, so that change was dropped.)

---

## 3. Functional freeze

The override is presentational. Verified preserved:

- Every `useState` / `useEffect` / `useCallback`, the owned-entry `editable` gate, the two-step
  delete, the admin-only user filter and every API call are unchanged.
- The timesheet owner still comes from the session, never the request body; `userId` is only sent
  when the caller is an Admin (FR-REPORT-02).
- Admin **read** of others' timesheets/reports is still the only admin privilege; update/delete
  remain owner-only (the detail page gates on the server's `editable` flag).
- Admin-only controls (the user screen, the report's user filter) remain hidden from a User, and the
  plan's note stands: hiding is only the visible half — the server re-checks the role (FR-USER-02).
- Server-supplied messages for 400/403/404/409 are still shown verbatim rather than replaced.
- Two labels moved cosmetically: the duration field's unit ("Duration (minutes)" → "Duration" plus a
  hint) and the report total sentence. No value or rule changed.

---

## 4. Verification — commands actually run

> **Environment note.** `npm run lint` and `npm run build` were blocked by a sandbox restriction on
> the `rtk` history database (`C:\Users\aldyi\AppData\Local\rtk\history.db-wal`), not by the code.
> The underlying binaries were run directly instead, which is what the npm scripts invoke.

**Lint** — `.\node_modules\.bin\oxlint.cmd` (the `lint` script's binary):

```
Found 0 warnings and 0 errors.
Finished in 34ms on 30 files with 116 rules using 12 threads.
```

**Type check** — `.\node_modules\.bin\tsc.cmd -b` (the first half of the `build` script): exit code
`0`, no diagnostics. Strict mode with `noUnusedLocals`, `noUnusedParameters`, `erasableSyntaxOnly`
and `verbatimModuleSyntax`; no `any` introduced.

**Production build** — `.\node_modules\.bin\vite.cmd build`:

```
✓ 49 modules transformed.
dist/index.html                   1.04 kB │ gzip:   0.55 kB
dist/assets/index-CjqUJB_g.css   24.40 kB │ gzip:   5.35 kB
dist/assets/index-CprDab7V.js   356.71 kB │ gzip: 108.00 kB
✓ built in 205ms
```

### 4.1 Bundle delta vs. the pre-overhaul baseline

| Artifact | Before | After | Δ raw | Δ gzip |
| -------- | ------ | ----- | ----- | ------ |
| `index.html` | 0.45 kB (0.29) | 1.04 kB (0.55) | +0.59 kB | +0.26 kB |
| CSS | 10.64 kB (2.23) | 24.40 kB (5.35) | +13.76 kB | +3.12 kB |
| JS | 340.38 kB (104.79) | 356.71 kB (108.00) | +16.33 kB | +3.21 kB |
| build time | 663 ms | 205 ms | — | — |

Reading of the delta — no regressions, and the cause of each line:

- **HTML +0.6 kB** is the new `<meta>` block (description, `color-scheme`, two `theme-color`).
- **CSS +13.8 kB raw / +3.1 kB gzip** is the cost of having a design system at all — before, five
  blocks were duplicated and there were no tokens, states, or dark theme. It is one file, no
  download, and gzips to 5.35 kB end-to-end.
- **JS +16.3 kB raw / +3.2 kB gzip** is the redesigned markup plus the two shared components
  (`Logo`, `EmptyState`) that are now used on every screen. Nothing new was added to
  `package.json`; React, React DOM and React Router are the same versions as before.
- **Build time** varies run to run (an intermediate run measured 282 ms, the final 205 ms, the
  baseline 663 ms); it is not a meaningful signal at this size and is reported only for
  completeness.

No network request is introduced: there are no web fonts and no image URLs — every visual asset is
inline SVG or CSS, which carries forward the recorded lesson in `docs/decisions.md` (2026-11-24).

---

## 5. Accessibility

The contract is written out in `docs/design-system.md` §7.1. What is verifiable in the source:

- A **skip link** is the first focusable element and targets `#main` (present in `AppShell.tsx`).
- A **global `:focus-visible` ring** exists where previously there was none.
- Async regions announce with `role="status"`; failures with `role="alert"`; decorative SVG is
  `aria-hidden`; icon-only controls carry `aria-label`.
- The collapsed mobile nav is `inert`, so a closed drawer is not reachable by Tab or a screen
  reader.
- **Invalid fields** carry `aria-invalid` and link their message with `aria-describedby` — all four
  timesheet fields, including the project select, now do this.
- **Colour is never the sole signal**: status pills keep their text ("Active"/"Inactive") beside the
  dot, and an invalid field keeps its message.
- `@media (prefers-reduced-motion: reduce)` collapses every duration and iteration globally.
- **Contrast** ratios are documented in `docs/design-system.md` §7.1, derived from the token values.
  They are *not* machine-verified (see §8).

---

## 6. Originality — what stops it reading as a generic template

1. **One metaphor, not a pile of flourishes.** The direction is recorded in `docs/decisions.md`
   (2026-11-24): a categorical refusal of the generic indigo/purple-gradient skin, with the "warm
   ledger" metaphor supplying one coherent set of choices instead of unrelated flourishes.
2. **Paper, not haze.** The canvas is warm cream with two single-hue radial washes below 7% alpha,
   sized to the document so nothing repaints on scroll.
3. **A stamp, not an icon.** Project codes render as letter-spaced rubber-stamp chips, so a scan of
   the list reads `APOLLO` before it reads the sentence around it.
4. **Shape before number.** The dashboard's per-project rows carry a gold share meter, so the shape
   of the month is visible without reading a single figure.
5. **Purpose-drawn art.** The landing hero is a bound ledger page — punched holes, a single
   accent-coloured ruled margin, dotted rules, four written entries with duration chips, a ruled-off
   day total, and an angled "LOGGED" stamp overlapping the page edge. It repeats the product's own
   signature elements rather than importing an unrelated "abstract shapes" illustration.
6. **No placeholders.** There are no stock photos, no generic "feature icon" grids, no gradient
   dashboard mock-ups, and no remote image or font requests.

---

## 7. Responsive behaviour

| Breakpoint | Change |
| ---------- | ------ |
| ≤ 1080 px | Stat grids drop to 2 columns |
| ≤ 900 px | Landing hero stacks (art first); nav collapses into the drawer |
| ≤ 640 px | Data tables become labelled cards; filters go full width; page head stacks |
| ≤ 560 px | The user chip drops its name/role and keeps the avatar |
| ≤ 420 px | Stat cards become a single column |

Every interactive control is at least 40 px tall; the mobile nav rows are 44 px.

---

## 8. What was **not** done — stated plainly

1. **Usability testing with representative users was not run.** There are no users to recruit or
   observe from here, and the environment cannot host a facilitated session. No test result is being
   implied. §9 supplies a ready-to-run facilitator script so a human can run one and record the
   outcome honestly.
2. **No automated frontend tests were added.** `vitest` remains deferred by the recorded decision;
   the redesign therefore rests on the type checker, the linter, the production build (§4) and a
   manual walkthrough (§9). This matches the project rule that nothing be claimed as tested unless
   it was actually run.
3. **No browser-based visual or performance measurement was taken.** No Lighthouse/WebPageTest trace,
   no screenshot diff, and no interaction-timing capture — none of those tools are available here,
   and a static build did not exist as a runnable server in this pass. The performance signal in
   §4.1 is the build output only; it is *not* a Lighthouse score.
4. **Contrast ratios are declared, not machine-verified.** The ratios in `docs/design-system.md`
   §7.1 are derived from the token values; no automated contrast checker was run.
5. **CSS class mismatches are not type-checked.** `tsc` cannot see a class name that has no rule, so
   the vocabulary was checked by hand: the class names introduced or reused this pass
   (`form-card`, `data-table__wrap--flush`, `user-cell__meta`, `user-cell__email`,
   `select--compact`, `pill--sage`, `pill--muted`, `pill__dot`, `meter__fill`, `stat__value--accent`,
   `report__summary`, `project-list`, `state__art--muted`, …) were each confirmed to resolve to a
   rule in `App.css`. Two inert modifiers found mid-flight (`data-table__wrap--flush`, `form-card`)
   and one missing rule pair (`user-cell__meta`/`__email`) were defined as part of F7.
6. **No light/dark toggle was added.** Both themes are specified and follow the OS setting; a switch
   would add persistence state for no requirement.

---

## 9. How to verify by hand

Start the app (`npm run dev` in `frontend/`, with the backend on `:8080`) and check:

1. **First impression** — `/` renders the ledger-page hero with no network image request
   (Network tab shows only JS/CSS/favicon).
2. **Keyboard** — press Tab once on any page: the "Skip to content" link appears and jumps to the
   main region. Every control shows the 2 px terracotta focus ring.
3. **Theme** — toggle the OS between light and dark; canvas, ink and accent all move to the warm
   charcoal palette, and native controls (date picker, select) follow.
4. **Responsive** — narrow to < 900 px: the nav becomes a Menu button that opens a drawer; press Tab
   with it closed and the links are skipped (`inert`). Narrow to < 640 px on `/timesheets`: each row
   becomes a card with its column label printed beside each value.
5. **States** — on `/dashboard`, `/timesheets`, `/reports` and `/users`, a slow/blocked API shows a
   shimmer skeleton, not a bare "Loading…"; an empty result shows the designed empty state; a failed
   call shows the server's message in a clay error notice.
6. **Reduced motion** — enable the OS "reduce motion" setting; button lifts, the nav marker grow and
   the page entry all become instant.
7. **Flow walkthrough (facilitator script)** — ask a colleague to, without help: sign in, record an
   entry, find it in the list, open it, edit it, delete it, read the report, and (as an Admin) create
   a user and change a role. Note where they hesitate, and whether the interface "felt warm" (the
   stated goal) versus merely working.

---

## 10. PRD IDs and assumptions

- **Screens restyled (behaviour unchanged):** FR-USER-01/02, FR-TIME-01/02/03/04, FR-REPORT-01/02.
- **Assumption:** the PRD specifies no visual design, so every colour, type, spacing and motion
  choice here is a design decision recorded in `docs/design-system.md`, not a PRD requirement. No
  PRD rule, status code, role gate or route was altered to make a screen look better.
- **Assumption:** `h:mm` totals are shown exactly as the backend returns them; the report's sentence
  around them was re-laid-out but the figures were not reformatted.
