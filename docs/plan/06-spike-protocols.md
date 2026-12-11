# 06 — Spike Protocols

Three throwaway spikes answer "is this feasible on cheap phones?" before production code exists (Phase 1). The document's proposed gates are **adjusted below** — reasons given per spike. Every run is recorded on a shared sheet; the sheet schema is part of each protocol.

## Common rules

- Spikes live in `:spikes` module — never shipped; reuse of code into production requires the production task to re-verify gates (G4).
- All spike devices run the **same build**; results are per-device AND pooled.
- Recording sheet columns for all spikes: `date, device, os, ram_gb, run_id, scenario, result, primary_metric, secondary_metric, notes`.

---

## Spike A — Reliable alarm (GO/NO-GO for the whole product)

**Question:** does `setAlarmClock` + mediaPlayback FGS + FSI ring on time on target phones under real overnight conditions?

**Devices:** all 5 acquired (Samsung A-series, Tecno or Infinix, itel, Xiaomi/Redmi, Pixel-class). ≥2 low-RAM (2–3 GB).

**Runs:**
- **Overnight matrix:** 14 consecutive real nights per device (user-simulated: bedside, screen off, unplugged, typical charge 20–90%). → 70 overnight runs total.
- **State battery:** per device, one run each of: Doze-forced (`adb shell dumpsys deviceidle force-idle`), battery saver ON, DND ON, airplane mode ON, low battery (<15%), app swiped away during ring (watchdog check), reboot 1 h before alarm, force-stop then alarm time passes (expected: no ring — documents the limit), camera-over-lockscreen sanity.

**Environment:** real bedroom conditions; alarm set ~8–10 h ahead; phone face-up on nightstand.

**Record:** harness logs `scheduledMs`, `firedMs`, delta, device state flags, whether FSI displayed, whether audio audible (manual checkbox).

**Pass gate — ADJUSTED from doc:**
- Doc proposed: "≥98% of 50 overnight alarms within 10 s across all phones" — statistically weak (~10 runs/device; one miss = boundary; pooling hides a bad OEM family).
- **New gate:** per device ≥13/14 nights fire within 10 s AND 0 nights >60 s AND 0 missed fires; **every device family must pass individually** (Transsion + Xiaomi are the risk, not the average). State battery: all subtests behave per spec (force-stop = expected miss).

**If it fails:** (1) fix on that family — battery-allowlist deep link, OEM autostart guide, then 7-night rerun; (2) if a family still fails >2/14, evaluate belt-and-suspenders: secondary `setExactAndAllowWhileIdle` backup fire; (3) if a family can't reach ≥85%: ship-blocking decision — onboard-warning + documented limitation vs. dropping the family from the target list. **Do not start Phase 2 with Spike A red on a target family** (doc rule, kept).

---

## Spike B — Face check (GO for face as a default mission)

**Question:** do bundled ML Kit face detection + randomized challenges pass genuine users and reject held-up photos?

**Devices:** 3 — one low-RAM Transsion, one Xiaomi/Redmi, one Pixel/Samsung.

**Runs:**
- **Genuine normal light:** 100 attempts (~150–300 lux, arm's length 30–50 cm, screen at default brightness) — ≥3 participants × ≥2 sessions each to avoid single-face bias.
- **Genuine dim light:** 60 attempts (~20–50 lux) with screen-brighten fill active.
- **Cheat:** 40 attempts — 20 held-up printed/phone photos, 20 replayed videos of the participant.

**Record:** per attempt: challenge set drawn, frames-to-pass or fail-reason, lux band, participant id (initials), outcome.

**Pass gate — KEPT from doc with instrumentation:**
- ≥90/100 genuine normal-light pass; ≥42/60 (70%) dim-light pass; ≥38/40 (95%) cheat attempts fail.
- 95% CI note: 100 genuine attempts ⇒ ±~6% around a true 90% — acceptable for a feasibility gate.

**If it fails:** tune once — `setMinFaceSize`, classification thresholds, frames-required (8→6), `PERFORMANCE_MODE_ACCURATE` on devices that hold frame rate. Re-run 50 attempts. If genuine pass still <85% → face becomes an **opt-in** mission (not default) with fallback always offered; the product survives on QR/steps/math + dance.

---

## Spike C — Dance detection (GO for dance in MVP)

**Question:** does beta pose detection score "energy" reliably on low-end phones, and does it reject standing-still/shaking?

**Devices:** same 3 as Spike B.

**Runs:**
- **Genuine:** 40 dances ×30 s, ≥4 different people, self-chosen movement, phone propped 2–3 m away, vertical, full body in frame, normal light.
- **Cheat:** 40 attempts — 10 stand-still, 15 hold phone and shake it, 15 play a video of a dancing person on a second screen in front of the camera.

**Record:** energy trace (sampled), activeMs accumulated, joints-visible %, fps achieved, thermal throttling observed.

**Pass gate — ADJUSTED:**
- Genuine: ≥38/40 (95%) pass (doc kept).
- Cheat: **split the gate** — stand-still + phone-shake: 0/25 should pass (target ≤1 false-pass); video-of-dancer: measured but **no hard threshold** — pose detection fundamentally cannot distinguish a video of a real dancer (CON-05); result documented as accepted residual risk with mitigation (both-arms+legs requirement, rotation of missions).
- Perf floor: ≥8 fps sustained analysis on the low-RAM device for the full 30 s.

**If it fails:** tune `ENERGY_MIN` and required joint set once on collected traces (offline re-score). If genuine pass <90% or fps floor unmet on Transsion → invoke **REQ-066**: ship Steps + QR as the exercise missions; dance deferred to premium-later after a second-generation attempt. Product is not blocked.

---

## Spike evidence pack (for gate meeting G1)

- Filled protocol sheets (all runs).
- Per-device summary table: median/p95/worst lateness (A); pass% by scenario (B); pass% + cheat% + fps (C).
- One-paragraph risk note per spike incl. residual risks accepted.
- GO/NO-GO decision recorded in minutes; if NO-GO on A for a family → remediation plan attached.
