<div align="center">

<img src="docs/assets/sprint-mark.svg" alt="Sprint mark" width="72" height="72">

# Sprint

**Your fitness. Your data. Your progress.**

An offline-first native Android fitness journal built with Jetpack Compose, Classic Glass, Room, and Supabase Row-Level Security.

[![Android](https://img.shields.io/badge/Android-API%2028%2B-FF5938?style=flat-square&logo=android&logoColor=white)](docs/development.md)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.10-1F2937?style=flat-square&logo=kotlin&logoColor=white)](app/build.gradle.kts)
[![Room](https://img.shields.io/badge/Room-v6-1F2937?style=flat-square)](ARCHITECTURE.md)
[![Supabase](https://img.shields.io/badge/Supabase-17%20Migrations-1F2937?style=flat-square&logo=supabase&logoColor=white)](docs/self-hosting.md)
[![Sprint Preview](https://img.shields.io/badge/Download-Sprint%20Preview%20v0.1.0--alpha.2-FF5938?style=flat-square&logo=android&logoColor=white)](https://github.com/abbasahamed/sprint-app/releases/download/v0.1.0-alpha.2/Sprint-v0.1.0-alpha.2.apk)

<p>
  <strong><a href="https://github.com/abbasahamed/sprint-app/releases/tag/v0.1.0-alpha.2">Download Sprint Preview APK (v0.1.0-alpha.2)</a></strong> &middot; <a href="https://github.com/abbasahamed/sprint-app/releases/download/v0.1.0-alpha.2/SHA256SUMS.txt">SHA256SUMS.txt</a>
</p>

</div>

### Dark Obsidian

| Home | Training | Active workout |
| :---: | :---: | :---: |
| <img src="docs/screenshots/sprint-home-dark.png" alt="Sprint Home screen in Dark Obsidian with 8,426 synthetic steps" width="240"> | <img src="docs/screenshots/sprint-training-dark.png" alt="Sprint Training screen in Dark Obsidian with curated routines and exercise library" width="240"> | <img src="docs/screenshots/sprint-workout-dark.png" alt="Sprint Active Workout session in Dark Obsidian with rest timer and 60 kg × 10 set logging" width="240"> |

### Porcelain Light

| Home | Training | Active workout |
| :---: | :---: | :---: |
| <img src="docs/screenshots/sprint-home-light.png" alt="Sprint Home screen in Porcelain Light with 8,426 synthetic steps" width="240"> | <img src="docs/screenshots/sprint-training-light.png" alt="Sprint Training screen in Porcelain Light with curated routines and exercise library" width="240"> | <img src="docs/screenshots/sprint-workout-light.png" alt="Sprint Active Workout session in Porcelain Light with rest timer and 60 kg × 10 set logging" width="240"> |

<p align="center">
  <strong><a href="docs/screenshots/README.md">View full 12-screen Dark &amp; Light gallery</a></strong> (Home, Health, Training, Active Workout, Trends, Profile)
</p>

> *Populated screenshots above were captured on the `SprintAPI33` emulator in debug demo mode using synthetic athlete and workout data. The downloadable **Sprint Preview** (`0.1.0-alpha.2`) APK ships offline-only without fabricated health records and displays `—` until Health Connect or physical step data is available.*

---

## Features

| Today | Training | Health & Privacy |
| :--- | :--- | :--- |
| **360° Sprint Dial**, daily step goal progress, hydration quick-logging, and honest missing-data states (`—`). | Built-in and custom workout routines, 36-exercise catalog, set-by-set logging, rest timer, and completed session history. | Source-aware Health Connect & phone recording, per-account Room databases, JSON/CSV export, and resumable account deletion. |

- **Offline-first by default:** Guest mode works completely offline without any backend configuration.
- **Explicit Cloud Sync consent:** Authenticated fitness synchronization is opt-in and runs through a durable WorkManager outbox, independent of profile metadata sync.
- **Account isolation:** Each signed-in account owns a dedicated Room database and revocable `AccountLease` that cancels active flows on sign-out or account switch.

---

## Architecture

```mermaid
flowchart LR
    UI["Compose UI (Classic Glass)"] --> AR["AccountRuntime & AccountLease"]
    AR --> DB["Per-Account Room DB (v6)"]
    DB --> OB["Durable Outbox"]
    OB --> WM["WorkManager (SyncWork)"]
    WM --> SB["Supabase Auth + PostgreSQL RLS"]
    HC["Health Connect & Phone Recording"] --> HO["Device Health Ownership"]
    HO --> UI
```

Read [`ARCHITECTURE.md`](ARCHITECTURE.md) for details on lease boundaries, atomic row+outbox transactions, training-graph revision receipts, and deletion fencing.

---

## Tech Stack

- **UI:** Jetpack Compose (BOM `2024.12.01`), Material 3, Navigation 3, Classic Glass design tokens (`#FF5938` Sprint Orange, Inter & Barlow Condensed).
- **Local Storage:** Room `2.6.1` (schema `v6`), EncryptedSharedPreferences (Android Keystore).
- **Background & Sensors:** WorkManager `2.12.0`, Health Connect `1.1.0`, Google Play Services Fitness `21.2.0`.
- **Backend (Optional / Self-Hosted):** Supabase Auth (PKCE), PostgREST, PostgreSQL with Row-Level Security (`17` migrations).

---

## Download & Install (Sprint Preview)

Download the latest pre-release APK from **[GitHub Releases (`v0.1.0-alpha.2`)](https://github.com/abbasahamed/sprint-app/releases/tag/v0.1.0-alpha.2)** and verify its SHA-256 checksum before installing:

```bash
shasum -a 256 -c SHA256SUMS.txt
```

**About Sprint Preview:**
- Open-source portfolio preview distributed under a distinct application identity (`com.sprint.health.preview`, **Sprint Preview**).
- Supports offline **Guest mode** out of the box with no owner-hosted backend or credentials configured.
- Health data availability depends on on-device Health Connect providers or physical step sensors.
- **Not** medically validated or production-certified.

---

## Quick Start (Offline)

Requires **JDK 21** and **Android SDK 36** (`minSdk 28`). Ordinary debug builds default to offline mode with empty backend configuration.

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
adb -e install app/build/outputs/apk/debug/app-debug.apk
```

Launch Sprint and choose **Continue as Guest** to explore the offline app. See [`docs/development.md`](docs/development.md) for emulator setup, verification APKs, and R8 configuration checks.

---

## Local Supabase (Optional)

Sprint's public build never connects to a hosted backend out of the box. To test Cloud Sync, PKCE auth, and RLS locally against an isolated Docker stack with synthetic data:

```bash
./scripts/dev/backend-start.sh
./scripts/dev/backend-doctor.sh
python3 scripts/dev/backend-configure-android.py
./gradlew -Psprint.environment=local -Psprint.localBackend=true :app:assembleDebug
```

See [`docs/self-hosting.md`](docs/self-hosting.md) for PostgreSQL migration harnesses (`r41_disposable_migrations.py`, `backend_sql.py`), HTTP authorization probes (`r43_graph_http.py`, `r6_profile_http.py`), and downstream hosting requirements.

---

## Security & Testing

- **Account & Transport Hardening:** PKCE-only auth callbacks, redirect refusal on HTTP clients, server-assigned training-graph revisions (`put_training_graph_v3`), profile compare-and-set (`upsert_profile_v2`), and fail-closed release signing/origin gates.
- **Public Verification Status:** Verified in an isolated clean clone of this repository (JDK 21, offline-safe default config, API 33 emulator, and local loopback Supabase): **436 JVM tests**, **192/192 API 33 CI + UI instrumentation tests** (and **253** applicable offline instrumentation cases across runs), **54 R8 & preview configuration/artifact checks**, **0 lint errors** (debug & release), and **17 Supabase migrations** (`34/34` SQL, `34/34` graph HTTP, `27/27` profile HTTP). The minified signed `Sprint-v0.1.0-alpha.2.apk` passed `apksigner verify`, `aapt2 dump badging`, clean install, and same-key upgrade verification on API 33.
  - **Known Limitations:**
    - **Physical step-accuracy trials (Galaxy S23, `LocalRecordingClient`):** `14.29%` observed undercount on a 105-step handheld walk and `7.45%` observed undercount on a 510-step pocket walk; slow-walk and screen-off trials were not completed.
    - **Sync & hosting:** Full-history sync replay remains (unchanged complete training graphs skip detail RPCs); scalar tables rely on client-clock ordering; no owner-hosted backend or App Links `assetlinks.json` is configured.

Sprint is **not** production-ready or Play Store distributed. See [`SECURITY.md`](SECURITY.md) for vulnerability reporting.

---

## Roadmap

- Incremental server-cursor pull and server-assigned ordering for scalar health tables.
- Physical-device sensor accuracy, lowest-API (`28`) timestamp verification, and OEM background battery trials.
- Hosted staging/production deployment parity, App Links verification, and production signing custody.

---

## Contributing & Licensing

Contributions using synthetic fixtures are welcome — see [`CONTRIBUTING.md`](CONTRIBUTING.md) and [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md).

- **First-party code:** Licensed under the [Apache License 2.0](LICENSE).
- **Third-party notices:** Font (Inter, Barlow Condensed — SIL OFL 1.1), icon (Phosphor-derived vectors — MIT), and library attributions are documented in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).
