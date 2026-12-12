# NEBULA – Localization Audit

**Current audit update:** 2026-12-12  
**Branch:** `development`  
**Source baseline before this documentation-only update:** `07922cac4a563de63c913cd6971cf455db2b13dc`  
**Latest verified Android build of unchanged application source:** Run #860 – SUCCESS (source commit `b6bcac97968cda32e3d8b39eb7e5d5a0922b1bbd`)  
https://github.com/music4ever2026-collab/Nebula2026/actions/runs/49020494440

## Vault transition update – 12.12.2026

- The user has reviewed the current NEBULA build and accepted the localization state for the practical test; no further broad localization sweep is a blocker for Vault.
- Current inventory remains 629 keys per locale across ten locales. New Vault UI strings must still be added to all ten locales from the first implementation step.
- Vault architecture specification added: `docs/PRIVATE_VAULT_FORMAT_SPEC.md` (draft; no Vault code implemented).
- This is a documentation-only transition. Run #860 verifies the unchanged app source at `b6bcac97968cda32e3d8b39eb7e5d5a0922b1bbd`; the architecture-document commit itself has no new Android build run.
- The SHA above is the source baseline immediately before this documentation-only commit, not a self-referential SHA for the commit that updates this file.

## Latest Private Browser localization pass

- Four browser error messages in `PrivateSpaceActivity.kt` now use Android string resources: unsupported link scheme, page-load error, HTTP server response, and invalid SSL certificate.
- The second hardcoded HTTP/HTTPS validation message in the navigation helper now reuses the localized unsupported-link resource.
- Four new keys were added across all ten locales. Current resource inventory: **629 keys per locale**.
- Structural validation: identical key sets, zero missing/extra keys, zero duplicate keys, and matching placeholder signatures for formatted error messages.
- The newest final CI run for the combined source/resource/doc state must be checked before declaring this batch build-verified.
- Chechen remains a best-effort draft requiring fluent-speaker review. Arabic and Persian still require RTL/runtime layout checks.

## Current checklist update

- [x] Private Browser error messages moved into localized resources.
- [x] Unsupported URL scheme validation reuses the localized resource.
- [x] Ten-locale key-set, duplicate-key, and placeholder parity check at 629 keys per locale.
- [x] Verify Android unit tests and release workflow for the final source commit via Run #860 – SUCCESS.
- [ ] Continue hardcoded UI-text sweep in remaining Kotlin/Compose, XML, notification, widget, accessibility, and manifest surfaces.
- [ ] Recalculate exact-English candidate counts against the current 629-key inventory; older tables below refer to earlier snapshots and are historical.
- [ ] Complete Chechen native-speaker review.
- [ ] Verify Arabic/Persian RTL and text truncation on devices.
- [ ] Complete all-language phone/tablet/landscape UI review before declaring localization complete.

---

## Goal

Localize every user-visible NEBULA-owned text in every currently supported language. This includes Compose screens, dialogs, notifications, widgets, accessibility descriptions, errors, permission explanations, settings, and dynamically generated messages. Brand names, protocol names, codec names, file formats, URLs, units, and externally supplied media metadata remain unchanged where translation would be misleading.

## Supported locales

The existing locale IDs are retained:

- `de` – German (default)
- `en` – English
- `ar` – Arabic
- `fr` – French
- `tr` – Turkish
- `am` – Amharic
- `ru` – Russian
- `ce` – Chechen
- `fa` – Persian
- `lv` – Latvian

## Resource inventory

All ten `strings.xml` files now contain 625 string keys (598 before this Explorer pass plus 27 new Explorer resources), with no missing or extra keys relative to the German default. This key-count parity does not mean the translations are complete.

A comparison against the English resource file found the following exact English-value matches in the non-English locales:

| Locale | Values identical to English |
|---|---:|
| Arabic | 14 |
| French | 30 |
| Turkish | 15 |
| Amharic | 16 |
| Russian | 14 |
| Chechen | 19 |
| Persian | 322 |
| Latvian | 322 |

These counts are exact string matches, not a full linguistic quality score. The table reflects the earlier 372-key snapshot and must be recalculated against the current 625-key inventory. Product names, technical terms, URLs, and intentionally shared labels can legitimately remain unchanged. The Persian and Latvian counts nevertheless show a substantial translation gap.


## Chechen locale – additional language-quality finding

The Chechen file (`values-ce/strings.xml`) has the complete 372-key structure, but the language review raised a valid concern about Russian influence and untranslated text. A direct comparison with the Russian locale found 38 identical values. Some are expected shared technical terms or international labels (for example `Radio`, `Тип`, product names, and codec terminology), so an exact-match count alone cannot prove a Russian translation.

The file inspection nevertheless found clear items requiring correction or native review:

- Several interface values are still English, including `CLOSE`, `TIMER OFF`, `A sleep timer is active.`, `Music playback will stop when the timer expires.`, `VOLUME`, `SLEEP`, and `TRACKS`.
- Some entries visibly contain Russian-derived wording or incomplete Russian-looking terms, for example `Хранен` (storage), `Исходни текст` (source text), and `Рұхсат` (permission; this spelling also appears non-Chechen).
- The use of Cyrillic letters such as `Ӏ` is normal in Chechen orthography; Cyrillic script alone must not be treated as evidence of Russian text.
- A fluent Chechen reviewer should validate grammar, case endings, natural interface terminology, and whether Russian loanwords are appropriate or should be replaced with native Chechen wording.

**Decision:** do not label Chechen as fully translated until a fluent speaker has reviewed the entire resource file. Keep locale ID `ce`; do not replace the language with Russian or silently fall back to Russian. The implementation pass must fix the obvious English leftovers, then run a full native-language review before calling this locale complete.

## Hardcoded UI text found in source

A source scan found user-visible German or English literals outside Android resources. These do not change with the selected app language. Confirmed examples include:

- `MainActivity.kt`: playlist import results, delete confirmations, loading labels, and channel counts.
- `NebulaMenu.kt`: empty playlist state, active playlist labels, and related menu copy.
- `NebulaBackup.kt`: backup and restore dialog titles, explanations, and actions.
- `NebulaDiagnosticLogger.kt`: diagnostic screen labels, export status, and delete confirmation.
- `PrivateSpaceActivity.kt`: private-space setup, PIN prompts, browser actions, and media detection dialog.
- `Epg.kt`: TV guide headings, station management, search, empty states, and programme details.
- `NebulaDivxScreen.kt`: codec details and playback diagnostics.
- `NebulaMusicLibraryScreen.kt` and `NebulaMusicPlayerScreen.kt`: library counts, favorites, folder browser, and playlist labels.
- `NebulaMusicEqualizerScreen.kt`: preamp, limiter, Bass Lab descriptions, and several controls.
- `NebulaPlayerScreen.kt`: playback controls, aspect-ratio labels, and error dialogs.
- `RadioScreen.kt`: visualizer captions and accessibility descriptions.
- `TvLogoGallery.kt`: logo search, automatic matching, and empty states.
- `NebulaMediaDetection.kt`: download and unsupported-stream messages.
- `NebulaSkullBassSkin.kt`: a hardcoded accessibility description.
- `widget_nebula_mp3.xml` and `widget_nebula_radio.xml`: hardcoded widget headings.

This list contains confirmed examples, not an exhaustive final count. Remaining Kotlin, XML, manifest, notification, and widget paths must be checked as part of implementation.

## Required implementation work

1. Preserve all existing locale IDs, package names, application IDs, licensing logic, and unrelated application behavior.
2. Move every NEBULA-owned user-facing hardcoded literal into Android string resources. Keep diagnostic-only log messages and machine-readable protocol values separate from UI copy.
3. Add resource keys consistently to all ten locales, including accessibility labels, widget copy, errors, confirmations, plural forms, and formatted messages.
4. Translate all resource values into their target language. Do not use English or German as silent fallback text in non-English locales.
5. Preserve format placeholders such as `%1$d` and `%1$s`, XML escaping, and newline formatting.
6. Verify Arabic and Persian right-to-left behavior in layouts and Compose surfaces, not just in resource files.
7. Review text length, truncation, punctuation, and terminology in narrow/mobile, tablet, and landscape layouts.
8. Check Android system-owned surfaces separately: OS permission dialogs and third-party web pages cannot be translated by NEBULA itself.

## Validation checklist

- [ ] Every user-visible literal in app-owned Kotlin/Compose UI is a resource reference.
- [ ] Every user-visible XML/widget/manifest label is localized.
- [ ] All ten locales have identical complete key sets.
- [ ] No untranslated English/German fallback remains except approved proper nouns and technical terms.
- [ ] Format placeholders match the default resource exactly.
- [ ] XML resources parse and Android resource linking succeeds.
- [ ] Arabic and Persian RTL layouts are checked.
- [ ] All supported languages are reviewed in representative screens.
- [ ] Unit tests and the Android release build pass in GitHub Actions.

## Work sequencing

The audit is the baseline only; it does not mark any translation as complete. Implementation should proceed in reviewable batches, with Persian and Latvian treated as high-priority gaps, followed by a systematic linguistic review of every other locale and a final cross-app hardcoded-text sweep.


## Implementation progress – 2026-12-12

The initial audit above is a historical baseline. The following implementation work has since been committed to `development`:

- Persian (`fa`): translated the previously English menu, radio, discovery, browser, Explorer, music library, equalizer, TV, playlist, alarm, permission, player, widget, and timer strings. The remaining exact English matches are the product label `NEBULA DIVX` and the example M3U URL.
- Latvian (`lv`): translated the previously English menu, radio, discovery, browser, Explorer, music library, equalizer, TV, playlist, alarm, permission, player, widget, and timer strings. Remaining exact matches are the shared word `Radio`, product label `NEBULA DIVX`, and the example M3U URL.
- Arabic, French, Turkish, Amharic, and Russian: translated the previously English MP3 close/timer/status/minutes/tool labels in a focused pass.
- `NebulaMenu.kt`: the empty-playlist message now uses the existing localized `menu_no_playlists` resource instead of a hardcoded German sentence.

### Resource integrity check

A source-level resource comparison was run across all ten locales after these changes:

| Check | Result |
|---|---:|
| Resource keys in each locale | 372 |
| Missing keys | 0 |
| Extra keys | 0 |
| Duplicate keys | 0 |
| Placeholder mismatches | 0 |

This confirms structural parity and matching formatting placeholders. It does not replace Android resource compilation, runtime layout checks, or native-language review.

### Remaining exact English matches in non-English resources

The latest exact-value comparison against English reports:

| Locale | Exact matches |
|---|---:|
| Arabic | 6 |
| French | 24 |
| Turkish | 7 |
| Amharic | 8 |
| Russian | 6 |
| Chechen | 20 |
| Persian | 2 |
| Latvian | 3 |

These are candidate review items, not automatically translation errors: product names, shared international terms, short labels, and URL examples can legitimately match English. Each candidate must be checked in context. Chechen still requires special care and native-speaker review.

### Current status

- [x] Persian resource translation pass.
- [x] Latvian resource translation pass.
- [x] Focused MP3 label pass for Arabic, French, Turkish, Amharic, and Russian.
- [x] Ten-locale resource-key and placeholder integrity check.
- [ ] Complete review and translation of remaining candidate strings in every locale.
- [ ] Move all remaining app-owned hardcoded UI strings into resources.
- [ ] Replace the Persian language-picker flag with the approved historic Lion-and-Sun graphic.
- [ ] Review RTL behavior and visual truncation in Persian and Arabic.
- [ ] Obtain native-speaker validation where language quality cannot be established confidently, especially Chechen.
- [ ] Run the final Android build and tests only after the localization work is complete.


## Backup and diagnostics implementation – 2026-12-12

- Backup and restore dialog text, operation status, confirmation text, and item-count summaries now use Android string resources in all ten supported locales.
- User-facing backup errors no longer expose raw exception messages; users receive translated, understandable status text instead. Internal validation exceptions remain internal.
- Diagnostic screen labels, empty/read failures, export feedback, delete confirmation, share chooser copy, and module labels now use localized resources.
- Stable diagnostic module keys, logging behavior, storage paths, and backup/restore data scope were not changed.
- Resource additions were committed across all ten locales. Chechen is a best-effort draft and still requires fluent native-speaker review.
- Structural resource parity, placeholder parity, and a complete Android build remain to be verified after this batch.


## Expanded localization implementation – 2026-12-12

The following app-owned UI surfaces have now been moved to localized Android resources across all ten locales:

- Private Space PIN prompts, session privacy notice, private browser description, and its media-detection/download prompts.
- TV guide channel management, search, favorite ordering, update/search progress, result counts, empty states, and programme-description fallback.
- NEBULA DIVX codec counts, video/audio headings, LibVLC diagnostic dialog, and playback accessibility label.
- Music library counts, folder-browser actions, track selection, playlist transfer actions, export/import feedback, and backup toast.
- TV logo picker labels, search, automatic matching, empty state, and media-download status/errors.
- Equalizer/Bass Lab explanations and controls, player source/aspect-ratio/error controls, radio result counts and accessibility descriptions.
- Widget headings now use existing localized resources; the Skull Bass visualizer accessibility description uses the localized player label.
- The Persian language picker now uses a dedicated vector drawable of the historic Lion-and-Sun tricolor flag. The Persian locale tag remains `fa`; no other language flag or locale ID was changed.

### Latest resource integrity check

All ten locale resource files now contain 509 string keys each. The source-level check found:

| Check | Result |
|---|---:|
| Keys per locale | 509 |
| Missing/extra keys | 0 |
| Duplicate keys | 0 |
| Placeholder mismatches | 0 |

This is structural validation only. It does not prove native-language quality or visual layout correctness. Chechen remains a best-effort draft pending review by a fluent speaker. Arabic and Persian still require runtime RTL/layout verification.

### Remaining work before localization can be declared complete

- Continue the hardcoded-text sweep in remaining screens and services, including other music/player, browser, settings, and accessibility paths.
- Check notifications, widgets, manifest labels, dialogs, and dynamic status/error paths for remaining NEBULA-owned text.
- Review exact-English candidates in every locale in context; do not translate product names, URLs, protocol names, codec names, or externally supplied media metadata blindly.
- Validate Persian/Arabic RTL, truncation, and landscape/tablet layouts on device.
- Obtain native Chechen review.
- Run and verify the final Android unit tests, signed release APK build, and release workflow after the remaining implementation changes.


## Resource compile repair – 2026-12-12

- Restored 17 string resources referenced by the latest Kotlin UI changes in all ten locales (sleep timer, private space, license gate, playlist track count, and Discovery stream validation).
- The seven Private Space PIN resources were already present in all ten locales and were retained.
- Marked `player_volume_boost_help` as `formatted="false"` consistently in all ten locales because its percentage examples are literal text, not format arguments.
- The resulting expected resource inventory is 582 string keys per locale (565 existing + 17 restored), with identical key sets. Placeholder-bearing values use the same `%1$d` argument where required.
- Chechen additions are best-effort draft translations and require fluent native-speaker review. Arabic and Persian still require RTL/runtime verification.

### Validation status

- [x] Confirmed 17 missing resource keys in all ten locale files before repair.
- [x] Confirmed seven PIN-flow keys already existed in all ten locale files.
- [x] Applied the missing resources and aligned literal-percent formatting.
- [ ] Re-run Android resource linking, unit tests, and release build in GitHub Actions.
- [ ] Inspect and resolve any remaining Turkish resource-parser diagnostics from the next build.
- [ ] Complete native-language and RTL/device review.


## Follow-up audit – 2026-12-12 (current development head 3e533fac5d4f)

### Current resource integrity

A fresh comparison of all ten locale resource files at the current branch head found:

| Check | Result |
|---|---:|
| String keys in each locale | 582 |
| Missing keys against German default | 0 |
| Extra keys against German default | 0 |
| Placeholder mismatches | 0 |

Exact English/German value matches were reviewed as candidates rather than automatically treated as errors. Most remaining matches are intentional shared terms, product/feature names, formats, abbreviations, or URLs (for example NEBULA DIVX, EPG, Bluetooth, and the M3U example). This comparison does not certify translation quality.

### Confirmed source findings and fixes in this pass

- The diagnostic delete action used a hardcoded German label; it now uses the existing localized `menu_delete` resource.
- The private-browser site-card badge used hardcoded `PRIVATE`; it now uses the existing localized `private_space_title` resource.
- The legacy diagnostic-log read fallback now uses the localized `diagnostic_log_read_failed` resource.
- The diagnostic module key `INTERNET_RADIO` now resolves to the existing localized radio module label instead of falling through to its German internal fallback.

### Remaining language-quality candidates

- Chechen still contains confirmed English UI values in the MP3 timer/tool labels (including `CLOSE`, `TIMER OFF`, an active-timer sentence, a playback-finished sentence, `VOLUME`, `SLEEP`, and `TRACKS`). Do not mark Chechen complete; these need a fluent Chechen translation/review rather than speculative wording.
- A handful of other exact matches are acceptable international terms or brand labels; continue checking them in context.
- Arabic/Persian RTL and all-language device/layout checks remain pending.

### Current validation

- [x] All ten locale files have 582 keys with identical key sets.
- [x] Placeholder signatures match across all ten locales.
- [x] The latest GitHub Actions build for the prior resource repair was reported green by the project owner (Run #836).
- [ ] Re-run Android resource linking, unit tests, and release build after this source-only cleanup.
- [ ] Continue the exhaustive scan through remaining source subpackages, XML layouts, manifest, notifications, and widgets.
- [ ] Complete Chechen native-speaker review and Arabic/Persian RTL/device testing.


### Manifest app label follow-up

- The Android launcher/application label is now backed by the shared `app_name` resource rather than a hardcoded manifest literal.
- The brand name `Nebula Stream` is intentionally identical across all locales; the resource indirection keeps the manifest localization-ready without translating the product name.


### Final resource-count reconciliation for this audit slice

After moving the Android application label into the resource system, the current inventory is **583 string keys in each of the ten locales**. The latest source-level check confirms identical key sets and zero placeholder-signature mismatches in all ten files. The shared `app_name` value is intentionally `Nebula Stream` in every locale because it is the product name.


## Live-TV panel localization pass – 2026-12-12

- Moved the NEBULA Live TV panel's remaining user-visible status, empty-state, search-result, channel-count, refresh, and stream-source labels from hardcoded German strings into Android string resources.
- Refresh failures now show a localized, stable message and preserve the previous cached channel list; raw exception text is no longer exposed as user-facing copy.
- Added 15 matching resource keys to all ten locales (German, English, Arabic, French, Turkish, Amharic, Russian, Chechen, Persian, Latvian).
- Expected resource inventory after this pass: 598 keys per locale. Verify through XML parsing/resource linking, key-set and placeholder comparison, and the Android CI build.
- Chechen remains a best-effort draft and is not certified without fluent-speaker review. Arabic/Persian RTL and visual truncation checks remain pending.
