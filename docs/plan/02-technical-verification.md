# 02 — Technical Verification

**Date checked:** 2026-12-11. Every claim in the source document was checked against current official documentation. Status values: **Confirmed** (doc is right), **Changed** (doc wrong/incomplete — plan adjusted), **Unverified** (no authoritative source found — flagged, mitigated).

---

## A. Alarm scheduling & exact-alarm permissions

| # | Claim / API | Document says | Official docs say | Source | Status | Impact on plan |
|---|---|---|---|---|---|---|
| A1 | `AlarmManager.setAlarmClock` for wake-ups | Use it; shows system alarm icon, treated as user-visible alarm | Correct — highest-priority alarm path; "the system never adjusts their delivery time"; **requires `SCHEDULE_EXACT_ALARM` or `USE_EXACT_ALARM` or SecurityException** | developer.android.com/develop/background-work/services/alarms | Confirmed | Keep. Permission check `canScheduleExactAlarms()` mandatory before every schedule |
| A2 | `USE_EXACT_ALARM` vs `SCHEDULE_EXACT_ALARM` | Manifest declares `USE_EXACT_ALARM` | Correct choice **for an alarm app**: granted on install, no user prompt; `SCHEDULE_EXACT_ALARM` is denied-by-default on Android 14+ for new installs | developer.android.com/about/versions/14/changes/schedule-exact-alarms | Confirmed | Keep `USE_EXACT_ALARM`; still check `canScheduleExactAlarms()` (user/OEM can revoke); listen for `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`; deep link `ACTION_REQUEST_SCHEDULE_EXACT_ALARM` for the denied case |
| A3 | Play declaration for exact alarms | "needs a Play declaration" | Confirmed: `USE_EXACT_ALARM` is a restricted permission; app cannot publish with it unless it qualifies (alarm/timer/calendar). Declaration required in Play Console | support.google.com/googleplay/android-developer/answer/9888170; answer/12253906 | Confirmed | Submit declaration + video early (internal track, Phase 2). Our use case (alarm clock) is a listed acceptable case |
| A4 | Doze / App Standby effects | Spike A tests "survive Doze" | `setAlarmClock` alarms "continue to fire normally. The system exits Doze shortly before those alarms fire." Wake locks ignored in Doze | developer.android.com/training/monitoring-device-state/doze-standby | Confirmed | `setAlarmClock` is the only scheduling API that guarantees this. Battery-saver testing still required (OEM managers can still kill the app process — see H) |
| A5 | Reschedule on reboot/time-change | BootReceiver with BOOT_COMPLETED, TIME_SET, TIMEZONE_CHANGED, MY_PACKAGE_REPLACED | Correct — and all four are also **exemptions allowing FGS starts** if ever needed | developer.android.com/develop/background-work/services/fgs/restrictions-bg-start | Confirmed | Keep; see C2 caveat |
| A6 | PendingIntent flags | `FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE` | Correct | developer.android.com reference PendingIntent | Confirmed | Keep |

## B. Ring service, full-screen intent, lock screen

| # | Claim / API | Document says | Official docs say | Source | Status | Impact on plan |
|---|---|---|---|---|---|---|
| B1 | Start FGS from alarm BroadcastReceiver | `ContextCompat.startForegroundService` in `onReceive` | **Allowed** — the FGS-launch exemption list explicitly includes "your app invokes an exact alarm to complete an action that the user requests" | developer.android.com/develop/background-work/services/fgs/restrictions-bg-start | Confirmed (doc didn't prove it; now verified) | Skeleton approach works on Android 12+ **because** the broadcast comes from an exact alarm |
| B2 | FGS type `mediaPlayback` | "confirm the right type and Play declaration" | `mediaPlayback` = "continue audio or video playback"; permission `FOREGROUND_SERVICE_MEDIA_PLAYBACK` required (Android 14+); runtime prerequisites: none | developer.android.com/develop/background-work/services/fgs/service-types | Confirmed | Declare both. Camera must NOT be in this service — camera runs in RingActivity (a `camera`-type FGS can't even be created while app is backgrounded — while-in-use rule). Service = audio/wake only |
| B3 | FGS declared in Play Console | Implied | Each declared FGS type needs a Play Console declaration with description + demo video | support.google.com …/9888170 (FGS section) | Confirmed | Add to compliance tasks (09) |
| B4 | `USE_FULL_SCREEN_INTENT` on Android 14+ | Special access; user can revoke; setup screen must check | Confirmed: auto-granted **only** for alarm/call core apps; user-toggleable. Check `NotificationManager.canUseFullScreenIntent()`; fix via `Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT` | developer.android.com/about/versions/14/behavior-changes-14; …/9888170 | Confirmed | Setup screen checks at onboarding AND before each schedule; degrade to high-priority heads-up notification if revoked |
| B5 | `showWhenLocked`/`turnScreenOn` manifest attrs | In manifest skeleton | Manifest attrs **deprecated since API 27**; use `Activity.setShowWhenLocked(true)`/`setTurnScreenOn(true)` (current APIs) | developer.android.com/reference/android/app/Activity | Changed | Skeleton updated in 03-architecture (methods in `onCreate`, not manifest) |
| B6 | Camera while screen is locked | Assumed working | Camera is while-in-use: allowed whenever the app is foreground. RingActivity over the keyguard *is* foreground → legal. OEM lock-screen camera quirks are device-dependent | restrictions-bg-start (while-in-use rules); CameraX docs | Partially confirmed | Spike A/B must test camera-over-lockscreen per device; design an "unlock to continue" fallback state |
| B7 | Audio on `USAGE_ALARM` | In skeleton | Correct stream for alarms; respects alarm volume, bypasses DND for alarm audio on stock Android | AudioAttributes reference | Confirmed | Keep; add `AudioFocusRequest` handling + `VIBRATE` permission (missing) |
| B8 | `excludeFromRecents`, `singleTask` | In skeleton | Valid | Activity docs | Confirmed | Keep |

## C. Lifecycle resilience (reboot, swipe-away, force-stop, boot)

| # | Claim / API | Document says | Official docs say | Source | Status | Impact on plan |
|---|---|---|---|---|---|---|
| C1 | Survive swipe-away | Watchdog re-rings if app killed | Partially true: swipe-away kills the task but the scheduled `setAlarmClock` PendingIntent survives → next fires anyway. Mid-mission swipe-away needs the persisted-state watchdog the doc describes | doze-standby + FGS docs | Confirmed | Persist alarm/mission state in Room after every transition (03) |
| C2 | BootReceiver starts FGS | Implied safe | **Changed on Android 15**: `BOOT_COMPLETED` receivers may NOT launch `mediaPlayback` (or camera/mic/dataSync/phoneCall/mediaProjection) FGS → ForegroundServiceStartNotAllowedException | developer.android.com/about/versions/15/behavior-changes-15#fgs-boot-completed | Changed | BootReceiver must ONLY reschedule alarms — never start services. Alarm that was ringing when phone rebooted: reschedule → if its time window is still valid, ring again via `setAlarmClock` (immediate) |
| C3 | Force-stop | Listed in test matrix | After force-stop, ALL PendingIntents/alarms are cleared and nothing restarts until user opens app — **unfixable by design** | AlarmManager semantics (docs + AOSP behavior) | Confirmed (limitation) | Detect "was ringing → force-stopped" at next launch; show guidance; onboarding explains force-stop kills alarms |
| C4 | Watchdog via FGS | "re-show FSI + restart audio if UI not foreground 45 s" | Legal: the already-running FGS can update/re-post its FSI notification; re-posting while ringing is the standard pattern | NotificationCompat + FGS docs | Confirmed | Implement watchdog inside RingService (not a second service) |

## D. Notifications & runtime permissions

| # | Claim / API | Document says | Official docs say | Source | Status | Impact on plan |
|---|---|---|---|---|---|---|
| D1 | `POST_NOTIFICATIONS` | In manifest | Runtime permission on Android 13+; off-by-default for new installs; **not required to *run* an FGS** — the FGS notification is then hidden from drawer (still in Task Manager) | developer.android.com/develop/ui/views/notifications/notification-permission | Confirmed | Request in onboarding (it's the channel for FSI + next-morning diagnostics). If denied: FGS still rings; FSI may not fire → treat as critical in setup checklist |
| D2 | Channel `IMPORTANCE_HIGH` + `CATEGORY_ALARM` + `PRIORITY_MAX` + FSI | In skeleton | Correct combination for alarm-style FSI | Notification docs | Confirmed | Keep; add `setVisibility(VISIBILITY_PUBLIC)` for lock-screen notification |
| D3 | `ACTIVITY_RECOGNITION` | **Missing from skeleton** | Runtime permission required for `TYPE_STEP_COUNTER`/`TYPE_STEP_DETECTOR` on Android 10+ | developer.android.com/about/versions/10/privacy/changes | Changed (gap confirmed) | Add to manifest + onboarding permission flow |
| D4 | `CAMERA` runtime | In manifest | Required for face/dance/QR; while-in-use (foreground only) | Permissions docs | Confirmed | Request at first camera mission, not at install; "no-camera" routine must remain possible → build-time mission availability flags |
| D5 | Battery optimization exemption | Setup asks "battery unrestricted" | Two paths: `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (needs Play declaration — alarm apps qualify) or `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` deep link (no declaration) | doze-standby; …/9888170 | Confirmed | Use settings deep-link first (zero review risk); offer direct request only if testing shows it necessary — decision recorded in 11 |

## E. Camera & ML Kit

| # | Claim / API | Document says | Official docs say | Source | Status | Impact on plan |
|---|---|---|---|---|---|---|
| E1 | CameraX for preview + analysis | CameraX `ImageAnalysis` | Stable **1.7.0** (Nov 18, 2026); `camera-mlkit-vision` integration artifact exists; device quirks database built-in — good fit for Transsion devices | developer.android.com/jetpack/androidx/releases/camera | Confirmed | Pin 1.7.0; use `STRATEGY_KEEP_ONLY_LATEST`, 480×360+ analysis stream |
| E2 | ML Kit face detection | Face detection, eye-open/smile/head-Euler | Available. **Bundled** `face-detection:16.1.7` (+6.9 MB, offline-safe) vs **unbundled** `play-services-mlkit-face-detection:17.1.0` (~800 KB, model downloads via Play Services — silent "no results" before download finishes) | developers.google.com/ml-kit/vision/face-detection/android | Confirmed + gap | Use **bundled** (offline guarantee, no Play-Services dependency on Transsion phones). `CLASSIFICATION_MODE_ALL` for eye/smile probs. Euler-angle sign is device-dependent — calibrate in spike (doc already flags) |
| E3 | ML Kit pose detection | Dance scoring via pose landmarks | **Still beta**: `pose-detection:18.0.0-beta5` "not subject to any SLA or deprecation policy"; **bundled only** (+10.1 MB base, +13.3 MB accurate); ~30 fps on Pixel 3XL base | developers.google.com/ml-kit/vision/pose-detection/android | Confirmed (beta status = risk) | Beta + 10 MB weight + low-end CPU → Spike C is genuinely load-bearing; Steps/QR contingency (REQ-066) stays |
| E4 | ML Kit barcode scanning | Scan QR | Bundled `17.3.0` (+2.4 MB) / unbundled `18.3.1`; restrict to `FORMAT_QR_CODE` for speed; auto-zoom available ≥17.2.0 | developers.google.com/ml-kit/vision/barcode-scanning/android | Confirmed | Bundled, QR-only format filter |
| E5 | Model availability offline | Assumed | Unbundled models return no results until downloaded; install-time download via manifest `DEPENDENCIES` meta-data or `ModuleInstallClient` | ML Kit installation-paths docs | Confirmed | Bundled choice removes the failure mode entirely; still warm-up detectors once at onboarding (first-inference CPU init is slow) |

## F. Sensors

| # | Claim / API | Document says | Official docs say | Source | Status | Impact on plan |
|---|---|---|---|---|---|---|
| F1 | Step counter | "steps use the step counter" | `TYPE_STEP_COUNTER` = steps since boot (needs baseline subtraction); `TYPE_STEP_DETECTOR` = per-step events, <2 s latency — **better for a short mission**; both need ACTIVITY_RECOGNITION | sensor docs + privacy-changes-10 | Confirmed | Use `TYPE_STEP_DETECTOR` primarily; counter as cross-check. Some itel/feature-class devices lack the sensor → detect `PackageManager.FEATURE_SENSOR_STEP_COUNTER`, hide mission if absent |

## G. Libraries & SDK levels

| # | Claim / API | Document says | Official docs say | Source | Status | Impact on plan |
|---|---|---|---|---|---|---|
| G1 | Room | In library list | Stable **2.8.5**; Room Gradle Plugin exports schemas for migrations | developer.android.com/jetpack/androidx/releases/room | Confirmed | 2.8.5 + KSP + schema export |
| G2 | Compose | In library list | BOM current at **2026.12.00**; pin **2026.11.01** (≥7-day vetting rule); needs Kotlin 2.x Compose compiler plugin | developer.android.com/jetpack/compose/bom/bom-mapping | Confirmed | Pin per version-catalog in 04 |
| G3 | WorkManager | Listed as alarm infra | Only for **deferrable** work (15-min flex floor); never for alarm timing | WorkManager + alarms docs | Confirmed (scope corrected) | Keep for log cleanup/reschedule-audit only |
| G4 | minSdk | Test matrix starts at Android 10 | ML Kit floor = 23; WorkManager floor = 24; CameraX = 21. Doc's matrix ⇒ **minSdk 29** | library release pages + §6 matrix | Confirmed recommendation | minSdk 29; revisit to 26 only if itel Android-Go devices matter (question in 11) |
| G5 | targetSdk | Not stated | **API 36 (Android 16) required for new apps since Aug 31, 2026** | support.google.com …/answer/11926878 | Changed (doc silent) | targetSdk 36 → edge-to-edge mandatory, predictive back (see H3) |
| G6 | Kotlin/AGP | Not stated | Compile with current stable AGP + Kotlin 2.x (Compose compiler plugin) | android build docs | Confirmed | Pin in project setup task |

## H. Cross-cutting behavior changes

| # | Claim / API | Document says | Official docs say | Source | Status | Impact on plan |
|---|---|---|---|---|---|---|
| H1 | While-in-use FGS restriction | Not mentioned | Can't create a camera/mic FGS from background *even with an exemption* — so camera logic must live in the Activity, never the service | restrictions-bg-start | Confirmed (reinforces design) | Architecture enforces: RingService = audio+notification only |
| H2 | Predictive back (target 36) | Not mentioned | `onBackPressed` / `KEYCODE_BACK` no longer dispatched — can't "trap" the back button | behavior-changes-16 | Changed (new constraint) | Don't intercept back; let user leave → watchdog re-rings. Simpler + policy-cleaner |
| H3 | Edge-to-edge (target 36) | Not mentioned | Mandatory, no opt-out | behavior-changes-16 | Confirmed | Design insets-safe ring screen |
| H4 | OEM battery killers | Onboarding guides planned | No official API exists; community data ranks Xiaomi #2, Samsung #4, Tecno #15 worst offenders | dontkillmyapp.com (community, unofficial) | Unverified (only community source) | Guides built per-OEM + runtime late-alarm diagnostics (REQ-104) — never claim a guaranteed fix |

## I. iOS path (later phase)

| # | Claim / API | Document says | Official docs say | Source | Status | Impact on plan |
|---|---|---|---|---|---|---|
| I1 | AlarmKit, iOS 26+ | iPhone later via AlarmKit | **Confirmed real**: AlarmKit framework, iOS/iPadOS 26.0+, macCatalyst 26. `AlarmManager`/`Alarm` types; schedule, pause, resume, cancel; snooze supported; **system-owned templated/widget presentations (Live Activity)** | developer.apple.com/documentation/alarmkit | Confirmed | iOS can't run mission logic *at ring time* — the system presents the alert; missions run only after the user opens the app. Doc's "plan follow-up alarms" mitigation is right: schedule backup rings that keep firing until the app records completion |
| I2 | iOS feature parity | Implied later | No verified path to camera-mission-at-fire-time on iOS | — | Unverified | iOS scope = alarm + post-dismiss routine verification; document the delta in 11 |

---

## Corrections applied to the document's skeleton code

1. **Manifest additions** (all verified above): `ACTIVITY_RECOGNITION`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `VIBRATE`. Manifest comment about `FOREGROUND_SERVICE_<TYPE>` was directionally right — the exact permission is `FOREGROUND_SERVICE_MEDIA_PLAYBACK`.
2. **`android:showWhenLocked`/`android:turnScreenOn` manifest attrs → Activity methods** `setShowWhenLocked(true)`/`setTurnScreenOn(true)` + `getWindow().addFlags(FLAG_KEEP_SCREEN_ON)` during missions.
3. **BootReceiver may not start any FGS** (Android 15) — reschedule only; also `MY_PACKAGE_REPLACED` works in the same receiver but keep actions in one `intent-filter` per system-broadcast group for clarity.
4. **ML Kit → bundled variants** for face/barcode (pose has no unbundled option anyway); removes first-run-download failure mode entirely; ~+19 MB APK — acceptable, or split via Play Feature Delivery later.
5. **`setAlarmClock` requires permission check first** — skeleton omits `canScheduleExactAlarms()` gate (SecurityException crash otherwise).
6. **`MediaPlayer` in FGS needs `AudioFocusRequest` + `VIBRATE` + doze-safe partial WakeLock** (partial wake locks are ignored *during* Doze but the system exits Doze before `setAlarmClock` fires — the wake lock matters for the mission duration after firing).
7. **Step mission must use `TYPE_STEP_DETECTOR`** (per-step events) not only `TYPE_STEP_COUNTER` (steps-since-boot needs a baseline — still useful as cross-check).
8. **Pose detection is beta** — pin `18.0.0-beta5`, isolate behind the `Mission` interface, keep the Steps/QR contingency warm.
9. **`getPoseLandmark(it)?.inFrameLikelihood`** — verify API shape on device (doc self-flagged the Euler sign; same caution applies to landmark confidence field naming across beta versions).
10. **Don't block the Back button** — Android 16 predictive back removes `onBackPressed`/`KEYCODE_BACK`; mission-abandon = watchdog path, not key interception.

## Could not verify

| Item | Why | Handling |
|---|---|---|
| Camera preview *on the lock screen* on Transsion/Xiaomi specifically | No official doc enumerates OEM lock-screen camera policy | Spike A/B acceptance criteria include it per device; "unlock first" fallback state designed |
| `headEulerAngleY` sign/front-camera mirroring | Doc self-flagged; device-dependent | Calibrate on each test device in Spike B |
| OEM autostart/battery-manager intents (Tecno/Infinix/itel) | No official documentation exists; only community sources (dontkillmyapp) | Guides shipped per-OEM + in-app self-test (REQ-103) + morning diagnostics (REQ-104) instead of blind trust |
| Android 16 "all apps" page full surface | Reviewed target-36 changes; all-apps page lists standard UX items — no alarm items found, but line-by-line review not completed | Re-check at Phase 2 environment setup |
| ML Kit pose accuracy on ≤3 GB RAM Transsion devices | Vendor states ~30 fps on Pixel 3XL only | Spike C measures per-device; contingency documented |
| AlarmKit mission-capable-at-ring-time | Docs show system-owned presentations; no documented way to run app logic at fire time | iOS treated as reduced-scope phase (I2) |
