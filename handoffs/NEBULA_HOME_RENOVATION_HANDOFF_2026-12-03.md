# NEBULA Home & Navigation Renovation — 2026-12-03

## Scope
Renovate only the app shell: start page, persistent bottom navigation, side menu, labels, spacing, and visual arrangement. Existing feature implementations are frozen.

## Hard freeze boundaries
- Do not refactor or alter the internals of Stream-TV / M3U playback, Discovery, EPG, Media Browser, licensing, or any other existing feature.
- Browser remains frozen exactly as documented in `handoffs/NEBULA_BROWSER_FREEZE_HANDOFF_2026-12-03.md`.
- Do not change Termux-Proxy, Vavoo, Kool, TSL1, or any other project.
- Do not change playlist parsing, persistence, import behavior, stream playback, discovery source logic, or EPG logic.
- Only move existing entry points / wrap existing screens where required for navigation.
- Work on `development` only. Never modify `main` unless the user explicitly says: “Please overwrite main”.

## Confirmed bottom navigation order
1. TV — M3U television, playlists, categories/groups, channels.
2. Aktuell — newspaper / current-affairs section (content not yet specified).
3. Browser — existing frozen browser.
4. Discovery — documentaries, reports, science, Mystery, etc.
5. Player — future standalone Nebula Media Player (separate from M3U player and Browser).

## Confirmed side menu order and labels
1. Stream-TV
2. TV Zeitung
3. Media Browser
4. Discovery - Dokus und mehr
5. Nebula Media Player
6. Einstellungen
7. Lizenz
8. Über

## Start page
- Remove Playlist Import card/actions from the Home screen in both portrait and landscape.
- Keep file and URL playlist import available from the side menu under Stream-TV / media management.
- The central Home area is reserved for the user's planned widgets. Widgets have priority in the Home implementation; their exact content and arrangement must follow the user's specifications.
- Preserve NEBULA identity and black/neon-blue visual language.
- Persistent bottom navigation should be available on the main app shell.

## Implementation approach
- Refactor only the Compose shell in `MainActivity.kt` to separate Home, TV, Aktuell, Browser, Discovery, and Player destinations.
- Reuse existing TV, Browser, Discovery, and EPG entry points without modifying their internals.
- The Player and Aktuell content areas remain shells/placeholders until their implementation/content is specified.
- Rework `NebulaMenu.kt` labels and order; existing settings and playlist-management actions remain available.
- Do not claim feature completion from a green CI build alone. CI success confirms compilation/build only; user device testing remains separate.

## Current baseline
- Last confirmed Android build: GitHub Actions run 47047138767, success, commit 50b15724d8aeb4f80daa82e059e4fc9c4170dc06.
- Latest development-branch workflow at handoff time: run 47049594663, success, documentation-only Discovery source permission audit commit 493af3252bc5a40aeb4502bcb42d9809fb4ea2f1.
- No Home/navigation source changes have been made yet.
