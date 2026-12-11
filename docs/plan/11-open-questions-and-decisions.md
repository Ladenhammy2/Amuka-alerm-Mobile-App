# 11 — Open Questions & Decisions

**Status: LOCKED by product owner, 2026-12-11.** Changes from earlier recommendations marked ►.

| ID | Decision | Resolution | Consequences applied |
|---|---|---|---|
| **D-01** | Platforms & order | **Android-only first** (as recommended). iOS/AlarmKit re-evaluated at G7 | iOS stays later-phase (T-2001 memo only) |
| **D-02** | Snooze | **No snooze in v1** (as recommended) | Ring screen has no snooze path; doc's "disabled when routine exists" trivially satisfied |
| **D-03** | Pricing model | ► **Free at launch — payments later** | Play Billing + paywall tasks (T-1201–T-1203) **deferred post-launch**; `EntitlementProvider` interface kept (returns "all unlocked") so the future paywall is config, not surgery. No free/paid split exists in v1 — CON-03 moot until monetization |
| **D-04** | Languages | ► **EN, AR, ES, SO, UR, ZH** | **AR + UR are RTL** → RTL layout pass becomes launch-blocking (T-1301 upgraded); ZH = Simplified assumed (confirm if Traditional needed); translation pipeline sized for 5 locales (T-1302) |
| **D-05** | Streak semantics | **COMPLETED/FALLBACK count; EMERGENCY_OFF/TIMED_OUT break** (as recommended) | Implemented in T-1001 |
| **D-06** | Overlapping alarms | **Queue within ceiling** (as recommended) | T-0405 |
| **D-07** | Remote analytics | **v1 local-only**, opt-in aggregate post-launch | EventStore local; privacy claim airtight |
| **D-08** | Payment methods | ► **Deferred with D-03** — revisit with monetization | T-1203 stays conditional |
| **D-09** | iOS timing | Re-evaluate at beta exit (G7) | unchanged |
| **D-10** | Target markets | ► **Worldwide** | Marketing/legal review shifts to generic; Play listing needs no geo exclusions; data-safety/privacy must satisfy strictest regimes (GDPR) — already compliant by design (on-device) |
| **D-11** | Emergency-off friction | Always ≤2 taps + confirm; optional user "hard mode" later | unchanged |
| **D-12** | Brand name | ► **"Amuka"** | Package name proposal `com.amuka.alarm` (verify Play/identifier availability before first upload — immutable). Update: app display name, listing, notification titles, OEM-guide copy |
| **D-13** | minSdk | **29** (as recommended) | Covers worldwide device spread incl. older Transsion stock; ML Kit floor is 23 — headroom exists if needed later |
| **D-14** | Backend | **None in v1** (as recommended) | unchanged |
| **D-15** | Free-tier definition | ► **Moot — everything free (D-03)** | When monetization returns: default position stays "≤2 steps, no dance, no rotation; math fallback always free" |

## Remaining small items (no blocker)

1. `com.amuka.alarm` — confirm availability in Play Console before first upload.
2. Chinese variant: Simplified (zh-CN) assumed; flag if Traditional also wanted.
3. Somali + Urdu + Arabic translations need native review — budget flagged in T-1302.
