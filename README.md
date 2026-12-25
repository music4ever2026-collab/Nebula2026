# Nebula Stream

Native Android media center built with Kotlin and Jetpack Compose.

> **Planned new name: Rocky Media Center.** There are already media applications using the name Nebula. To avoid confusion, the Android and Windows editions will be renamed together at the end of the current development work. Until then, NEBULA remains the visible app name. Existing Android editions will retain their application IDs and signing identities, with an increased version code, so installed apps can continue to receive updates and retain their data.
>
> **Geplante Umbenennung:** Da es bereits Medien-Apps mit dem Namen Nebula gibt, erhält unser gemeinsames Projekt am Ende der laufenden Entwicklung den Namen **Rocky Media Center** (Android und Windows). Die Umbenennung wird so vorbereitet, dass bestehende Installationen weiterhin aktualisiert werden können.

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

The existing application ID and signing identity of each edition must remain stable for ongoing updates, including during the planned rebranding. Do not change the app package or signing key as part of the name change.

## Repository migration check

This repository is a public development repository. The original `firetvstick2k2-afk/NEBULA` repository is retained as a reference source. If a missing historical file or decision is needed, consult that source rather than reopening it publicly.

## Development rules

- Work only on `development`.
- Never change `main` unless the owner explicitly says: **"Please overwrite main"**.
- Keep Nebula Stream isolated from other repositories and projects.
- **GitHub Actions / build-minute policy:** Public repositories may run their configured GitHub Actions workflows normally. For private repositories, do not start builds or Actions unless the owner explicitly requests it; preserve limited build minutes.
- Do not manually dispatch or rerun workflows unless explicitly requested.
- Report build and test results only after checking the actual GitHub Actions run.

> Entwicklungsstand 25.12.2026: Die gemeinsame Videothek (Filmregale, Cover und Weiterschauen) erhält nun ihren lokalen Android-Metadatenkern. Die Bedienoberfläche und reale Gerätetests folgen; Originalvideos werden nicht kopiert. Siehe [Videothek-Plan](handoffs/VIDEOTHEK_PLAN.md).

> Android: Das Filmregal ist nun unter DivX vorgesehen (lokale Filme, Cover, eigene Regale, „Weiterschauen“ und vorhandener Videoplayer). Die automatische CI und die echte Geräteabnahme stehen noch aus; die Videodateien bleiben unverändert an ihrem Speicherort.

> Einstellungen: kompakte Medien-, Radio/TV- und Systemrubriken; gespeicherte M3U-Listen erhalten die Umbenennen-Funktion, ohne die Sender oder Auswahl zu verändern. Android-Gerätetest steht aus.

> Der Android-Browser erhält den lokalen DOM-Quellcode-Viewer mit Suche, Kopieren und TXT-Export. Ursprüngliche HTTP-Antworten werden nicht nachträglich abgerufen; es wird nur der verfügbare, begrenzte aktuelle DOM angezeigt.

> RETRO LCD, ANALOG RMS und CRT SCOPE sind für Radio und MP3 vorgesehen. Die neuen Android-Skins zeigen tatsächliche Audiodaten; kein erfundenes Signal bei fehlendem PCM. Bestehende Skulls und andere Skins bleiben erhalten. Geräteabnahme steht aus.
