# Amuka — agent/build notes

Android alarm app (missions: face check, dance, sink QR, steps, math fallback).
Plan docs: `docs/plan/` on branch `docs/implementation-plan`.

## Build on this machine

- Working JDK: `C:\Users\USER\.jdks\jdk-21.0.13` (the `jbr-21.0.11` on PATH is broken —
  do not rely on system `java`).
- Android SDK: `C:\Users\USER\AppData\Local\Android\Sdk` (set in `local.properties`,
  which is git-ignored). Platforms 34/36/36.1/37.1 installed; AGP auto-installs
  missing SDK packages.
- Build:
  `JAVA_HOME="C:\Users\USER\.jdks\jdk-21.0.13" ./gradlew :app:assembleDebug`
- Output: `app/build/outputs/apk/debug/app-debug.apk`

## Toolchain pins

- Gradle 9.6.0 (wrapper), AGP 9.5.3, built-in Kotlin (KGP 2.4.10 via the
  compose/jvm plugin declarations — do NOT re-add `org.jetbrains.kotlin.android`,
  AGP 9 rejects it).
- compileSdk 37.1 (`compileSdk { version = release(37) { minorApiLevel = 1 } }` —
  required by Compose 1.13/navigation 2.10.x AAR metadata), targetSdk 36, minSdk 29.
- `jvmToolchain(17)` does NOT work here (no JDK 17 installed); modules rely on
  `compileOptions` Java 17 / `compilerOptions.jvmTarget`.

## Conventions

- Multi-module MVVM; dependency rule `feature:* -> core:*` only; `:feature:missions-vision`
  is the only module allowed CameraX/ML Kit imports.
- `.kts` build files, version catalog `gradle/libs.versions.toml`.
- Package `com.amuka.alarm` (applicationId — verify Play availability before upload).
