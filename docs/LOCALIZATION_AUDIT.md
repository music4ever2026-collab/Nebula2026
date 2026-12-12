# NEBULA – Localization Audit

Audit date: 2026-12-12  
Audited branch: `development`  
Audited base commit: `9076f0eee82e1ba76a183b3d6f096e950f888f4f`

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

All ten `strings.xml` files currently contain 372 string keys, with no missing or extra keys relative to the German default. This key-count parity does not mean the translations are complete.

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

These counts are exact string matches, not a full linguistic quality score. Product names, technical terms, URLs, and intentionally shared labels can legitimately remain unchanged. The Persian and Latvian counts nevertheless show a substantial translation gap.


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


## Additional screen sweep – 2026-12-12

- Localized the remaining music-player album-cover description and playlist track count, plus the active playlist/channel count in the main menu.
- Localized the open-source acknowledgement purpose descriptions while preserving library and project names.
- Replaced raw radio playback exception text in the dialog with a localized user-facing message.
- Added the approved historic Lion-and-Sun tricolor as a dedicated vector drawable in the Persian language picker; the locale remains `fa`.

### Updated resource integrity

After this additional sweep, all ten locales contain **522 string keys each**, with zero missing keys, zero extra keys, zero duplicates, and zero format-placeholder mismatches. Chechen remains provisional pending fluent-speaker review. RTL and device-level layout validation remain outstanding.


## Explorer, browser and discovery follow-up – 2026-12-12

- Explorer file information, file-size calculation/fallback, ADB storage guidance, archive compression-level labels, the 7z encryption limitation, deletion confirmation, and visible item counts now use localized resources.
- Browser search and favorite-deletion actions use localized controls.
- Documentary discovery source labels and the source/legal playback note now use localized resources.
- The 17 newly added strings are present in all ten locale resource files.
- Latest structural validation: 539 keys in each locale, zero duplicate keys, no missing/extra keys, and no placeholder mismatches.
- This check confirms resource structure and format-argument consistency only; it is not a native-language review or a runtime UI test.

### Still open

- Continue scanning service notifications, widget dialogs, settings, and remaining Compose screens for hardcoded user-facing text.
- Review translations in context, with native-speaker review still required for Chechen.
- Verify Arabic/Persian RTL and tablet/landscape layouts on actual devices.
- Run the full unit-test and signed-release workflow after the next batch; the previous fully green release run remains Run #789.


## Final hardcoded-text sweep – Explorer, discovery and notifications – 2026-12-12

- Explorer file details, ADB guidance, archive compression descriptions, 7z encryption limitation, deletion confirmation and item counts were localized.
- Browser search and favorite removal labels now use existing localized resources.
- Documentary source attribution and playback-source note were localized.
- The radio alarm notification title now uses the selected app language.
- Brand/product labels such as NEBULA, MP3, RADIO, iAdb and protocol/format names remain intentionally unchanged where they function as names rather than prose.
- All ten locale files now contain 540 string keys each; duplicate, missing/extra key and placeholder checks are being rerun against the final batch.


## Discovery search feedback pass – 2026-12-12

- Added four localized resources to all ten locales: initial MediathekView status, no-results feedback, formatted result count, and generic search-failure feedback.
- Reused the existing localized `discovery_searching` resource.
- `DiscoveryScreen.kt` now reads these messages from Android resources instead of embedding German UI copy. Raw exception text is no longer shown directly to users in the search status.
- Verified all ten locale files after the update: **544 keys per locale**, zero duplicate keys, zero missing/extra keys, and zero format-placeholder mismatches.
- This remains a structural check, not a native-speaker review or runtime UI validation. Chechen remains provisional pending fluent-speaker review; Arabic/Persian RTL and device layout checks remain open.

### Next hardcoded-text sweep candidates

The focused source review identified further candidates that still need contextual review before changing them:

- `DiscoveryScreen.kt`: category names/search labels, fallback title, and stream-check status/error text.
- `NebulaSleepTimer.kt`: visible `NEBULA SLEEP TIMER` heading (confirm whether it is intentionally branded or should be localized).
- `NebulaMp3Widget.kt` and `NebulaRadioWidget.kt`: picker dialog headings and generic `OK` actions; confirm whether existing localized action resources can be reused.


## Batched Discovery and widget localization – 2026-12-12

- Localized all Discovery category labels in all ten languages; internal search terms remain unchanged so provider queries retain their established behavior.
- Localized the Discovery fallback title and duration unit.
- Localized the MP3 and Radio widget picker confirmation buttons, the empty Radio picker title, and the widget sleep-timer title.
- Kept product names and provider identifiers intact; no package/application IDs or playback behavior changed.
- Structural validation after this batch: 558 string keys in each locale, zero duplicate keys, zero missing/extra keys, and zero format-placeholder mismatches.
- This validates resource parity only; translations still require native-speaker review and runtime RTL/device checks.


## Final hardcoded UI localization sweep – 2026-12-12

- [x] Localized the remaining sleep-timer panel heading and Private Space headings/close actions.
- [x] Localized license activation title, explanatory copy, serial-number label/placeholder, validation/storage errors, unlock action and security note.
- [x] Localized remaining music-library folder/playlist labels and playlist track count; reused the existing translated playlist creation label.
- [x] Replaced the MP3 widget's hardcoded dialog heading with the localized MP3 player label.
- [x] Reworked Discovery stream-check results to typed statuses and localized all user-facing outcomes (protocol restriction, HTTP status, invalid HLS response, reachable HLS/video and connection failure). Raw exception messages are no longer shown to users.
- [x] Added 24 missing string resources to all 10 locale files (17 in the main sweep plus 7 Private Space PIN-flow labels and validation messages) (German, English, Arabic, French, Turkish, Amharic, Russian, Chechen, Persian, Latvian). The existing `music_create_playlist` resource was reused.
- [ ] Native-speaker review remains recommended, especially for Chechen and Amharic; device/runtime checks for RTL and narrow layouts remain outstanding.

This pass targets the previously identified hardcoded strings and Discovery stream feedback. Brand names, product identifiers, technical labels, numeric media formats and search-provider query terms remain unchanged intentionally. Structural resource parity does not by itself prove every app surface is fully localized; further repository-wide review and runtime testing are still required.
