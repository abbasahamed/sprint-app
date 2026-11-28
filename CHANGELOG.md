# Changelog

## [0.1.0-alpha.2] — 2026-11-29 (Sprint Preview)

- Dedicated minified, offline-only **Sprint Preview** distribution (`com.sprint.health.preview`, `versionCode = 2`) with isolated build/signing gate.
- UI/UX polish across Health, Today, Training, Trends, Profile, and Welcome:
  - Source-accurate step attribution across Today, Health, and Trends, plus direct permission recovery in Data Sources.
  - Adaptive workout rest-timer `Skip` button and responsive set-row table/stacked layouts up to 200% font scale.
  - Corrected catalog rep-range prefill parsing (no longer concatenating ranges), live resume-card elapsed time, 48dp header targets, sentence-case copy, and exercise equipment glyphs.
- Portfolio 12-screen Dark Obsidian & Porcelain Light screenshot gallery under `docs/screenshots/`.

## [0.1.0-alpha.1] — 2026-11-28 (Initial Open-Source Publication)

- Native Classic Glass app for workouts, routines, hydration, weight and activity.
- Explicit guest mode, account-scoped Room v6 and revocable account leases.
- Durable offline outbox, workout graph receipts, profile conflict reconciliation and resumable account deletion.
- Seventeen Supabase migrations and local security verification.
- Offline-safe configuration with separate release verification identity.
