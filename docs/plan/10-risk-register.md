# 10 — Risk Register

L = likelihood (H/M/L), I = impact (H/M/L). Every risk has an early-warning signal, mitigation, owner, and the trigger that activates the contingency.

## Technical risks

| ID | Risk | L | I | Early warning | Mitigation | Owner | Contingency trigger |
|---|---|---|---|---|---|---|---|
| R-01 | OEM battery managers kill app → missed alarms | H | H | Farm shows family-specific misses; beta on-time <97% | Setup checklist, OEM guides, allowlist, self-test, morning diagnostics | DEV | Any family <85% in Spike A after fixes → family-specific onboarding warning or drop family |
| R-02 | `USE_EXACT_ALARM` / FSI / FGS declarations rejected by Play | M | H | Internal-track review returns policy flags | Apply early (Phase 2), demo video, alarm-first listing copy | TPM | Rejection after appeal → fall back to SCHEDULE_EXACT_ALARM user-grant flow + heads-up-only mode (degraded UX) |
| R-03 | Pose detection (beta) inaccurate/slow on low-RAM Transsion | H | M | Spike C genuine pass <90% or <8 fps | Tune ENERGY_MIN/joints; isolate behind Mission iface | DEV | Fail after one tuning round → REQ-066: ship Steps+QR, dance = later premium |
| R-04 | Face check weak in dark bedrooms | M | H | Dim-light pass <70% in Spike B | Screen-brighten fill, exposure bump, "Too dark"→fallback | DEV | Persistent <70% → face = opt-in mission only |
| R-05 | Camera unavailable over lockscreen on specific OEMs | M | H | Spike A/B camera-over-lockscreen test fails on a family | "Unlock to continue" fallback state designed in | DEV | Any Priority-1 device fails → default routines avoid camera-first ordering on that OEM |
| R-06 | ML Kit models unavailable/fail at runtime | L | M | `model_init_fail` events in beta | Bundled models + onboarding warm-up + auto-fallback | DEV | Failure cluster on a family → disable vision missions there, use QR/steps |
| R-07 | Watchdog/FSI re-post ignored by OEM | M | M | Farm swipe-away test misses | Re-post + audio restart + notification | DEV | Family fails → escalate mitigation or accept documented limitation |
| R-08 | Step sensor absent/locked on entry devices | M | M | `FEATURE_SENSOR_STEP_COUNTER` false rate in beta | Sensor-detect at build time; mission hidden | DEV | >20% of target fleet lacks it → deprioritize steps to optional |
| R-09 | 10–19 MB ML Kit size hurts install on metered data | M | M | Beta install size complaints / drop-off at download | Play Feature Delivery for vision module if needed | DEV | Install drop-off visible → move models to DFM |
| R-10 | Android version drift (16→17 changes) | M | M | Quarterly SDK review finds new alarm restriction | SDK-upgrade cadence in T-1902 | TPM | New restriction → mitigation sprint before targetSdk bump deadline |

## Product & market risks

| ID | Risk | L | I | Early warning | Mitigation | Owner | Contingency trigger |
|---|---|---|---|---|---|---|---|
| R-11 | **Users uninstall because alarm too hard** — core tension of the product | H | H | Beta uninstall rate, emergency-off rate, 1-star "too hard" reviews, fallback overuse | Tiered routine presets (easy/medium/hard), emergency-off always reachable, streak-reward framing, onboarding expectation-setting | PO | Beta: >30% daily emergency-off or uninstalls >15%/wk → simplify default routine to QR+math |
| R-12 | Crowded market (Alarmy, Wakin, WakeProof…) | H | M | CAC/install ratio poor in soft launch | Differentiate on routine chains + low-end reliability + local languages/pricing (doc's own bet) | PO | Soft-launch CTR < benchmark → reposition copy/onboarding before paid UA |
| R-13 | Free-tier limits feel punitive → bad reviews | M | M | Reviews mention paywall at 2 missions | Generous-feeling defaults (2 slots + math fallback free); paywall framed as "more wake-up power" | PO | Rating <4.2 with paywall complaints → adjust free cap |
| R-14 | Monetization model wrong for market (mobile money vs card) | M | M | Beta payment conversion ≈0 | D-08 decision early; mobile-money spike ready (T-1203) | PO | Conversion <1% after 2 weeks → activate alt payment path |
| R-15 | Cheat culture spreads (QR photo, video-of-dancer) | M | L | Community posts; mission-completion anomalies | Spot rotation, arms+legs rule, residual-risk acceptance | DEV | Measured cheat completion >20% → add challenge variants |
| R-16 | Emergency-off abuse renders app useless for a user segment | M | L | Stats show daily EMERGENCY_OFF per user | Surface pattern in stats; suggested friction toggle (D-11) — never remove the valve | PO | >25% of runs EMERGENCY_OFF → onboarding re-pitch + default harder routine nudge |
| R-17 | "Alarm didn't ring" review storm despite decent stats | M | H | Ratings keyword monitor | Diagnostics card, honest education, rapid response templates | TPM | Rating drop <4.0 → support push + reliability sprint |
| R-18 | Privacy press angle — "alarm watches you" | L | M | Press/community questions | Proactive on-device copy, open privacy page, no-upload guarantee verifiable | PO | Coverage → publish on-device data-flow explainer |
| R-19 | Schedule slips: spikes or reliability burn more cycles | H | M | Any gate slips >1 wk | Gates exist to catch early; scope-cut ladder ready: dance → premium, iOS → later, backend → never | TPM | G1/G4 slip >2 wks → cut ladder invoked, timeline re-baselined |
| R-20 | Solo-dev burnout/single point of failure (Team A) | M | H | Velocity drops | Docs in repo (this plan), CI, code review w/ external help if possible | TPM | Dev unavailable >1 wk → scope freeze, protect farm data, hire/partner |

## Risk themes worth noting

- **R-01 × R-11 interact:** an OEM-killed alarm *and* a hard-to-dismiss alarm read identically in reviews ("it didn't work"). Diagnostics + honest copy separate the two.
- **R-02 gates everything commercial:** no declaration approval → no Play listing with exact alarms. It's why declaration submission sits at Phase 2, not launch.
- Residual risks *accepted* (documented, not fixed): video-of-dancer cheat, QR-carried-to-bed, powered-off phone, force-stop.
