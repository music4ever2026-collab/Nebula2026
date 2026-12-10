# NEBULA – Browser Freeze Handoff (2026-12-03)

## Status
The user has declared the integrated browser feature set functionally complete for now and explicitly requested that it be documented in a handoff and frozen. Do not add browser features or refactor browser code unless the user explicitly reopens browser development.

Repository: `firetvstick2k2-afk/NEBULA`
Active branch: `development` only. Never modify `main` unless the user explicitly says the exact phrase "Please overwrite main".
Latest confirmed successful GitHub Actions run at handoff time: #167, run ID `47028435140`, commit `622c1bf75128bee689dd5c68676d7ee01c7520ad`.
Run URL: https://github.com/firetvstick2k2-afk/NEBULA/actions/runs/47028435140

## Browser features included
- Integrated Android WebView browser with URL/search field and Go action.
- Back, forward, reload, home, close, page loading progress, and useful web/SSL/HTTP/console diagnostics.
- Persistent local favorites on the browser's `about:blank` start page.
  - Heart control saves the current page.
  - Favorites remain on the start page and are not intended to replace or overlay loaded websites.
  - Duplicate URLs are prevented.
  - Individual favorites can be removed with confirmation.
  - Favorites are stored locally in normal browser preferences.
- Passive media-source detection in the normal browser and Private Space.
  - Green downward arrow appears when detectable media sources are found; tapping it opens the media list.
  - Media list is vertically scrollable.
  - Media metadata such as type, resolution, and duration is best-effort and may be unavailable.
- User-triggered downloads for supported direct media file URLs using Android DownloadManager.
  - Files are saved under Downloads/NEBULA.
  - HLS (.m3u8) and DASH (.mpd) manifests are not supported as single-file downloads and are explicitly excluded.
  - Extensionless media URLs may not be recognized.
  - Private Space cookies/session authentication are not guaranteed to transfer to Android DownloadManager.
- HTML5 fullscreen support with landscape orientation and Android immersive system bars.
- User can swipe from the bottom edge to reveal Android system navigation controls (Back/Home/Recents), as on the M3U player.

## Real-device verification reported by user
- Normal browser: standard browsing, navigation controls, favorites concept and media indicator have been exercised.
- Normal browser fullscreen was reported working again after the latest fix; previously the fullscreen image went black.
- Private Space: user previously confirmed video playback and landscape fullscreen working.
- Media dialog scroll was added to both browser variants.
- User confirmed the latest visible browser experience was good enough to freeze.

CI success is not a substitute for device testing; user device feedback is the evidence for the items above.

## Known limitations / deliberately out of scope
- Some streaming pages request HTTP media from HTTPS pages (mixed content). The browser blocks this by default. An explicit session-only button can allow mixed content when the diagnostic identifies it, but this does not guarantee playback.
- Some providers return HTTP 403 / manifestLoadError or require their own supported browser/app integration. This is a provider-side refusal, not something a browser setting can necessarily fix.
- Do not impersonate a provider-specific app/browser (e.g. VYPN), forge identity, or bypass provider restrictions.
- Some pages expose several alternate stream entries for one channel; user confirmed this can be intentional provider behavior. Do not deduplicate provider entries automatically.
- Media detection is best-effort; blob URLs, DRM/encrypted streams, protected/authenticated sources, and dynamically hidden URLs may not be detectable.
- No DRM, login, geo, paywall, or access-control bypasses.
- No automatic downloading, stream extraction, HLS/DASH merging, or custom download manager UI.
- Browser and M3U player remain separate areas. Playlist deletion remains exclusive to the M3U player.
- Do not touch Termux-Proxy, Vavoo, Kool, or other projects.

## Freeze instruction
Treat the browser as frozen/stable baseline. Keep the existing implementation unchanged while work continues elsewhere in NEBULA. If a browser issue is later reported, first reproduce and isolate it; make only a narrowly scoped bug fix with the user's agreement. Do not use the freeze as permission for unsolicited feature additions.

## Next steps
No browser work is currently scheduled. Continue other NEBULA work independently without modifying the frozen browser.
