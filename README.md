# Nebula Stream

Native Android media center built with Kotlin and Jetpack Compose.

## Current foundation

- Kotlin with the Compose compiler Gradle plugin
- Jetpack Compose + Material 3
- AndroidX Media3 (ExoPlayer) for media playback
- Room for local persistence
- Android-only application
- GitHub Actions build and unit-test workflow

## Project structure

- `:app` — Android application
- `.github/workflows/android.yml` — CI build and test workflow
- `handoffs/` — project handoff and decisions

## Build

The CI workflow installs Gradle 9.6.0 and Android SDK platform 37, runs unit tests, builds the debug APK, and uploads it as the `nebula-stream-debug-apk` artifact.

## Application identity

Current development application ID: `de.firetvstick2k2.nebulastream`.

Treat this ID as provisional until the owner confirms it for the first distributable release. Once published or installed for ongoing updates, the application ID and signing identity must remain stable.

## Repository migration check

This repository is a public development repository. The original `firetvstick2k2-afk/NEBULA` repository is retained as a reference source. If a missing historical file or decision is needed, consult that source rather than reopening it publicly.

## Development rules

- Work only on `development`.
- Never change `main` unless the owner explicitly says: **"Please overwrite main"**.
- Keep Nebula Stream isolated from other repositories and projects.
- **GitHub Actions / build-minute policy:** Public repositories may run their configured GitHub Actions workflows normally. For private repositories, do not start builds or Actions unless the owner explicitly requests it; preserve limited build minutes.
- Do not manually dispatch or rerun workflows unless explicitly requested.
- Report build and test results only after checking the actual GitHub Actions run.
