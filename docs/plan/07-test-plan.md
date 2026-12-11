# 07 — Test Plan

Scope follows REQ-170–177 and doc §6, extended with the verified-behavior list from `02`. Test levels: unit → integration → instrumented → UI → end-to-end → reliability farm.

## 1. Test pyramid

| Level | Tooling | Coverage targets |
|---|---|---|
| Unit (JVM) | JUnit5, Truth, Turbine, Room-testing | `NextTrigger` (DST, masks), `MissionRunner` state machine, `DanceScorer`/`FaceChallengeEvaluator` on synthetic inputs, streak logic, hash util, entitlement rules |
| Integration | Robolectric + in-memory Room | scheduler↔Room round-trips, rescheduler on boot-intent, overlap policy |
| Instrumented | AndroidJUnit4, CameraX test utils, UiAutomator | FGS start from alarm broadcast, FSI post, watchdog re-ring, permission states, mission UI flows |
| UI/Compose | Compose test rules + screenshot tests | all screens incl. empty/error/denied states, 200% font, RTL, dark |
| E2E | Firebase Test Lab + physical farm | install → onboard → schedule → sleep → ring → mission → success |
| Reliability farm | Physical devices + ADB harness + power logger | §5 below |

**Coverage budget:** unit ≥70% on `core`/`missions` logic; alarm/mission state machines 100% transitions covered.

## 2. Device matrix

| Tier | Devices | OS |
|---|---|---|
| Priority 1 (Transsion/Xiaomi killers) | Tecno Spark-class (2–3 GB), Infinix Hot-class, itel A/S-class, Redmi A-series | 10, 12/13 Go, 14/15 |
| Priority 2 | Samsung Galaxy A1x/A2x, Pixel 7a/8a | 14, 15, 16 |
| Emulator grid (CI) | API 29, 31, 33, 34, 35, 36 × low/normal RAM profiles | — |

*Gap noted: doc's matrix listed Android 10–15; 16 added (target requirement), 11 skipped per doc.*

## 3. Scenario test matrix (per device family)

| Scenario | Method | Expected |
|---|---|---|
| Plain overnight ring | schedule, screen off, unplugged | fires ≤10 s late, FSI up, audio audible |
| Reboot before alarm | reboot device 1 h prior | BootReceiver reschedules; fires on time |
| Reboot during ring | reboot mid-mission | alarm re-arms: rings if within ceiling else MISSED log |
| Doze | `adb shell dumpsys deviceidle force-idle` | setAlarmClock still fires |
| Battery saver | enable OS saver + OEM saver | fires (record lateness) |
| DND | DND all modes | alarm audio still plays (alarm stream); FSI shown |
| Airplane mode | radio off overnight | fires on time |
| Low battery <15% | drain device | fires; mission degrade path OK |
| App swiped away mid-ring | swipe task | watchdog re-posts FSI ≤60 s |
| App swiped away mid-mission | swipe task during dance | re-ring resumes persisted step |
| Force-stop | `am force-stop` | expected MISS; next-launch detection + guidance card |
| Timezone change | travel sim via `adb shell settings put` / manual | reschedules to correct wall-clock |
| DST boundaries | unit + device-level timezone tricks | no double-fire / no skipped day |
| Permission revoked mid-run | revoke camera while face mission active | mission→FALLBACK, no crash |
| Notification permission denied | fresh install, deny | FGS still rings; setup shows red row |
| FSI permission revoked | toggle off in special access | heads-up fallback; checklist flags |
| Alarm during voice call | simulated call | audio ducks to vibrate; resumes |
| Overlapping alarms | two alarms 1 min apart | serialized per AMB-04 policy |
| Phone powered off | power off before alarm | no ring (documented limitation; user warned in onboarding) |

## 4. Mission tests

| Mission | Pass tests | Cheat/fail tests |
|---|---|---|
| Face | each challenge type; multi-face pick-largest; glasses; dim light w/ fill | printed photo, phone-screen photo, video replay, eyes-closed, wrong-way turn, too-far face |
| Dance | 30 s genuine dance ×people; NEED_FULL_BODY prompt; resume after pause | standing still, phone-shake, arm-only, leg-only, video-of-dancer (document residual), dim light |
| QR | registered spot scans; second spot rotation | wrong QR, expired/unknown code, code photo on another phone (document behavior) |
| Steps | real 20–50 walks indoor/outdoor | desk-shake, car ride (vibration), strap-to-leg shake |
| Math | difficulty tiers, localization digits | timeout, wrong-answer path |
| Fallback | "I can't do this" from every mission | verify always ≤2 taps, never dead-ends |
| Emergency | ceiling auto-off at 10/30 min; manual control | confirm write outcome + streak impact |

## 5. Overnight reliability farm (REQ-172)

- **Harness:** per-device ADB-driven scheduler app pushes tomorrow's alarm each evening; device logs `scheduledMs`/`firedMs` via `alarm_event` export + `logcat` scrape; optional smart-plug/USB power telemetry for battery correlation.
- **Automation:** farm controller (PC/Raspberry) runs nightly job → asserts fire, records lateness, captures bugreport on miss. Daily markdown dashboard auto-committed (on-time %, misses, watchdog re-rings).
- **Duration:** ≥14 consecutive days × ≥5 devices pre-launch (gate G5); continues through beta.
- **Human check:** 1×/week physical walkthrough verifying audio audibility + FSI visibility (automation can't hear).

## 6. Accessibility & localization tests

- TalkBack script over every screen (T-0210 script); switch-access basic pass; font 200% screenshots on smallest device; contrast AA on energy meter/streak colors; seated-variant mission completes without standing; TTS prompts verified on 2 locales.
- Pseudo-locale build in CI; localized digit math test; RTL mirror screenshot test (Arabic pseudo).

## 7. Performance / battery / thermal

- Cold-start <1.5 s on low-RAM target; mission frame budget §03.8 (≥8 fps floor on 2 GB device); ring→first-mission <1 s.
- Battery: dance mission 30 s ≤1% on mid device (Perfetto/BB metrics); overnight service-idle drain ≈0 (service starts only at ring).
- Thermal: `addThermalStatusListener` degrade path exercised with sustained dance loop on cheapest device; no thermal shutdown in 3 consecutive routines.

## 8. Crash / ANR budgets & gates

- **Budgets:** crash-free sessions ≥99.5% (proposed — keep), crash-free users ≥99.8%, ANR <0.1% daily sessions, watchdog re-ring rate <10% of runs (higher = UX bug), mission-stuck >5 min <5% of runs (G7).
- **Release checklist:** zero P0/P1 open; farm green 14 days; cheat batteries re-run on release candidate; all Play declarations reviewed; rollback package ready.

## 9. Test ownership

DEV writes unit+integration per task; QA owns farm, scenario matrix, cheat batteries, a11y/l10n passes; TPM owns gate evidence; PO signs store-claims checks.
