# 11 — Open Questions & Decisions

Each decision lists my recommendation and the **cost of deciding late**. Decide D-01…D-05 this week (gate G0 blocks on them).

| ID | Decision | Options | Recommendation | Cost of deciding late |
|---|---|---|---|---|
| **D-01** | Platforms & order | Android-only first / parallel iOS | **Android-only first.** AlarmKit can't run mission logic at ring time (system-owned UI) — iOS is a reduced product; revisit after Android PMF | Low if decided now; high if iOS promised to stakeholders — it's a different feature set |
| **D-02** | Snooze for routine-less alarms | none / standard snooze | **No snooze in v1** — simpler, on-brand, one less escape path to police | Low — additive later, but user expectation resets if added then removed |
| **D-03** | Pricing model | one-time / subscription / hybrid | **One-time unlock (local-adjusted ~$3–5)** — matches offline-first, price-sensitive Transsion markets; subscription only if a backend feature later needs it | Medium — billing code is behind EntitlementProvider so switching is contained; but retro price changes anger early buyers |
| **D-04** | Languages | EN only / +market languages | **English at launch** + 1 market language once D-10 lands (Swahili if E. Africa; Hausa if Nigeria) | Low — strings externalized from day 1 (T-1301) |
| **D-05** | Streak semantics | strict / forgiving | **COMPLETED or FALLBACK count; EMERGENCY_OFF/TIMED_OUT break** — rewards showing up, doesn't reward the valve | Low — query-only change, but don't change post-launch (visible in stats) |
| **D-06** | Overlapping alarms | queue / mark MISSED / forbid | **Queue** — second rings when current run ends if within its ceiling | Low — policy switch in scheduler |
| **D-07** | Remote analytics | none / opt-in / always | **v1 local-only**; optional opt-in aggregate events post-launch w/ policy update — keeps "nothing uploaded" airtight | Low — EventStore already structures events for later opt-in upload |
| **D-08** | Payment methods | Play Billing only / +mobile money | **Play Billing first**; pre-build mobile-money path (T-1203) only if D-10 confirms a market where cards are rare | Medium — retrofitting payments mid-beta splits cohorts |
| **D-09** | iOS timing | after PMF / parallel / never | **Re-evaluate at beta exit (G7)** — needs the AlarmKit feasibility memo (T-2001) first | Low |
| **D-10** | Target markets | global / specific countries | **Pick ≤2 markets** (Transsion dominance ⇒ W./E. Africa likely); drives D-04, D-08, legal review, pricing tiers | High — every day undecided delays localization + payment + legal work |
| **D-11** | Emergency-off friction | none / confirm delay / extra task | **Always ≤2 taps + confirm** (current design); optional user-enabled "hard mode" adding a 10-s hold — suggested addition, not in doc scope | Low — additive |
| **D-12** | Brand/package name | TBD | **Lock before first Play upload** — `applicationId` is immutable forever | **High** — package name can't change post-upload; name in every screen/store asset |
| **D-13** | minSdk | 29 / 26 | **29** per doc's test matrix; drop to 26 **only if** research shows meaningful itel Android-Go (Oreo/Pie) share | Low — decided at T-0101; widening later is cheap |
| **D-14** | Backend now? | none / accounts+sync | **None in v1** — doc's own call; keeps privacy claim clean and cuts ~4 weeks | Low — architecture tolerates adding later |
| **D-15** | Free-tier definition (CON-03) | 2-steps-no-dance / other | **Free = ≤2 steps, no dance, no spot rotation; math fallback never counted** | Low — entitlement flag, but must ship consistently with listing copy |

## Assumptions I proceeded on (no answer needed unless wrong)

1. Mission timeouts: per-mission 180 s + global `emergencyOffMinutes` ceiling (AMB-01).
2. "I can't do this now" is available from the first second (CON-02).
3. Watchdog SLA: flag at 45 s, guaranteed re-ring ≤60 s (CON-01).
4. No wearable/companion devices in scope.
5. Documents' "mobile money" means African-market payment aggregators — gated behind D-08/D-10.
6. The app carries no ads (none mentioned in doc).
