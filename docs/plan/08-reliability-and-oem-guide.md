# 08 — Reliability & OEM Guide

OEM battery managers are the #1 cause of missed alarms (doc §8). There is **no official per-OEM API or documentation** — behavior is documented by the community (dontkillmyapp.com, run by Urbandroid) and must be **re-verified on each physical test device** because menu paths change per OS version. Source status: community-verified, marked accordingly.

## Universal checks (all devices) — the setup checklist order

1. Alarms & reminders special access granted (`canScheduleExactAlarms()`).
2. Full-screen intent allowed (`canUseFullScreenIntent()`, Android 14+).
3. Notifications enabled (`POST_NOTIFICATIONS`, Android 13+).
4. Battery optimization: app NOT in "optimized" bucket → deep link `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` (no Play declaration needed); `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` kept behind a flag pending declaration approval.
5. OEM autostart/background-launch permission — per-brand rows below.
6. "Test alarm in 1 minute" green.
7. **Post-reboot rule:** user must open the app once after any reboot (boot receiver reschedules, but users should verify — documented onboarding copy).

## Per-brand guidance

### Xiaomi / Redmi (MIUI → HyperOS) — dontkillmyapp rank #2 worst

| Setting | Path (verify per OS version) |
|---|---|
| Autostart | Settings → Apps → Manage apps → WakeUp Missions → **Autostart** ON |
| Battery | Same page → Battery saver → **No restrictions** |
| Other permissions | "Show on Lock screen", "Display pop-up windows while running in background" → Allow |
| Recents lock | Long-press app card → padlock (prevents aggressive cleanup) |
| MIUI quirk | "MIUI optimization"/memory extension kills background; morning diagnostics flags late fires |

### Samsung (One UI) — rank #4 worst

| Setting | Path |
|---|---|
| Unrestricted battery | Settings → Apps → WakeUp Missions → Battery → **Unrestricted** |
| Sleeping apps | Settings → Battery/Device care → Background usage limits → **Never sleeping apps** → add |
| Deep sleep check | Remove app from "Sleeping apps"/"Deep sleeping apps" lists if user added it |
| Adaptive battery | Optional; unrestricted covers it |

### Transsion — Tecno (HiOS), Infinix (XOS), itel — Tecno rank #15

| Setting | Path (community + device verification required — sparse docs) |
|---|---|
| Auto-launch | Phone Manager / Phone Master → App management → **Auto-launch management** → allow |
| Power Marathon / battery lab | Phone Manager → Battery → app battery management → **No restrictions / don't optimize** |
| Background keep-alive | Some builds: Settings → Battery → "Background power management" → allow |
| Notes | HiOS "Freezer"/memory-cleaner features are the common killers; low-RAM models worst |

### Google Pixel / stock Android — baseline (rank: clean)

| Setting | Path |
|---|---|
| Battery unrestricted | Settings → Apps → WakeUp Missions → Battery → Unrestricted (usually unnecessary) |
| Nothing else required | setAlarmClock is honored |

### Others in target markets (secondary)

- **Oppo/OnePlus/realme (ColorOS):** Battery → app → "Don't optimize"; App management → auto-launch ON; recents lock.
- **vivo:** Settings → Battery → High background power consumption → allow app.
- **Huawei (EMUI):** Battery → App launch → manage manually → enable all toggles.
- **Motorola/other:** generally clean; battery-unrestricted only.

## In-app implementation

- `OemGuideProvider`: maps `Build.MANUFACTURER` (+ model when needed) → ordered guide steps with screenshots per OS skin family; unknown OEM → generic "allow background activity" guide.
- Every guide ends at **"test alarm in 1 minute"** — the only objective verification.
- **Morning diagnostics** (`lateByMs`/`AlarmRun` gaps): late>30 s → card "Your phone made the alarm late — fix it" → relevant guide row.
- Guides are Markdown-ish content + images so they update without code changes (shipped in assets; verified quarterly — T-1902).

## Honest limits (user-facing copy, REQ-003)

- Force-stop or power-off = alarm cannot fire (system truth, documented, not promised around).
- Some OEMs (worst: older HiOS, MIUI battery) may still kill the app despite every toggle — the app detects and coaches; it cannot guarantee.
