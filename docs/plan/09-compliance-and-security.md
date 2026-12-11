# 09 — Compliance & Security

## 1. Google Play declarations & policy requirements

| Item | Requirement | Where handled | Source (checked 2026-12-11) |
|---|---|---|---|
| `USE_EXACT_ALARM` | Restricted permission — alarm/timer/calendar use case qualifies; declaration + review in Play Console | T-1601, Phase 2+ | Play Help 9888170 / 12253906 |
| `USE_FULL_SCREEN_INTENT` | Android 14+ special access; auto-grant only for alarm/call apps; declaration; user-revocable | T-0208 checklist, T-1601 | behavior-changes-14; Play Help 9888170 |
| FGS `mediaPlayback` | Per-type Play declaration (feature description + demo video) | T-1601 | FGS service-types docs; Play policy |
| `POST_NOTIFICATIONS` | Runtime request in context; app must remain functional if denied | T-0901 | notification-permission docs |
| `CAMERA` | Runtime in context; sensitive-permission policy — purpose disclosure | T-0901, privacy policy | Play sensitive-permissions page |
| `ACTIVITY_RECOGNITION` | Runtime in context | T-0901 | privacy-changes-10 |
| Battery-optimization exemption | `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` only with declaration; default path = settings deep link (no declaration) | T-0902 | Doze docs + Play policy |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, `VIBRATE` | Manifest declarations; no Play action | T-0101 | verified doc 02 |
| **Data safety form** | Camera: *"processed on device, not collected"*; motion: on-device; crash diagnostics (Crashlytics): collected; purchase history: collected; no precise location; "data not shared with third parties" for sensor data | T-1602 | Play data-safety guidance |

## 2. Privacy policy — required contents

- What is accessed: camera frames (transient, on-device, never stored/transmitted), motion sensors (transient, on-device), step sensor events, QR payload → salted hash only, alarm settings, local event log.
- What leaves the device: crash stack traces (Crashlytics), purchase records (Play Billing), optional opt-in aggregate analytics — **each with purpose + retention**.
- What is never collected: face templates/embeddings, images, precise location, contacts.
- Retention: local events 90 days; alarm history until user deletes; delete-all-data control (REQ-123); children's note (below); contact + jurisdiction clauses; last-updated date.
- Distribution: hosted URL in Play listing + in-app Settings.

## 3. Biometric-adjacent data & local law

- Design = **face detection only**: probability scores in RAM, no identification, no template storage → outside most biometric statutes' definitions (BIPA/GDPR art. 9 apply to *identification*), but keep a legal note in the file: re-review if any identification feature is ever proposed (doc rule REQ-163).
- Copy review: never write "face unlock", "identity", "verify it's you" anywhere (store, app, marketing) — REQ-162.
- Local legal check queued for target markets re: camera-processing disclosure norms (e.g., Nigeria NDPR, Kenya DPA if launched there — product to confirm markets, D-10).

## 4. User safety review

| Hazard | Control |
|---|---|
| User trapped by alarm (medical emergency, child needs them) | Emergency-off ≤2 taps + auto-ceiling (REQ-092/093); never block power/volume keys |
| Sudden standing → dizziness/fall | Seated-alternative missions + optional health warning (REQ-094/095); no mission requires standing |
| Dance injury risk | "Clear space" prompt; 30 s cap; not for users with mobility limits (alternative offered) |
| Photos/locations leaked | None stored — nothing to leak |
| Children using app | Not directed at children; data-safety marks accordingly; no ads |
| Accessibility exclusion | Seated path, TalkBack, voice prompts, math fallback — every mission has a non-camera alternative |
| Alarm fails → user oversleeps/job risk | Honest copy: "no alarm app can guarantee wake-up"; don't over-claim in listing |

## 5. Security review — local storage & data flows

| Asset | Store | Risk | Control |
|---|---|---|---|
| Alarms/routines | Room, app-private | device-root reads only | acceptable — low sensitivity |
| QR registrations | `sha256(salt‖payload)` + per-row random salt | original QR payload could be printed on sink — hash prevents DB→payload reversal only | adequate; threat model is trivial (local data) — documented |
| `alarm_run`/events/local_event | Room | none sensitive | 90-day purge for events |
| Entitlement/license | DataStore + Play cache | tamper on rooted device | Play license verify online periodically; graceful — not a hard gate for offline promise |
| Backup export file | user-selected URI (SAF) | file contains alarm config only (no QR hashes exported) | schema-versioned JSON; warn user it contains schedule data |
| Logs | debug-only Timber; release = Crashlytics traces | lint rule blocks image/frame logging | CI-enforced |
| Backend | **none in v1** | — | if added later: accounts+sync review required (new doc) |

## 6. Dependency & license review

| Dependency | License | Note |
|---|---|---|
| AndroidX (Room, CameraX, WorkManager, Compose, DataStore, Hilt) | Apache 2.0 | fine |
| ML Kit face/pose/barcode (bundled) | proprietary — free to bundle, Google ToS | on-device only; ToS prohibits uploading frames to own servers — compatible |
| Firebase Crashlytics | proprietary | privacy disclosed; disable in FOSS flavor if ever needed |
| Play Billing | proprietary | **deferred (D-03 — free at launch); add with monetization** |
| Timber | Apache 2.0 | fine |
| Pose SDK is **beta** (18.0.0-beta5) | no SLA — can break on upgrade | isolated behind `Mission` iface; pinned; contingency REQ-066 |

**Policy watch items:** USE_EXACT_ALARM/FSI declarations can be rejected if listing doesn't clearly present alarm-first functionality — listing copy must lead with "alarm clock". Keep demo videos ready for FGS + camera declarations.
