# 03 — Architecture & Design

All decisions trace to `01-requirements-trace.md` (REQ-xxx) and `02-technical-verification.md` (row IDs A1…F1). Changes from the source document are flagged **[CHANGED]**.

## 1. Module structure

Single-app-module → multi-module is justified here because test spikes and the app need different build speeds, and the mission framework must be unit-testable without the Android framework.

```
:app                      — composition root, MainActivity, navigation, Play-only wiring
:core:common              — time/DST math, result types, logging, feature flags
:core:data                — Room (entities, DAOs, migrations), DataStore settings, repositories
:core:designsystem        — Compose theme, shared components, motion/accessibility helpers
:feature:alarm            — AlarmScheduler, receivers, RingService, RingActivity, watchdog
:feature:routine          — routine editor, step config UIs, entitlement checks
:feature:missions         — Mission interface, MissionRunner, MathMission, StepMission
:feature:missions-vision  — FaceMission, DanceMission, QrMission, camera pipeline
:feature:setup            — onboarding, permission flow, OEM guides, self-test
:feature:history          — streaks, history, stats, export
:feature:settings         — settings, backup/restore, paywall entry
:feature:billing          — Play Billing wrapper, entitlement store
:spikes (build-time only) — Spike A/B/C throwaway screens, never shipped
```

**Dependency rules** (enforced by `:app` wiring + a `modules.gradle` convention, or Gradle's `dependencies` inspection in CI):

- `feature:*` modules may depend on `core:*` only. Never on other features.
- `missions-vision` is the only module allowed to depend on CameraX/ML Kit.
- `core:data` exposes suspend APIs/Flows; no Android UI dependencies.
- `feature:alarm` owns the alarm state machine; `feature:missions` owns mission execution; they communicate through a narrow `MissionHost` contract (see §4), not by sharing state directly.
- `billing` is behind an `EntitlementProvider` interface in `core:common` so routine code never touches Play Billing.

## 2. Technology choices

| Choice | Pick | Why / change vs doc |
|---|---|---|
| Language/UI | Kotlin 2.4.10 (KGP via AGP 9.5.3 built-in Kotlin), Jetpack Compose (BOM 2026.11.01), Material 3, edge-to-edge | Doc-correct; [CHANGED] predictive-back mandatory (target 36) — no back interception anywhere |
| compileSdk / targetSdk / minSdk | **37.1 / 36 / 29** | [CHANGED] doc silent; Play requires target 36 since Aug-2026; compileSdk 37.1 required by Compose 1.13/nav 2.10 AAR metadata (`compileSdk { version = release(37) { minorApiLevel = 1 } }`); 29 matches doc test matrix |
| Scheduling | `AlarmManager.setAlarmClock` only | Doc-correct; only Doze-exempt path (A4); `canScheduleExactAlarms()` gate added |
| Ring audio | `mediaPlayback` FGS + USAGE_ALARM + partial WakeLock during missions | Doc-correct; [CHANGED] `FOREGROUND_SERVICE_MEDIA_PLAYBACK` permission + Play FGS declaration added |
| Persistence | Room 2.8.5 (KSP, schema export) | Doc-correct |
| Settings | DataStore Preferences | Added (doc silent — needed for entitlement flags, install salt, watchdog tuning) |
| Camera | CameraX 1.7.0 | Doc-correct; `camera-mlkit-vision` artifact evaluated in spikes |
| ML Kit | **Bundled** face 16.1.7, barcode 17.3.0, pose 18.0.0-beta5 | [CHANGED] bundled, not Play-Services models — offline-safe on Transsion phones; +~19 MB APK accepted |
| Steps | `TYPE_STEP_DETECTOR` (+ counter cross-check) | [CHANGED] detector over counter for <2 s latency per step |
| DI | Hilt (standard for this size) — added at T-0301 with KSP (KSP plugin version must match built-in KGP 2.4.10; AGP 9.5 requires KSP ≥ 2.2.10-2.0.2) | Added — doc silent; scaffold intentionally ships no annotation processors |
| Async | Coroutines + Flow everywhere; no RxJava | Doc-consistent |
| Crash/analytics | Crashlytics (crash) + local-first event log in Room | Analytics = local EventStore; any network analytics is opt-in and aggregate-only (privacy promise) |
| Billing | `EntitlementProvider` stub — all unlocked in v1 (D-03: free at launch; Play Billing deferred) | Keeps future paywall as config, not surgery |
| Feature flags | Local `FeatureFlags` object in `core:common` (build-time + settings-toggleable); **no remote config in v1** | Remote config would violate "nothing leaves the device" unless opt-in — deferred (decision D-07) |

## 3. Alarm state machine

```mermaid
stateDiagram-v2
    [*] --> DISABLED : alarm created disabled
    DISABLED --> SCHEDULED : enable + canScheduleExactAlarms()
    SCHEDULED --> DISABLED : user disables (cancel PendingIntent)
    SCHEDULED --> RINGING : setAlarmClock fires → AlarmReceiver → startForegroundService
    RINGING --> MISSION : user opens ring UI / FSI launches RingActivity
    RINGING --> EMERGENCY_OFF : emergencyOffMinutes elapsed (rung ceiling)
    RINGING --> RINGING : watchdog re-post FSI if UI absent >45s
    MISSION --> MISSION : step Passed → next step (persist index)
    MISSION --> FALLBACK : user taps "I can't do this now" OR mission error (REQ-046)
    MISSION --> EMERGENCY_OFF : global ceiling elapsed
    FALLBACK --> COMPLETED : backup task passed
    MISSION --> COMPLETED : all steps Passed
    COMPLETED --> RESCHEDULED : write AlarmEvent, streak, success screen
    EMERGENCY_OFF --> RESCHEDULED : write AlarmEvent(outcome=EMERGENCY_OFF)
    RESCHEDULED --> SCHEDULED : NextTrigger.compute → setAlarmClock next occurrence
    any --> MISSED : detected late>30s at next launch (diagnostic only)
```

**States & timeouts**

| State | Meaning | Timeout / SLA |
|---|---|---|
| DISABLED | no PendingIntent scheduled | — |
| SCHEDULED | PendingIntent armed via setAlarmClock | — |
| RINGING | FGS started, audio looping, FSI posted | global ceiling `emergencyOffMinutes` (default 10) starts at first RINGING |
| MISSION(step i) | RingActivity foreground, step i of n active | per-mission timeout default 180 s (setting); contributes to global ceiling |
| FALLBACK | backup task (default math ×3) running | 180 s |
| COMPLETED | all steps passed | terminal for this occurrence |
| EMERGENCY_OFF | auto (ceiling) or user emergency control | terminal; outcome logged |
| RESCHEDULED | transition state while re-arming | — |
| MISSED | diagnostic flag, never entered live | computed at next app launch |

**Watchdog (REQ-090/091):** inside `RingService` — a 15 s ticker. While state ∈ {RINGING, MISSION} and `RingActivity` has not been foreground for **45 s** (flag `Watchdog.graceMs`, tunable locally): re-post the FSI notification, restart/continue audio, and emit `WatchdogReRing` event. Guarantee: re-ring visible ≤60 s. If the *process* was killed, `START_STICKY` restarts the service with a null intent → service reloads the in-progress `AlarmRun` row from Room and resumes at the persisted step (REQ-020/091).

**Overlapping alarms (AMB-04):** `AlarmScheduler` refuses scheduling a second alarm inside an active run window: if an AlarmRun is live when another fires, the second is queued; when the current run ends, queued alarm rings immediately if still inside `emergencyOffMinutes`, else logged MISSED.

## 4. Mission framework

```kotlin
// :feature:missions — kept identical in spirit to doc §4.4
sealed interface MissionResult {
    data object Passed : MissionResult
    data class Failed(val reason: String) : MissionResult
    data object Fallback : MissionResult      // "I can't do this now"
}
interface Mission {
    val type: MissionType                      // FACE, DANCE, QR, STEPS, MATH
    val timeoutMs: Long                        // per-mission timeout (default 180_000)
    suspend fun prepare(ctx: MissionContext)   // warm camera/models; may throw MissionUnavailable
    @Composable fun Content(ctx: MissionContext, onResult: (MissionResult) -> Unit)
}
```

- `MissionRunner` (state machine, lives in RingActivity's ViewModel, backed by `AlarmRunDao`): loads ordered `RoutineStep`s, instantiates each `Mission` via `MissionFactory`, enforces order (REQ-042), timeout (REQ-043), persists `stepIndex` + partial progress so watchdog restarts resume mid-routine.
- `MissionContext` exposes: params JSON, haptics, low-light helper, accessibility mode flags, `onEvent(AnalyticsEvent)`.
- `MissionUnavailable` (camera busy/missing, model init fail, sensor absent, permission revoked mid-run) → auto-route to FALLBACK (REQ-046). **A mission can never hard-block the alarm.**

**Component diagram**

```mermaid
graph TD
    AM[AlarmManager.setAlarmClock] --> AR[AlarmReceiver]
    AR --> RS[RingService · mediaPlayback FGS]
    RS --> NT[Notification: alarm_channel · FSI]
    NT --> RA[RingActivity · showWhenLocked]
    RS --> WD[Watchdog ticker]
    WD --> NT
    RA --> MR[MissionRunner]
    MR --> M1[FaceMission]
    MR --> M2[DanceMission]
    MR --> M3[QrMission]
    MR --> M4[StepMission]
    MR --> M5[MathMission]
    M1 --> CP[CameraPipeline]
    M2 --> CP
    M3 --> CP
    CP --> MLK[ML Kit bundled models]
    MR --> DB[(Room)]
    RS --> DB
    BR[BootReceiver] --> SCH[AlarmScheduler] --> AM
    SCH --> DB
    RA --> ENT[EntitlementProvider]
```

## 5. Ring-to-dismiss sequence

```mermaid
sequenceDiagram
    participant Sys as AlarmManager
    participant Rx as AlarmReceiver
    participant Svc as RingService
    participant UI as RingActivity
    participant MR as MissionRunner
    participant DB as Room

    Sys->>Rx: broadcast fires (exact, Doze-exempt)
    Rx->>Svc: startForegroundService(alarmId)
    Svc->>DB: insert AlarmRun(state=RINGING)
    Svc->>Svc: post FSI notification + start audio (ramp)
    Note over Svc: watchdog ticker 15s starts
    alt screen locked
        Svc->>UI: FSI launches activity over keyguard
    else unlocked
        UI->>UI: heads-up + tap opens
    end
    UI->>MR: start routine (persist stepIndex)
    loop per step
        MR->>MR: Mission.Content → Passed/Failed/Fallback
        MR->>DB: persist progress
    end
    alt all passed
        MR->>Svc: COMPLETED → stopSelf()
        Svc->>DB: AlarmEvent(COMPLETED) → reschedule
        Svc->>UI: success + streak
    else emergency ceiling
        Svc->>DB: AlarmEvent(EMERGENCY_OFF)
        Svc->>Svc: stopSelf + reschedule
    end
```

## 6. Room schema

```sql
alarm(alarmId PK, hour, minute, daysMask, label, toneUri, enabled,
      routineId FK→routine, emergencyOffMinutes DEFAULT 10,
      volumeRampSeconds DEFAULT 30, createdAt)
  INDEX(routineId), INDEX(enabled)

routine(routineId PK, name)
routine_step(stepId PK, routineId FK, position, type, paramsJson)
  UNIQUE(routineId, position), INDEX(routineId)

qr_registration(regId PK, label, codeHash, salt, createdAt)   -- [CHANGED] salt column added (GAP-13)

alarm_event(eventId PK, alarmId FK, firedAt, completedAt,
            outcome, stepsDone, durationMs, lateByMs)
  INDEX(alarmId, firedAt DESC)

alarm_run(runId PK, alarmId FK, state, stepIndex, stepProgressJson,
          startedAt, updatedAt)                                -- watchdog recovery source
  UNIQUE(active flag via partial state), INDEX(state)

local_event(eventId PK, ts, name, propsJson)                   -- local analytics, 90-day purge
settings(DataStore — not Room)
```

**Streak** is a query over `alarm_event` (days with outcome ∈ {COMPLETED, FALLBACK} on scheduled days — pending D-05 semantics decision).

**Migration strategy:** `room.gradle` plugin exports schema JSON per version into `schemas/`; every version bump ships an explicit `Migration` + `MigrationTest` (room-testing) — no destructive fallback in release builds (`fallbackToDestructiveMigration` forbidden by lint rule).

## 7. Resilience matrix (reboot / force-stop / swipe-away / battery opt)

| Event | Behavior |
|---|---|
| Reboot | `BootReceiver` (BOOT_COMPLETED + LOCKED_BOOT_COMPLETED for direct-boot rescheduling) reads enabled alarms → `setAlarmClock`. **Never starts FGS** (Android 15 ban, C2). Alarm that was ringing at reboot → if trigger time still within ceiling → re-arm immediately; else MISSED event |
| App update | `MY_PACKAGE_REPLACED` → same reschedule path |
| Timezone/time set | `TIMEZONE_CHANGED`/`TIME_SET` → recompute `NextTrigger` wall-clock times |
| Swipe-away | Scheduled alarms unaffected; mid-run swipe → watchdog (45 s) re-posts FSI + audio; process death → START_STICKY + `alarm_run` resume |
| Force-stop | All alarms cleared — unfixable; next launch detects gap → "you force-stopped, alarms restored" + guidance |
| Battery saver / OEM killer | Prevention impossible; mitigation = setup checklist + power-allowlist deep link + `TestAlarm` + next-morning lateness diagnostics (fire-time vs scheduled delta in `alarm_event.lateByMs`) |

## 8. Camera & ML pipeline

- **Graph:** `Preview` (UI) + `ImageAnalysis` (`STRATEGY_KEEP_ONLY_LATEST`, YUV_420_888, target 640×480 — above ML Kit's 480×360 floor, cheap on weak CPUs) bound to the mission's lifecycle; a single `CameraController`-backed session per mission.
- **Threading:** analyzers on a dedicated `Executors.newSingleThreadExecutor()`; results → main via `StateFlow`; heavy scoring on `Dispatchers.Default`; strict: one frame in flight, drop on back-pressure.
- **Frame budget:** face ≈10 fps analyze (challenge needs 8 consecutive → ~0.8 s minimum); pose ≈15 fps target, degrade to 8 on low-RAM (energy math is rate-agnostic — uses timestamps, not frame counts — [CHANGED] skeleton's `dt` math already supports this).
- **Low-light:** `LowLightHelper` — screen brightness to max, white fill overlay, exposure-compensation bump via `CameraControl`, torch OFF for front camera (blinds user); "Too dark" state after N low-luma frames → fallback offered (REQ-055).
- **Thermal/battery:** cap analysis to mission lifetime; stop analyzers during pause; thermal-listener (`PowerManager.addThermalStatusListener`, API 29+) → reduce analysis rate / shorten dance target.
- **Lifecycle:** analyzer bound to `RingActivity`; unbind on mission end; camera released before switching to a non-camera step (StepMission/MathMission release it).

## 9. Anti-cheat per mission

| Mission | Checks |
|---|---|
| Face | Randomized ≥2 challenges incl. ≥1 motion (head-turn/blink-sequence) (AMB-05); ≥8 consecutive frames; min face-size gate; texture/screen-moiré heuristic only if spike shows photo cheats passing |
| Dance | Full-body `inFrameLikelihood>0.5`; energy normalized by torso length; movement required in **both** arms AND legs; whole-frame translation rejected (pose centroid jitter while joints static = shake); video-of-dancer = accepted residual risk (CON-05) |
| QR | Hash must equal registered `sha256(salt‖payload)`; optional multi-spot rotation; freshness not checkable — residual risk documented (AMB-06) |
| Steps | `TYPE_STEP_DETECTOR` cadence window (reject >240 steps/min = shake territory); accelerometer cross-check optional if detector spoofed in tests |
| Math | Randomized operands/difficulty; no cheat surface worth gating |

## 10. Privacy, logging, analytics, flags

- **Privacy:** frames flow memory-only → analyzer → discarded; nothing persisted; no face templates/embeddings; QR payload never stored (salt+hash); all processing on-device (REQ-120/121).
- **Logging:** structured `EventLogger` → `local_event` table (90-day purge, WorkManager nightly task); verbose `Timber` in debug only. No image/frame logging ever (CI lint: forbid `Bitmap`/`ImageProxy` in log calls).
- **Analytics:** local-first dashboards from `alarm_event`/`local_event`. Remote analytics optional-opt-in later; Crashlytics collects stack traces only (no PII, no images) — disclosed in data-safety.
- **Feature flags:** `FeatureFlags` (debug toggles: watchdog grace, per-mission on/off, energy thresholds); defaults ship baked; **no remote-config SDK in v1** — keeps the "nothing uploaded" claim airtight (D-07).

## 11. Error handling & fallbacks

| Failure | Handling |
|---|---|
| `canScheduleExactAlarms()` false | Block "Save" with guided deep link; schedule inexact placeholder only with explicit user consent + warning banner |
| FSI permission revoked | Heads-up HIGH notification + re-check on every schedule; setup screen shows red row |
| Camera denied/unavailable/mission unavailable | mission → FALLBACK automatically (REQ-046) |
| ML model init fails | mission → FALLBACK; log `model_init_fail` |
| Step sensor absent | mission hidden at routine-build time; runtime → FALLBACK |
| Audio focus lost (call arrives) | duck to vibration + visual; resume on focus return |
| Null-intent service restart | recover from `alarm_run` row (REQ-020) |
| DB corruption | `SupportSQLiteOpenHelper` callback → backup file → recreate (data loss logged; alarms re-prompt) |

## 12. Accessibility & localization

- **Accessibility:** TalkBack labels + announce-for-accessibility on state changes; voice prompts optional (TTS locale); ≥48 dp targets; large-text layouts tested at 200% font scale; seated alternative mission pack (REQ-094); no color-only signals (energy meter = shape + fill).
- **Localization:** launch set **EN, AR, ES, SO, UR, ZH** (D-04, worldwide market); all strings via `strings.xml`; `%1$s` placeholders; `plurals`; **RTL-safe layouts mandatory** (AR/UR — `layoutDirection` tested, mirrored icons where directional, Arabic-Indic digit support in math problems via locale-aware generator); ZH = Simplified.

## 13. Changes from the document (rolled up)

1. Manifest attrs → `setShowWhenLocked()/setTurnScreenOn()` methods.
2. `mediaPlayback` FGS confirmed + `FOREGROUND_SERVICE_MEDIA_PLAYBACK` permission added; BootReceiver cannot start it (Android 15).
3. `ACTIVITY_RECOGNITION`, `VIBRATE` added to manifest.
4. ML Kit **bundled** models (offline-safe) instead of unbundled Play-Services path; +~19 MB APK.
5. `TYPE_STEP_DETECTOR` primary (doc said "step counter"); counter retained as cross-check.
6. Multi-module split of the doc's single `app/` tree — same package boundaries, enforced as modules.
7. `alarm_run` table added (doc had no persisted mid-run state → watchdog couldn't resume after process death).
8. `QrRegistration.salt` column added (doc said "salted hash" but no salt storage).
9. Per-mission timeout made explicit (doc's "the timeout" was ambiguous — AMB-01).
10. No remote config in v1; no snooze (pending D-02); predictive-back means Back is never blocked — escape → watchdog.
