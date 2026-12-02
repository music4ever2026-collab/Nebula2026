# Handoff: Nebula Stream
**Stand:** 02.12.2026  
**Status:** Eigenständiges Repository `firetvstick2k2-afk/NEBULA`; Entwicklung ausschließlich auf `development`.  
**Zweck:** Maßgebliche Projektübergabe für Nebula Stream. Dieses Dokument gehört ausschließlich zum NEBULA-Projekt.

## Projektziel
Plattformübergreifendes Mediencenter mit nativer Android-App (APK) und perspektivisch schlanker Windows-Desktop-App (EXE) sowie langfristig stabiler Update-Strategie.

## Technische Richtung
- Native Android-Entwicklung mit Kotlin und Jetpack Compose.
- AndroidX Media3 für Medienwiedergabe, Room für lokale Datenhaltung.
- Android bleibt eine native Kotlin-/Jetpack-Compose-App. Zusätzlich ist eine eigenständige Windows-Version vorgesehen; keine iOS-Zielplattform.
- Android- und Windows-Oberflächen bleiben plattformspezifisch; gemeinsame Datenverträge und nachweislich plattformneutrale Logik werden gezielt geteilt.
- Modulare, wartbare Architektur.
- Application ID und Release-Signaturschlüssel dauerhaft sichern.
- `minSdk`, `compileSdk` und `targetSdk` bewusst und kompatibel festlegen.

## Verbindliche Priorität / Reihenfolge
1. Aktuellen roten Build auf `development` anhand des tatsächlichen Logs reparieren und einen vollständig grünen Build samt APK-Artefakt verifizieren.
2. **Sicherheits- und Lizenzsystem hat ausdrücklich Vorrang vor der weiteren EPG-/Medienfunktionalität.** TSL1-Kompatibilität implementieren und testen, bevor EPG weiter ausgebaut wird.
3. **Danach haben Streaming-Funktionen und der integrierte Browser Vorrang.** Zuerst zuverlässigen Stream-Import, Senderverwaltung, Wiedergabe und Browser-Grundfunktionen umsetzen.
4. EPG und weitere Live-TV-Funktionen passend in den Stream-Bereich integrieren und ausbauen.
5. **Ein Universal-Mediaplayer ist ein ausdrücklich gewünschtes späteres Ausbauziel**, aber nicht vor Stream und Browser. Die Player-Architektur soll so geplant werden, dass dieser Ausbau ohne grundlegenden Umbau möglich ist.

## Lizenzierung / gemeinsamer TSL1-Standard
- Ausdrücklicher Nutzerwunsch: Der vorhandene Licence-Studio-Prüfschlüssel und dieselbe Schlüsseltechnik wie in Topf Secret und ASTRALIUM sollen verwendet werden.
- Ein gemeinsamer Lizenzschlüssel soll appübergreifend für alle Apps gelten. Die Lizenzprüfung muss daher denselben gemeinsamen Produkt-/Claim-Vertrag wie die bestehenden Apps akzeptieren; keine NEBULA-exklusive Produktkennung einführen, die vorhandene Lizenzen aussperrt.
- Tokenformat: `TSL1.<base64url-payload>.<base64url-ECDSA-SHA256-signature>`.
- Signatur: ECDSA P-256 / `prime256v1`, SHA-256, DER-kodierte ECDSA-Signatur.
- Öffentlicher Schlüssel: X.509 SubjectPublicKeyInfo (SPKI), Base64URL-kodiert. Den vom Nutzer bereitgestellten öffentlichen Schlüssel als unveränderte Konstante in der Client-Prüfung verwenden; niemals einen privaten Schlüssel in die App aufnehmen.
- Payload-Vertrag entsprechend den vorhandenen Prüfern: Version, gemeinsamer Produkt-Claim, Lizenz-ID als UUID, Kundenname, Lizenztyp, `issuedAt`, und bei zeitlich begrenzten Lizenzen `expiresAt`, `durationValue`, `durationUnit`.
- Unterstützte Typen gemäß bestehendem Vertrag: `lifetime`, `monthly`, `quarterly`, `half_yearly`, `yearly`, `custom`.
- Vor Freischaltung Signatur, Payload-Struktur, Version, Claim, UUID, Pflichtfelder, Zeitstempel und Ablauf prüfen. Manipulierte, ungültige oder abgelaufene Tokens ablehnen.
- Lizenz-Token lokal in Android Secure Storage speichern und beim App-Start erneut verifizieren. Fehlerzustände und Ablauf sauber behandeln.
- Tests: gültiges Token, ungültige Signatur, manipulierte Payload, falscher Claim/Version, ungültige UUID, fehlende Pflichtfelder, abgelaufene und Lifetime-Lizenz.
- Referenzimplementierungen:
  - Topf Secret: `app/src/main/java/de/topfsecret/app/LicenseVerifier.kt`
  - ASTRALIUM: `lib/infrastructure/licensing/tsl1_license_verifier.dart` und `lib/services/tsl1_license_service.dart`
- **Schutzregeln:** Nur der öffentliche Prüfschlüssel darf im Client liegen. Private Signierschlüssel und andere Geheimnisse bleiben ausschließlich in Licence Studio bzw. geschützter Backend-/Secret-Konfiguration. Niemals private Schlüssel, echte Tokens oder Zugangsdaten in Quellcode, Handoff, Logs oder APK-Ressourcen schreiben.
- Licence Studio nicht unaufgefordert umbauen. Zunächst die Client-Kompatibilität mit dem vorhandenen TSL1-Vertrag umsetzen; falls Backend-/Aktivierungsänderungen nötig sind, vorher abstimmen.
- Eine lokale Signaturprüfung bestätigt die Echtheit des Tokens, verhindert aber allein keine Token-Kopie zwischen Geräten. Gerätebindung/Widerruf/Online-Prüfung nur ergänzen, wenn der vorhandene Licence-Studio-Vertrag dies unterstützt und die Details geklärt sind.

## Geplante Funktionen
- M3U/M3U8-Import per URL und lokaler Datei.
- Sendergruppen und Favoriten.
- EPG / elektronische Programmzeitschrift.
- Suche.
- Vollbild-Wiedergabe.
- Kleiner integrierter Browser für erlaubte/offizielle Streaming-Webseiten und gespeicherte Links.
- Später optional VPN.

## Stream- und Browser-Ausbau – verbindliche Nutzerentscheidung (2026-12-02)
- **Priorität:** Stream-Funktionen und integrierter Browser zuerst. Der Nutzer hat ausdrücklich festgelegt: „Stream und Browser vorrang.“
- Streaming soll nicht auf M3U/M3U8 als Eingabeformate begrenzt bleiben. Weitere Playlist-/Streamformate sollen bei Bedarf modular ergänzt und anhand tatsächlicher Android-/Engine-Unterstützung geprüft werden.
- Browser als eigenständiger NEBULA-Bereich: erlaubte/offizielle Streaming-Webseiten aufrufen und Links speichern. Browser und Stream-Wiedergabe sollen sauber getrennte, aber miteinander nutzbare Module bleiben.
- Live-TV-Basis: M3U/M3U8-Import per URL und lokaler Datei, Sendergruppen, Favoriten, Suche, zuverlässige Wiedergabe und anschließend EPG-Integration.
- **Späteres Ziel: Universal-Mediaplayer in Richtung VLC**, mit eigener NEBULA-Oberfläche und ohne zwingenden Wechsel in eine externe Player-App.
- Der spätere Player soll nach Möglichkeit lokale Medien von USB-Stick, SD-Karte und NAS/Netzwerkfreigaben sowie Netzwerkstreams abspielen können.
- Geplante Medienbereiche: Video, Audio, Untertitel und Wiedergabelisten. Zu prüfende Container-/Playlistformate sind unter anderem MP4, MKV, AVI, MOV, WebM, TS, M3U/M3U8, XSPF und PLS. Audioformate unter anderem MP3, AAC, FLAC, WAV, OGG und Opus. Untertitel unter anderem SRT, WebVTT, ASS/SSA und TTML.
- Container und Codec sind getrennt zu behandeln: tatsächliche Wiedergabe hängt vom enthaltenen Codec, Android-Version, Gerät, Hardwaredecoder und gegebenenfalls zusätzlichen Softwaredecodern ab. Keine pauschale Codec-Garantie allein anhand der Dateiendung geben.
- Architektur-Prüfrichtung für den späteren Universalplayer:
  - AndroidX Media3/ExoPlayer als bevorzugte native Standard-Engine.
  - libVLC als mögliche optionale Kompatibilitäts-Engine für zusätzliche bzw. problematische Formate und Streams.
  - Engine-Auswahl und Fallback erst nach technischem Prototyp, Geräteprüfung, Größen-/Performancevergleich und Lizenzprüfung festlegen. LGPL-/weitere Lizenzpflichten von libVLC und mitgelieferten Komponenten vor Einbindung prüfen.
- Der Universalplayer darf die aktuelle Stream-/Browser-Roadmap nicht verzögern. Zuerst TSL1 abschließen, danach Stream- und Browserfunktionen priorisiert umsetzen; Universalplayer anschließend als eigener Ausbauabschnitt.
- Keine privaten oder nicht autorisierten Streamquellen integrieren; Browser-/Streamfunktionen sollen nur mit rechtmäßig nutzbaren Quellen verwendet werden.

## VPN
- AVG Secure VPN perspektivisch ersetzen, möglichst ohne laufende Kosten.
- Niederlande ist ein erster möglicher VPN-Ausgang; WireGuard benötigt dafür einen erreichbaren Server im Zielland.
- Kosten, Limits, Verfügbarkeit, Datenschutz und Nutzungsbedingungen vor Einsatz prüfen.
- AVG erst kündigen, wenn eine Alternative eingerichtet, getestet und zuverlässig nutzbar ist.

## GitHub-Arbeitsregeln
- Repository: `firetvstick2k2-afk/NEBULA`.
- Ausschließlich auf Branch `development` entwickeln.
- `main` niemals verändern, außer der Nutzer sagt ausdrücklich: **„Please overwrite main“**.
- Keine Änderungen an anderen Projekten im Rahmen der Nebula-Arbeit.
- Nach jedem Push GitHub Actions prüfen; Erfolg nur nach tatsächlicher Verifikation melden.
- Nach abgeschlossenen Schritten den Actions-Link bereitstellen.

## Kommunikationsstil
Kurze, klare Statusmeldungen auf Deutsch; freundlich und locker. Bei roten Runs zuerst den tatsächlichen Fehler untersuchen, keine geratenen Änderungen.


## Build-Verifikation: EPG-Compile-Fix erfolgreich (2026-12-02)
- Der vorher rote Build wurde anhand des tatsächlichen Kotlin-Fehlers korrigiert: In `Epg.kt` fehlte der Import `androidx.lifecycle.lifecycleScope`.
- Fix-Commit auf `development`: `be956c8d7871cbf212a18d0efa40cd0379f58555` – „Fix missing lifecycleScope import in EPG screen“.
- GitHub Actions Run #19: `46790001668` – **completed / success**.
- Job „Build and test“ erfolgreich; Schritte „Run unit tests“, „Build debug APK“ und „Upload debug APK“ jeweils erfolgreich.
- Debug-APK-Artefakt `nebula-stream-debug-apk` vorhanden (14.774.726 Bytes; nicht abgelaufen).
- Actions-Link: https://github.com/firetvstick2k2-afk/NEBULA/actions/runs/46790001668
- Damit ist der CI-Build samt Unit-Tests und Debug-APK-Upload für diesen Commit bestätigt. Ein Installationstest auf einem realen Android-Gerät ist davon getrennt und noch nicht dokumentiert.
- Nächster Arbeitsschritt bleibt gemäß Priorität: TSL1-Sicherheits-/Lizenzsystem mit dem gemeinsamen `topf_secret`-Produkt-Claim integrieren und testen. EPG-/Medienfeatures erst danach weiter ausbauen.


## Windows-Version – verbindliche Nutzerentscheidung (2026-12-02)
- Der Nutzer hat entschieden, NEBULA zusätzlich als Windows-EXE für schwächere Lenovo-Windows-Tablets vorzubereiten.
- **Kein Neustart und keine Umwandlung der APK:** Die Windows-App wird als separates Desktop-Modul im selben Repository ergänzt; das Android-Modul bleibt bestehen.
- Vorgehen: Windows von Anfang an bei Datenmodellen, Playlist-/Sender-/EPG-Verträgen und plattformneutraler Logik mitdenken; Android- und Windows-UI getrennt halten.
- Eine spätere Portierung soll dadurch gezielt und ohne grundlegenden Umbau möglich sein. Gemeinsamen Code nur dort extrahieren, wo er technisch tatsächlich gemeinsam nutzbar ist.
- Für die Windows-Technologie wird zunächst ein schlanker nativer .NET-Prototyp (WinForms/WPF im Vergleich zu WinUI 3) geprüft. Kotlin Multiplatform bleibt eine Alternative, falls ein Prototyp messbar Vorteile bringt. Noch keine endgültige Framework-Festlegung.
- Performance ist ein zentrales Abnahmekriterium: Startzeit, RAM- und CPU-Verbrauch im Leerlauf, Ressourcenverbrauch beim Navigieren und Stream-Wiedergabe werden auf realer schwacher Hardware gemessen.
- Vor der endgültigen Zielplattformentscheidung das genaue Lenovo-Modell, CPU, RAM und Windows-Architektur (x64/ARM64) erfragen.
- Die Windows-Vorbereitung darf die vereinbarte Reihenfolge TSL1, danach Stream und Browser nicht blockieren. Bestehende TSL1-Infrastruktur und Lizenzverträge bleiben unverändert.
- Architekturentscheidung im Detail: `docs/architecture/WINDOWS_DESKTOP_DECISION.md`.
