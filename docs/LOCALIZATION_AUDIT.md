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
