# 05 — Phases, Schedule & Gates

Phases follow the document's structure, adjusted where verification changed the work (see notes). Estimates are honest replans of the doc's numbers — the doc's 16-week plan implicitly assumes ~1.5–2 devs.

## Phase table

| Phase | Scope | Entry criteria | Exit criteria (gate) | Deliverables |
|---|---|---|---|---|
| **P0 Validate & set up** (W1) | Prototype study, device procurement, decisions, repo+CI | Kickoff | **G0**: ≥5 user sessions done; ≥5 devices on-site; decisions D-01…D-10 locked; repo+CI green | Study report, decision log, repo |
| **P1 Spikes** (W1–4) | Spike A/B/C throwaway protos + protocols (doc 06) | G0 | **G1**: Spike A passes per adjusted protocol on all 5 devices; B and C pass or contingency declared | Protocol sheets, gate minutes |
| **P2 Alarm engine + shell** (W5–7) | Room, screens shell, scheduler, receivers, RingService/Activity, watchdog, emergency-off | G1 | **G2**: 10 consecutive correct nights × 3 phones, locked; emergency-off verified | Internal build 0.2 |
| **P3 Mission framework + QR/Steps/Math** (W8–10) | Mission interface+runner, routine editor, QR reg+mission, steps, math, fallback | G2 | **G3**: full routine QR+steps+math dismisses; mid-mission leave re-rings ≤60 s | Internal build 0.3 |
| **P4 Face + Dance** (W11–13) | Productionize spikes B/C, low-light, haptics, a11y pass | G3 | **G4**: adjusted spike gates pass on production code, all test devices | Internal build 0.4 |
| **P5 Reliability + onboarding** (W14–15) | Setup checklist, OEM guides, self-test, morning diagnostics, streaks/history/settings/backup | G4 | **G5**: §6 matrix subset green; overnight farm running 14 days clean | Internal build 0.5 |
| **P6 Compliance + localization** (W16–17) | Declarations, privacy policy, listing, **6-language localization**, a11y (billing removed — D-03) | G5 | **G6**: internal-track review green incl. USE_EXACT_ALARM + FSI + FGS declarations; crash-free ≥99.5% on internal | Internal build 0.9 |
| **P7 Beta + launch** (W18–20) | 30–100 beta × 2 wks, fix sprint, staged rollout | G6 | **G7**: on-time ≥99% beta (per 06 adjusted measure); <5% stuck >5 min; staged rollout live | Release build 1.0 |

## Week-by-week — Team A: 1 developer — **OPERATIVE SCHEDULE (decided: solo dev, ≈19–21 weeks)**

| Wk | Work |
|---|---|
| 1 | T-0101–0104 setup/CI/Play; T-0001 study (owner drives); T-1701 Spike A start. Devices ordered — long-lead risk flagged |
| 2 | Spike A harness done → overnight runs begin (14 nights across 5 devices, parallel); Spike B proto days |
| 3 | Spike C proto; B/C human-attempt runs (volunteers); farm keeps collecting |
| 4 | Finish 14-night matrix; **G1 gate review**; buffer for Spike A fixes if a device family fails |
| 5 | T-0301–0304 data layer; T-0401–0404 alarm engine |
| 6 | T-0501–0505 ring experience + watchdog + emergency |
| 7 | Screens shell (T-0202/0203/0205); **G2**: 10-night check starts W6 end → confirm by W8 |
| 8–9 | T-0601–0603 framework; T-0701 math, T-0702 steps, T-0703/0704 QR; T-0204 routine builder |
| 10 | **G3** verify; T-0705 face mission build |
| 11–12 | Face tuning on devices; T-0706 dance build; T-0801/0802 anti-cheat batteries |
| 13 | **G4** production gates re-run; T-0707 warm-up; T-1401/1402 a11y+haptics |
| 14–15 | T-0901–0905 permissions+OEM+diagnostics; T-1001–1003 streaks/history; T-1101–1103 settings/backup; **G5** + farm formal launch |
| 16 | T-1601–1603 compliance pack (declarations, privacy, listing); T-1301 strings/RTL audit |
| 17 | T-1302 five-locale translation + review; T-0210 a11y pass; internal-track submission → **G6** |
| 18–19 | Closed beta (T-1801) + fix sprint (T-1803); farm report |
| 19–21 | **G7** → staged rollout (T-1804), monitoring (T-1901) |

## Week-by-week — Team B: 2 devs + part-time QA (≈16–17 weeks — matches doc's 14–16 with buffer)

| Wk | Dev 1 | Dev 2 | QA (part-time) |
|---|---|---|---|
| 1 | Setup/CI; Spike A start | Design system; Room schema | Device inventory + harness plan |
| 2 | Spike A runs live; Spike B | Spike C proto | Runs B/C attempt batteries |
| 3 | B tuning; farm watches | C tuning | Overnight log review daily |
| 4 | **G1** review; fixes | fixes | Gate evidence pack |
| 5 | Alarm engine T-0401–0405 | Screens shell T-0202/03/05 | — |
| 6 | Ring Svc/Act T-0501–0505 | Routine builder T-0204 | G2 10-night run |
| 7 | Mission framework T-0601–03 | Math+Steps missions | — |
| 8 | QR reg+mission T-0703/04 | Onboarding+setup T-0208/0901 | **G3** verify |
| 9 | Face mission T-0705 | Dance mission T-0706 | Face/dance test batteries |
| 10 | Face tuning | Dance tuning | Cheat battery runs |
| 11 | **G4** prod-gate rerun | warm-up, haptics, a11y | Regression |
| 12 | OEM guides+diagnostics T-0902–05 | Streaks/history T-1001–03 | §6 matrix execution |
| 13 | Settings/backup T-1101–03 | Billing T-1201–02 | **G5** farm formal start |
| 14 | Paywall finish; compliance T-1601–04 | Localization T-1301–02 | Internal-track checks → **G6** |
| 15–16 | Beta support + fix sprint | fix sprint | Beta metrics watch → **G7** → staged rollout |

## Critical path

```
devices arrive → Spike A harness → 14-night matrix → G1 → alarm engine →
ring+watchdog → G2 → missions+framework → G3 → face/dance prod → G4 →
reliability+setup → G5 → billing+declarations → G6 → beta → G7 → rollout
```

Longest single dependency: the 14-night reliability matrix — **start Spike A's harness in week 1**; everything else can slip a week except this. Second: Play declaration review latency (submit at first internal build, not at launch — REQ-164).

## Go/No-Go gates

| Gate | Pass condition | Fail action |
|---|---|---|
| G0 | study done, devices here, decisions locked | Delay build start; escalate procurement |
| G1 | Spike A ≥ protocol on all families; B, C measured | A fails on a family → fix + rerun before ANY feature work (doc rule); C fails → REQ-066 contingency (dance→premium-later) |
| G2 | 10/10 nights correct ×3 phones locked | No mission work until alarm core proven |
| G3 | routine dismisses; watchdog re-ring ≤60 s | Fix before vision missions |
| G4 | prod code meets adjusted B/C gates | Tune or cut dance to premium |
| G5 | matrix green + farm stable 14 days | Hold launch scope; don't enter billing sprint |
| G6 | internal track approved incl. all declarations | Escalate declaration rejection to Play support w/ video evidence |
| G7 | beta on-time ≥99%; <5% stuck >5 min | Extend beta; don't stage rollout |
