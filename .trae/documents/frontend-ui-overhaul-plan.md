# Frontend UI/UX Overhaul — Implementation Plan

Status: **executed** (see `frontend-ui-overhaul-validation.md` for the result)
Date: 2026-11-25
Scope: `frontend/` only. No backend, API-contract, PRD-behaviour or routing change.

## 1. Why

The functional phases (P0–P9) left the UI as a *working* Vite-template skin:

| # | Finding | Evidence |
| - | ------- | -------- |
| A1 | The accent is `#aa3bff`, the default "AI purple", with no semantic palette beside it | `index.css` `--accent` |
| A2 | `#root` is a hard `1126px` centre column with side borders and `text-align: center` | `index.css` `#root` |
| A3 | One system font, no type scale, no display face | `--sans` / `--heading` are identical |
| A4 | **No `:focus-visible` rule exists anywhere** | grep of `*.css` |
| A5 | Loading, empty and error states are bare sentences | every page's `Loading…` branch |
| A6 | Six-column tables overflow on phones; the nav has no small-screen mode | `AppShell.tsx`, `.timesheet-table` |
| A7 | Five table/button/form blocks are re-declared in CSS | `App.css` |
| A8 | Unreferenced template leftovers ship in the bundle context | `assets/hero.png`, `assets/{react,vite}.svg`, `public/icons.svg`, `public/favicon.svg` |

## 2. Design direction — "Warm ledger"

A timesheet is a ledger. The metaphor gives one coherent set of choices instead of
a pile of unrelated flourishes, and it is the opposite of the generic
indigo/purple-gradient SaaS skin.

| Axis | Choice |
| ---- | ------ |
| Mood | Warm, analog, approachable — paper, ink, terracotta stamp |
| Canvas | Warm cream (`#fdf8f1`) with two very low-alpha warm radial washes, fixed |
| Ink | Warm near-black (`#2e2723`), never pure `#000` |
| Accent | Terracotta (`#bf5a34`); gold (`#b5852f`) as a rare second voice |
| Semantics | Sage `#47775a` for active/positive, clay `#a83a2c` for danger |
| Display type | Warm serif stack (Georgia-class), no download |
| Body type | System sans; **tabular figures** for every number |
| Signature | Project codes as rubber-stamp chips, proportional share meters on the dashboard, ledger double-rule on the app header, hand-drawn-style inline SVG icons |
| Motion | 120/200/320 ms, one easing family, fully disabled under `prefers-reduced-motion` |

No web fonts and no image requests are introduced — the earlier lesson from the
remote hero image (`docs/decisions.md`, 2026-11-24) is carried forward: every
visual asset is inline SVG or CSS.

## 3. Files touched

**New**
- `frontend/src/components/Logo.tsx` — brand mark + wordmark, inline SVG, theme-aware.
- `frontend/src/components/EmptyState.tsx` — icon + title + body + optional action, used by every empty/error surface.
- `docs/design-system.md` — the token and component specification.
- `.trae/documents/frontend-ui-overhaul-plan.md`, `…-validation.md` — this plan and its result.

**Rewritten**
- `frontend/src/index.css` — tokens (light + dark), reset, base type, focus ring, motion guard, utilities.
- `frontend/src/App.css` — one component layer replacing the duplicated blocks.
- `frontend/index.html` — description, `theme-color`, viewport hardening.
- `frontend/public/favicon.svg` — the warm brand mark replaces the purple Vite bolt.

**Restructured (markup only — no logic, no API call, no route change)**
- `components/AppShell.tsx` — real header, mobile nav, skip link, user chip.
- `features/auth/{LoginPage,AccessDeniedPage,SessionProvider}.tsx`
- `features/landing/LandingPage.tsx`
- `features/home/DashboardPage.tsx`
- `features/timesheets/{TimesheetListPage,TimesheetDetailPage,TimesheetForm}.tsx`
- `features/reports/ReportPage.tsx`
- `features/users/{UserListPage,UserCreateForm}.tsx`
- `features/projects/ProjectSelect.tsx`

**Deleted** — unreferenced template leftovers (`assets/hero.png`, `assets/react.svg`, `assets/vite.svg`, `public/icons.svg`).

`router.tsx` is **unchanged**: the skip-link target (`#main`) lives inside `AppShell`'s own `<main>`, so the wrapper element this plan anticipated was never needed.

## 4. Phases

| Phase | Work | Exit check |
| ----- | ---- | ---------- |
| **F0** | Audit + baseline capture | baseline bundle recorded in the validation report |
| **F1** | Design tokens: colour, space, radius, type, motion, layout; reset; focus ring; reduced-motion guard | `npm run build` clean |
| **F2** | Shell: header, ledger rule, nav with animated active marker, mobile drawer, skip link, avatar chip, footer | keyboard tab order reaches skip link first |
| **F3** | Landing + Login + access-denied + session loader (first impression) | hero art is inline SVG, no network request |
| **F4** | Dashboard: greeting, stat cards, quick actions, per-project share meters, recent list | empty state renders when the month is empty |
| **F5** | Timesheets: list (stamp chips, duration chips, filters, pagination), detail (field grid, confirm-delete), form | columns collapse to labelled cards < 640 px |
| **F6** | Reports + Users: filter bar, totals summary, role/status pills, admin actions | admin-only controls still admin-only |
| **F7** | State surfaces: skeleton loaders, empty states, error notices; responsive + motion polish | every async branch has a designed state |
| **F8** | Validation: typecheck, lint, build, bundle delta, a11y heuristics, manual walkthrough | report published |

## 5. Constraints honoured

- **PRD is the source of truth.** No label, status code, validation rule, role gate
  or route is changed. Two visible label changes are cosmetic only: the report's
  "Total" sentence is re-laid-out, and `h:mm` is still shown as returned.
- **Behaviour is frozen.** Every `useState`/`useEffect`/API call, the ownership
  `editable` gate, admin-only filters and CSRF handling are untouched.
- **No new dependency**, no icon package, no font package, no CSS framework.
- `loading`/`empty`/`error` states remain the *server's* wording wherever the
  backend supplies a message (400/403/404/409).

## 6. Not done here

- **Testing with representative users.** I cannot recruit or observe real users,
  so no usability session was run. §5 of the validation report gives a heuristic
  evaluation plus a ready-to-run script for a human facilitator. This is stated
  rather than implied.
- **Automated frontend tests.** `vitest` is still deferred by the recorded
  decision in `docs/decisions.md`; the redesign therefore rests on the type
  checker, the linter, the production build and a manual walkthrough.
- **A manual light/dark toggle.** Both themes are specified and system-following;
  a switch would add persistence state for no requirement.
- **A router wrapper element.** §3 originally anticipated adding one for the
  skip-link target; `AppShell`'s own `<main id="main">` already serves that role,
  so `router.tsx` and the route table are untouched.
