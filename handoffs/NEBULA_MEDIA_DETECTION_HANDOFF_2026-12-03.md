# NEBULA – Passive Media Detection Handoff (2026-12-03)

## Scope
- Added passive media-source detection to the normal integrated browser and the isolated Private Space browser.
- A green "MEDIEN" indicator appears when detectable sources are found. Tapping it opens a compact list showing media type and source URL.
- Detection only; there is no download action, quality selector, destination picker, extractor, or background transfer in this phase.
- No DRM, login, geo, paywall, or access-control bypasses.

## Implementation
- Shared helper: `NebulaMediaDetection.kt`.
- Detects common public URL suffixes for MP4/WebM/MOV video, MP3/M4A/AAC/OGG/Opus/WAV/FLAC audio, and HLS M3U8 / DASH MPD manifests.
- Also scans exposed `video`, `audio`, and `source` DOM elements after page load.
- Normal browser: indicator in browser header; media list dialog.
- Private Space: indicator in private browser header; same media list dialog. Detection state is in-memory only and is discarded with the Activity/session.
- This is best-effort detection. Blob URLs, encrypted/DRM streams, media hidden behind scripts, and sources without recognizable URLs may not be detected. No guarantee that every playable stream will be listed.

## Verification
- Changes are on `development` only.
- GitHub Actions build for the final commit must be checked before calling this CI-verified.
- Real-device testing is still required on ordinary MP4/WebM, HLS/M3U8, audio, and a dynamic streaming page. A green build does not prove detection works on every site.
