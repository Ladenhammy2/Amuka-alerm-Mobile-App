# 00 — Executive Summary

**Product:** **Amuka** (formerly "WakeUp Missions") — an Android alarm that rings until the user completes a routine of missions (face check → dance → sink-QR → steps → math fallback). Android-first, fully on-device camera/motion processing, emergency dismiss always available, watchdog re-rings if the user escapes. **Free at launch** (monetization deferred), **worldwide**, **6 languages**: EN, AR, ES, SO, UR, ZH (Arabic + Urdu = RTL).

**Verdict on the source document:** good draft by a non-expert — the architecture shape is right, the phased approach is right, and its humility markers ("proposed", "verify") were warranted. Verified claims held up ~85%; the corrections below are meaningful but not fatal.

## Recommended approach

- **1 app, gated phases, spikes first.** The three feasibility spikes (alarm reliability, face, dance) run weeks 1–4 on 5 real devices before any production code — the whole product stands on Spike A.
- **Team: 1 Android dev ≈ 19–21 weeks** to staged launch (decided: solo dev). The 2-dev+QA alternative ≈16–17 wks is in doc 05 if staffing changes. Removing billing from v1 trims ~1 week off the earlier 20–22 estimate.
- **Stack:** Kotlin, Compose (BOM 2026.11.01), Room 2.8.5, CameraX 1.7.0, ML Kit **bundled** models, `setAlarmClock` + `mediaPlayback` FGS + FSI; minSdk 29, targetSdk 36.

## Three biggest corrections to the document

1. **Permission/service model had real gaps:** `ACTIVITY_RECOGNITION` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK` + `VIBRATE` were missing; Android 15 bans starting a `mediaPlayback` FGS from `BOOT_COMPLETED` (boot = reschedule-only); `setAlarmClock` still needs an exact-alarm permission check; predictive back (target 36) means the ring screen *cannot* trap the back button — the watchdog, not key-blocking, is the anti-escape mechanism.
2. **ML Kit reality:** pose detection is **still beta** (+10 MB, bundled-only) — dance stays a gated spike with a Steps+QR contingency; face/barcode should use **bundled** models or first-use offline fails silently on Transsion phones.
3. **Statistically weak gates:** "98% of 50 alarms pooled" can't detect a killer OEM family — replaced by per-family criteria (≥13/14 nights, zero >60 s misses); the "video of a dancer" cheat test is unachievable by design (pose can't tell video from reality) — gate split, residual risk accepted in writing.

## Top 10 risks (full register: doc 10)

1. OEM battery killers → missed alarms (Transsion/Xiaomi) — *the* product risk.
2. Users uninstall because it's too hard — the product's central tension.
3. Play declaration rejections (exact alarm / FSI / FGS).
4. Pose-detection quality on 2 GB phones (beta SDK).
5. Dark bedrooms break face check.
6. Camera-over-lockscreen unknowns per OEM.
7. Crowded market — differentiation must land.
8. Free-tier backlash / pricing-model miss.
9. "Didn't ring" review storm even at 99% reliability.
10. Schedule slip on the 14-night reliability matrix (longest dependency — starts week 1).

## Decisions — locked 2026-12-11 (doc 11)

- **D-01** Android-only first; iOS/AlarmKit re-evaluated at beta exit.
- **D-03/D-08/D-15** Free at launch; billing+paywall deferred post-launch (entitlement abstraction kept).
- **D-10** Worldwide market; **D-04** EN/AR/ES/SO/UR/ZH — RTL support is launch-blocking.
- **D-12** Brand = **Amuka**; package `com.amuka.alarm` pending availability check.
- **Team** 1 developer; **D-13** minSdk 29; **D-14** no backend.
- Still open (non-blocking): package availability confirm, Chinese Traditional variant need.

## Go / No-Go

**GO — conditional.** The concept is buildable today; every mechanism verified against current docs. Conditions: (a) Spike A passes per-family on the 5 devices before Phase 2; (b) Play declarations applied at Phase 2, not launch; (c) the honest-limits copy (force-stop/power-off kills alarms; "hard, not impossible") ships in onboarding and listing; (d) dance is scoped as a gated feature with the Steps+QR fallback ready.

*Files: 00–11 in `docs/plan/`. Requirements: 76 traced (54 Must / 17 Should / 5 Could), 21 contradictions/gaps resolved, all verified claims sourced as of 2026-12-11.*
