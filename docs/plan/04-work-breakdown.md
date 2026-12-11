# 04 — Work Breakdown

Structure: **Epic → Story → Task**. Every task has testable acceptance criteria (AC), dependencies (task IDs), estimate (hours + S/M/L where S<8h, M 8–24h, L 24–80h), owner role, and the REQ-xxx it satisfies (from `01-requirements-trace.md`).
Roles: **DEV** Android dev, **QA**, **DES** designer, **PO** product owner, **TPM** tech program manager.
Total: 20 epics, 121 tasks.

---

## EP-00 · Research & decisions (Phase 0)

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-0001 | Prototype usability study: show 8 screens to 5–10 heavy sleepers; record which missions they'd use | ≥5 sessions completed; written report answers "dance/sink-QR/both/neither" per user | — | 16 M | PO+DES | REQ-176 |
| T-0002 | Procure ≥5 test devices (Samsung A, Tecno/Infinix, itel, Xiaomi/Redmi, Pixel-class; ≥2 low-RAM) | Devices on-site, inventoried with model/Android/RAM | — | 8 M | PO | REQ-177, 171 |
| T-0003 | Lock decisions D-01…D-10 (see doc 11) | Decision log signed off | T-0001 | 4 S | PO | all |

## EP-01 · Project setup & CI/CD

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-0101 | Repo init: AGP+Kotlin 2.x, version catalog, module skeleton per 03 §1 | `./gradlew assembleDebug` green; all 11 modules listed | T-0003 | 8 M | DEV | REQ-001 |
| T-0102 | CI pipeline: PR → build, lint, unit tests; nightly → assembleRelease + schema check | CI green on trivial PR; artifacts retained | T-0101 | 12 M | DEV | REQ-174 |
| T-0103 | Crashlytics + local EventStore skeleton; Timber debug-only logging | Crash visible in console from test crash; `local_event` table write/read works | T-0101 | 8 M | DEV | REQ-150, 122 |
| T-0104 | Signing + Play Console app + internal track + artifact upload in CI | Internal build installs via Play link | T-0102 | 8 M | DEV | REQ-164 |
| T-0105 | Lint rules: forbid destructive Room fallback; forbid image data in log calls | Rules fail a planted violation | T-0101 | 4 S | DEV | REQ-120 |

## EP-02 · Design system & screens

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-0201 | Design system: M3 theme, type scale, 48dp min targets, dark scheme, edge-to-edge insets helper | Theme applied app-wide; screenshot tests pass 200% font scale | T-0101 | 16 M | DES+DEV | REQ-140, H3 |
| T-0202 | Alarm list screen (+empty state, next-alarm chip) | Renders alarms sorted; toggle calls scheduler; empty state copy approved | T-0201 | 8 M | DEV | REQ-010 |
| T-0203 | New/edit alarm screen: time, days, label, tone, emergency minutes, ramp | Saves valid alarm; invalid inputs blocked | T-0202 | 12 M | DEV | REQ-010, 092 |
| T-0204 | Routine builder: add/reorder/remove steps; per-step config sheets (QR spot, step count, math difficulty, dance seconds, face challenge count) | Drag-reorder persists order; entitlement hook wired to T-1200 stub | T-0203 | 24 L | DEV | REQ-030–033, 135 |
| T-0205 | Ring screen shell: alarm info, step-preview list, mission host area, "I can't do this now", **emergency-dismiss affordance (absent on mock — add per GAP-21)** | Matches prototype + emergency control ≤2 taps; buttons reachable at 200% font | T-0201 | 8 M | DEV | REQ-044, 092, 093 |
| T-0206 | Mission screens: Face (preview, challenge checklist rows, "too dark" banner, **fallback btn on ALL screens per GAP-22**), Dance (skeleton overlay, energy meter, timer, NEED_FULL_BODY state), QR (reticle, registered-spot label), Steps (count ring), Math (problem + keypad) | Each renders loading/active/success/error/denied states; TalkBack labels present | T-0205 | 40 L | DES+DEV | REQ-045, 050, 060, 071, 080, 082 |
| T-0207 | Success + streak screen | Shows outcome, duration, streak per semantics | T-0205 | 6 S | DEV | REQ-111, 115 |
| T-0208 | Reliability setup screen: checklist rows (exact alarm, FSI, camera, **notifications, activity recognition**, battery, OEM guide w/ `Build.MANUFACTURER`-driven label, "test alarm in 1 min") — mock lacks notifications/activity rows; add per GAP-23 | Each row reflects real permission state live; fix actions deep-link correctly | T-0201 | 16 M | DEV | REQ-100–103 |
| T-0209 | Missing screens (GAP-10): onboarding flow, QR registration, history, settings detail, paywall, emergency-confirm dialog, fallback chooser | Each implemented + approved | T-0201 | 32 L | DES+DEV | REQ-070, 112–114, 130 |
| T-0210 | Screen-reader & large-text pass on all screens | TalkBack walkthrough script passes on 2 devices | T-0202–T-0209 | 12 M | QA | REQ-140 |

## EP-03 · Data layer

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-0301 | Room DB v1: entities+DAOs per 03 §6; schema export wired | Migration test 1→latest passes; queries covered by unit tests | T-0101 | 16 M | DEV | REQ-010, 030, 070, 110 |
| T-0302 | `NextTrigger` util: wall-clock next occurrence, days mask, DST-safe | Unit tests: DST spring-forward skips, fall-back no double-fire, midnight, week wrap | T-0301 | 8 M | DEV | REQ-142, GAP-15 |
| T-0303 | Repositories: alarms, routines, QR regs, events, alarm_run | Flow APIs; suspend writes; repository unit tests | T-0301 | 8 M | DEV | all data REQs |
| T-0304 | DataStore settings: theme-less prefs, entitlement flag, install salt, watchdog tuning | Read/write verified; salt generated once at install | T-0301 | 4 S | DEV | REQ-121, GAP-13 |

## EP-04 · Alarm engine

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-0401 | `AlarmScheduler`: setAlarmClock + AlarmClockInfo, cancel, per-alarm PendingIntent ids | Unit tests mock AM; instrumented: schedule fires within 2 s of target on unlocked device | T-0303 | 12 M | DEV | REQ-011 |
| T-0402 | Permission gate: `canScheduleExactAlarms()` check + `ACTION_REQUEST_SCHEDULE_EXACT_ALARM` + `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` listener → auto-reschedule on grant | Revoked → save blocked w/ guidance; granted → alarm armed | T-0401 | 8 M | DEV | A2, REQ-100 |
| T-0403 | `AlarmReceiver` → `ContextCompat.startForegroundService`; `BootReceiver` (BOOT_COMPLETED, LOCKED_BOOT_COMPLETED, TIME_SET, TIMEZONE_CHANGED, MY_PACKAGE_REPLACED) reschedule-only, never FGS | Reboot instrumented test: alarm reschedules; logcat shows no FGS attempt | T-0401 | 8 M | DEV | REQ-012, C2 |
| T-0404 | `NextTrigger` integration + missed-alarm detection (firedAt vs scheduled → `lateByMs`, MISSED flag) | Late fires recorded; MISSED surfaced to diagnostics | T-0302, T-0401 | 8 M | DEV | REQ-017, 110 |
| T-0405 | Overlap policy: second alarm during active run → queue or MISSED per AMB-04 decision | Tested both branches | T-0401, D-06 | 4 S | DEV | REQ-021 |

## EP-05 · Ring experience

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-0501 | `RingService` (mediaPlayback FGS): IMPORTANCE_HIGH `alarm_channel`, CATEGORY_ALARM, FSI to RingActivity, ongoing; audio on USAGE_ALARM, looping, volume ramp, AudioFocus handling, vibrate | Locked-device test: FSI appears ≤3 s; audio ramps; call arrival ducks→resumes | T-0401 | 16 M | DEV | REQ-013, 014, B7 |
| T-0502 | `RingActivity`: `setShowWhenLocked/setTurnScreenOn` methods, FLAG_KEEP_SCREEN_ON, singleTask, excludeFromRecents, edge-to-edge | Shows over keyguard on all test devices; recents-empty | T-0501 | 8 M | DEV | REQ-014, B5 |
| T-0503 | Watchdog in service: 15 s ticker; UI-absent >45 s → re-post FSI + ensure audio; re-ring ≤60 s guaranteed | Instrumented: swipe-away mid-ring → FSI re-posted ≤60 s; events logged | T-0501 | 8 M | DEV | REQ-090, CON-01 |
| T-0504 | State persistence: `alarm_run` write per transition; START_STICKY null-intent recovery resumes at persisted step | Kill process mid-mission → service restarts at same step | T-0303, T-0503 | 8 M | DEV | REQ-020, 091 |
| T-0505 | Emergency-off: ceiling timer + visible control; writes EMERGENCY_OFF + stops service | Timer fires at configured minutes; manual control ≤2 taps w/ confirm | T-0501 | 6 S | DEV | REQ-092, 093 |

## EP-06 · Mission framework

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-0601 | `Mission` interface, `MissionResult`, `MissionContext`, `MissionFactory` | Compile-time contract; fake mission drives a full run in unit test | T-0301 | 8 M | DEV | REQ-040 |
| T-0602 | `MissionRunner`: ordered execution, per-mission timeout, global ceiling check, fallback routing, `AlarmEvent` write | Unit tests cover pass/fail/fallback/timeout/ceiling paths | T-0601 | 12 M | DEV | REQ-041–044 |
| T-0603 | `MissionUnavailable` → auto-fallback path (camera fail, model fail, sensor absent, permission revoked mid-run) | Simulated failure routes to fallback; event logged | T-0602 | 8 M | DEV | REQ-046, GAP-16 |

## EP-07 · Missions

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-0701 | `MathMission`: N problems, 3 difficulties, localized digits, keypad UI | Pass on correct answers; timeout→Failed; TalkBack reads problems | T-0602, T-0206 | 8 M | DEV | REQ-082, 083 |
| T-0702 | `StepMission`: TYPE_STEP_DETECTOR counting + counter cross-check, cadence shake-rejection (>240 steps/min), sensor-absent → unavailable | Walk 30 steps passes; shaking phone in hand fails | T-0602, T-0206 | 12 M | DEV | REQ-080, 081, F1 |
| T-0703 | `QrRegistration` flow: scan→label→`sha256(salt‖payload)` store; list/manage spots | Registered code scans→match; unregistered→reject; raw payload never stored (code review + test) | T-0602, T-0209 | 12 M | DEV | REQ-070, 121 |
| T-0704 | `QrMission`: viewfinder + bundled barcode scanner, QR-format filter, multi-spot acceptance, wrong-code feedback | Correct spot passes; wrong code fails w/ retry | T-0703 | 8 M | DEV | REQ-071–073 |
| T-0705 | `FaceMission`: bundled face detector, randomized ≥2 challenges incl. ≥1 motion, ≥8 consecutive frames, low-light helper + "Too dark"→fallback | Production gates of Spike B pass on test devices | T-0602, T-0206, T-1702 | 24 L | DEV | REQ-050–056 |
| T-0706 | `DanceMission`: bundled pose (beta-isolated), full-body gate, energy meter, arms+legs requirement, shake rejection, thermal degrade | Production gates of Spike C pass | T-0602, T-0206, T-1703 | 24 L | DEV | REQ-060–065 |
| T-0707 | Model warm-up at onboarding end (bundled models: first-inference CPU init) | First mission frame latency <500 ms after warm-up | T-0705, T-0706 | 4 S | DEV | REQ-105 |

## EP-08 · Anti-cheat hardening

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-0801 | Face: photo/video replay test battery integrated into QA suite; optional moiré heuristic if needed | Photo fails ≥95% on all devices | T-0705 | 12 M | DEV+QA | REQ-053 |
| T-0802 | Dance: whole-frame-translation shake detector; cheat battery (still/shake/video) in suite | ≤10% cheat pass per adjusted gate | T-0706 | 12 M | DEV+QA | REQ-064, 065 |
| T-0803 | Steps: cadence window tuned on devices | Shake produces <target count on 3 devices | T-0702 | 6 S | DEV+QA | REQ-080 |

## EP-09 · Permissions & OEM onboarding

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-0901 | Permission flow: POST_NOTIFICATIONS, CAMERA (contextual), ACTIVITY_RECOGNITION, exact alarm, FSI — each with rationale + graceful denial path | Denial → app still usable; re-prompt once via settings link | T-0208 | 16 M | DEV | REQ-100, D1–D5 |
| T-0902 | Battery-optimization deep link (`ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`) + optional direct-request flag | Row shows real allowlist state | T-0208 | 4 S | DEV | D5, REQ-101 |
| T-0903 | OEM guides: Tecno, Infinix, itel, Xiaomi, Samsung, + generic — per-brand step paths verified on devices | Guide screens show correct menu paths per Build.MANUFACTURER | T-0208 | 16 M | DEV | REQ-102, H4 |
| T-0904 | "Test alarm in 1 minute" self-check + result report | Schedules, fires, reports latency | T-0401, T-0208 | 6 S | DEV | REQ-103 |
| T-0905 | Morning diagnostics: lateByMs>30 s or missed run → fix-it card w/ relevant guide | Simulated late run shows card next launch | T-0404 | 8 M | DEV | REQ-017, 104 |

## EP-10 · Streaks & history

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-1001 | Streak query + display per D-05 semantics | Unit tests cover streak break/continue edge cases | T-0303 | 6 S | DEV | REQ-111, GAP-14 |
| T-1002 | History screen: event list, outcome badges, filter | Renders 90-day log correctly | T-0209, T-0303 | 8 M | DEV | REQ-112 |
| T-1003 | Stats view: on-time rate, completion, fallback, emergency-off, drop-off per step | Matches AlarmEvent contents | T-1002 | 8 M | DEV | REQ-151 |

## EP-11 · Settings & backup

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-1101 | Settings screen: tone, emergency minutes, ramp, watchdog, accessibility toggles, data controls | Each setting takes effect live | T-0209 | 12 M | DEV | REQ-113 |
| T-1102 | Export alarms (JSON) + import/restore + schema-versioned file | Round-trip preserves alarms+routine steps | T-0303 | 8 M | DEV | REQ-114, 123 |
| T-1103 | Delete-all-local-data control (DB wipe + salt reset) | Post-delete DB empty; onboarding re-offered | T-1101 | 4 S | DEV | REQ-123 |

## EP-12 · Billing & paywall — **DEFERRED post-launch (D-03: free at launch)**

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-1200 | `EntitlementProvider` stub returning "all unlocked" (+ debug flag to simulate limits for future paywall testing) | Routine builder reads entitlement; all features unlocked in v1 | T-0204 | 2 S | DEV | REQ-135 |
| T-1201 | *Deferred:* Play Billing 8.x wrapper + entitlement rules | — post-launch | T-0204 | 16 M | DEV | REQ-130–133 |
| T-1202 | *Deferred:* Paywall + purchase + restore + offline license cache | — post-launch | T-1201 | 12 M | DEV | REQ-131, 134 |
| T-1203 | *Deferred:* Mobile-money path (needs D-08/D-10 market decision at monetization time) | — post-launch | T-1202, D-08 | 24 L | DEV | REQ-132 |

## EP-13 · Localization

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-1301 | Strings externalization audit + plurals + **RTL pass (launch-blocking: AR/UR)** | 0 hardcoded strings lint hits; RTL screenshot tests green on AR | T-0201 | 12 M | DEV | REQ-141, 142 |
| T-1302 | Translations: AR, ES, SO, UR, ZH-Hans (source EN) — incl. native review for Somali/Urdu/Arabic + localized math digits | All 5 locales shipped; pseudo-locale build verified | T-1301 | 24 L | DEV+PO | REQ-141 |

## EP-14 · Accessibility

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-1401 | Voice prompts (TTS) for missions; haptics on challenge/pass/fail | TTS announces each challenge; haptic on pass | T-0206 | 8 M | DEV | REQ-140, 045 |
| T-1402 | Seated-alternative mission variant + health warning toggle | "Seated" option swaps dance/steps missions | T-0702, T-0706 | 8 M | DEV | REQ-094, 095 |

## EP-15 · Analytics & quality gates

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-1501 | Event taxonomy: alarm_fired/late/completed/fallback/emergency/watchdog/mission_step; wired through EventLogger | Events land in local_event; sample export matches | T-0103 | 8 M | DEV | REQ-151 |
| T-1502 | Crash-free ≥99.5% gate: Crashlytics alerting + release checklist check | Dashboard shows per-build crash-free % | T-0103 | 4 S | TPM | REQ-150 |

## EP-16 · Compliance & store

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-1601 | Play declarations: USE_EXACT_ALARM, FSI, FGS mediaPlayback (+video), camera use | Declarations accepted in Play Console | T-0104 | 8 M | TPM | REQ-160 |
| T-1602 | Data safety form + privacy policy (camera-on-device, motion, analytics, billing) | Published URL; contents reviewed vs app behavior | T-1601 | 8 M | TPM+PO | REQ-161, 124 |
| T-1603 | Store listing: screenshots, copy (no identity/medical claims; honest "hard to dismiss"), local languages | Listing approved; claims checklist signed | T-1602 | 8 M | PO+DES | REQ-003, 124, 162 |
| T-1604 | Internal-track review pass on all declarations before feature-complete | Green review on internal build | T-1601 | 8 M | TPM | REQ-164 |

## EP-17 · Spikes (throwaway — Phase 1)

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-1701 | Spike A — reliable alarm proto: schedule→ring→FSI over lockscreen; reboot/Doze/swipe harness; latency logger | Harness logs fire-time delta per device; runs unattended overnight | T-0101 | 24 L | DEV | REQ-011–016, 175 |
| T-1702 | Spike B — face check proto: camera+challenges per 06-spike-protocols | Protocol sheet filled: ≥95% documented runs recorded | T-0101 | 16 M | DEV | REQ-050–054, 175 |
| T-1703 | Spike C — dance proto: pose+energy scorer + cheat battery | Protocol sheet filled incl. residual-risk note | T-0101 | 16 M | DEV | REQ-060–065, 175 |
| T-1704 | Spike gate review meeting + GO/NO-GO minutes | Decisions recorded; contingency invoked if C fails | T-1701–T-1703 | 4 S | TPM+PO | REQ-175 |

## EP-18 · Beta & release

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-1801 | Closed beta: 30–100 users, enrollment flow, consent, 2-week run | Cohort live; metrics dashboard reads beta events | T-1604 | 8 M | TPM | REQ-152 |
| T-1802 | Overnight automated alarm farm: ≥5 devices × 14 days pre-launch | Daily on-time report auto-generated | T-1701 | 16 M | QA | REQ-172 |
| T-1803 | Top-reliability-fix sprint from beta + farm data | On-time ≥99% on beta devices (adjusted per 06) | T-1801, T-1802 | 24 L | DEV | REQ-173 |
| T-1804 | Staged rollout plan (5%→25%→50%→100%) + rollback triggers | Rollout configured; triggers documented | T-1803 | 4 S | TPM | REQ-152 |

## EP-19 · Post-launch monitoring

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-1901 | Launch dashboard: on-time rate, stuck-in-mission rate, crash-free, uninstall/1-star signal | Thresholds alert via Crashlytics + Play metrics | T-1804 | 8 M | TPM | REQ-150, 173 |
| T-1902 | OEM regression watch: new-device onboarding + guide updates | Quarterly review cadence set | T-0903 | 4 S | QA | REQ-102 |

## EP-20 · iOS path (later phase — scope note only)

| ID | Task | Acceptance criteria | Deps | Est | Owner | REQs |
|---|---|---|---|---|---|---|
| T-2001 | iOS feasibility memo: AlarmKit alarm + follow-up rings + post-dismiss routine check | Memo approved; scope delta documented | D-09 | 16 M | DEV | REQ-002, I1–I2 |

---

## Sprint 1 (ready to start — execution order)

1. **T-0101** Repo + module skeleton (DEV)
2. **T-0102** CI pipeline (DEV)
3. **T-0103** Crashlytics + EventStore (DEV)
4. **T-0002** Test-device procurement (PO) — long-lead, start day 1
5. **T-0001** Prototype user study (PO+DES) — days 1–5
6. **T-1701** Spike A harness (DEV) — critical path start
7. **T-0201** Design system v0 (DES+DEV)
8. **T-0301** Room v1 schema (DEV)
9. **T-0302** NextTrigger + DST unit tests (DEV)
10. **T-1701-cont** Spike A overnight runs begin (DEV+QA)
11. **T-1702** Spike B proto (DEV)
12. **T-1703** Spike C proto (DEV)
13. **T-0904** Test-alarm self-check (DEV) — reused by Spike A validation
14. **T-0003** Decision-lock review (PO) — gate before Phase 2
15. **T-1704** Spike gate review (TPM+PO) — GO/NO-GO

> **Critical path:** T-0101 → T-1701 → overnight runs → T-1704 gate → Phase 2 build-out.
