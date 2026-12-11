# 01 — Requirements Trace

**Source:** `WakeUp-Missions-Development-Plan.docx` (read via identical `wakeup-missions-dev-plan.md`; docx text verified identical).
**UI reference:** the 8 prototype screens were reviewed via screenshot (2026-12-11 — artifact URL needs sign-in; static capture analyzed). Screen names per the document: **Alarms, New alarm, Ringing, Face check, Dance, Scan QR, You are up, Setup.** Screen-by-screen extracted details and deltas are in the coverage map at the bottom. A screen column reading "none yet" marks a gap.
**Priorities:** Must = cannot launch without it. Should = needed for a good launch, degradable. Could = later phase / optional.
**Status legend used throughout the plan:** Confirmed / Changed / Unverified — requirements are all *draft-sourced* until verified in `02-technical-verification.md`.

---

## A. Platform & product principles

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-001 | Android-first app: Kotlin + Jetpack Compose | §1, §2 | Must | All |
| REQ-002 | iPhone version deferred to a later phase using AlarmKit (iOS 26+); plan follow-up alarms because the system lets users stop alarms | §1, §3 "Later phases" | Could | none yet (iOS) |
| REQ-003 | Promise is "hard to dismiss, not impossible": users can always force-stop or power off; UX and store copy must never claim otherwise | §1 | Must | Ringing + listing copy |
| REQ-004 | Alarms and all missions work fully offline; backend optional (accounts, streak sync, payments only) | §1 | Must | All (NFR) |
| REQ-005 | Product name "WakeUp Missions" is a placeholder to be replaced before release | §header | Could | Listing |

## B. Alarm engine — scheduling, ringing, resilience

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-010 | Create/edit/enable/disable alarms: hour, minute, days-of-week mask, label, tone, routineId, per-alarm `emergencyOffMinutes`, `volumeRamp` | §2 data model, §3-P2 | Must | Alarm list, New alarm |
| REQ-011 | Exact scheduling via `AlarmManager.setAlarmClock` (AlarmClockInfo + broadcast PendingIntent, FLAG_IMMUTABLE) — the system alarm-clock path, not WorkManager | §4.2, §9 | Must | none |
| REQ-012 | Reschedule all enabled alarms on BOOT_COMPLETED, TIME_SET, TIMEZONE_CHANGED, MY_PACKAGE_REPLACED | §4.1–4.2 | Must | none |
| REQ-013 | Ring through a foreground service: USAGE_ALARM audio, looping, configurable volume ramp, keeps ringing until COMPLETED or EMERGENCY_OFF | §4.3 | Must | Ringing |
| REQ-014 | Full-screen intent + activity over the lock screen; turn screen on and keep it on during missions (`showWhenLocked`, `turnScreenOn`, `singleTask`, `excludeFromRecents`) | §4.1, §4.3 | Must | Ringing |
| REQ-015 | Survive: app swipe-away, reboot, Doze, App Standby, battery saver, DND, airplane mode, low battery, force-stop (graceful degrade), timezone change | §3-P1 Spike A, §6 | Must | Reliability setup |
| REQ-016 | Ring on time: ≥98% of test alarms within 10 s of set time (proposed gate — see GAP-17, protocol in `06`) | §3-P1 | Must | none |
| REQ-017 | Detect late/missed alarms (fired >30 s late or app killed) and show a fix-it prompt the next morning | §3-P5, §8 | Should | none yet |
| REQ-018 | Snooze disabled when the alarm has a routine (snooze for routine-less alarms unspecified — AMB-03) | §3-P2 | Should | Ringing |
| REQ-019 | Only MissionRunner may stop RingService, and only on COMPLETED or EMERGENCY_OFF | §4.3 | Must | none |
| REQ-020 | RingService START_STICKY; on null-intent restart, recover the active alarm from persisted state and resume ringing | §4.3 + gap (skeleton drops id=-1) | Must | none |
| REQ-021 | Overlapping alarms serialized — a second alarm may not corrupt an active routine (doc silent — AMB-04) | gap | Should | Ringing |

## C. Routine builder

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-030 | Routine = ordered list of mission steps per alarm (`Routine` + `RoutineStep{position,type,params JSON}`) | §2 | Must | New alarm and routine builder |
| REQ-031 | Routine editor: add, reorder, remove steps | §3-P3 | Must | New alarm and routine builder |
| REQ-032 | Free tier ≤2 missions per routine; paid = unlimited (reconcile with dance being paid-only — CON-03) | §1 | Must | New alarm and routine builder + paywall (none yet) |
| REQ-033 | Step params configure: which QR spots accepted, step count target, math difficulty/count, dance duration, face challenge set | §2, §4.5–4.7 | Must | New alarm and routine builder |
| REQ-034 | Routine optional — a plain alarm with no routine still works (implied by snooze rule) | §3-P2 implied | Should | New alarm |

## D. Mission framework

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-040 | `Mission` interface: `type` + `@Composable Content(onResult)`; results Passed / Failed(reason) / Fallback | §4.4 | Must | none (framework) |
| REQ-041 | `MissionRunner` executes steps in order, persists progress, writes `AlarmEvent` with outcome | §4.4 | Must | Ringing (host) |
| REQ-042 | Mission order enforced — no skipping ahead | §3-P3 | Must | Ringing |
| REQ-043 | Per-mission timeout + global routine ceiling (scope ambiguous — AMB-01) | §4.4, §1 | Must | All mission screens |
| REQ-044 | "I can't do this now" button always visible → backup task (default Math) → alarm completes; never a dead end | §1, §4.4, §5 | Must | Ringing + all mission screens |
| REQ-045 | Mission UI patterns: progress rows, energy meter (dance), timer, haptics | §3-P4 | Should | Face check, Dance, Scan sink QR |
| REQ-046 | Graceful degradation: camera failure / ML model unavailable / permission revoked mid-routine → fallback task, not a stuck alarm | gap (partial §5) | Must | All mission screens |

## E. Face check mission

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-050 | Front camera via CameraX `ImageAnalysis` → ML Kit face detection (PERFORMANCE_MODE_FAST, CLASSIFICATION_MODE_ALL) | §4.5 | Must | Face check |
| REQ-051 | Randomized challenges per ring (eyes open / head turn / smile); order shuffled; ≥2 challenges incl. ≥1 motion challenge (tightening — AMB-05) | §4.5, §5 | Must | Face check |
| REQ-052 | Challenge passes only after ≥8 consecutive qualifying frames (tunable) | §4.5 | Must | Face check |
| REQ-053 | Anti-cheat: held-up photo fails ≥95% (proposed gate) | §3-P1 | Must | Face check |
| REQ-054 | Gates: ≥90% of 100 genuine attempts pass in normal light; ≥70% in dim light with screen-brighten (proposed) | §3-P1 | Must | Face check |
| REQ-055 | Low-light helper: raise screen brightness, white fill around preview, clear "Too dark" message + fallback path | §3-P4, §5 | Must | Face check |
| REQ-056 | Detection and liveness only — no face templates stored, no identification | §1, §5 | Must | none (design constraint) |

## F. Dance mission

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-060 | ML Kit pose detection tracking wrists, elbows, ankles + shoulders/hips | §4.6 | Must | Dance |
| REQ-061 | Full-body gating: all tracked joints `inFrameLikelihood > 0.5`, else NEED_FULL_BODY "step back" prompt | §4.6 | Must | Dance |
| REQ-062 | Movement-energy score normalized by torso length per second; ENERGY_MIN = 0.8 starting value, tuned on devices | §4.6 | Must | Dance |
| REQ-063 | Required accumulated active-movement time, default 30 s | §4.6 | Must | Dance |
| REQ-064 | Anti-cheat: movement required in both arms AND legs; reject whole-frame translation (phone shaking) | §4.6, §5 | Must | Dance |
| REQ-065 | Gates: ≥95% of 40 genuine 30-s dances pass; ≤10% of 40 cheat attempts (still, shake, video) pass (proposed — CON-05) | §3-P1 | Must | Dance |
| REQ-066 | Contingency: if Spike C fails, ship Steps + QR as exercise missions, dance later as premium | §3-P1 | Could | none |

## G. Sink QR mission

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-070 | QR registration flow: scan a code, label it ("Bathroom sink"), store `sha256(salt+payload)` + createdAt — raw payload never stored | §4.7, §2 | Must | none yet (gap) |
| REQ-071 | Mission scans with ML Kit barcode scanning; hash must match a registered spot accepted by the step | §4.7 | Must | Scan sink QR |
| REQ-072 | Support ≥2 registered spots and optional rotation between them | §4.7, §5 | Should | none yet |
| REQ-073 | Wrong code → clear fail feedback + retry inside the mission timeout | §4.7, §6 | Must | Scan sink QR |

## H. Steps & Math missions

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-080 | Step mission uses hardware `TYPE_STEP_COUNTER`; shake-pattern rejection; needs ACTIVITY_RECOGNITION permission (absent from skeleton manifest — GAP-01) | §3-P3, §5 | Must | none yet |
| REQ-081 | Step target configurable in step params | §2 params | Should | none yet |
| REQ-082 | Math mission: N arithmetic problems, configurable difficulty; serves as standalone mission | §1, §3-P3 | Must | none yet |
| REQ-083 | Math is the default backup task behind "I can't do this now" | §1, §4.4 | Must | none yet |

## I. Watchdog & safety valve

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-090 | Watchdog: while RINGING or MISSION, if ring UI not in foreground >45 s (proposed) → re-post full-screen intent + restart audio; guaranteed re-ring ≤60 s (CON-01) | §2, §3-P3 | Must | none |
| REQ-091 | Watchdog resumes the mission at the persisted step/progress, not from zero | §2, §4.4 | Must | none |
| REQ-092 | Timed emergency dismiss: auto-dismiss after `emergencyOffMinutes` (default 10); outcome logged as EMERGENCY_OFF | §1, §2, §4.4 | Must | Ringing |
| REQ-093 | User-reachable emergency dismiss — the alarm can never trap the user | §1, §5 | Must | Ringing |
| REQ-094 | Seated / low-exertion alternative for users reporting dizziness; no mission requires sudden standing | §5 | Should | Mission settings (none yet) |
| REQ-095 | Optional health-conditions warning; no medical claims anywhere in app or listing | §5, §7 | Should | Onboarding/Settings + listing |

## J. Setup, permissions & OEM onboarding

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-100 | Runtime permissions flow: POST_NOTIFICATIONS, CAMERA, ACTIVITY_RECOGNITION + special-access deep links (exact alarm, full-screen intent, battery optimization) | §3-P5, §4.1 (+ gaps) | Must | Reliability setup |
| REQ-101 | Reliability setup screen shows a checklist per capability with per-item fix actions | §3-P5 | Must | Reliability setup |
| REQ-102 | OEM autostart/battery guides for Tecno, Infinix, itel, Xiaomi, Samsung (+ any others verifiable) | §2, §3-P5, §8 | Must | Reliability setup |
| REQ-103 | "Test alarm in 1 minute" self-check button | §3-P5 | Should | Reliability setup |
| REQ-104 | Morning diagnostics prompt when reliability degraded (late fire / killed) | §3-P5, §8 | Should | none yet |
| REQ-105 | ML Kit model warm-up during onboarding — models may need a Play Services download; cold offline mission would fail (gap found in review — verify in 02) | gap | Must | Onboarding (none yet) |

## K. Streaks, history & settings

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-110 | `AlarmEvent` log: firedAt, completedAt, outcome ∈ {COMPLETED, FALLBACK, EMERGENCY_OFF, TIMED_OUT}, stepsDone, durationMs | §2 | Must | Success and streak (partial), history (none yet) |
| REQ-111 | Streak derived from AlarmEvent; shown after each completion (semantics need definition — GAP-14) | §2, §3-P5 | Must | Success and streak |
| REQ-112 | History view of past alarm outcomes | §3-P5 | Should | none yet |
| REQ-113 | Settings: tone, emergency timeout, volume ramp, accessibility, data controls | §3-P2, §3-P5 | Must | none yet |
| REQ-114 | Backup/restore alarms; export alarms; delete all local data | §3-P5, §7 | Must | Settings (none yet) |
| REQ-115 | Post-completion success screen with streak and summary | §header screens | Must | Success and streak |

## L. Privacy & data

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-120 | All camera and motion processing on-device; frames neither stored nor uploaded | §1, §7 | Must | none (constraint) |
| REQ-121 | QR stored only as salted hash `sha256(salt+payload)` (salt storage detail — GAP-13) | §4.7 | Must | none |
| REQ-122 | Local-first analytics; any optional analytics tool must be consistent with the "nothing uploaded" claim; no images or biometric data leave the device | §2 | Must | none |
| REQ-123 | In-app delete-all-data and export-alarms controls | §7 | Must | Settings (none yet) |
| REQ-124 | Store listing states on-device processing plainly | §1, §7 | Must | Listing |

## M. Monetization — **DEFERRED post-launch (D-03: app ships fully free)**

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-130 | Free: ≤2 missions per routine and no dance; Paid: unlimited missions, dance, multi-step routines (wording conflicts — CON-03) | §1 | Deferred | none yet (paywall) |
| REQ-131 | Play Billing integration; one-time vs subscription undecided | §1, §3-P6 | Deferred | none yet |
| REQ-132 | Mobile-money payment path if the target market requires it | §1, §3-P6 | Deferred | none yet |
| REQ-133 | Upgrade prompt inside routine builder when free limits are hit | §1, §3-P6 implied | Deferred | none yet |
| REQ-134 | Purchase restore + offline license caching (doc silent — gap) | gap | Deferred | none yet |
| REQ-135 | *(added)* `EntitlementProvider` abstraction kept so monetization = config change later | D-03 | Must | none |

*Trace note (post-decision): all mission types and unlimited routine steps are unlocked for everyone in v1; REQ-130–134 re-activate when monetization returns.*

## N. Accessibility & localization

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-140 | Voice prompts, large text, alternative missions, TalkBack/screen-reader support, one-handed use | §3-P4, §6 | Must | All mission screens |
| REQ-141 | Localization launch set **EN, AR, ES, SO, UR, ZH** (D-04); AR+UR are RTL → launch-blocking | §3-P6 | Must | All |
| REQ-142 | Wall-clock local times, locale date/time formats; DST-safe next-trigger computation (gap — GAP-15) | gap | Should | All |

## O. Analytics, telemetry & quality gates

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-150 | Crash reporter integrated; crash-free sessions ≥99.5% (proposed) | §2, §3-P6 | Must | none |
| REQ-151 | Local metrics: alarm on-time rate, mission completion rate, fallback rate, emergency-off rate, drop-off by step | §3-P7 | Must | none yet |
| REQ-152 | Closed beta: 30–100 users × 2 weeks → staged rollout | §3-P7 | Must | none |

## P. Compliance & store

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-160 | Play Console declarations: exact alarm (USE_EXACT_ALARM), full-screen intent, foreground-service type + permission, camera | §7, §4.1 | Must | Play Console |
| REQ-161 | Privacy policy covering camera, motion sensors, analytics, optional accounts | §7 | Must | Listing |
| REQ-162 | No identity-verification or medical-benefit claims in app or store copy | §7 | Must | Listing |
| REQ-163 | If face identification were ever added → check local biometric laws (doc recommends against) | §7 | Could | none |
| REQ-164 | Submit declarations early; dogfood on internal testing track from Phase 2 | §8 risk mitigation | Should | none |

## Q. Reliability NFRs & process gates

| ID | Requirement | Doc § | Priority | Screen |
|---|---|---|---|---|
| REQ-170 | Support Android 10+ per test matrix (minSdk decision pending — GAP-08); test versions 10, 12, 13, 14, 15, and current (16+) | §6 | Must | none |
| REQ-171 | Works on low-RAM (2–3 GB) and mid-range devices; Transsion brands (Tecno/Infinix/itel) and Xiaomi are priority targets | §3-P0, §6 | Must | none |
| REQ-172 | Overnight automated alarm tests on ≥5 phones × 2 weeks pre-launch | §6 | Must | none |
| REQ-173 | Beta exit: on-time rate ≥99%; <5% of users stuck in a mission >5 min (proposed) | §3-P7 | Must | none |
| REQ-174 | Phase gates enforced: no phase starts until prior exit criteria pass | §3 | Must | process |
| REQ-175 | Spikes A/B/C built as throwaway prototypes with measured pass/fail before production code | §3-P1 | Must | process |
| REQ-176 | Phase 0 user research: test the 8 screens with 5–10 heavy sleepers; record which missions they'd use | §3-P0 | Must | process |
| REQ-177 | Acquire ≥5 real test phones: Samsung A, Tecno or Infinix, itel, Xiaomi/Redmi, Pixel-class | §3-P0 | Must | process |

## Non-goals stated in the document

- Face **identification** / identity verification — explicitly excluded (§1, §5).
- Detecting "wash your face" — not detectable; sink QR (or NFC tag) is the proxy (§1).
- A required backend — optional only (§1).
- iOS in MVP (§1).

---

## Contradictions, ambiguities and gaps

Each item gets a recommended resolution. Status: **Open** = needs product owner / verification.

| ID | Type | Issue | Recommended resolution |
|---|---|---|---|
| CON-01 | Ambiguity | Watchdog: "not foreground >45 s → re-show" (§2) vs exit criterion "re-rings within 60 s" (§3-P3) | Compatible; define SLA: detect at 45 s, guarantee re-ring ≤60 s |
| CON-02 | Ambiguity | "Emergency dismiss after a set time (default 10 min)" vs always-available "I can't do this now" | Both: button always available → backup task; `emergencyOffMinutes` is the auto-dismiss ceiling |
| CON-03 | Contradiction | Free = "2 missions per routine" but paid lists "unlimited missions, **dance**, multi-step routines" — a 2-step routine is already multi-step | Resolve: free = ≤2 steps AND no dance AND no spot rotation; paid removes all three limits. Confirm with owner (11-decisions) |
| CON-04 | Weak gate | Spike A "≥98% of 50 alarms within 10 s across all phones" ≈ 10 alarms/phone — one miss is the pass/fail boundary; statistically fragile | Per-phone-family criterion (e.g., ≥28/30 nights within 10 s, 0 misses >60 s); protocol in `06` |
| CON-05 | Infeasible claim | Spike C counts "playing a video of a dancer" as a cheat that should fail — pose detection fundamentally cannot distinguish a video of a real dancing person | Keep the test, expect partial failure; mitigate with both-arms+legs requirement, screen-moiré heuristics (best effort), and accept residual risk in writing |
| CON-06 | Possible error | `foregroundServiceType="mediaPlayback"` on a service whose alarm flow uses the camera | Defensible (camera runs in the *Activity*, the service only plays audio) — but Android 14+ needs `FOREGROUND_SERVICE_MEDIA_PLAYBACK` + Play declaration; verify in `02` |
| AMB-01 | Ambiguity | "the timeout" in MissionRunner — per-mission or whole routine? | Both: per-mission timeout (configurable ~2–3 min) + global routine ceiling = `emergencyOffMinutes` |
| AMB-02 | Ambiguity | Do ALL missions count toward the free-2 limit, including math fallback? | Recommend: fallback task never counts toward limits |
| AMB-03 | Ambiguity | Does snooze exist for alarms without routines? | Recommend: v1 has no snooze at all (simpler, on-brand); decide in `11` |
| AMB-04 | Missing | Overlapping alarms firing during an active routine | Serialize: later alarm waits (show queued notice) or is logged as SKIPPED; decide in `11` |
| AMB-05 | Weak anti-cheat | A still photo can satisfy SMILE + EYES_OPEN if it lucks the challenge draw | Require ≥1 *motion* challenge (head turn / blink sequence) in every set; keep ≥8-frame rule |
| AMB-06 | Residual risk | User photographs the QR code or carries it to bed — defeats the mission | Spot rotation mitigates weakly; accept residual risk, document it; suggested addition: random spot per day |
| AMB-07 | Missing | Emergency-dismiss abuse (user hits it daily → product useless) | Already logged via AlarmEvent; surface pattern in stats; suggested addition: optional extra-friction toggle — do NOT block the valve |
| GAP-01 | Missing | `ACTIVITY_RECOGNITION` permission absent from manifest skeleton (required for step counter, Android 10+) | Add to manifest + permission flow; verify in `02` |
| GAP-02 | Missing | POST_NOTIFICATIONS runtime request flow (Android 13+) not described | Permission step in onboarding; verify FGS behavior when denied in `02` |
| GAP-03 | Missing | `FOREGROUND_SERVICE_<TYPE>` permission + Play FGS-type declaration specifics | Verify exact permission + declaration form in `02` |
| GAP-04 | Missing | Whether `startForegroundService` from a BroadcastReceiver is allowed on Android 12+ (background-FGS restrictions) | Verify the exact-alarm/alarm-clock exemption in `02`; fallback: WakefulBroadcastReceiver-style acquire + `setAlarmClock`'s allowed-start window |
| GAP-05 | Missing | Camera access while screen locked / activity over lock screen — device-dependent behavior | Verify in `02`; on phones that block it, camera missions must prompt unlock first (design the flow now) |
| GAP-06 | Missing | ML Kit models are Play-Services-delivered (thin SDK) — first use may need a download; an offline first mission could fail | Model warm-up during onboarding + retry/degrade path (REQ-105); verify in `02` |
| GAP-07 | Unverified | Pose detection may still be beta with accuracy/device limits | Verify in `02`; drives the dance contingency (REQ-066) |
| GAP-08 | Missing | No minSdk/targetSdk; Play requires a recent targetSdk each August | Recommend minSdk 29 (matches test matrix) or 26 if itel Android Go devices matter — decision in `11`; verify current Play target requirement in `02` |
| GAP-09 | Unverified | "AlarmKit (iOS 26+)" naming/limits | Verify in `02` (later-phase note only) |
| GAP-10 | Missing screens | No prototype screen for: QR registration, Math mission, Steps mission, paywall, history, settings detail, onboarding/welcome, permission rationale, emergency-dismiss confirm, fallback chooser, empty/error states, edit-routine reuse | Add to design backlog — listed in `04` |
| GAP-11 | Missing | Phone powered off → no alarm (native clock apps on some OEMs power the device on; generic apps cannot) | Document limitation; optional "bedtime reminder" notification — suggested addition |
| GAP-12 | Missing | Audio focus conflicts (call in progress, other alarm app), ringtone source (bundled vs user tone), DND interaction with alarm stream | Verify alarm-stream behavior under DND in `02`; spec audio-focus policy in `03` |
| GAP-13 | Detail | Salt for `codeHash` undefined | Per-registration random salt stored in the row (not secret — defeats rainbow/prediction, raw payload still unrecoverable) |
| GAP-14 | Missing | Streak semantics undefined (does FALLBACK count? EMERGENCY_OFF?) | Recommend: streak counts COMPLETED or FALLBACK on the alarm's scheduled days only — decide in `11` |
| GAP-15 | Missing | DST "spring forward" nonexistent local times / "fall back" double-fires | NextTrigger must resolve to next valid instant; add unit tests in `04` |
| GAP-16 | Missing | Permission revoked mid-routine (user in Settings during ring) | Mission pause → fallback task; re-check permissions on every mission start (REQ-046) |
| GAP-17 | Missing | "98% within 10 s" origin unstated; also phone-off impossible | Keep as aspiration, but spike protocol measures the *distribution* (median, p95, worst) per device — `06` |
| GAP-18 | Clarify | WorkManager in the library list is wrong for exact alarm timing | Restrict WorkManager to deferrable maintenance (log cleanup, reschedule audit); never alarm triggering |
| GAP-19 | Missing | FSI permission is user-revocable on Android 14+; app must re-check before every schedule | Re-check at setup AND each scheduling pass; degrade to heads-up notification + log |
| GAP-20 | Missing | Telemetry/log retention & purge policy | Define in `09` (privacy section) — recommend local only, 90-day cap |

---

## Screen → requirement coverage map (from prototype screenshot, 2026-12-11)

| Prototype screen | What the mock actually shows | Covers | Notably missing (new gap items) |
|---|---|---|---|
| **Alarms** | Brand header "WAKEUP MISSIONS" (→ Amuka), next-alarm banner "Tomorrow 06:00 · in 7h 20m", alarm cards w/ time/label/days/mission summary ("1 Face • 2 Dance • 3 Scan QR"), toggles, one disabled card, "+ New alarm" CTA | REQ-010, 030 | empty state; MISSED/late badge (REQ-017/104) |
| **New alarm** | Big time, weekday circle selector, "WAKE-UP ROUTINE (IN ORDER)" numbered steps + sub-text, "+ Add step", "Emergency off — Allow simple dismiss after 10 min" toggle, Save | REQ-010, 030–033, 092 | tone picker, volume-ramp control, emergency-*minutes* editor, per-step param sheets, routine-less path |
| **Ringing** | Label "ALARM – WORK", big time, "Finish 3 steps to switch me off", audio-wave glyph, ordered step preview ("Next up"/"Then…"), "Start routine" + "I can't do this right now" | REQ-013, 014, 041, 044 | **emergency-dismiss affordance (REQ-093) not shown** → add subtle control (GAP-21); queued-alarm notice |
| **Face check** | "STEP 1 OF 3", dotted face-outline guide, "(on-device only)" label, "Too dark…" banner, checklist: ✓Face found ✓Eyes open ○Turn head left ○Smile | REQ-050–055, 045, 120 | fallback button absent here but present on Dance/QR → standardize (GAP-22); camera-denied state |
| **Dance** | "STEP 2 OF 3 Dance for 30 seconds", pose skeleton overlay, "Move energy" bar + "18s" countdown, "Keep your whole body in view", "I can't dance right now" | REQ-060–065, 045, 044 | NEED_FULL_BODY needs a distinct prompt state |
| **Scan QR** | "STEP 3 OF 3", walk-to-sink instruction, reticle, "Registered spot: Bathroom sink", "Can't find it? Use backup task" | REQ-071, 073, 044 | registration flow (REQ-070) has no screen |
| **You are up** | Green check, "Routine took 2 min 14 s", "STREAK 12 days" + 7-dot week dots, "Start my day" | REQ-111, 115, 110(partial) | per-step breakdown |
| **Setup** | "ONE-TIME SETUP" rows: Exact alarms ✓, Full-screen alerts ✓, Camera ✓"(stays on device)", Battery ✗[Fix], Auto-start "(Tecno, Infinix, Xiaomi)" ✗[Open], "Test alarm in 1 minute" | REQ-100–103 | **POST_NOTIFICATIONS + ACTIVITY_RECOGNITION rows missing (GAP-23)**; OEM label hardcoded (ours = `Build.MANUFACTURER`-driven) |
| *No screen* | Math, Steps, QR registration, history, settings detail, onboarding, backup/restore | — | — |

**New gaps from mock review:** GAP-21 emergency-dismiss affordance absent on Ringing (REQ-093). GAP-22 "I can't do this" must appear on EVERY mission screen (missing on Face check). GAP-23 add notifications + activity-recognition rows to Setup.

**Trace totals:** 76 requirements (REQ-001…177) — 54 Must, 17 Should, 5 Could — all traced to document sections or explicitly marked as identified gaps (GAP-xx). Every requirement is satisfied by ≥1 work item in `04-work-breakdown.md`.
