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


## Aktueller Arbeitsstand – Stream-Player und nächste Schritte (2026-12-02, aktualisiert)

### Zuletzt umgesetzt
- Player startet im immersiven Vollbild; Dialogfenster nutzt Edge-to-Edge und füllt den Bildschirm.
- Der Nutzer hat den Vollbild-Hintergrund auf einem realen Android-Gerät geprüft und bestätigt: Die darunterliegende Senderliste scheint nicht mehr links durch; die Player-Steuerung lässt sich sauber ein-/ausblenden.
- Beschriftung der Player-Aktion „Schließen“ wurde auf **„Stop“** geändert, damit das Beenden der Wiedergabe nicht mit dem Ausblenden der Steuerung verwechselt wird.
- Play/Pause-Anzeige wird über Media3-Player-Callbacks mit dem tatsächlichen Wiedergabestatus synchronisiert.
- Tonspur- und Untertitelauswahl sind über Media3 `TrackSelectionDialogBuilder` an den Player angebunden.
- Player-Orientierungsumschaltung implementiert:
  - Vollbild-Modus setzt Querformat.
  - Fenster-Modus setzt Hochformat.
  - Beim Verlassen des Players wird die zuvor eingestellte Geräteausrichtung wiederhergestellt.
  - Der Nutzer hat auch die Orientierungsumschaltung auf dem Gerät getestet und bestätigt: Vollbild/Querformat und Fenster/Hochformat funktionieren wie gewünscht.
- Alle Änderungen ausschließlich auf `development`; `main` blieb unangetastet.

### Relevante Commits und CI
- `d905342b7f9f9ad02acebb81a0635ac5c325c81f` – Media3-Tonspur-/Untertitel-Dialogkonstruktoren korrigiert.
  - Actions Run #62: `46860541034` – success.
- `3222573557ab40850cfe74d5252e3f07d22054ea` – Play/Pause-Zustand mit Media3 synchronisieren.
  - Actions Run #63: `46863542299` – success.
- `8c496fce66d18e507c529751c18fb920b29c3fe6` – Player-Aktion in „Stop“ umbenennen.
  - Separater Run #64 wurde durch den direkt folgenden Push abgebrochen; die Änderung ist im nachfolgenden Quellstand enthalten.
- `1fd7cb7c7bafdc6e171a5f9ecf34df95a60fd770` – Player-Dialog Edge-to-Edge.
  - Actions Run #65: `46865567821` – success.
- `04c8e1ea52d15fcc8862c0a82576c672dabc1938` – Player zwischen Quer- und Hochformat umschalten.
  - Actions Run #66: `46866968386` – **completed / success**.
- Actions: https://github.com/firetvstick2k2-afk/NEBULA/actions

### Aktuelle Nutzerentscheidung / Prioritäten
- Der Nutzer ist mit dem aktuellen Vollbildverhalten zufrieden; die darunterliegende Senderliste ist nicht mehr sichtbar.
- Kleinere Player-Verfeinerungen (z. B. weitere Stabilitäts-/Bedienungsprüfungen, Format-/Senderwechsel-Feinschliff) werden ausdrücklich **vorerst zurückgestellt**. Es sind keine aktuell bestätigten Blocker; als spätere Verbesserungen vormerken und nicht ungefragt weiter ausbauen.
- Nächster größerer Arbeitsschritt ist der **Menü-Ausbau**.
- Für den ersten Sprachumfang verbindlich vorgesehen: **Deutsch (Standardsprache), Englisch, Arabisch, Französisch und Türkisch**.
- Spracharchitektur von Beginn an erweiterbar gestalten; weitere Sprachen später ergänzen, insbesondere Amharisch und weitere äthiopische Sprachen.
- Arabisch muss RTL-Layout unterstützen, nicht nur übersetzte Texte.
- Menüstruktur: klare Kategorien und Unterbereiche; geplante Funktionen können als vorbereitete Menüeinträge/Schaltflächen vorgesehen werden.
- **Browser und Streaming-Webseiten kommen erst nach dem Menü-Ausbau.** Browserbereich für rechtmäßig nutzbare/offizielle Streaming-Seiten und gespeicherte Links.
- Aktuelle Reihenfolge: (1) Menü-Ausbau inkl. Sprachwahl und RTL-Grundlage, (2) danach Browser und erlaubte Streaming-Webseiten/gespeicherte Links. Player-Feinschliff bleibt geparkt, bis der Nutzer ihn wieder priorisiert.
- Bestehende Player-Funktionen nicht unbeabsichtigt regressieren; vor Änderungen an Player/Dialog/Orientierung prüfen, dass Vollbild, Stop und Orientierung erhalten bleiben.


### Nutzerbestätigung nach Gerätetest
- Der Nutzer hat bestätigt: „Vollbild/Fenster klappt MEGA“ und ist mit dem aktuellen Player-Stand sehr zufrieden.
- Vollbild/Querformat und Fenster/Hochformat sind damit sowohl CI-grün als auch praktisch auf dem Gerät bestätigt.
- Player-Feinschliff bleibt weiterhin bewusst geparkt.

### Nächster konkreter Arbeitsabschnitt: Menü-Grundlage
- Jetzt mit dem Menü-Ausbau beginnen; Browser bleibt bis nach dem Menü zurückgestellt.
- Menü soll übersichtlich in Hauptbereiche und Unterbereiche gegliedert werden; bestehende Playlist-Verwaltung und EPG-Einstieg nicht verlieren.
- Spracheinstellung als Teil der Einstellungen vorsehen: Deutsch (Standard), Englisch, Arabisch, Französisch und Türkisch.
- Sprachwahl muss persistent sein und die App-Oberfläche wirklich umstellen; keine bloße dekorative Auswahl.
- Arabisch benötigt RTL-Unterstützung auf Layout-/Komponentenebene.
- Übersetzungen zentral über Android-Ressourcen organisieren, damit weitere Sprachen später durch zusätzliche Ressourcen ergänzt werden können.
- Weitere Sprachen (insbesondere Amharisch/Äthiopische Sprachen) erst später.
- Zuerst Menü-/Navigationsstruktur und Lokalisierungsgrundlage sauber umsetzen; danach weitere Browser-Funktionen ergänzen.


## Menü-Grundlage und Sprachwahl – erste Umsetzung (2026-12-02)
- Beginn des Menü-Umbaus ausschließlich auf `development`.
- Das bisherige kleine Dropdown wurde durch einen eigenständigen, vollflächigen NEBULA-Menüdialog mit Unterbereichen ersetzt.
- Erste Navigationsbereiche:
  - Medien & Live-TV: gespeicherte Playlists auswählen, Playlist per Datei/URL importieren und Senderkategorien filtern.
  - Programmübersicht: Einstieg in das vorhandene EPG.
  - Einstellungen: App-Sprache auswählen.
  - Vorbereitete, noch deaktivierte Bereiche: Browser/Streaming-Webseiten, Mediathek/lokale Medien und VPN. Diese Einträge sind ausdrücklich Platzhalter und noch keine implementierten Funktionen.
- Sprachressourcen für Deutsch (Standard), Englisch, Französisch, Arabisch und Türkisch angelegt.
- Sprachwahl wird in `nebula_settings` gespeichert und über AndroidX AppCompat `setApplicationLocales` angewendet.
- Unterstützte App-Sprachen sind in `res/xml/locales_config.xml` deklariert; Manifest unterstützt RTL. Arabische Ressourcen sind vorhanden; RTL muss zusätzlich auf echten Geräten geprüft werden.
- **Wichtige Abgrenzung:** In diesem ersten Schritt sind die Menütexte lokalisiert. Viele bestehende Bildschirm-, Dialog-, EPG- und Player-Texte in `MainActivity.kt`, `Epg.kt` und `NebulaPlayerScreen.kt` sind weiterhin fest deutsch codiert. Die vollständige Übersetzung der gesamten App ist daher noch offen und wird als nächster Lokalisierungsschritt erledigt.
- Weitere Sprachen (insbesondere Amharisch und andere äthiopische Sprachen) bleiben für später vorgemerkt.
- Nach dem Einbau wurden die schnellen Push-bedingten Zwischenläufe von GitHub Actions abgebrochen, weil unmittelbar weitere Dateien committed wurden. Ein abschließender Build für den vollständigen Menüstand muss noch erfolgreich durchlaufen und geprüft werden.
- Nächste Schritte: abschließenden CI-Build verifizieren, etwaige Fehler anhand der Logs beheben, anschließend vollständige UI-Lokalisierung und RTL-Gerätetest.


## Erweiterung Sprachumfang: Türkisch (2026-12-02)
- Auf ausdrücklichen Nutzerwunsch wurde Türkisch bereits in den ersten Sprachumfang aufgenommen.
- Türkische Menü-Übersetzungsressourcen unter `res/values-tr/strings.xml` ergänzt.
- Türkisch in der App-Sprachauswahl und der Android-Locale-Konfiguration registriert.
- Aktueller Sprachumfang: Deutsch (Standard), Englisch, Arabisch (mit RTL-Anforderung), Französisch und Türkisch.
- Weitere Sprachen wie Amharisch und andere äthiopische Sprachen bleiben für spätere Erweiterung vorgesehen.


## Menü-Lokalisierung: Türkischer XML-Fix und CI-Verifikation (2026-12-02)
- Ursache des roten Runs #86 war das nicht maskierte Apostroph im türkischen Menütext `EPG'yi aç` in `app/src/main/res/values-tr/strings.xml`.
- Korrektur: Apostroph Android-konform maskiert: `EPG\\'yi aç`.
- Fix-Commit auf `development`: `a388ea6456311069e26fb20ad97a2763c2d612bd` – „Escape apostrophe in Turkish EPG resource“.
- GitHub Actions Run #87: `46870763817` – **completed / success**.
- Job „Build and test“ vollständig erfolgreich; Unit-Tests, Debug-APK-Build, APK-Umbenennung und Veröffentlichung des direkten APK-Releases erfolgreich.
- Actions-Link: https://github.com/firetvstick2k2-afk/NEBULA/actions/runs/46870763817
- Der erfolgreiche CI-Lauf bestätigt den Build für diesen Commit. Ein erneuter Installationstest der aktuellen Menü-/Sprachwahlversion auf dem realen Android-Gerät steht noch aus.
- Nächster Schritt: Menü, Sprachwechsel/Persistenz und insbesondere arabisches RTL auf dem Gerät prüfen. Danach die noch fest deutsch codierten Texte in Hauptansicht, EPG, Player und Dialogen vollständig in die fünf Sprachressourcen überführen.


## Menüknopf auf dem Startbildschirm sichtbar gemacht (2026-12-02)
- Gerätetest des Nutzers zeigte: Auf dem Hochformat-Startbildschirm war kein Menüknopf sichtbar.
- Ursache: Das ☰-Element war im Compose-`BoxWithConstraints` vor der vollflächigen `Surface` angeordnet und wurde dadurch überzeichnet.
- Korrektur auf `development`: Menüknopf nach der Inhalts-`Surface` angeordnet, damit er sichtbar und antippbar über dem Startbildschirm liegt.
- Fix-Commit: `be2346dd2425cd100c62f04151fbe0318934f00f` – „Show menu trigger above home screen surface“.
- Nächster Schritt: Actions für den vollständigen Stand verifizieren und anschließend neue APK auf dem Gerät testen; insbesondere Menüknopf oben rechts öffnen.


## Menü-Icons und unmittelbarer Sprachwechsel (2026-12-02)
- Nutzer-Gerätetest bestätigt, dass die fünf Sprachoptionen angezeigt werden, aber die Auswahl die Oberfläche noch nicht sichtbar umstellt.
- Ursache: Die Hauptaktivität basiert auf `ComponentActivity`; nach Setzen der App-Locale wurde keine explizite Activity-Neuerstellung ausgelöst. Sprachwahl speichert weiterhin `app_language` und setzt AppCompat-Locale; nun wird die Activity danach explizit neu erstellt, damit die Ressourcen neu geladen werden.
- Nutzerwunsch: Menüeinträge benötigen eindeutige, sprachunabhängige Icons, damit Navigation auch bei unbekannter Sprache verständlich bleibt.
- Ergänzt: Icons für Medien/Live-TV, EPG, Einstellungen, Browser, Mediathek, VPN, Playlist-Datei/-URL und Gruppen; Flaggen-Icons bei den fünf Sprachoptionen.
- Commit auf `development`: `72288efbe87af67a344cbc24cf19c1718f2cfa87` – „Add visual menu icons and apply language changes immediately“.
- Noch zu testen: tatsächlicher Sprachwechsel auf Gerät (Menütexte sofort; übrige fest codierte deutsche App-Texte werden in einem späteren Lokalisierungsschritt übertragen) sowie arabisches RTL.


## Eigenes NEBULA Launcher-Icon integriert (2026-12-02)
- Nutzer stellte das finale quadratische NEBULA-Logo bereit: Galaxie, leuchtendes Play-Symbol, Neon-Blau-Rahmen und Schriftzug „NEBULA – IPTV STREAM PLAYER“.
- Das Motiv wurde als WebP-Launcher-Grafik in die Android-Ressourcen übernommen.
- Adaptive-Icon-Konfiguration (mipmap-anydpi-v26/ic_launcher.xml) nutzt nun das originale NEBULA-Motiv als Vordergrund auf schwarzem Hintergrund.
- Zusätzlich wurde eine mipmap-nodpi/ic_launcher.webp-Fallback-Ressource für Geräte ohne Adaptive-Icon-Unterstützung ergänzt.
- Manifest verweist bereits auf @mipmap/ic_launcher und @mipmap/ic_launcher als Round Icon; diese Referenzen bleiben unverändert.
- Commit auf development: 0e1b815f33fb2d944d3d0331eda5e195d2d8f078 – „Add custom NEBULA galaxy launcher icon“.
- Noch offen: CI-Build verifizieren und anschließend auf dem Android-Gerät kontrollieren, wie der Launcher das Icon mit der jeweiligen Gerätemaske darstellt.


## Toleranter M3U/M3U8-Import (2026-12-02)
- Nutzer-Gerätetest zeigte eine importierbare IPTV-Playlist, die wegen fehlender `#EXTM3U`-Kopfzeile abgewiesen wurde.
- Parser auf `development` toleranter gestaltet: fehlende Headerzeile ist erlaubt, sofern mindestens ein lesbarer HTTP(S)- oder RTSP-Stream gefunden wird; BOM/Leerzeilen werden bereinigt; unbekannte Kommentar-/Metadatenzeilen werden ignoriert; direkte Stream-URLs ohne `#EXTINF` erhalten einen automatisch abgeleiteten Sendernamen.
- Unbrauchbare Dateien ohne erkennbare Stream-Adresse werden weiterhin mit verständlicher Fehlermeldung abgewiesen.
- Unit-Tests ergänzen Fälle für fehlende Kopfzeile, direkte Stream-URL und unbekannte Zeilen.
- Hinweis: Dies verbessert die Playlist-Importtoleranz. Container-/Codec-Fehler bei der eigentlichen Medienwiedergabe sind ein separater Bereich und hängen auch von Media3 und den Geräte-Decodern ab.
- CI-Verifikation für den endgültigen Commit steht noch aus.


## Player-Lautstärkeregler verschlankt (2026-12-02)
- Laut Nutzerwunsch wurde der horizontale Lautstärkeregler in `NebulaPlayerScreen.kt` kompakter gemacht: Höhe 24 dp, Track-Höhe 3 dp.
- Lautstärkefunktion und Verhalten bleiben unverändert; Änderung betrifft nur die Darstellung.
- Commit auf development: `f504d5694531d724ddadfff895cf364f5119d235`.
- CI-Verifikation für diesen Commit steht noch aus.


## Player-Overlay insgesamt kompakter gestaltet (2026-12-02)
- Nutzer präzisierte, dass nicht nur der Lautstärkeregler, sondern die gesamte untere Player-Leiste deutlich weniger Bildfläche einnehmen soll.
- Steuerung in drei eng gesetzte Zeilen umgebaut: Kopfzeile mit Sendername/-gruppe, TS (Tonspur), UT (Untertitel), Fenster/Vollbild und Stop; Transportzeile mit Pfeil-zurück, kompakter Play/Pause-Taste und Pfeil-weiter; dritte Zeile mit Ton/Stumm, dünnem Lautstärkeregler und Fit/Fill/Zoom.
- Lange Beschriftungen Zurück/Weiter/Tonspur/Untertitel entfallen zugunsten kompakter Kürzel bzw. Pfeile. Abstände und vertikales Padding stark reduziert.
- Commit auf development: `84861c63c74df0054539762aab2f59cac4e04193`.
- CI-Verifikation steht noch aus.


## Amharisch als App-Sprache ergänzt (2026-12-02)
- Auf Nutzerhinweis zur Landessprache eines Kollegen wurde Amharisch (አማርኛ, Android locale `am`) aufgenommen.
- Sprachwahl um Äthiopien-Flagge und Amharisch-Eintrag erweitert.
- Android `locales_config.xml` registriert `am`; `values-am/strings.xml` enthält Übersetzungen der vorhandenen Menü-/Einstellungsstrings.
- In der Standardsprache wird der Sprachname als `አማርኛ` angezeigt.
- Amharisch verwendet LTR; keine RTL-Sonderbehandlung erforderlich.
- Commits auf development: `7b28cff3f511809fd3ac537fda2c4edcab2b7504`, `d41e39afd2e887a7006c4b2c7bce0c9e3a5776e6`, `af3b3d9c70caa59382c8fba1870f5cb9fa61c2b8`, `8c3695d0395d32b0d0a4178b396329ce0840791d`.
- CI-Verifikation steht noch aus.


## Browser + M3U-Playlistverwaltung – Implementierungsstand (2026-12-03)
- Beauftragt: integrierter NEBULA-Browser und zusätzliche Playlist-Löschfunktion direkt in Einstellungen.
- Playlistverwaltung in Einstellungen zeigt gespeicherte M3U/M3U8-Playlists mit Senderanzahl und Aktiv-Markierung. Antippen des Playlistnamens aktiviert sie; „Löschen“ öffnet die zentrale Sicherheitsabfrage. Das rote X im Querformat bleibt erhalten und verwendet dieselbe Ziel-Playlist-ID.
- Beim Bestätigen wird die gewählte Playlist entfernt; bei Löschung der aktiven Playlist wird die erste verbleibende Playlist aktiviert. Ohne verbleibende Playlists ist keine aktiv.
- Browser-Menüeintrag ist aktiviert. Neuer WebView-Bildschirm bietet HTTP(S)-Adress-/Suchfeld, Los, Zurück, Vorwärts, Neu laden, Home/Leeren und Schließen. JavaScript ist für moderne Webseiten aktiviert; es wird kein JavaScript-Bridge-Interface bereitgestellt, lokaler Datei-/Content-Zugriff ist deaktiviert und Mixed Content bleibt gesperrt. Es gibt keinen DRM-/Login-/Zugriffsschutz-Bypass.
- Stream-Extractor ist weiterhin ausdrücklich Folgeausbau, nicht Teil dieser Browser-Grundintegration.
- Änderungen ausschließlich für den Branch development vorbereitet; CI muss nach Commit separat geprüft werden.


## Gerätetest Build #121 – Browser und Playlistverwaltung bestätigt (2026-12-03)
- Nutzer hat Build #121 auf einem realen Android-Gerät installiert und getestet.
- Browser: `https://example.com` wird korrekt dargestellt; Zurück, Vorwärts, Neu laden und Schließen funktionieren.
- Aufruf von `https://geil.to/` zeigte zunächst eine graue Fläche. Da example.com danach korrekt geladen wurde, ist die WebView-Grundfunktion bestätigt; die Ursache ist seiten-/redirect-/kompatibilitätsspezifisch und noch nicht diagnostiziert. Browser-Fehleranzeige bleibt als Verbesserung vorgemerkt.
- Playlist-Löschung in den Einstellungen erfolgreich getestet, einschließlich Sicherheitsabfrage.
- Aktive Playlist löschen: NEBULA aktiviert automatisch die nächste noch vorhandene Playlist.
- Alle Playlists löschen: Nutzer bestätigt, dass die App sauber mit leerer Playlistliste bleibt.
- **Abnahme:** Browser-Grundnavigation und Playlist-Löschverwaltung sind auf dem Gerät erfolgreich bestätigt. Eine grüne CI allein war zuvor kein Ersatz für diesen Gerätetest.
- **Nächster Entwicklungsschritt:** Stream-Extractor-Grundlage. Öffentlich erreichbare HLS/M3U8- und MP4-Quellen erkennen, gefundene Streams auswählbar machen und ausgewählte Einträge in eine separate M3U8-Playlist übernehmen. Direkte Stream-URLs sollen an den vorhandenen Media3-Player übergeben werden. Keine DRM-/Login-/Geo-/Bezahlschranken-Umgehung. Browser und M3U-Player bleiben getrennte Bereiche.


## Prioritätskorrektur nach Android-Browser-Gerätetest (2026-12-03)
- Nutzer hat klargestellt: **Vor einem Stream-Extractor müssen Streaming-Webseiten im integrierten Browser zuverlässig angezeigt und bedient werden können.** Der Extractor ist nachrangig.
- `example.com` wurde auf dem Gerät erfolgreich dargestellt; Browsernavigation (Zurück/Vorwärts/Neu laden/Schließen) funktioniert.
- `geil.to` zeigte im selben Browser zunächst eine graue Fläche. Ursache ist noch nicht ermittelt. Daraus darf nicht geschlossen werden, dass die Seite grundsätzlich inkompatibel ist oder dass eine bestimmte Schutzmaßnahme blockiert.
- **Neue Reihenfolge:**
  1. Browserdiagnose und Fehleranzeige ergänzen (WebView-Fehler, HTTP-Status, SSL-Fehler, Konsolen-/Ladezustand nachvollziehbar darstellen; keine sensiblen Inhalte protokollieren).
  2. Normale, öffentlich erreichbare Streaming-Portale auf Darstellung, Navigation, Cookies/Sitzungszustand, Weiterleitungen, Pop-ups/neue Fenster und HTML5-Medienwiedergabe prüfen. Erforderliche WebView-Funktionen gezielt und sicher ergänzen.
  3. Streaming-Seiten im Browser praktisch bedienen und – soweit die Quelle es zulässt – Video-/Audiowiedergabe im Browser testen.
  4. Erst wenn Browser und Seitenbedienung stabil sind: Stream-Extractor für öffentlich zugängliche HLS/M3U8-/MP4-Streams entwickeln.
- Keine DRM-, Login-, Geo-, Paywall- oder sonstigen Zugriffsschutz-Umgehungen. Browser darf normale, vom Nutzer autorisierte Seitenfunktionen unterstützen, aber keine Schutzmaßnahmen umgehen.
- Browser, M3U-Player und späterer Stream-Extractor bleiben getrennte Module mit klarer Übergabe an Media3.


## Browser-Zielbild präzisiert (2026-12-03)
- Nutzer möchte ausdrücklich **einen kleinen, zuverlässigen, schlanken integrierten Browser**, keinen Chrome-/Firefox-Ersatz und keine überladene Funktionssammlung.
- Browserumfang auf das Nötige begrenzen: URL-/Suchfeld, Laden/Zurück/Vorwärts/Neu laden/Home/Schließen, notwendige Cookies/Sitzungsdaten, übliche Weiterleitungen und HTML5-Medien inklusive Vollbild, verständliche Lade-/HTTP-/SSL-Fehler.
- Keine Tabs, Lesezeichenverwaltung, Verlauf, Downloadmanager, private Modi, umfangreiche Berechtigungskonsole oder Engine-Austausch, solange kein konkreter Bedarf besteht.
- Ziel ist, normale und öffentlich zugängliche Streaming-Webseiten möglichst zuverlässig darzustellen und bedienen zu können, ohne DRM/Login/Paywall/Geo-/Zugriffsschutz zu umgehen.
- Bestehende Android-Gerätetests für Browsernavigation und Playlistverwaltung bleiben gültig; neue Browseränderungen müssen erneut auf dem Gerät getestet werden.


## Private Space browser feature (2026-12-03)
- User-approved behavior: local special address `nebula://private` opens an offline NEBULA Private Space portal; first visit creates a 4–12 digit PIN, later visits require the same PIN; PIN verifier is stored as salted PBKDF2-HMAC-SHA256 (120,000 iterations), not plaintext.
- Private Space runs in a dedicated Android process (`:private`) and uses a separate WebView data directory on Android 9+ so cleanup does not clear normal browser cookies.
- Closing/backing out of the private session clears WebView history/cache/form/SSL state, cookies, and WebStorage. PIN remains saved.
- Initial portal has shortcut tiles for user-requested adult websites and an embedded private WebView. Mixed content remains blocked; no DRM/login/paywall/access-control bypasses.
- Implementation commits: PrivateSpaceActivity.kt, manifest isolated process, browser local-address routing. Build and device verification still required; do not describe as complete until CI and Android device test pass.


## Private Space – separate portal tiles (2026-12-03)
- Private Space home portal shortcuts now comprise four separate tiles: Chaturbate, 1820Club, WhereToPorn, and Astrina.
- Destinations: `https://chaturbate.com/`, `https://1820club.com/check.php`, `https://wheretoporn.com/`, and `https://astrina.io/catalog/?cat=adult`.
- Tiles open in the isolated Private Space WebView; the link-directory sites are not embedded into the portal itself.
- Added the missing `androidx.activity.compose.setContent` import required by PrivateSpaceActivity.
- Commit: `c8ff503a4fa305920b79f5679266e3c32f00211d`.
- CI/device verification pending.


## Aktueller Arbeitsabschnitt: Audio-Visualizer für NEBULA Live TV (2026-12-03)

### Ziel und verbindlicher Umfang
- Bei reinen Audio-/Radio-Streams im NEBULA-Live-TV-Player soll statt einer schwarzen Videofläche eine vollwertige Visualisierung erscheinen.
- Audio-only-Erkennung erfolgt anhand der Media3-Trackgruppen: unterstützte Audiospur vorhanden, keine unterstützte Videospur. Bei Stream-/Quellenwechsel Erkennung zurücksetzen und nach dem Laden erneut versuchen.
- **Primärer Visualizer: ATS Mini V4 „NEON BARS“** aus dem Repository `glucosedaten/Mini-Dev`, Branch `development`. Gemeint ist ausdrücklich nur NEON BARS, nicht Ridge 3D oder Classic Spectrum.
- Stilmerkmale des NEON-BARS-Vorbilds: segmentierte Balken, schneller Anstieg, langsamer Abfall, Peak-Hold-Markierungen. In NEBULA mit Neonblau und dunklem Hintergrund.
- Die Visualisierung soll echte Audiodaten des laufenden Media3-Players auswerten, nicht das Mikrofon und nicht bloß zufällige/dekorative Animationen. Androids `Visualizer`-API ist dafür vorgesehen; die Berechtigung `RECORD_AUDIO` kann Android-seitig erforderlich sein, obwohl keine Mikrofonaufnahme beabsichtigt ist. Visualizer an die Audio-Session des Players binden und Lifecycle/Freigabe sauber behandeln.
- Frequenzbereiche sollen Bass, Mitten und Höhen erkennbar abbilden. Balkenhöhen und Peak-Marker müssen bei lauter/leiser Musik reagieren und bei Stille abfallen.
- Dieselben FFT-/Spektraldaten sollen auch die alternative Ringdarstellung speisen: Bass beeinflusst Ringbewegung/Puls, Gesamtpegel die Pulsstärke, Höhen können zusätzliche Lichtimpulse auslösen.
- Ein kleiner Skin-Auswahlknopf im Player ist vorgesehen. NEON BARS ist zunächst die aktive Skin; weitere Skins folgen nach und nach. Auswahl nicht als funktionsfähig ausgeben, solange nur ein Eintrag/Platzhalter vorhanden ist.
- Bei Audio-only-Wiedergabe im Querformat soll die Visualisierung den Bildschirm vollständig nutzen; Player-Steuerung blendet sich dafür aus. Bei Hochformat zurück zur normalen Playeransicht.
- **Kein Uhr-/Radiowecker-Modus im Live-TV-Player.** Eine spätere eigenständige Internet-Radio-Funktion darf separat Radio-Uhr, Dimmen, Sleep-Timer und Wecker bekommen; diese Funktionen gehören ausdrücklich nicht in diesen aktuellen Player-Arbeitsabschnitt.
- Normale TV-/Videostreams dürfen durch die Visualizer-Funktion nicht verändert werden.

### Bereits im Code vorhandener Stand
- Bisherige Audio-only-Ring-/Musikdarstellung: Commit `b8f556aa7d3c0e069b683918c224403393ce0d2e`; fehlenden `sp`-Import anschließend mit `af01fbe06cb5baa748d3c119ada1a64c18f27152` behoben.
- Manuelle Auto/An/Aus-Umschaltung wurde zwischenzeitlich getestet, später auf Nutzerwunsch wieder entfernt. Automatische Erkennung mit erneuten Track-Prüfungen nach Streamwechsel blieb erhalten.
- Verfeinerte bisherige Ringdarstellung mit Überschrift „NEBULA MUSIC“, Sendername unten und ohne „LIVE AUDIO STREAM“: Commit `541848e14fbf812f359e67bcdd98728db23601d9`; Build #214 / Run `47172202972` erfolgreich.
- Orientierung nicht mehr beim Öffnen des Players erzwingen; tatsächliche Geräteausrichtung erkennen: Commit `2b1dae1c` (vollständige SHA bei Bedarf aus Git-Historie nachschlagen).
- Live-FFT/NEON-BARS-Implementierung begonnen: Commit `913b0c74b8bd7c2177dbd97a30ca786166598737`. Vorgesehen sind Android `Visualizer`, FFT-Verarbeitung in 24 logarithmische Balken, Player-Audio-Session und animierte segmentierte Bars mit schneller Attack/slow decay/Peak-Markern.
- Manifest-Berechtigung `RECORD_AUDIO` ergänzt: Commit `1f64dd3a51551dc90dc677a530c5699548fe68b0`.
- Querformat-Vollbild für Audio-only-Visualizer (Steuerung ausgeblendet) begonnen: Commit `639f2a4d37a65cf1252101f932d3b9abf585c11a`.
- Erster zusammengeführter CI-Lauf #218 / Run `47174270646` schlug fehl.
- Importkorrektur für Canvas, Activity Result API, PackageManager und Android Visualizer sowie Umstellung auf `context.checkSelfPermission`: Commit `d5af251b62395f9a971cb671fcb29901b202fd5b`.
- **Aktueller CI-Status:** Build #219 / Run `47176854009`, Commit `d5af251b62395f9a971cb671fcb29901b202fd5b`, abgeschlossen mit **failure**. Actions: https://github.com/firetvstick2k2-afk/NEBULA/actions/runs/47176854009
- Der aktuelle Stand ist daher nicht als build-grün oder auf Gerät getestet zu bezeichnen. Vor jeder neuen Visualizer-Erweiterung zuerst Job-/Compile-Logs von Run #219 lesen und den tatsächlichen Fehler beheben.

### Neue Visualizer-Idee des Nutzers: „NEBULA DJ“ (Idee / noch nicht implementiert)
- Nutzer hat ein YouTube-Beispiel geteilt: https://youtube.com/watch?v=RHq-Irm-kJA und die gewünschte Richtung beschrieben: eine KI-generierte Dame an einem DJ-Mischpult mit Animation.
- Gewünschter Look: möglichst **fotorealistisch**, wie eine echte Frau; kein Comic-/Anime-Stil. Futuristisches Musikstudio/Club-Setting mit professionellem DJ-Mischpult, dunkler Umgebung und NEBULA-Neonblau.
- Denkbare Animationen: natürliche Körper-/Kopfbewegungen, Hände bedienen Regler/Jogwheels, Mischpult-Lichteffekte und Studio-Beleuchtung reagieren synchron auf Bass/Mitten/Höhen bzw. dieselben Live-FFT-Daten des Players.
- Das soll eine **zusätzliche Skin** werden; NEON BARS bleibt erhalten. Weitere vom Nutzer nach und nach gepostete Videos/Bilder/Links dienen als Inspirationsquellen für eine wachsende Visualizer-Galerie.
- Jede neue Inspiration bei Sichtung hinsichtlich Stil, Animation, Audioreaktivität und realistischer Android-Umsetzung bewerten und anschließend hier im Handoff dokumentieren. Bei nicht direkt abspielbaren Links offen sagen, welche Inhalte tatsächlich zugänglich waren; keine Videoanalyse vortäuschen.
- Technische Präferenz: eher Echtzeit-3D/animiertes Modell oder sinnvoll kombinierte Animation plus FFT-Steuerung als ein statisches Bild oder eine einfache, musikunabhängige Videoschleife. Zunächst Machbarkeit/Performance auf Android prüfen, bevor eine aufwendige 3D-Implementierung festgelegt wird.
- Querformat-Ansicht für Audio-only soll auch diese Skin bildschirmfüllend zeigen; Hochformat kehrt zur normalen Playeransicht zurück.
- Die spätere eigenständige Internet-Radio-Funktion bleibt getrennt; kein Radiowecker, keine Uhr, kein Sleep-Timer/Alarm im Live-TV-Visualizer.

### Nächste konkrete Schritte
1. Run #219 öffnen und vollständige Fehlerlogs auswerten.
2. Buildfehler gezielt korrigieren, CI erneut laufen lassen und erst bei erfolgreichem Build den Code auf Gerät testen.
3. Verifizieren, dass Android-`Visualizer` tatsächlich Daten für die Media3-Audio-Session liefert, Berechtigungsablauf verständlich ist und die Visualizer-Instanz bei Streamwechsel/Player-Ende sauber freigegeben wird.
4. Prüfen, ob 24 Balken korrekt und flüssig auf Bass/Mitten/Höhen reagieren; Stille-/Peak-Hold-Verhalten testen.
5. Ringdarstellung an dieselben FFT-Daten anschließen.
6. Audio-only Querformat-Vollbild und Hochformat-Rückkehr testen, ohne normale Videostreams oder bestehende Player-Steuerung zu regressieren.
7. Erst danach NEBULA-DJ-Skin technisch prototypisieren und mit weiteren Inspirationsbeispielen des Nutzers verfeinern.

### Arbeitsregel für Handoffs
- Aktuelle Nutzerentscheidungen, neue Ideen, gepostete Inspirationsquellen, ausdrücklich geparkte Themen, offene Fehler und nächste konkrete Schritte fortlaufend in diesem Stream-Handoff aktualisieren. Bei Übergabe an einen neuen Chat zuerst dieses Dokument lesen, damit Wünsche und offene Arbeit nicht verloren gehen.


### Buildfehler #219/#220 analysiert und Compose-Scope-Fix gepusht (2026-12-03)
- Run #219 (`47176854009`) scheiterte beim Kotlin-Compile in `NebulaPlayerScreen.kt:622`: `maxHeight` konnte im impliziten Receiver-Kontext des inneren `Column` nicht aufgelöst werden (`DSL_SCOPE_VIOLATION`).
- Run #220 (`47178307117`) wurde durch den Handoff-Dokumentationscommit ausgelöst, verwendete denselben fehlerhaften Quellstand und ist ebenfalls rot; kein separater Dokumentationsfehler.
- Korrektur: `maxHeight` wird direkt im `BoxWithConstraints`-Scope in `availableHeight` übernommen und innerhalb der nachfolgenden Layout-Modifier verwendet.
- Fix-Commit auf `development`: `fbed414bc8efecd6d4764e9b18a18d22b73b6bb2` – „Fix visualizer height scope in Compose layout“.
- Neuer Android-Build wurde durch den Push ausgelöst; Run-ID/Ergebnis nach Abschluss ergänzen.


### Zwei getrennte Audio-Visualizer-Skins und Querformat-Neon-Bars (2026-12-03)
- Nutzerpräzisierung: **NEON BARS und NEBULA MUSIC sind zwei eigenständige Skins**. Niemals beide Grafiken gleichzeitig darstellen. Auswahl ausschließlich über einen Skin-Umschalter; pro Zeitpunkt wird genau ein Skin gerendert.
- Umsetzung auf `development`: Commit `1d5661dcfa51e94da6262a6a2ae76dea66d0e15b` – „Separate Live TV audio visualizer skins and expand landscape Neon Bars“.
- `RadioVisualizerSkin` enthält `NEON_BARS` und `NEBULA_MUSIC`; der Umschalter wird in beiden Ansichten angeboten.
- `NeonBarsSkin`: eigenständige 24-Balken-Ansicht mit individuellen Frequenzwerten, schnellem Anstieg, langsamerem Abfall und eigenen Peak-Markern. Sensitivität der FFT-Abbildung durch logarithmische Skalierung erhöht.
- Querformat bei NEON BARS: separate Vollbild-Canvas über die volle Breite; Grundlinie am unteren Bildschirmrand, Balken wachsen nach oben bis maximal ca. 66 % der Höhe. Sendername und Skin-Umschalter bleiben dezent am oberen Rand sichtbar.
- Hochformat bei NEON BARS: eigener Balkenbereich zwischen Überschrift/Skin-Auswahl und Senderanzeige, ohne Ringgrafik.
- `NebulaMusicSkin`: nur Ring-/Noten-Animation, keine Equalizer-Balken; dieselben Live-FFT-Werte steuern getrennt Bass-, Mitten- und Höhen-Puls.
- Buildlauf nach Codecommit: Android Build #223 / Run `47181314977`; beim letzten Statusabruf noch in Bearbeitung (Unit-Tests). Den endgültigen Status nachfolgender Läufe prüfen; kein Gerätetest bestätigt.
- Nächste Prüfung am Gerät: erst NEON BARS im Hochformat, dann Querformat (Balken unten, Ausschläge unterschiedlich hoch), anschließend Umschalten auf NEBULA MUSIC und verifizieren, dass keine Balken sichtbar sind und die Ringe auf Musik reagieren.


### Vollbild-Navigationsleiste und Skin-Dateistruktur (2026-12-03)
- Nutzer meldete Screenshot-Bug: Im Vollbild-TV-Player blieb die untere App-Navigationsleiste (TV/Aktuell/Browser/Discovery/Player) sichtbar und verdeckte Video-/Audiofläche.
- Ursache in `MainActivity.kt`: `NavigationBar` wurde unabhängig von `playerFullscreen` gerendert.
- Fix-Commit `66dadb1694a6262577960a78de794d855688e99d`: NavigationBar wird nur bei `!playerFullscreen` aufgebaut. Gilt zentral für Video und Audio.
- Skin-Refactor Dateistruktur: Neue Datei `RadioVisualizerSkins.kt` enthält den öffentlichen Skin-Dispatcher und die zwei separaten Ansichten. Der alte kombinierte private `NebulaRadioVisualization`-Block in `NebulaPlayerScreen.kt` wurde entfernt, damit keine doppelte Definition/alte kombinierte Grafik bestehen bleibt.
- Entfernen des Legacy-Blocks: Commit `85cc6cb70fc40f2826a42a0408f71be16c3535f9`.
- Neue Skin-Datei: Commit `c44c167b1bac75fae46efd0dcee72adb120391e8`.
- Android Build #227 / Run `47182749787` für den Vollbildleisten-Fix stand beim letzten Check auf `pending`; Build noch nicht bestätigt. Frühere Runs #223/#224 schlugen fehl, #226 wurde durch den Folgecommit abgebrochen. Nach Run #227 unbedingt den aktuellen vollständigen Buildstatus prüfen.
- Nach erfolgreichem Build am Gerät prüfen: Vollbild Video ohne App-Leiste, Vollbild Audio ohne App-Leiste, Zurück/Schließen stellt die normale Navigation wieder her; Skin-Auswahl zeigt nur einen der beiden Skins.


### NEON BARS Frequenzverteilung angepasst (2026-12-03)
- Nutzerfeedback anhand der Screenshots: linke Bass-/Tiefmittenbalken schlagen etwas zu hoch aus; rechte Hochfrequenzbalken bewegen sich zu wenig. Gewünscht ist eine gleichmäßigere Verteilung, links nur geringfügig weniger Ausschlag.
- FFT-Abbildung in `NebulaPlayerScreen.kt` angepasst: leichte Gesamtabsenkung (0,94), sanfte Dynamikkompression (Exponent 0,88) und progressiver Hochfrequenz-Ausgleich (Gain 0,90 bis 1,85 über die 24 Bänder). Die Anzeige bleibt vollständig aus den echten Media3-Player-FFT-Daten gespeist; keine künstliche/random Aktivität.
- Commits: `b0fda3046739e496040ea42af428c94928755cc5` (FFT-Balancing) und `ef7fe1ea3098529e0a4708f2701a61ee8e337396` (Kotlin-`pow`-Import).
- Noch offen: Android-Build abwarten und anschließend am Gerät mit Musik/Trance testen. Bei Bedarf Hochfrequenz-Ausgleich feinjustieren.



### Stabiler NEON-BARS-Stand bestätigt – Build #234 (2026-12-03)
- Nutzer hat Build #234 ausdrücklich als „mega“ bestätigt und als festen stabilen Ausgangsstand freigegeben.
- Stabiler Commit: `5642cffd66d53549952cca84268308014a799b2c` – „Document Neon Bars frequency balance adjustment“.
- Android Actions Run #234: `47190486335` – **completed / success**, Job „Build and test“ erfolgreich.
- Enthält die getrennten Skins NEON BARS und NEBULA MUSIC mit Umschalter; pro Auswahl wird ausschließlich die gewählte Visualisierung angezeigt.
- NEON-BARS-FFT-Frequenzabgleich aus Commit `b0fda3046739e496040ea42af428c94928755cc5` plus Kotlin-Importfix `ef7fe1ea3098529e0a4708f2701a61ee8e337396`: leichte Gesamtabsenkung, sanfte Dynamikkompression und progressiver Hochfrequenz-Ausgleich über 24 FFT-Bänder.
- **Verbindliche Stabilitätsregel:** Build #234 ist die bekannte stabile Basis. Bei der folgenden DJane-Entwicklung keine unnötigen Änderungen an FFT-Balancing, NEON BARS, NEBULA MUSIC, Umschalter oder Player-Grundverhalten. Änderungen möglichst isoliert in der neuen DJane-Skin und ihren eigenen Ressourcen/Render-Komponenten halten. Nach jeder Integration CI prüfen und bei Regression auf diesen stabilen Commit zurückgehen.
- CI grün bedeutet nicht automatisch Gerätetest; der Nutzer hat den Build selbst als stabil und sehr gut bestätigt.


### Nächste Visualizer-Skin: NEBULA DJane – Spezifikation (2026-12-03)
- Nutzer möchte als zusätzliche Skin eine **fotorealistische DJane** in einem futuristischen Musikstudio/Club, ausdrücklich keine Comic-, Anime- oder stilisierte Zeichentrickfigur.
- Referenz/Inspiration: YouTube-Link `https://youtube.com/watch?v=RHq-Irm-kJA`; Nutzer möchte weitere Videos/Bilder nach und nach als Inspiration liefern. Inhalte nur als analysiert bezeichnen, wenn tatsächlich angesehen/zugänglich.
- Bildsprache: realistische erwachsene DJane an einem professionellen DJ-Mischpult; dunkles Studio/Club-Ambiente; NEBULA-Neonblau `#087BFF`, hochwertige Lichtstimmung und realistische Materialien.
- Gewünschte Bewegung: natürliche, subtile Kopf-/Körperbewegungen; Hände bedienen Fader, Drehregler und Jogwheels; Mixer-LEDs und Studio-Licht reagieren dynamisch auf die Musik. Keine unnatürlichen/ruckartigen Bewegungen.
- **Echte Audioreaktivität ist zentral:** DJane-Skin soll dieselben Live-FFT-Daten des laufenden Media3-Players nutzen wie NEON BARS und NEBULA MUSIC. Bass/Mitten/Höhen sollen geeignete Elemente unterschiedlich beeinflussen (z. B. Bassimpulse/Beleuchtung, Mitten-/Höhenakzente an Mixer-LEDs und Lichteffekten). Keine zufällige Animation, die nur so tut, als würde sie auf Musik reagieren.
- NEON BARS und NEBULA MUSIC bleiben unverändert als getrennte auswählbare Skins. DJane wird ein weiterer eigener Eintrag im bestehenden Skin-Umschalter; immer nur eine Skin zur selben Zeit darstellen.
- Querformat: DJane-Skin soll die verfügbare Fläche als immersive Vollbild-Visualisierung nutzen; Hochformat kehrt entsprechend dem bestehenden Verhalten zur normalen Playeransicht zurück. Keine Uhr, kein Radiowecker, kein Sleep-Timer oder Alarm in diesem Live-TV-Player.
- Technische Umsetzung noch offen: vor einer aufwendigen 3D-Lösung zunächst Android-taugliche Machbarkeit, Bild-/Animationsqualität, GPU-/Akkuverbrauch und Synchronität mit FFT prüfen. Ziel ist eine glaubwürdige animierte Darstellung (z. B. Echtzeit-3D/animiertes Modell oder sinnvoll kombinierte Animation mit FFT-gesteuerten Licht-/Mixer-Effekten), nicht bloß ein statisches Bild oder eine unverbundene Videoschleife.
- Vorgehen: DJane als isolierte neue Skin prototypisieren, vorhandene Audio-FFT-Schnittstelle wiederverwenden, bestehende Skins nicht umbauen. Nutzer wird weitere Referenzen liefern; diese jeweils konkret nach Aussehen, Bewegung, Audioreaktivität und Android-Umsetzbarkeit bewerten.
- Nächster Arbeitsschritt: vorhandene Skin-Dispatcher-/Skin-Dateistruktur prüfen und eine saubere, additive NEBULA-DJ-Skin-Architektur planen, bevor Codeänderungen erfolgen.



### NEBULA DJane – visuelle Charakterpräferenzen ergänzt (2026-12-03)
- Nutzerpräferenz für die erwachsene, fotorealistische DJane:
  - Schwarze Haare, bevorzugt lang und offen.
  - **Keine Kopfhörer** – weder auf den Ohren noch auf dem Kopf.
  - Attraktive, figurbetonte und eher freizügige Club-/DJ-Kleidung; etwas mehr Ausschnitt und sichtbare Schulterpartie sind ausdrücklich erwünscht.
  - Männeraugenfreundlicher, glamouröser und selbstbewusster Look, dabei geschmackvoll und hochwertig statt billig oder explizit.
- Diese Charaktergestaltung ergänzt die bereits festgelegte futuristische, dunkle NEBULA-Clubumgebung mit Neonblau #087BFF.
- Fotorealismus, natürliche Bewegungen und echte FFT-gesteuerte Licht-/Mixerreaktionen bleiben unverändert.


### NEBULA DJane – erster FFT-reaktiver Skin-Prototyp (2026-12-03)
- Erster additive Code-Schritt auf `development`: Commit `2a91275b5ad6219a3956d8049528fe99634f7ff1` – „Add FFT-reactive NEBULA DJane visualizer skin“.
- `RadioVisualizerSkin.DJANE` / Anzeige „NEBULA DJANE“ als dritter Eintrag im bestehenden Skin-Selector ergänzt. Dispatcher leitet nur bei Auswahl dieses Eintrags auf `NebulaDjaneSkin`; NEON BARS und NEBULA MUSIC bleiben eigenständige, unveränderte Zweige.
- Neuer Android-Canvas-Prototyp: dunkle Clubbühne, schwarze lange offene Haare, kein Headset/Kopfhörer, DJ-Deck mit Jogwheels, Fader-/LED-Elementen und NEBULA-blauen Lichtstrahlen. Kanalname und Titel sind integriert.
- Reaktivität nutzt dieselben 24 Live-FFT-Werte: Bass steuert Lichtintensität/Deck-Akzente, Mitten subtile Körperbewegung, Höhen zusätzliche Lichtimpulse und die Deck-LEDs. Keine Zufallsdaten und keine Mikrofonaufnahme.
- **Wichtige Qualitätsabgrenzung:** Dies ist ausdrücklich ein erster grafischer/technischer Prototyp, noch keine fotorealistische Figur und keine echte skelettbasierte DJ-Animation mit unabhängig animierten Händen/Fadern. Dafür braucht es als nächsten Schritt ein geeignetes fotorealistisches Charakter-Asset bzw. animiertes Modell und eine Android-taugliche Animationspipeline. Nicht als fertig oder fotorealistisch bezeichnen.
- Android-Build nach Commit muss noch geprüft werden; anschließend auf Gerät testen (Querformat, FFT-Reaktion, Temperatur/Performance, Umschalten zwischen allen drei Skins).
- Neue spätere Idee des Nutzers: Für die Damenwelt soll zusätzlich ein eigener schöner, eleganter männlicher DJ als separates Gegenstück entstehen. Nicht mit der DJane vermischen; erst nach dem DJane-Ausbau angehen.
- Stabilitätsregel bleibt bestehen: Build #234 ist die bestätigte Basis. Keine Änderungen an NEON-BARS-FFT-Balancing, NEBULA MUSIC oder deren Darstellung.


### NEBULA DJANE – fotorealistisches Bildmotiv integriert (2026-12-03)
- Nutzer hat das finale Bildmotiv unter `app/src/main/res/drawable-nodpi/nebula_djane.png` auf `development` hochgeladen (PNG, ca. 2,12 MB). Motiv: fotorealistische erwachsene DJane mit langen schwarzen Haaren, direktem Blickkontakt, DJ-Pult und blauer NEBULA-Clubkulisse; Titel „NEBULA DJANE“ ist bereits im Bild enthalten.
- Code-Commit `c7a9d57e3914046251aaf2134f658b379ead9635` – „Use photorealistic artwork for NEBULA DJANE skin“.
- `NebulaDjaneSkin` verwendet nun `R.drawable.nebula_djane` als bildfüllendes Artwork statt der zuvor gezeichneten Canvas-Figur. Der doppelte Compose-Titel wurde entfernt, da der Schriftzug im Asset enthalten ist.
- Echte Live-FFT bleibt angebunden: Bass steuert eine sehr dezente Bildskalierung und unteren Lichtsaum, Mitten eine subtile blaue Lichtlage, Höhen einen weichen Lichtimpuls; im Querformat kommen dezente FFT-Meter am unteren Rand hinzu. Der Sendername bleibt als kleine dunkle Beschriftung am unteren Rand.
- NEON BARS und NEBULA MUSIC wurden nicht geändert.
- **Abgrenzung:** Das Bild ist jetzt in der DJANE-Skin eingebunden, aber Gesicht, Haare und Hände sind noch nicht unabhängig animiert. Die FFT-Overlays sind live-reaktiv; echte Charakter-/Handbewegungen bleiben ein eigener Animationsschritt.
- Nach dem Commit GitHub Actions prüfen. Nach erfolgreichem Build am Gerät insbesondere Bildausschnitt im Querformat, Skinwechsel und FFT-Lichtreaktion testen.


### NEBULA DJANE – Bildformatsteuerung und erste Idle-Animation (2026-12-03)
- Nutzerfeedback zum ersten Gerätestand: Motiv wird korrekt angezeigt, aber Vollbild-Crop schneidet Teile des Motivs ab; 16:9 / 4:3 / Original-Auto / Fit / Fill hatten auf DJANE keinen sichtbaren Einfluss.
- DJANE-Renderer nutzt jetzt die übergebenen `frameRatio`- und `resizeMode`-Werte. Der Artwork-Frame wird innerhalb des Viewports mit gewähltem Seitenverhältnis zentriert; FIT zeigt das vollständige Bild mit Letterboxing, FILL füllt den Frame, ZOOM croppt bewusst.
- Erster Bewegungsbaustein hinzugefügt: langsame, subtile Idle-Atmung und minimale seitliche Neigung/Vertikalbewegung der gesamten Artwork-Ebene (kein separater Gesicht-/Haar-/Hand-Rig). Die FFT-Reaktion bleibt zusätzlich aktiv.
- Commit `393c890a550a1974dc55301140665becf5359cfb` – „Add subtle idle breathing and sway animation to DJane“.
- Zu prüfen: Compile/CI, sichtbare Seitenverhältnisänderung bei 4:3/16:9, FIT/FILL/ZOOM und Vollbild; Motion darf nicht störend wirken oder Gesicht/Hände abschneiden.
- Ehrliche Grenze: Die Figur bewegt sich als Ganzes sehr leicht; Blinzeln, Blickrichtung, Kopf-/Haar- und Handanimation erfordern ein separates animiertes Asset bzw. Video-/3D-Charakterpipeline.


### NEBULA Live TV – manuelle Aktualisierung und dauerhafter lokaler Bestand (2026-12-03)
- Nutzer wünscht ausdrücklich keine automatische Aktualisierung beim Öffnen der NEBULA-Live-TV-Kategorie und keine wiederkehrenden Abrufe bei App-Neustarts.
- Implementiert auf `development`:
  - Gespeicherte Live-TV-Senderliste wird beim App-Start aus SharedPreferences (`live_tv_cache`) geladen und sofort angezeigt.
  - Provider werden ausschließlich nach manuellem Druck auf „Senderliste aktualisieren“ abgefragt.
  - UI zeigt den letzten Aktualisierungszeitpunkt und „Automatische Updates: Aus“.
  - Erfolgreiches Update ersetzt den lokalen Cache und aktualisiert den Zeitstempel.
  - Fehlgeschlagenes Update lässt den vorhandenen Senderbestand unverändert; Fehler wird angezeigt.
  - Die normale Kategorie-/Tab-Auswahl löst keinen Netzwerkabruf mehr aus.
- Provider-Requests reduzieren sich damit auf explizite manuelle Aktualisierungen durch den Nutzer.
- Code-Commits:
  - `ad39da80ddece4dacacb9cd7eca0ec829715c1d8` – „Make NEBULA Live TV playlist updates manual and persistent“
  - `80421626a0fdc341c09d3dd88170a1485ea0694f` – „Keep saved Live TV list when manual refresh fails“
- Nach Build prüfen: App-Neustart ohne Netzwerkabruf, gespeicherte Sender erscheinen sofort; Button lädt beide Quellen; bei Fehler bleibt der alte Bestand samt Zeitstempel bestehen.


### NEBULA Live TV – Senderbereich ein-/ausklappbar (2026-12-03)
- Auf Wunsch des Nutzers wurde rechts neben den Playlist-Chips (Mix / NEBULA Live TV) ein kompakter Pfeil zum Ein- und Ausklappen ergänzt.
- Im eingeklappten Zustand wird der komplette darunterliegende TV-Senderbereich ausgeblendet: Überschrift/Anzahl, manuelles Update samt Zeitstempel, Suchfeld, Sprachkategorien, Statusmeldungen und Senderliste. Dadurch steht mehr vertikaler Platz für die übrige Oberfläche zur Verfügung.
- Beim Aufklappen bleiben Suchtext, Kategorieauswahl und geladene Liste im Compose-State erhalten.
- Umsetzung in `MainActivity.kt`, Commit `fd415c34885e42e64a5fa67bc4f6d0efe8fc5915` – „Add collapsible NEBULA Live TV channel panel“.
- Default ist aufgeklappt. Prüfen: schmaler Bildschirm, viele Playlist-Chips, Pfeil bleibt erreichbar; Ein-/Ausklappen darf weder Suchtext noch Kategorieauswahl zurücksetzen.


## Nutzerbestätigung: NEBULA Live TV – manuelles Update stabil (2026-12-04)
- Der Nutzer hat die manuelle Aktualisierung und den persistenten lokalen Senderbestand auf seinem Gerät getestet und ausdrücklich bestätigt: „Funktioniert alles wunderbar“.
- Damit sind Laden des gespeicherten Bestands, manuelles Aktualisieren per Button und das Beibehalten der vorhandenen Liste bei fehlgeschlagenem Update praktisch bestätigt.
- Dieses Verhalten gilt als stabiler, vom Nutzer getesteter Funktionsstand. Keine automatische Aktualisierung beim App-Start oder beim Öffnen der Kategorie ergänzen, solange der Nutzer das nicht ausdrücklich neu entscheidet.

## NEBULA DJANE – verbleibende Animationsarbeiten für die Fortsetzung (Stand 2026-12-04)
- Der Nutzer hat entschieden, die Animationsentwicklung heute Abend in Ruhe fortzusetzen. Bis dahin bleibt der aktuelle Stand erhalten; keine ungefragten Änderungen an der Skin vornehmen.
- Aktueller Ausgangspunkt: fotorealistisches Artwork `app/src/main/res/drawable-nodpi/nebula_djane.png`, Seitenverhältnis-/Resize-Steuerung und eine dezente Idle-Animation (leichte Gesamtbewegung/Atmung) sind integriert. Die FFT-gesteuerten Lichtakzente bleiben aktiv.
- **Noch offen / nächste Ausbaustufen:**
  1. Gesicht lebendiger machen: natürliches Blinzeln und subtile Blickrichtungswechsel.
  2. Kopf- und Oberkörperbewegung voneinander lösen; natürliche, kleine Bewegungen statt der bisherigen Bewegung der gesamten Bildebene.
  3. Lange, offene schwarze Haare mit leichter, glaubwürdiger Bewegung animieren.
  4. Hände und DJ-Bedienung animieren: Fader, Drehregler und Jogwheels sollen passend und plausibel bewegt werden.
  5. Mixer-LEDs, Deck-Akzente und Clubbeleuchtung weiter an dieselben echten Live-FFT-Daten koppeln (Bass/Mitten/Höhen differenziert); keine Zufallsanimation und keine bloß dekorative, nicht musikabhängige Bewegung.
  6. Prüfen, welche Technik für unabhängige Charakterbewegungen auf Android geeignet ist (z. B. animiertes/rigged Charakter-Asset oder Echtzeit-3D bzw. geeignete kombinierte Animationspipeline). Vor einer aufwendigen Umsetzung Qualität, Synchronität, GPU-/CPU-/Akkuverbrauch und Wärmeentwicklung auf dem Zielgerät bewerten.
  7. Seitenverhältnisse und Modi 16:9, 4:3, Original/Auto sowie Fit/Fill/Zoom erneut prüfen; Bildausschnitt darf Gesicht, Hände oder Mischpult nicht ungewollt abschneiden.
  8. Alle drei Skins auf Regression prüfen: NEON BARS, NEBULA MUSIC und NEBULA DJANE. NEON BARS / NEBULA MUSIC sowie deren FFT-Balance und Skin-Umschalter nicht unnötig verändern.
- Unveränderte Charaktervorgaben: erwachsene fotorealistische DJane, lange offene schwarze Haare, keinerlei Kopfhörer, glamouröser und selbstbewusster hochwertiger Club-Look, figurbetont und etwas freizügiger mit sichtbarer Schulter-/Dekolletépartie, aber geschmackvoll und nicht explizit.
- Die DJane bleibt eine zusätzliche Skin im **Live-TV-Audio-Visualizer**. Querformat nutzt die immersive Vollbildansicht; Hochformat kehrt zur normalen Playeransicht zurück. Keine Uhr, kein Radiowecker, kein Sleep-Timer und kein Alarm in diesem Live-TV-Player.
- Späteres separates Gegenstück für die Damenwelt: ein schöner, eleganter männlicher DJ. Nicht Teil des jetzigen DJane-Arbeitspakets.

## Separates NEBULA Internetradio – bestätigter Einstieg und Abgrenzung (2026-12-04)
- Der Nutzer hat nach dem Pausieren der DJane-Animation den nächsten Arbeitsbereich festgelegt: **das eigenständige Internetradio**.
- Menüposition verbindlich: **nach „TV-Zeitung“ und vor „Video-Player“**.
- Das Internetradio erhält ein eigenes Untermenü. Timer und Wecker werden darin als getrennte Bereiche/Funktionen behandelt.
- Bestätigte Kernanforderungen:
  - Hintergrundwiedergabe.
  - Sleep-Timer: Wiedergabe nach einer gewählten Zeit beenden, z. B. nach 15 Minuten.
  - Radiowecker.
  - Radio-Clock/Uhr-Ansicht und Display-Dimmen gehören ausschließlich zum separaten Internetradio.
- Bereits besprochene Funktionsideen, die bei der Planung berücksichtigt werden sollen (Status noch nicht als vollständig implementiert oder abschließend spezifiziert behandeln):
  - Senderwiedergabe über geeignete Internetstream-URLs und M3U/M3U8.
  - Falls verfügbar mehrere Audioqualitäten/Streamvarianten.
  - Favoriten und „zuletzt gehört“.
  - Senderlogos und Metadaten.
  - Wecker mit Uhrzeit, Sender und Wochentagen; sanfter Lautstärkeanstieg und Schlummerfunktion.
  - Sleep-Timer mit auswählbarer Abschaltzeit.
- **Strikte Trennung zu NEBULA Live TV:** Radio-Senderverwaltung und Radiofunktionen nicht mit der NEBULA-Live-TV-Senderliste vermischen. Der manuelle Live-TV-Update-Button und der persistente TV-Cache bleiben unverändert.
- **Strikte Trennung zum Live-TV-Audio-Visualizer:** Radio-Clock, Dimmen, Radiowecker und Sleep-Timer werden nicht in den Live-TV-Player eingebaut. Dort bleiben ausschließlich die auswählbaren Audio-Visualizer-Skins.
- Nächster sinnvoller Arbeitsschritt für Radio: vorhandene Menü-/Navigationsstruktur und Player-/Audio-Wiedergabe-Architektur prüfen, anschließend ein eigenständiges Radio-Untermenü und die Daten-/Wiedergabegrundlage planen. Bestehende TV-Playlist- und Player-Funktionen nicht regressieren.


## NEBULA Internetradio – Referenz-App „Radiowecker +“ und konkretisierte Radio-Bibliothek (2026-12-04)
- Der Nutzer verwendet aktuell die Android-App „Radiowecker + (Internetradio)“ als Funktionsreferenz. Die hochgeladenen Screenshots dienen als Inspiration für Funktionsumfang und Bedienabläufe, **nicht** als Vorgabe, das alte Design 1:1 zu kopieren.
- Grundrichtung ausdrücklich umgedreht: NEBULA wird zuerst ein vollwertiges Internetradio; Wecker und Timer sind ergänzende, sauber integrierte Radiofunktionen – nicht eine Wecker-App, an die nachträglich Radio angehängt wird.
- Aus den Screenshots abgeleitete Radio-Bibliothek:
  - Durchsuchbare Senderdatenbank mit großem Katalog; die Referenz zeigt rund 47.074 gefundene Sender. Das ist eine Größenordnung/Referenz, keine zugesicherte NEBULA-Senderzahl.
  - Freitextsuche und Filter; mehrere Suchwörter können durch Leerzeichen getrennt werden.
  - Senderzeilen mit Name, verfügbarer Bitrate, Frequenz/Genre bzw. zusätzlichen Senderinformationen, Play-Schaltfläche und Favoriten-Herz.
  - Sender abspielen und mit einem Tipp zu Favoriten hinzufügen/entfernen.
  - Eigene Sender hinzufügen: frei vergebener Sendername plus direkte Stream-URL.
  - Zusätzlich Playlist-/Senderimport berücksichtigen (M3U/M3U8; die Referenz erwähnt auch PLS/ASX, deren Unterstützung separat technisch zu prüfen ist).
  - Senderkatalog und eigene Sender/Favoriten sollen lokal gespeichert und nach App-Neustart verfügbar sein; Datenbank-Aktualisierung soll bewusst und ressourcenschonend erfolgen, nicht bei jedem Öffnen unnötig neu laden.
- Aus den Wecker-Screenshots abgeleitete Anforderungen:
  - Eigenständiger Bereich „Radiowecker“ mit mehreren Weckern (Plus-Schaltfläche zum Anlegen).
  - Pro Wecker mindestens Uhrzeit, aktiv/inaktiv, gewünschter Radiosender bzw. Favorit und Wiederholungstage.
  - Wecklautstärke separat konfigurierbar; sanfter Lautstärkeanstieg und Schlummerfunktion als gewünschte Ausbaustufen.
  - Anruf-/Audio-Fokus-Verhalten berücksichtigen: bei Unterbrechungen Radio/Wecker angemessen pausieren oder stummschalten und danach den Zustand sinnvoll wiederherstellen.
  - Android-Alarm-/Benachrichtigungs-/Exaktalarm-Berechtigungen und Gerätehersteller-Energiesparregeln frühzeitig technisch prüfen. Eine App kann erforderliche Laufzeit-/Spezialberechtigungen nicht selbst stillschweigend vom Betriebssystem genehmigen; Nutzerfreigaben müssen über die vorgesehenen Android-Dialoge/Einstellungen erfolgen.
  - Zuverlässigkeit ist wichtiger als ein hübscher Weckerbildschirm: Fehlerfälle bei Netzwerk, Stream-Ausfall, Neustart des Geräts, DND/Anruf, Bluetooth und Energiesparmodus testen. Für Weckzeit einen sinnvollen Fallback/Fehlerhinweis vorsehen, wenn der gewählte Stream nicht erreichbar ist.
- Sleep-Timer als eigener Bereich/Funktion im Radio: frei wählbare Dauer (z. B. 15 Minuten), Countdown/Restzeit sichtbar, danach Wiedergabe zuverlässig stoppen; optional sanftes Ausblenden der Lautstärke.
- Radio-Uhr/Clock-Ansicht und Display-Dimmen sind Radio-exklusive Ansichten/Funktionen. Display darf auf Wunsch stark gedimmt werden, ohne den Hintergrund-Wiedergabedienst zu beenden.
- Die Screenshots zeigen die visuelle Referenz mit dunklem blauem Sternenhintergrund, transparenten blauen Panels, klarer heller Schrift und großen Play-/Herz-Symbolen. Für NEBULA an das etablierte Schwarz/Neonblau `#087BFF` und die vorhandene Space-Optik anpassen; Lesbarkeit und große Touch-Flächen priorisieren.
- Konzeptionell getrennte Bereiche im Radio-Untermenü:
  1. **Radio / Sender entdecken** – Suche, Filter, Senderkatalog, Wiedergabe.
  2. **Favoriten** – persönliche Senderliste.
  3. **Eigene Sender / Import** – Name + Stream-URL, M3U/M3U8-Import; weitere Playlist-Formate erst nach Prüfung.
  4. **Radiowecker** – mehrere Wecker, Senderzuordnung, Tage, Lautstärke, Schlummern.
  5. **Sleep-Timer** – Dauer, Restzeit, optional Fade-out.
  6. **Radio-Uhr** – große Uhr, Dimmen, Rückkehr zur Wiedergabe.
- Offene technische Entscheidungen vor größerer Umsetzung: Quelle/Provider für den Senderkatalog und deren API-/Nutzungsbedingungen, Datenbank-Synchronisierung und Offline-Cache, Metadaten-/Logoqualität, robuste Streamvalidierung sowie Alarmarchitektur unter aktuellen Android-Versionen.
- Umsetzung weiterhin nur auf Branch `development`; Radio bleibt vollständig getrennt von NEBULA Live TV, dessen manuelle Senderlistenaktualisierung und Cache nicht verändert werden dürfen.


## Recherche abgeschlossen: Senderdatenbank von „Radiowecker +“ identifiziert (2026-12-04)
- Der Entwickler Benjamin Laws nennt in seiner offiziellen Datenschutzerklärung ausdrücklich `radio-browser.info` als Dienst, den „Radiowecker +“ zur Suche nach Radiosendern und zum Abruf von Senderinformationen nutzt.
- Offizielle Quelle: https://android-co.de/legal/app-data-privacy-info.htm (deutscher Abschnitt; nennt Radiowecker + ausdrücklich).
- Damit ist die Datenbank-/Verzeichnisquelle mit hoher Sicherheit identifiziert: **Radio-Browser.info** (Community-gepflegtes Internetradio-Verzeichnis mit öffentlicher API).
- Offizielle API-Dokumentation: https://docs.radio-browser.info/
  - Suche u. a. nach Name, Land, Sprache, Tags/Genre und Codec.
  - Liefert Sender-UUID, Name, Stream-URL und aufgelöste Stream-URL, Homepage, Favicon/Logo, Tags, Land, Sprache, Codec, Bitrate, HLS-Kennzeichnung und Status-/Prüfzeitpunkte.
  - Unterstützt JSON/XML/CSV sowie M3U/PLS/XSPF-Ausgaben.
  - Dokumentiert paginierte Abfragen über `offset` und `limit`, sodass der Katalog nicht komplett auf einmal geladen werden muss.
  - API-Dokumentation empfiehlt, dynamisch verfügbare Server über `all.api.radio-browser.info` zu ermitteln statt einen einzelnen API-Host fest einzubauen; außerdem einen aussagekräftigen User-Agent zu senden.
  - Für Senderauswahl soll der dokumentierte Station-Click-Counter genutzt werden, damit die Community-Statistik aktualisiert wird.
- Der Google-Play-Eintrag nennt aktuell „40.000+ Radio-Sender aus aller Welt“; der vom Nutzer gezeigte App-Screenshot zeigte 47.074 Treffer. Das sind zeit-/filterabhängige angezeigte Zahlen, keine feste Datenbankgröße.
- Datenschutz-Hinweis des Entwicklers: Radio-Browser erhält bei der Suche IP-Adresse und anfragebezogene technische Daten; Sender-Klick-Anfragen werden zur Senderstatistik gesendet. Die eigentlichen Streams kommen von den jeweiligen Drittanbietern.
- Architekturentscheidung für NEBULA: Radio-Browser.info als primäre Senderverzeichnisquelle evaluieren und als Grundlage für Suche/Filter/Metadaten verwenden. Favoriten, eigene Sender, zuletzt gehört, Wecker-Zuordnungen und Cache bleiben lokal in NEBULA. Streamwiedergabe erfolgt direkt über die vom Verzeichnis gelieferten Stream-URLs; Verfügbarkeit muss zur Laufzeit geprüft werden.
- Vor Integration noch Lizenz-/Nutzungsbedingungen, API-Betrieb ohne Verfügbarkeitsgarantie, Rate-Limits/faire Nutzung, User-Agent und Datenschutztext prüfen. Keine 47k-Sender als statische App-Ressource einbetten; Suche serverseitig paginieren und lokale Metadaten sparsam cachen.


## NEBULA Radio – eigener Eintrag in der unteren Navigation (2026-12-04)
- Nutzer wünscht einen dedizierten Radio-Knopf in der unteren Hauptnavigation der TV-Startoberfläche.
- Eingefügt als sechster Navigationseintrag direkt nach „Aktuell“ (TV-Zeitung) und vor „Browser“; damit liegt er ebenfalls vor dem späteren „Player“-Eintrag.
- Alle sechs Navigationseinträge nutzen kompaktere Icons/Beschriftungen, damit sie auf schmalen Android-Displays nebeneinander Platz finden.
- Radio-Einstieg zeigt zunächst einen klaren NEBULA-RADIO-Platzhalter mit Hinweis auf Senderbibliothek, Favoriten, Radiowecker und Sleep-Timer. Das ist nur das Navigationsgerüst; Radio-Datenbank und echte Funktionen werden separat aufgebaut.
- Commit f79b1adbce1c13c1fec583ba15f9c7bfe8d3eb44 – Add Radio destination to compact bottom navigation.
- CI zum Zeitpunkt der Dokumentation: Workflow #256, Run 47275752174, pending. Nach Abschluss prüfen und anschließend auf dem Gerät die Lesbarkeit/Touch-Flächen der sechs Navigationspunkte testen.


## NEBULA Radio – erweiterte Suche, eigene Stream-Links und Probe-Hören (2026-12-04)
- Nutzer bestätigt das dreiteilige Radio-Layout (schlanker Mini-Player oben, Online-Suche darunter, Favoritenliste unterhalb der Suche) und ergänzt folgende Anforderungen:
  - Die Sendersuche soll erweiterbar sein: neben Radio-Browser-Suche auch eine Möglichkeit „Eigene Stream-URL hinzufügen“ / „Eigene Quelle“.
  - Nutzer kann einen eigenen Stream-Link einfügen und optional einen Sendernamen vergeben.
  - Vor dem Speichern gibt es ausdrücklich eine **Probe-Hören**-Funktion: Stream testweise im Radio-Player starten, damit der Nutzer prüfen kann, ob tatsächlich Ton kommt.
  - Erst nach erfolgreichem Probehören bzw. eigener Bestätigung, dass der Stream hörbar funktioniert, wird das Herz/Favoriten-Speichern angeboten bzw. aktiviert. Ein technischer Media3-Status wie STATE_READY allein beweist nicht, dass der Nutzer Ton hört; deshalb UI-Bestätigung/Herz bewusst durch Nutzer.
  - Nach Herz-Tap wird der eigene Sender dauerhaft in der lokalen Favoritenliste gespeichert und erscheint unterhalb des Suchbereichs, genau wie ein Favorit aus den Radio-Browser-Suchergebnissen.
  - Für Radio-Browser-Treffer gilt derselbe Ablauf: Play/Probe-Hören direkt in Ergebnisansicht; wenn der Sender funktioniert und der Nutzer Ton hört, Herz antippen und zur Favoritenliste hinzufügen.
- Suchergebnisse bleiben in einem separaten Dialog/Fenster (oder bei kleinen Displays Vollbild); Mini-Player bleibt oben sichtbar. Die Suche selbst und die Favoritenliste bleiben auf der Radio-Hauptseite.
- Empfohlene UX-Details:
  - Bereich „Sender suchen“ mit Quelle Radio-Browser und Aktion „Eigene Stream-URL“.
  - Formular für Sendername + URL, Aktion „Probehören“.
  - Während Probe-Hören Lade-/Verbindungsstatus und verständliche Fehlermeldung bei ungültiger/unerreichbarer URL.
  - Nach bestätigtem Hörtest Herz-Aktion „Zu Favoriten“; keine automatische Speicherung bloß aufgrund eines technischen Verbindungsstatus.
  - Bei Favoriten Metadaten/Quelle mit ablegen (Radio-Browser UUID bzw. eigene URL), Favoriten bleiben lokal persistent.
- Dies ist eine verbindliche Radio-UX-Anforderung; keine Änderung an NEBULA Live TV oder dessen getrennten Quellen-/Cache-Funktionen.


## NEBULA Radio – erster funktionaler Implementierungsschritt (2026-12-04)
- Radio-Navigationsziel ist jetzt mit neuer Compose-Oberfläche `NebulaRadioScreen` verbunden; Platzhalter entfernt.
- Neue Datei: `app/src/main/java/de/firetvstick2k2/nebulastream/RadioScreen.kt`.
- Enthält:
  - kompakten Mini-Player mit Senderanzeige, Play/Pause und Stop;
  - Online-Sendersuche gegen Radio-Browser API (aktuell Namenssuche, max. 60 Treffer, broken streams ausgeblendet, nach Clickcount sortiert);
  - separate Vollbild-Ergebnisansicht mit Sendername, Land, Sprache, Tags, Bitrate, Play-/Probe-Hören und Herz;
  - Favoritenliste unter der Suche;
  - dauerhafte Favoritenspeicherung in SharedPreferences (`nebula_radio/favorites`);
  - „Eigener Stream“-Dialog mit Sendername und HTTP(S)-URL, Probe-Hören und Speichern per Herz erst nachdem Media3 `STATE_READY` meldet. Der Nutzer bestätigt durch bewusstes Herz-Tippen, dass er den Stream tatsächlich gehört hat.
  - Ergebnis-Favoriten-Herz bleibt bis zu erfolgreichem Probe-Start deaktiviert.
- Geänderte Dateien:
  - `RadioScreen.kt` neu.
  - `MainActivity.kt`: Radio-Navigation öffnet jetzt `NebulaRadioScreen()`.
- Commits:
  - `fe6f28ca683921cf170c1686a12df3441c0d3213` – initial radio screen.
  - `1ca4caf0eb22054c391bf304aafa1f132abff279` – gate favorites behind successful audition.
  - `083e8b5ad55358b289a36b67eb5d54722376f1e8` – connect screen to navigation.
- Wichtige Abgrenzung/offene nächste Schritte:
  - Dieser erste Schritt ist ein eingebetteter Player, kein Foreground-Service; Wiedergabe beim Verlassen des Radio-Bereichs bzw. im Hintergrund ist noch nicht umgesetzt.
  - Radio-Browser-Suche ist vorerst Namenssuche; separate Land-/Sprach-/Genre-Filter und Pagination folgen.
  - Eigene Streams werden als Favorit gespeichert; Import von M3U/PLS und Bearbeiten/Löschen eigener Favoriten folgt.
  - Noch keine echte Laufzeitprüfung der Hörbarkeit; `STATE_READY` zeigt nur, dass Media3 bereit ist. Bewusstes Herz-Tippen ist die Nutzerbestätigung. Fehlerdialog bei Playback-Fehler vorhanden.
  - Noch nicht auf echtem Gerät getestet; Build #261 Run `47278205633` läuft zum Zeitpunkt dieses Eintrags.
  - Bestehende NEBULA Live TV- und Playlist-Funktionen bleiben unverändert.


### Radio-Link-Kompatibilität: HTTP und HTTPS
- Nutzerwunsch: Eigene Radio-Streams sollen unabhängig davon eingebunden werden können, ob die URL mit `http://` oder `https://` beginnt.
- `app/src/main/res/xml/network_security_config.xml` wurde angepasst: Android Cleartext-HTTP ist jetzt global für die App erlaubt, damit auch legitime HTTP-Radiostreams abgespielt werden können. HTTPS bleibt bevorzugt, wenn ein Anbieter es anbietet.
- Eigene Stream-Eingabe akzeptiert bereits ausschließlich gültige HTTP-/HTTPS-URLs; Radio-Browser-Suchergebnisse übernehmen die vom Anbieter gelieferte URL unverändert.
- Commit: `968f14d2022091fbe800872466bc32316f7069d7` – `Allow HTTP and HTTPS internet radio streams`.
- Hinweis: HTTP ist unverschlüsselt. Außerdem hängt die tatsächliche Abspielbarkeit weiterhin vom Streamformat/Codec und der Serverkonfiguration ab; HTTP/HTTPS allein garantiert nicht, dass jeder beliebige Stream läuft. Build und Gerätetest dieses Updates stehen noch aus.


## NEBULA Radio – Bitrate im Mini-Player (2026-12-04)
- Nutzer hat auf dem Gerät den Radio-Bildschirm mit laufendem Sender und gespeicherten Favoriten gezeigt; Grundlayout und Wiedergabe sind sichtbar.
- Der Mini-Player zeigt jetzt zusätzlich die vom Radio-Browser gelieferte Bitrate des aktuell ausgewählten Senders, aber ausschließlich wenn `bitrate > 0`.
- Format: `128 kbit/s` (mit tatsächlichem gelieferten Wert). Wenn keine Bitrate vorhanden ist – insbesondere bei eigenen Streams – wird die Zeile vollständig ausgeblendet. Keine Platzhalter und keine Live-Bandbreitenmessung.
- Umsetzung in `app/src/main/java/de/firetvstick2k2/nebulastream/RadioScreen.kt`.
- Commit: `efc8cd87ff3ad52e70c8d7c68a59081dae4bab7e` – „Show reported bitrate in radio mini player“.
- Noch zu prüfen: GitHub Actions Build für diesen Commit; anschließend auf dem Gerät mit einem Sender mit Bitrate sowie einem Sender ohne Bitrate testen. Die Senderzeile in der Favoritenliste zeigt die Bitrate weiterhin nur an, wenn ein Wert vorliegt.

### NEBULA Radio – Bitrate im Mini-Player (2026-12-04)
- Nutzer bestätigt die einfache Übernahme des beim Suchtreffer vorhandenen Bitratenwerts (z. B. 192 kbit/s).
- Keine eigene Messung und keine zusätzliche Prüfung durchführen: den bereits gelieferten Wert aus dem Radio-Browser-Sendereintrag in die aktuelle Sender-Metadaten übernehmen und im oberen Mini-Player anzeigen.
- Wenn kein Bitratenwert vorhanden ist, die Bitratenanzeige vollständig weglassen (kein Platzhalter). Das gilt ebenso für eigene Streams ohne Angabe.
- Umsetzung in `RadioScreen.kt`: Mini-Player zeigt `current.bitrate` nur bei `bitrate > 0` als kbit/s an. Suchtreffer und Favoriten verwenden bereits denselben Sender-Metadatenwert.
## NEBULA Radio – Landscape DAB-style display and visualizer skins (2026-12-04)
- Nutzer möchte im Radio-Bereich einen separaten Vollbildmodus im Querformat, der sich wie ein modernes DAB+-Radio anfühlt.
- Einstieg über einen gut sichtbaren Radio-/Equalizer-Button. Nur in diesem bewusst aktivierten Landscape-Modus Display wach halten (FLAG_KEEP_SCREEN_ON bzw. Compose/Window-äquivalente Lösung); beim Verlassen/Zurückwechseln zuverlässig zurücksetzen. Kein künstliches Ping und keine Hintergrund-Wakelock-Schleife: Androids Keep-Screen-On-Mechanismus ist für genau diesen sichtbaren Modus vorgesehen. Normales Hochformat und andere App-Bereiche bleiben unverändert.
- Uhr dauerhaft sichtbar; Sendername, optionale Bitrate (nur vorhandener Radio-Browser-Wert), Senderlogo/Artwork, Wiedergabe- und Stop-Steuerung.
- Neue zusätzliche Skin-Variation „DAB Radio“/„Digital Radio“ mit eigenem Layout: prominentes Senderlogo, Sendername, Untertitel/Genre und Bitrate. Bestehende Visualizer-Skins (NEON BARS, NEBULA MUSIC, DJANE) sollen weiterhin auswählbar bleiben und als alternative Ansichten im Radio-Vollbildmodus nutzbar werden.
- Logo-Auflösung:
  1. Radio-Browser-`favicon` zuerst nutzen; API beschreibt es ausdrücklich als URL zu einem Icon/Bild, das den Stream repräsentiert.
  2. Wenn kein Favicon vorhanden/ladbar ist, später kontrolliert die offizielle `homepage` des Senders als Quelle nutzen (kein beliebiges unsicheres Name-only-Matching).
  3. Fallback auf NEBULA-Platzhalter; perspektivisch Option, bei eigenen Streams ein Logo manuell zuzuweisen.
  4. Logos lokal cachen, damit die Vollbildansicht schnell lädt und bei temporärem Netzfehler nicht leer bleibt.
- Radio-Browser API-Referenz: https://docs.radio-browser.info/ (Station-Felder `homepage`, `favicon`, `bitrate`; favicon wird als repräsentatives Icon/Bild beschrieben).
- Nach dem Vollbild-/Skin-Grundgerüst folgen Radio-Timer und Wecker als eigener Radio-Funktionsbereich. Keine Sleep-/Alarm-Funktionen in den separaten TV-Player einbauen.
- Noch zu implementieren und auf echtem Gerät zu testen; Designidee und Anforderungen sind verbindlich, Umsetzung noch nicht begonnen.

## NEBULA Radio – verbindliches Vollbilddesign, Radio-Einstellungen und Hintergrundwiedergabe (2026-12-04)
- Nutzer hat den generierten NEBULA-Radio-Landscape-Entwurf ausdrücklich als visuelle Zielvorlage bestätigt. Die Umsetzung soll sich möglichst eng daran orientieren:
  - Kopfbereich mit markanter Schrift/Branding „NEBULA RADIO“ und Unterzeile „Internet Radio · LIVE“.
  - Dunkler Weltraum-/Erdhorizont-Hintergrund mit Satellitenschüssel und kräftigen Neonblau-Akzenten (#087BFF).
  - Prominente Senderlogo-Kachel, große Sender-/Sendungsinformationen, Land und Metadaten.
  - Animierter Equalizer, große gut erkennbare Wiedergabesteuerung und klar abgegrenzte untere Funktionsleiste.
  - Untere Leiste mit sechs Bereichen: Radio (Standard), Equalizer (NEON BARS), NEBULA MUSIC (Spectrum), DJANE (Decks), Timer und Wecker. Schrift, Buttons, Abstände und Leuchtakzente des Entwurfs sind Teil der Designreferenz.
  - Nutzer wird das passende Sender-/Projektlogo noch hochladen; Logo-Integration soll danach erfolgen. Senderlogos sollen dynamisch je Sender wechseln, NEBULA-Rahmen/Branding bleibt konsistent.
- Timer und Wecker sollen sowohl direkt im Radio-Vollbild als auch zentral über „Einstellungen > Radio“ erreichbar und verwaltbar sein.
- Zentrale Radio-Einstellungen sollen mehrere Wecker erlauben: Uhrzeit, Wiederholungstage, Favoritensender-Auswahl, Wecklautstärke, speichern/bearbeiten/aktivieren/deaktivieren/löschen. Beispielablauf: Wecker für morgen 06:00 Uhr mit einem ausgewählten Radio-Favoriten anlegen und speichern; Android-Alarmplanung startet zur eingestellten Zeit die Radio-Wiedergabe auch dann, wenn NEBULA nicht im Vordergrund ist. Sleep-Timer ebenfalls zentral konfigurierbar.
- Wecker-/Timer-Funktionen bleiben ausschließlich Radio-Funktionen; keine Vermischung mit Live-TV-Player oder Video-Player.
- **App-weite Hintergrundwiedergabe ist eine verbindliche Architektur-/Qualitätsanforderung:** Wenn der Nutzer NEBULA minimiert bzw. zu WhatsApp oder einer anderen App wechselt, soll laufende Wiedergabe bis zu einem ausdrücklichen Stop durch den Nutzer weiterlaufen. Gilt für Video/Filme, Audio/MP3, Internetradio, Live-TV/Streams und – soweit technisch unterstützt – Audio-/Videowiedergabe im Browser. Beim Zurückkehren soll der Wiedergabestatus erhalten bleiben.
- Dafür ist die Wiedergabearchitektur aller Module zu prüfen. Media3-Wiedergabe, Lifecycle-Verhalten, Audio-Fokus, Foreground-Service/MediaSession, Benachrichtigung und Android-Hintergrundlimits sind pro Modul zu untersuchen. Nicht einfach pauschal einen einzigen Service erzwingen: Radio, TV/Video, lokale Medien und Browser haben unterschiedliche Anforderungen; gemeinsame Infrastruktur nur, wenn technisch sauber.
- Gewünschtes Verhalten: App in den Hintergrund wechseln/minimieren darf nicht wie Stop oder Verlassen des Players wirken. Nur explizites Stop, Ende des Mediums, ein tatsächlicher Wiedergabefehler oder eine vom Nutzer gewählte Abschaltaktion beendet die Wiedergabe. Unterbrechungen durch Anrufe/Audio-Fokus und Bluetooth sollen sinnvoll behandelt werden.
- Testmatrix für späteren app-weiten Durchgang: je Wiedergabemodul starten, Home/Task-Wechsel zu WhatsApp und zurück, Bildschirm sperren, Display aus, Benachrichtigung öffnen, Audio-Fokus/Anruf-Unterbrechung, Bluetooth-Ausgabe, längere Hintergrunddauer, App-Prozess-/Geräte-Neustart (bei Alarm zusätzlich), Stop und Rückkehrstatus. Auf echten Geräten testen; CI-grün allein belegt Hintergrundverhalten nicht.
- Nächster Architekturabschnitt nach dem Radio-Vollbild-Grundgerüst: vollständige Bestandsaufnahme aller Wiedergabe-Einstiegspunkte und Lebenszyklen; danach gezielte Umstellung auf zuverlässige Hintergrundwiedergabe und Regressionstests. Bestehende Live-TV-Cache-/manuelle Update-Logik unverändert lassen.


## NEBULA – zentrale Einstellungen mit App-Unterkategorien und schlanke Radio-Hauptseite (2026-12-04)
- Nutzerentscheidung zur Informationsarchitektur: Die globalen **Einstellungen** sollen künftig alle internen NEBULA-Apps/Module als eigene Einträge bzw. Unterkategorien auflisten. Beim Öffnen eines Moduls erscheinen dort ausschließlich dessen spezifische Einstellungen.
- Geplante Struktur als Orientierung:
  - Einstellungen
    - Radio
    - Live TV / Streams
    - Video-Player
    - Audio / Musik / MP3
    - Browser
    - Mediathek / lokale Medien
    - weitere interne Module nach tatsächlichem Funktionsumfang
  - Die Liste wird mit dem Ausbau der App ergänzt. Keine leeren oder irreführenden Funktionsversprechen; noch nicht vorhandene Moduleinstellungen als geplant kennzeichnen oder erst bei Umsetzung anzeigen.
- Ziel: Hauptoberflächen der einzelnen Module schlank und übersichtlich halten; detaillierte Konfigurationen gehören in den zentralen Einstellungen-Unterbereich des jeweiligen Moduls.
- **Radio-Hauptseite bleibt in ihrem aktuellen übersichtlichen Zustand:** Mini-Player, Sendersuche und Favoritenliste. Keine zusätzlichen Wecker-/Timer-Formulare oder umfangreichen Konfigurationsblöcke zwischen Suche und Favoriten quetschen.
- Im Radio-Vollbild dürfen die bereits bestätigten direkten Schnellzugriffe **Timer** und **Wecker** als eigene untere Funktionsbereiche/Schaltflächen bestehen bleiben. Diese dienen als schnelle Aktionen/Ansichten, nicht als Ersatz für die vollständige Verwaltung.
- Die vollständige Konfiguration mehrerer Wecker und Timer erfolgt zentral unter **Einstellungen > Radio**: Uhrzeit, Wiederholungstage, Favoritensender, Wecklautstärke, speichern/bearbeiten/aktivieren/deaktivieren/löschen sowie Sleep-Timer-Optionen.
- Die app-weite Hintergrundwiedergabe bleibt ausdrücklich zurückgestellt und wird erst in einem späteren eigenen Arbeitsabschnitt angegangen. Bis dahin keine ungefragten Änderungen an den Wiedergabe-Lifecycle-/Service-Architekturen vornehmen.
- Diese Entscheidung ergänzt die bestehende Anforderung zur Hintergrundwiedergabe, ändert aber nicht deren spätere Zielsetzung. Radio bleibt weiterhin getrennt von Live-TV- und Video-Player-Funktionen.


## NEBULA Radio – DAB-SPACE-Cockpit: aktueller Implementierungsstand und Handoff-Regel (2026-12-04)
- Der Radio-Vollbildmodus wurde als eigenes Landscape-Cockpit begonnen. Einstieg über den Vollbild-Button im Radio-Mini-Player; beim Öffnen wird Querformat angefordert. Der bestehende Media3-Player bleibt derselbe Player, damit der Stream beim Öffnen nicht neu gestartet werden muss.
- Radio-exklusive Cockpit-Seiten: DAB SPACE (Standard), NEON BARS, NEBULA MUSIC, DJANE, Timer und Wecker. DAB SPACE bleibt ausschließlich im Radio-Cockpit und darf nicht in den allgemeinen/shared Visualizer-Skin-Selector anderer Player aufgenommen werden. Der gemeinsame RadioVisualizerSkin-Enum und dessen Selector bleiben auf NEON BARS, NEBULA MUSIC und DJANE begrenzt.
- Hintergrundasset: app/src/main/res/drawable-nodpi/nebula_radio_landscape_background.png; es dient als statischer Hintergrund. Uhr/Datum, Senderlogo, Sendername, Metadaten, Bedienelemente und Navigation werden als dynamische Compose-Elemente darübergelegt.
- Cockpit-Auswahl wird in SharedPreferences nebula_radio unter cockpit_page gespeichert. Uhr/Datum aktualisieren sich sekündlich. Keep-Screen-On ist auf den sichtbaren Cockpit-Modus begrenzt.
- Der RadioStation-Datensatz enthält favicon; dieses wird bereits an NebulaRadioLandscapeCockpit übergeben, aber im Logo-Feld noch nicht tatsächlich gerendert. Aktuell steht dort noch ein Platzhalter. Logo-Anzeige und lokales Caching sind offen.
- Die drei bestehenden Visualizer-Ansichten sind eingebunden, erhalten im Cockpit aktuell jedoch nur ein statisches FloatArray(24) mit Nullen. Echte Audio-Reaktivität/NEBULA Pulse ist noch offen.
- Timer-/Wecker-Seiten sind derzeit nur Hinweis-/Platzhalteransichten. Die vollständige Konfiguration gehört zentral nach Einstellungen > Radio; Implementierung und Alarm-/Timer-Planung sind offen.
- Sechs untere Cockpit-Bereiche sind vorhanden und schalten die Radio-Cockpit-Seiten um. Die vollständige Funktionalität und Geräteprüfung aller Bereiche steht noch aus.
- Relevante Commits auf development: f0436fff6819009a79d059a396e257759263ade2 (Radio-only Cockpit-Grundgerüst), db82b3b3ad77088161fcce03d246b3aade7beee0 (Fullscreen-Button), 1d4a2f19b96a5ca0ce608dce57c9486c70ee8ff9 (doppelten Fullscreen-Button entfernt), dce7fe5b68d077923da891797a6ed2c71513053b (Build-Fehler durch versehentliches @Composable vor Enum korrigiert).
- GitHub Actions Run #281 war wegen des ungültigen @Composable-Annotationsziels fehlgeschlagen. Für den Fix-Commit dce7fe5b68d077923da891797a6ed2c71513053b läuft Workflow #282 (Run-ID 47299905177) zum Zeitpunkt dieses Handoff-Eintrags noch; Ergebnis muss vor weiterer Gerätefreigabe geprüft werden: https://github.com/firetvstick2k2-afk/NEBULA/actions/runs/47299905177
- Nächste Schritte in Reihenfolge: (1) Run #282 abschließend prüfen und ggf. Fehler aus Logs beheben, (2) Favicon/Logo im DAB-SPACE-Feld tatsächlich rendern, (3) echte Audio-Datenquelle für Visualizer/NEBULA Pulse integrieren, (4) Timer und Wecker unter Einstellungen > Radio implementieren und Cockpit-Schnellzugriffe verbinden, (5) Navigation/Streamfortsetzung/Querformat auf echtem Gerät testen, (6) alle Regressionen prüfen.

## Verbindliche Handoff-Pflege und Ideen-Protokoll (Nutzerentscheidung 2026-12-04)
- Das bestehende zentrale Projekthandoff ist handoffs/NEBULA_STREAM_HANDOFF_2026-12-02.md auf Branch development (nicht DEVELOPMENT_HANDOFF.md im Repository-Root).
- Jede tatsächliche Codeänderung wird zeitnah im Handoff dokumentiert, einschließlich betroffener Dateien, Verhalten, Commit-SHA und zugehörigem GitHub-Actions-Workflow/Status.
- Jede neue Nutzeridee oder Anforderung wird sofort im Handoff festgehalten, auch wenn sie zunächst nur vorgemerkt ist. Dabei klar als Idee, verbindliche Entscheidung, geplant, in Arbeit, umgesetzt oder gerätegetestet kennzeichnen.
- Tests und Nutzer-Rückmeldungen werden mit Ergebnis dokumentiert. CI-Erfolg und erfolgreicher Gerätetest sind getrennte Nachweise und dürfen nicht verwechselt werden.
- Bei jedem Chatwechsel ist dieses Handoff die maßgebliche Übergabe; vor Fortsetzung zuerst den aktuellen Stand aus diesem Dokument und den aktuellen GitHub-Status prüfen.
- Entwicklung ausschließlich auf development; main bleibt unangetastet.


## DAB-SPACE-Cockpit – CI-Verifikation nach Handoff-Aktualisierung (2026-12-04)
- Nutzer bestätigt: „Er ist durchgelaufen. Alles grün.“
- GitHub Actions für den nachfolgenden Commit `1c92855873b2f0e2d64ac4a06abf41942ae151f9` (Handoff-Pflege) wurde geprüft: Android Build Workflow #283, Run-ID `47300582018`, **completed / success**.
- Damit ist der aktuelle Branch-Stand einschließlich des DAB-SPACE-Grundgerüsts und der Handoff-Ergänzungen durch den CI-Build bestätigt. Dies ist ein CI-Nachweis; ein Gerätetest des Cockpits steht weiterhin aus.
- Der vorherige Workflow #282 (Run-ID `47299905177`) endete als `cancelled`, weil der nachfolgende Push den Lauf ablöste. Der erfolgreiche Folge-Workflow #283 ist der maßgebliche grüne Nachweis für den aktuellen Stand.
- Workflow-Link: https://github.com/firetvstick2k2-afk/NEBULA/actions/runs/47300582018
- Nächster Schritt: Favicon im DAB-SPACE-Logo-Feld anzeigen; danach echte Audiodaten für die Visualizer/NEBULA Pulse anbinden.


## DAB-SPACE – dynamische Senderlogo-Anzeige implementiert (2026-12-04)
- Der bisherige statische Platzhalter „RADIO LOGO“ wurde im DAB-SPACE-Cockpit durch das dynamische Radio-Browser-Favicon ersetzt.
- `NebulaRadioLandscapeCockpit` nutzt jetzt Coil Compose `AsyncImage`, um die übergebene Favicon-URL zu laden und innerhalb der bestehenden Logo-Kachel proportional (`ContentScale.Fit`) darzustellen. Das NEBULA-Rahmenlayout bleibt bestehen.
- Bei leerer Favicon-URL oder Ladefehler wird weiterhin ein klarer „RADIO LOGO“-Fallback angezeigt; die Cockpit-Ansicht bleibt dadurch auch bei Sendern ohne Logo nutzbar.
- Geänderte Dateien: `app/src/main/java/de/firetvstick2k2/nebulastream/RadioScreen.kt` (Favicon-Rendering und Fehler-Fallback) sowie `app/build.gradle.kts` (Dependency `io.coil-kt:coil-compose:2.7.0`).
- Commits: `670ab32364cca996f0bd2ef81077879afd75498d` (Logo-Rendering) und `5eeb75a95c0f8e170ea4434388b60d32f38ec34c` (Coil-Dependency).
- Status: implementiert und an GitHub Actions übergeben; CI-Build und echter Gerätetest stehen für diesen Schritt noch aus. Zu prüfen: DAB SPACE mit Sender mit Favicon, Sender ohne Favicon sowie Favicon-URL, die nicht erreichbar ist. Danach folgt echte Audio-Datenanbindung für Visualizer/NEBULA Pulse.


## DAB-SPACE – verbindlicher NEBULA-Radio-Fallback (2026-12-04)
- Nutzer hat das zuletzt generierte quadratische Radio-Motiv ohne Schriftzug ausdrücklich als endgültiges Platzhalterbild bestätigt („genau dieses Bild eins zu eins“).
- Das Motiv zeigt ausschließlich ein mittig platziertes, hochwertiges Radio mit Antenne, Lautsprecher, Equalizer-Display und Bedienelementen; dunkler Weltraum-/Nebel-Hintergrund und leuchtender Neonblau-Rahmen. Kein zusätzlicher NEBULA-Text im Bild.
- Verbindliche Anzeige-Regel: Wenn ein Sender-Favicon vorhanden und ladbar ist, wird das Senderlogo angezeigt. Wenn das Favicon fehlt oder nicht geladen werden kann, wird exakt dieses NEBULA-Radio-Bild als Fallback in derselben DAB-SPACE-Logo-Kachel verwendet.
- Geltungsbereich: ausschließlich die Senderlogo-Kachel im Internet-Radio-DAB-SPACE-Cockpit. Keine Änderung an anderen Playern, Visualizer-Skins oder Layout-Hintergründen.
- Status: Gestaltung vom Nutzer final bestätigt; Einbindung der Grafikdatei und Ersetzen des bisherigen Text-Fallbacks stehen noch aus. Anschließend CI-Build und Gerätetest (Sender mit Favicon, ohne Favicon und mit fehlerhafter Favicon-URL).


## DAB-SPACE – bestätigtes Radio-Platzhalterbild eingebunden (2026-12-04)
- Das vom Nutzer hochgeladene Originalmotiv liegt bereits im Branch `development`: `app/src/main/res/drawable-nodpi/nebula_radio_placeholder.png` (Upload-Commit `1e965283e91c2786366dfe56b0c0b4695af3326a`). Die Datei wurde unverändert übernommen; Android-Drawable-Ressourcen unterstützen das vorhandene Bildformat.
- In `RadioScreen.kt` wurde der bisherige Text-Fallback „RADIO LOGO“ durch das bestätigte Bild ersetzt. Das dynamische Sender-Favicon bleibt vorrangig; bei leerer URL oder Ladefehler wird `R.drawable.nebula_radio_placeholder` angezeigt.
- Geltungsbereich bleibt ausschließlich die Senderlogo-Kachel im Internet-Radio-DAB-SPACE-Cockpit. Andere Player, Visualizer und Hintergründe bleiben unverändert.
- Code-Commit: `576f8a2667cca150e1d9a8799de30c515ba91869` – „Use approved NEBULA radio artwork as missing-station-logo fallback“.
- Status: Bilddatei vorhanden und Code-Integration abgeschlossen. GitHub Actions CI-Build und echter Gerätetest stehen noch aus. Gerätetest: Sender mit Favicon, ohne Favicon sowie mit fehlerhafter Favicon-URL.


## Verifikation – NEBULA-Radio-Platzhalterbild (2026-12-04)
- Nutzer bestätigt, dass GitHub Actions Run #291 grün ist.
- Damit ist der Build für den Code-Commit `576f8a2667cca150e1d9a8799de30c515ba91869` laut Nutzer erfolgreich.
- Der CI-Build bestätigt die Kompilierung; der Gerätetest steht weiterhin aus.
- Nächster Test auf dem Android-Gerät: DAB-SPACE öffnen und drei Fälle prüfen: Sender mit Favicon (Senderlogo muss erscheinen), Sender ohne Favicon (NEBULA-Radio-Platzhalter muss erscheinen), ungültige/nicht ladbare Favicon-URL (NEBULA-Radio-Platzhalter muss erscheinen).


## Radio-Cockpit – Korrekturen nach erstem Gerätetest (2026-12-04)
- Nutzer hat drei Geräte-Screenshots geliefert. Festgestellte Probleme: Dialog war nicht immersiv (Android-Systemleisten sichtbar), DAB-SPACE-Seitenlabel überlagerte das Branding im Hintergrund, Uhr/Datum saßen nicht vollständig in einem eigenen Kasten, JETZT-LÄUFT-/Metadaten-Kontrast war zu gering, NEON BARS blieb leer und DJANE zeigte seitliche Letterbox-Flächen.
- Umsetzung auf `development`:
  - `RadioScreen.kt`: Dialogfenster blendet Status- und Navigationsleisten über WindowInsetsController im sichtbaren Cockpit aus und zeigt sie per Swipe temporär; Keep-Screen-On bleibt auf Cockpit begrenzt.
  - DAB SPACE zeigt kein zusätzliches „DAB SPACE“-Label im Kopfbereich; das Branding des Hintergrundbildes bleibt sichtbar.
  - Uhr und Datum erhalten einen eigenen dunklen, blau umrandeten Container und angepasste Schriftgrößen.
  - „JETZT LÄUFT“ und Sender-Metadaten erhalten deutlich hellere, kontrastreichere Farben.
  - NEON BARS / NEBULA MUSIC / DJANE erhalten FFT-Daten aus Androids `Visualizer`, gekoppelt an die Media3-Audio-Session des Radio-Players; bei Pause/Stop wird der Spektrumzustand zurückgesetzt. `RECORD_AUDIO` ist im Manifest bereits deklariert.
  - `RadioVisualizerSkins.kt`: DJANE-Artwork nutzt im Landscape-Cockpit die volle verfügbare Fläche mit Crop statt Letterboxing.
- Commits: `bf266bc98e7431db40d2cfa8062867ff143275c9` (immersives Cockpit, Clock/Contrast, Audio FFT) und `0915647c8addb3a32884c92ab5d2152e52d93c72` (DJANE full-bleed Landscape).
- Status: Codeänderungen committed; GitHub Actions und Gerätetest dieses Korrekturdurchgangs stehen noch aus. Besonders zu prüfen: Android-Systemleisten bleiben im Cockpit verborgen; FFT-Capture liefert auf dem Gerät tatsächlich Werte; alle vier Radio-Ansichten füllen die Cockpitfläche sinnvoll aus. Falls Android Visualizer auf einem Gerät/Stream keine Capture-Daten liefert, ist eine alternative Media3-AudioProcessor-Datenquelle zu prüfen.


## NEBULA Pulse – Bewegungsrichtung präzisiert (2026-12-04)
- Nutzer bestätigt die gewünschte horizontale Audio-Wellenform an der gelb markierten Position im DAB-SPACE-Cockpit.
- Bewegungsrichtung: Die Impulse/Wellen starten an der Mitte und laufen von innen nach außen zu beiden Seiten.
- Die Ausschläge bauen sich nach außen auf; an den äußeren Bereichen schlagen sie deutlich nach oben aus. Die Bewegung soll bassbetont und links/rechts symmetrisch wirken.
- Optik: helle weiße Kernlinie mit schimmerndem neonblauem Rand/Glow auf dunklem Hintergrund. Bei Bassimpulsen lebendige Ausschläge, in ruhigen Passagen beruhigt sich die Linie, bei Pause fällt sie zurück, bei Stop wird sie deaktiviert.
- Position: horizontal unter den Sender-Metadaten an der vom Nutzer gelb markierten Stelle, ohne Senderinformationen zu überdecken.
- Diese Präzisierung ist verbindliche Spezifikation für NEBULA Pulse; bestehende NEON BARS/NEBULA MUSIC/DJANE-Skins bleiben eigenständig.

- Ergänzung zur Bassdarstellung: Bei einem kräftigen Bassimpuls sollen beide Seiten der Linie deutlich und weit ausschlagen – links und rechts gut sichtbar und kräftig. Die Intensität soll klar vom Basspegel abhängen; schwache/ruhige Passagen bleiben entsprechend zurückhaltend.


## DAB-SPACE-Uhr – Korrektur nach Gerätetest (2026-12-04)
- Nutzer stellt klar: Ein Datum wird nicht benötigt und soll nicht angezeigt werden. Ausschließlich die Uhrzeit im 24-Stunden-Format ist gewünscht.
- Der konkrete Fehler betrifft nur DAB SPACE: Die Uhrzeit sitzt noch nicht sauber innerhalb des Uhrkastens/der Umrandung und muss korrekt zentriert und vollständig innerhalb des Kastens positioniert werden.
- Keine Datumszeile ergänzen oder Platz für ein Datum vorsehen.


## Radio-Cockpit – Folgekorrekturen nach Gerätetest (2026-12-04)
- Nutzerpräzisierung: Im DAB-SPACE-Uhrkasten ausschließlich die Uhrzeit anzeigen; kein Datum. Fehler war die Positionierung/Größe der Uhrzeit im Rahmen.
- Umsetzung auf `development`:
  - `RadioScreen.kt`: Datums-State und Datumsformatierung entfernt. Uhrkasten erhält eine definierte Mindestbreite/-höhe und zentriert die Uhrzeit allein vertikal/horizontal. Schließen-X ist kleiner und dezenter.
  - `RadioVisualizerSkins.kt`: DJANE-Artwork wird im Landscape-Cockpit ohne Idle-Zoom, Rotation oder vertikale Verschiebung gerendert, damit der obere Bildbereich/Kopf nicht durch die Animation angeschnitten wird. Portrait-Verhalten bleibt unverändert.
- Commits: `d2212bd45e1687a9a247e857769cad6138de7c13` (DAB-Uhr / dezentes X), `c3c0ddc3b7a613d7faa75f5525e48a2edf7add45` (DJANE-Landscape ohne künstliches Cropping durch Bewegung).
- Noch offen aus dem Gerätetest: Die normale Radio-Hauptseite benötigt ein eigenes responsives Landscape-Layout, damit sie nach Schließen des Cockpits im Querformat nicht wie eine gestreckte Hochformatseite wirkt. Das ist ein separater nächster Implementierungsschritt und wurde in diesen beiden Commits noch nicht umgesetzt.
- Status: Code committed; CI-Build und Gerätetest für diese Änderungen stehen noch aus. Gerätetest: DAB-Uhrzeit sitzt komplett im Kasten, X wirkt dezenter, DJANE-Kopf vollständig sichtbar.


## CI-Fehleranalyse und Korrektur – Build #303 (2026-12-04)
- Builds #301 und #302 wurden während des schnellen Pushens vor dem Testschritt abgebrochen/cancelled; sie waren keine Compilerfehler.
- Build #303 (Run-ID `47314319325`) schlug im Schritt `Run unit tests` beim Kotlin-Compile fehl.
- Exakte Ursache laut Log: `RadioVisualizerSkins.kt:382:51 Unresolved reference 'blur' on receiver of type 'Modifier'`.
- Korrektur: fehlenden Import `androidx.compose.ui.draw.blur` in `RadioVisualizerSkins.kt` ergänzt.
- Fix-Commit: `0126eb8575497baa41874a0f6e265cf867448e42`.
- Status: neuer CI-Lauf für den Fix-Commit wird geprüft; kein APK-Test vor grünem Build.

## Radio-Hauptseite – Landscape-Sicherheitsabstand (2026-12-04)
- Nutzer meldet, dass nach dem Schließen des Radio-Cockpits die normale Radio-Hauptseite im Querformat rechts abgeschnitten ist: der Vollbild-Button im oberen Bereich sowie Pause-, Stopp- und Vollbild-Steuerelemente am Player liegen teilweise außerhalb des sichtbaren Bereichs.
- Umsetzung auf `development`: Der äußere, scrollbare Hauptseiten-Container berücksichtigt jetzt zusätzlich `WindowInsets.navigationBars`. Damit wird der vom Android-Navigationsbereich belegte Rand bei der Layoutbreite/-fläche berücksichtigt, statt Inhalte darunter laufen zu lassen.
- Commit: `3ffd5d39a27088a9487485c53ea0040055d7422e`.
- DJANE-Hinweis des Nutzers: Das im älteren Screenshot sichtbare abgeschnittene DJANE-Foto ist bereits behoben. Keine weitere Änderung am DJANE-Artwork oder dessen Zuschnitt vornehmen.
- Status: GitHub Actions Android Build #306 läuft (Run-ID `47320104519`). Gerätetest erst nach erfolgreichem Build. Zu prüfen: normale Radio-Hauptseite im Querformat nach Cockpit-Schließen; oberer Vollbild-Button sowie Pause/Stopp/Vollbild vollständig sichtbar und rechts bündig. Falls weiterhin abgeschnitten, Insets-/Window-Layout des Activity-Fensters und die äußere Content-Breite weiter untersuchen.


## Radio-Cockpit – kompakte Steuerleiste und Skin-Auswahlmenü (2026-12-04)
- Nutzerentscheidung: Die bisher sechs großen unteren Cockpit-Kacheln werden durch eine einzelne, schmale Steuerleiste ersetzt. Ziel ist deutlich mehr sichtbare Fläche für das jeweilige Skin-Artwork bzw. den Visualizer.
- Neue Reihenfolge in einer Zeile: **Pause/Play**, **Stop**, **SKINS** (Popup-Auswahl), **Timer**, **Wecker**.
- Der SKINS-Popup enthält ausschließlich die vier Radio-Skins DAB SPACE, NEON BARS, NEBULA MUSIC und DJANE. Timer und Wecker bleiben separate Direktzugriffe neben dem Skin-Menü. Dadurch können später weitere Skins ergänzt werden, ohne die Cockpit-Leiste zu verbreitern.
- Umsetzung in `app/src/main/java/de/firetvstick2k2/nebulastream/RadioScreen.kt`:
  - Die sechs breiten Skin-/Funktionskacheln wurden entfernt.
  - Kompakte Pause-/Stop-Icons und flache Buttons (36 dp) in einer einzigen horizontalen Zeile ergänzt.
  - SKINS öffnet ein Material-3-Popup; die aktuelle Skin-Auswahl ist mit einem Häkchen markiert und wird wie zuvor über `cockpit_page` gespeichert.
  - Der Content-/Skin-Bereich wurde von 52 % auf 70 % des gewichteten Cockpit-Layouts vergrößert; Kopfbereich und Steuerleiste sind auf 11 % bzw. 9 % reduziert.
  - Timer und Wecker schalten weiterhin auf ihre vorhandenen Cockpit-Seiten; ihre vollständige Funktionalität bleibt wie bisher separat geplant.
- Code-Commits auf `development`: `a5bf394aace3fbb43a5070cb8f5e6990135e5a00` (Popup und kompakte Steuerleiste), `bc82fec6425ca301bedde234526eee93a8803a7c` (Skin-/Content-Fläche für alle Cockpit-Seiten vergrößert).
- CI: GitHub Actions wurde durch die Code-Pushes neu gestartet. Maßgeblicher Build ist nach dem letzten Code-Commit zu prüfen; der vorherige Run #306 endete `cancelled` und ist kein Fehlernachweis. Ein grüner CI-Build und der anschließende Gerätetest sind getrennt zu dokumentieren.
- Gerätetest nach erfolgreichem Build: prüfen, dass die Steuerleiste vollständig in einer Zeile bleibt, das SKINS-Popup alle vier Skins korrekt auswählt, Timer/Wecker direkt erreichbar sind und insbesondere DAB SPACE sowie DJANE deutlich mehr sichtbare Skin-Fläche erhalten.


## Radio-Cockpit – Uhr- und Senderlogo-Position nach kompakter Leiste (2026-12-04)
- Nutzer bestätigt die kompakte einzeilige Steuerleiste ausdrücklich; diese bleibt unverändert.
- Aktueller Gerätetest zeigt zwei reine Layout-/Positionsprobleme im DAB-SPACE-Cockpit: Die Uhr sitzt nicht mittig im dafür vorgesehenen Rahmen des Hintergrundbildes; das Senderlogo ist weiterhin vorhanden, aber gegenüber seiner vorgesehenen linken Kachel zu groß/verschoben.
- Korrektur auf `development` in `app/src/main/java/de/firetvstick2k2/nebulastream/RadioScreen.kt`:
  - Uhr-Surface horizontal um 7,5 % der Cockpitbreite nach links versetzt, damit sie im statischen Uhrrahmen sitzt; Uhrzeit bleibt ausschließlich im Format HH:mm.
  - Logo-Spalte von 27 % auf 23 % der DAB-Inhaltszeile verkleinert und Textspalte entsprechend von 73 % auf 77 % erweitert. Dadurch passt die quadratische Logo-Kachel wieder besser in den links vorgesehenen Hintergrundrahmen; Favicon und NEBULA-Radio-Fallback bleiben erhalten.
  - Kompakte Steuerleiste, SKINS-Menü, Timer/Wecker und Visualizer-Skins nicht verändert.
- Code-Commit: `130f54ca821a0e51fba16d32b19a2871f5213f77`.
- Status: GitHub Actions CI und anschließender Gerätetest stehen noch aus. Beim Gerätetest prüfen: Uhr mittig und vollständig im Hintergrundrahmen; Senderlogo mittig innerhalb des linken Rahmens, ohne Überstand; Favicon und Platzhalter-Fallback weiterhin funktionsfähig.


## DAB SPACE – Logo und Sendertext wieder höher ausrichten (2026-12-04)
- Nutzerfeedback zum Gerätetest: Senderlogo war nach der vorherigen Größenanpassung zu niedrig im linken blauen Rahmen; der Sendertext („JETZT LÄUFT“, Sendername, Metadaten) soll ebenfalls wieder auf die frühere höhere Position.
- Korrektur: DAB-Inhaltszeile als Ganzes leicht nach oben verschoben (`-2 %` der Cockpithöhe); Logo-Spaltengewicht auf den vorherigen Wert 0,27 und Textspaltengewicht auf 0,73 zurückgesetzt. So bleibt die frühere Logo-Größe erhalten und beide Elemente bewegen sich gemeinsam nach oben.
- Uhrposition und kompakte Steuerleiste bleiben unverändert.
- Code-Commit: `e578938647e65a33fa9977002602302d84641969`. CI und Gerätetest ausstehend.


## DAB SPACE – Logo separat nach oben, Sendertext zurück auf Ausgangsposition (2026-12-04)
- Präzisierung des Nutzerfeedbacks: Die Senderlogo-Größe war bereits korrekt und darf nicht verändert werden. Ausschließlich das Logo soll innerhalb des linken blauen Rahmens nach oben rücken. Der Sendertext soll unabhängig davon wieder seine ursprüngliche vertikale Position erhalten.
- Umsetzung in `RadioScreen.kt`: gemeinsame vertikale Verschiebung der gesamten DAB-Zeile entfernt; stattdessen nur die Logo-Box mit `offset(y = -cockpitHeight * 0.02f)` nach oben verschoben. Logo-Spaltengewicht bleibt exakt bei 0,27 (ursprüngliche Größe); Textspalte bleibt 0,73 und wird nicht versetzt.
- Uhr und kompakte Steuerleiste unverändert.
- Code-Commit: `50156023c044e11711beb815363f088c83fd6e7a`. CI und Gerätetest ausstehend.


## DAB SPACE – Feinausrichtung nach neuestem Gerätetest (2026-12-04)
- Nutzerfeedback/Screenshot: Uhrzeit sitzt inzwischen korrekt, aber die zusätzliche programmatische Umrandung erzeugt zusammen mit dem statischen Hintergrundrahmen einen doppelten Rahmen. Der zusätzliche Uhr-Surface-Rahmen wurde entfernt; Uhrtext bleibt an der bisherigen Position, der Hintergrund liefert den einzigen sichtbaren Rahmen.
- Senderlogo behält unverändert seine Größe (Logo-Spaltengewicht 0,27); nur die Logo-Box wird zusätzlich leicht nach links (1,2 % Cockpitbreite) und weiter nach oben (4,5 % Cockpithöhe) versetzt, damit sie in den linken blauen Hintergrundrahmen passt.
- Sendertext wird unabhängig davon um 2 % der Cockpithöhe nach oben versetzt.
- Kompakte Steuerleiste, Uhrposition/Schriftgröße und Skin-Bereich unverändert.
- Code-Commit: `16da56a41fb30835cc68b73f1bbe164b8ab57f1a`. CI und Gerätetest ausstehend.


## DAB SPACE – letzter Feinschliff der Cockpit-Ausrichtung (2026-12-04)
- Nutzerfeedback zum aktuellen Screenshot: Logo und Text sind deutlich besser, benötigen aber noch minimale vertikale Korrektur; Uhrzeit muss minimal weiter nach links.
- Umsetzung in `RadioScreen.kt`:
  - Logo bleibt unverändert groß und wird von 4,5 % auf 5,8 % der Cockpithöhe nach oben verschoben.
  - Uhrzeit wird horizontal von 7,5 % auf 8,5 % der Cockpitbreite nach links verschoben; der einzelne Hintergrundrahmen bleibt erhalten, kein zusätzlicher Surface-Rahmen.
  - Sendertext-Spalte wird unabhängig von 2,0 % auf 3,5 % der Cockpithöhe nach oben verschoben, damit der gesamte Textblock optisch mittiger zum Senderlogo sitzt.
  - Kompakte Steuerleiste und Scope-Bereich unverändert.
- Code-Commit: `b48bdb40db3d0be66fe13c1f076a1369073027e4`. CI und Gerätetest ausstehend.


## Radio-Cockpit – Hochformat nach X-Schließen wiederherstellen (2026-12-04)
- Nutzer hat den tatsächlichen Fehler präzisiert: Radio läuft im DAB-SPACE-Vollbild-Querformat; Tippen auf das dezente X schließt das Cockpit und führt zurück zum normalen Radio-Menü (Sender, Suche etc.), aber dieses Menü bleibt im Querformat und kann nicht zurück ins Hochformat wechseln.
- Ursache im Code bestätigt: Die Exit-Pfade (X, Dialog-Dismiss und BackHandler) setzten `requestedOrientation` erneut fest auf `SCREEN_ORIENTATION_LANDSCAPE`.
- Korrektur in `RadioScreen.kt`: Vor dem Öffnen des Cockpits wird die bisherige Activity-Orientierung gespeichert. Beim Verlassen über X, Back oder Dialog-Dismiss wird genau diese vorherige Orientierung wiederhergestellt, statt Landscape festzuhalten. Beide Einstiege ins Cockpit verwenden dieselbe Sicherung.
- Änderung betrifft nur den Wechsel zwischen normalem Radio-Menü und Vollbild-Cockpit; Skin-Auswahl, Player und Layout bleiben unverändert.
- Code-Commit: `7ad09e613cdf122852e7cded25bcd7e8c4bd6253`. CI und Gerätetest ausstehend.


## DAB SPACE – Logo und Sendertext gemeinsam weiter anheben (2026-12-04)
- Nutzer bestätigt im aktuellen Gerätetest: Uhrposition ist jetzt korrekt und bleibt unverändert; das Schließen über X stellt die vorherige Ausrichtung korrekt wieder her (X-Orientierungsfehler vom Nutzer als behoben bestätigt).
- Neues Screenshot-Feedback: Senderlogo links und kompletter Sendertext rechts daneben sollen gemeinsam nochmals um denselben kleinen Schritt nach oben rücken.
- Umsetzung in `RadioScreen.kt`: Logo-Box bleibt in Größe und horizontaler Position unverändert; vertikaler Offset wird von 5,8 % auf 7,3 % der Cockpithöhe erhöht. Textspalte bleibt in Größe und horizontaler Position unverändert; vertikaler Offset wird von 3,5 % auf 5,0 % der Cockpithöhe erhöht. Damit werden beide Elemente jeweils um weitere 1,5 % der Cockpithöhe angehoben.
- Uhr, Hintergrundrahmen, kompakte Steuerleiste, Skins und X-Orientierungslogik bleiben unverändert.
- Code-Commit: 597c5d9d862f33e62616be949732c08e2254940a. CI-Build und anschließender Gerätetest stehen noch aus.


## DAB SPACE – letzte Mikro-Feinausrichtung und Start von NEBULA Pulse (2026-12-04)
- Nutzerfeedback zum aktuellen Screenshot: Senderlogo und kompletter Sendertext sollen nur noch einen winzigen Schritt gemeinsam höher rücken; Uhr ist korrekt und bleibt unverändert.
- Umsetzung in `RadioScreen.kt`: Logo vertikaler Offset von 7,3 % auf 7,7 % der Cockpithöhe; Textspalte von 5,0 % auf 5,4 %. Größe und horizontale Position bleiben unverändert. Uhr, X-Orientierungsverhalten, Steuerleiste und bestehende Skins bleiben unberührt.
- Code-Commit für die Mikro-Feinausrichtung und Vorbereitung der neuen Skin-Auswahl: `3fffaa6484b59071f90b708fc7895fd83f047849`; Skin-/Visualisierungs-Implementierung: `e43d2efe282598b5361b8efd357eaee4ccdd6b01); Einbindung in Cockpit-Auswahl: `77c761997fe33c935711e2f645dbbe5f774835b5`.

## NEBULA PULSE – erste Implementierungsphase (2026-12-04)
- Nutzer gibt grünes Licht, direkt mit dem neuen Scope zu beginnen.
- Neuer eigenständiger Radio-Skin `NEBULA PULSE`, zusätzlich zu DAB SPACE, NEON BARS, NEBULA MUSIC und DJANE; bestehende Skins bleiben erhalten und unverändert.
- Visualisierung: horizontale weiße Kernlinie mit blauem Neon-Glow; symmetrische Impulse beginnen in der Mitte und laufen sichtbar nach links und rechts außen. Die Ausschläge reagieren auf die tiefen FFT-Bänder/Bassenergie; kräftiger Bass erzeugt deutlich stärkere Ausschläge, ruhige Passagen bleiben dezent. Dezente laufende Phasenbewegung unterstützt den Eindruck der Ausbreitung.
- Der Skin ist in `RadioVisualizerSkin`, im Renderer `NebulaRadioVisualization`, im Radio-Cockpit-Seitenrouting und im SKINS-Popup ergänzt. Kein Eingriff in die bestehenden Visualizer-Skins.
- Technische Basis: dieselbe bestehende `spectrum`-FFT-Datenquelle des Radio-Players, kein zweiter Audio-Capture-Worker und keine Änderung am Player.
- Noch offen: CI-Build/Kotlin-Compile sowie echter Gerätetest mit Musik unterschiedlicher Bassintensität, leisen Passagen, Pause und Stop. Danach Feintuning der Amplitude, Ausbreitungsgeschwindigkeit und Linienposition nach Nutzerfeedback.
- Umgesetzte Commits: `e43d2efe282598b5361b8efd357eaee4ccdd6b01` und `77c761997fe33c935711e2f645dbbe5f774835b5`; DAB-Positionsfeinschliff: `3fffaa6484b59071f90b708fc7895fd83f047849`.


## NEBULA PULSE zusätzlich direkt in DAB SPACE integriert (2026-12-04)
- Nutzer bestätigt ausdrücklich: NEBULA PULSE bleibt als eigenständiger Skin bestehen, derselbe Scope muss zusätzlich auch in DAB SPACE sichtbar sein.
- Umsetzung: gemeinsamer Renderer `NebulaPulseSkin` ist jetzt als wiederverwendbare Composable-Funktion verfügbar. Im DAB-SPACE-Bildschirm wird er transparent über dem vorhandenen Weltraum-Hintergrund im unteren freien Bereich eingeblendet; Senderlogo, Sendertext, Uhr, X, Hintergrund und kompakte Steuerleiste bleiben erhalten.
- Der eigenständige NEBULA-PULSE-Skin bleibt separat über SKINS auswählbar und behält seinen dunklen Hintergrund sowie seine Beschriftung.
- Scope-Darstellung und FFT-Reaktion werden gemeinsam genutzt, sodass Verbesserungen an der Scope-Animation beiden Ansichten zugutekommen.
- DAB-SPACE-Integration Commit: `fdabdf0ee5f0935477f138e70997bdc18d0061fe`; gemeinsame Renderer-Freigabe/Annotation-Fix: `2cc594c5d20695eae8c57d28c3a41540eed8899d`.
- CI-Build und Gerätetest stehen noch aus; prüfen: Scope liegt im DAB-Bild im unteren Bereich, überdeckt weder Logo/Text noch Uhr und reagiert synchron auf Bass. Separat NEBULA PULSE aus SKINS auswählen und Funktion vergleichen.


## NEBULA PULSE – echte dynamische Neon-Wellenform statt Balken (2026-12-04)
- Nutzer hat anhand eines YouTube-Referenzvideos die Zieloptik präzisiert: Die Linie selbst ist eine zusammenhängende, scharf gezackte EKG-/Audio-Wellenform; keine senkrechten Balken und keine separat animierten Striche.
- Gemeinsamer Renderer `NebulaPulseSkin` ersetzt die bisherigen Impulsstriche durch eine durchgehende, symmetrisch aufgebaute Zickzack-Wellenlinie mit weißem Kern und kräftigem NEBULA-Blau-Glow.
- Automatisches Verhalten:
  - Bei allgemeiner Musik reagiert die Wellenform über die gesamte Breite.
  - Bei bassdominanter Musik wird die Ausschlagsenergie zunehmend zu beiden Außenbereichen verlagert; die Mitte bleibt als leicht bewegte, leuchtende Verbindung sichtbar.
  - Bassimpulse erhalten schnellen Attack und kurze Reaktionszeit; ruhigere Passagen bleiben deutlich zurückhaltender.
- Audioanalyse: Die 24 FFT-Bänder werden nun logarithmisch von ca. 30 Hz bis maximal 12 kHz gruppiert. Dadurch ist die Region um ca. 80 Hz gezielter erkennbar. Frequenzhöhe allein bestimmt nicht die Amplitude; maßgeblich bleibt die gemessene Energie, mit besonderer Gewichtung der Bassregion ab ungefähr 80 Hz. Tiefbass unterhalb davon bleibt ebenfalls berücksichtigt.
- Beide Ansichten verwenden unverändert denselben Renderer: DAB SPACE (transparent über vorhandenem Hintergrund) und eigenständige NEBULA PULSE-Skin.
- Bestehende Skins, Player, Audio-Capture-Lifecycle, DAB-Uhr, Senderlogo/-text, Cockpit-Steuerleiste und Hintergrundassets bleiben unangetastet.
- Code-Commits auf `development`: `9dabdfff047ea7b8faa833383ed94f646b0c8a04` (Wellenform-Renderer), `0724eb623e28f1c7d503b91c5df5864f4d61ab34` (logarithmische FFT-Bänder), `442d660c1707de5102a8a749049c220336085db4` (Kotlin-kompatible Frequenzberechnung).
- CI und Gerätetest sind für diese neue Wellenform noch ausstehend. Beim Gerätetest gezielt normale Musik, basslastige Techno-/Hardcore-/Schranz-Passagen, harte Drops, leise Stellen, Pause und Stop prüfen. Besonders auf kräftige symmetrische Außenausschläge bei bassdominanten Passagen und durchgehende Zickzack-Linie über die gesamte Breite bei allgemeiner Musik achten.

- Feintuning nach Code-Review: Bassdominanz wird gegen Mitten/Höhen statt gegen die Gesamtlautstärke bewertet. Dadurch soll breitbandige normale Musik nicht fälschlich dauerhaft in den basslastigen Außenmodus wechseln. Commit: `03f15be6bbc659b80142f955ac46b0bc39389da4`.


## NEBULA PULSE – räumliche Frequenztrennung und Impulse von der Mitte nach außen (2026-12-04)
- Nutzer-Gerätetest des ersten ECG-Waveform-Builds: Farbe/Glow und Reaktion auf Bass sowie Ruhe gefallen; Fehlerbild: gleichförmige, sinusartige Welle, die scheinbar von rechts nach links läuft.
- Neue Zielvorgabe:
  - Bewegung muss in der Mitte starten und synchron nach links und rechts zu den Außenrändern laufen.
  - Mittlerer Bereich: Mitten/Höhen (musikalische Töne) erzeugen einzelne, nach oben gerichtete, scharf zulaufende Peaks. Je höher das Frequenzband, desto spitzer wird die Spitze.
  - Äußere Bereiche: ausschließlich Bass-/Kick-Energie; hohe, kräftige Peaks, keine gleichförmige Wellenform.
  - Keine global durchlaufende Sinus-/Dreieckwelle mehr.
- Renderer neu aufgebaut: zentrale Ton-Peaks werden aus FFT-Bändern 8–23 gespeist; äußere Bassflügel aus FFT-Bändern 0–7. Ein synchroner, animierter Impulsfront-Verlauf läuft von der Mitte nach außen auf beiden Seiten. Die Wellenlinie bleibt zusammenhängend, mit dem bereits bestätigten weißen Kern und NEBULA-Blau-Glow.
- Beide Ansichten bleiben an denselben Renderer gebunden: DAB SPACE transparent und eigenständige NEBULA PULSE-Skin.
- Commits auf `development`: `d85fe90b69d97b9f53d24032ab5e41609fd66f2e` (neue räumliche Frequenztrennung und Auswärtsbewegung), `4d6aee9666389747d4264b0f7054ffb884dee0ae` (robuste Peak-Shaping-Berechnung).
- Nächster Gerätetest: Musik mit klaren Vocals/Melodien (mittlere Zone), danach Hardcore/Schranz mit Kick-Bass (Außenflügel). Prüfen, ob die Impulse sichtbar aus der Mitte nach außen laufen und die Mitte hohe, spitze Ton-Peaks zeigt.


## NEBULA PULSE – feste Frequenzlinie mit unabhängigen Peaks (2026-12-04)
- Nutzer hat eine Zeichnung zur endgültigen Funktionsweise geliefert: Die Linie bewegt sich nicht. Jede horizontale Position gehört dauerhaft zu einem eigenen Frequenzband; nur die Amplitude an dieser Position schlägt entsprechend der dort gemessenen Energie aus.
- Entfernt wurden die animierte Auswärts-Impulsfront, Phasen-/Sinusbewegung und jede wandernde Wellenbewegung.
- Neue Darstellung: statische Frequenzpositionen mit schmalen, hohen, spitz zulaufenden Zacken; die gemessene Bandenergie verändert ausschließlich die jeweilige Peakhöhe.
- Frequenzverteilung bleibt räumlich getrennt: äußerer Bereich links/rechts = Bassbänder 0–7; mittlerer Bereich = Mitten-/Höhenbänder 8–23. Bass-Peaks außen erhalten höhere Verstärkung. Peak-Form ist stark zugespitzt; abwechselnde Ausschlagsrichtung bildet die Zeichnung des Nutzers nach.
- Die weiße Kernlinie und der bestätigte NEBULA-Blau-Glow bleiben erhalten. DAB SPACE und eigenständige NEBULA PULSE nutzen weiterhin denselben Renderer.
- Code-Commit auf `development`: `899c89c5ed7d4d26f5ec9a4da5b5fdbd45aefc04`.
- Build und Gerätetest für diese Fassung ausstehend. Testziel: Positionen dürfen nicht wandern; nur lokale Frequenzbänder erzeugen einzelne scharfe Peaks, Ruhe ergibt eine gerade Linie.


## NEBULA PULSE – symmetrische Peaks pro Frequenzband (2026-12-04)
- Nutzerpräzisierung: Ein einzelnes Frequenzband (Beispiel 80 Hz) schlägt gleichzeitig und gleich stark nach oben und unten aus. Beide Seiten sind synchron und bilden einen symmetrischen Peak um die Mittellinie.
- Die bisherige alternierende Polarität (ein Band nur nach oben, das nächste nur nach unten) wurde entfernt.
- Renderer zeichnet nun zwei parallele Konturen (oberhalb/unterhalb der Basislinie), deren Ausschlagshöhe aus exakt demselben FFT-Band und demselben Frame stammt. Bass außen, Mitten/Höhen in der Mitte; Frequenzpositionen bleiben statisch.
- Code-Commit auf `development`: `2708303226c659cf703c60b7ea37fbfc4889031e`.
- Build und Gerätetest für die symmetrische Version ausstehend.


## NEBULA PULSE – Bass-Außenbereiche verstärkt und DAB-Vordergrundebene (2026-12-04)
- Nutzerfeedback anhand aktueller DAB-SPACE-Screenshots: Optik gefällt; äußere Frequenzzonen ab etwa Logo-/1LIVE-Höhe sollen auf Bass deutlich stärker reagieren als das Mittelfeld.
- Bassbänder außen erhalten jetzt eine deutlich stärkere, dynamisch geformte Reaktion (Gain 3.25, weiche Pegelkennlinie); Mitten/Höhen in der Mitte sind bewusst zurückgenommen (Gain 0.62, steilere Kennlinie). Symmetrische Ausschläge nach oben/unten, feste Frequenzpositionen und Neon-Blau/Weiß bleiben bestehen.
- DAB SPACE zeichnet den Scope nun nach Senderlogo und Metadaten als oberste Ebene. Die Scope-Fläche umfasst den gesamten Visualizerbereich; Baseline liegt bei 68 %, Amplitudenbereich bei 32 %, sodass äußere Bass-Peaks sichtbar über das Senderlogo schlagen können.
- Standalone NEBULA PULSE behält seine Standard-Baseline und -Amplitude; nur DAB SPACE nutzt die neuen Layout-Parameter.
- Code-Commits auf `development`: `fd02c4ba` (Bassgewichtung/Layoutparameter), `9fed5dfb` (DAB Vordergrundebene), `c8dea402` (Pow-Funktion kompatibel korrigiert).
- Build und Gerätetest für diese Anpassung ausstehend.


## NEBULA PULSE – Bass-Transienten, Mittellinie und Peak-Begrenzung (2026-12-04)
- Nutzerfeedback zum aktuellen DAB-Test: Außenpeaks bleiben bei anhaltendem Bass zu lange oben. Erwartet werden kurze, kräftige Ausschläge mit schnellem Rücklauf; bei schnellerem Bass sollen sie entsprechend häufiger reagieren.
- Renderer nutzt jetzt pro FFT-Band eine Transienten-Hüllkurve: schneller Anstieg bei neuem Pegelimpuls, exponentieller Rücklauf (Faktor 0,70 je Aktualisierung), nur 10 % Restpegel für gehaltene Töne. Dadurch sollen Bass-Peaks nicht mehr dauerhaft oben stehen.
- DAB-Scope-Mittellinie von 68 % auf 55 % der Fläche verschoben, damit oberer und unterer Ausschlag im schwarzen Visualizerbereich ausgewogener Platz haben.
- Maximale DAB-Auslenkung von 32 % auf 20 % reduziert, damit extreme Peaks das Senderlogo nur noch begrenzt überlagern. Symmetrischer Ausschlag nach oben/unten bleibt.
- Standalone NEBULA PULSE verwendet weiterhin Standardwerte; Anpassungen der Mittellinie/Peakhöhe gelten nur für DAB SPACE.
- Code-Commits auf `development`: `7040e73e` (Transienten-Hüllkurven), `c9dc7ded` (DAB-Baseline/Peakhöhe).
- Build und Gerätetest ausstehend.


## NEBULA PULSE – knackige Bass-Impulse und DAB-Mittellinie nach unten (2026-12-04)
- Nutzerfeedback: Bass-Peaks sollen auf jeden Kick sofort hochschießen und unmittelbar wieder zur Linie zurückfallen; auch bei Speedcore müssen einzelne Schläge erkennbar bleiben. Der Mittelbereich soll unverändert bleiben.
- Äußere Basszone von 8 auf 4 Peak-Positionen je Seite reduziert. Zur Abdeckung des bisherigen Bass-Frequenzbereichs werden die FFT-Bänder 0, 2, 4 und 6 verwendet; dadurch mehr Abstand zwischen den Peaks.
- Transienten-Attack verstärkt (Anstiegsfaktor 5,5), Release pro FFT-Aktualisierung auf Faktor 0,38 verkürzt und stationärer Restpegel auf 4 % reduziert. Ziel: kurze, klar getrennte Bass-Peaks statt langem Halten oben.
- Mittlere Zone (16 Positionen, bisherige Frequenzzuordnung und Formung) unverändert.
- DAB SPACE: Mittellinie ausdrücklich NACH UNTEN auf 68 % der Scope-Höhe verschoben; maximale Auslenkung bleibt bei 20 %. Die Änderung betrifft die DAB-Integration, nicht die Standalone-Standardposition.
- Code-Commits auf `development`: `e5bd40ff` (Transienten/Peakdichte), `fcf2d69a` (DAB-Linie nach unten).
- Build und Gerätetest ausstehend; reale zeitliche Synchronität hängt von FFT-Aktualisierungsrate und Audioquelle ab und muss am Gerät geprüft werden.


## DAB SPACE – Scope-Mittellinie weiter nach unten (2026-12-04)
- Nutzer bestätigt die aktuelle Peak-Höhe und Bass-Ausschläge ausdrücklich als genau richtig; diese bleiben unverändert.
- Einziger Änderungswunsch: Die horizontale Scope-Basislinie soll nochmals deutlich weiter nach unten, optisch ungefähr mittig im schwarzen Darstellungsbereich liegen.
- Umsetzung in `RadioScreen.kt`: DAB-spezifische `baselineFraction` von 0,68 auf 0,76 erhöht. Dadurch wandert die Mittellinie innerhalb derselben Scope-Fläche nach unten; symmetrische obere/untere Peaks, Peak-Maximum (0,20), Frequenzverteilung, Farben, Attack/Release und mittlere Zone bleiben unverändert.
- Standalone NEBULA PULSE bleibt unverändert.
- Code-Commit auf `development`: `804ca8c9803b63f71fcd39f60973ea22f9b1119a`.
- CI-Build und Gerätetest ausstehend; beim Test nur die neue Linienposition bewerten.


## DAB SPACE – Scope-Mittellinie auf 90 % gesetzt (2026-12-04)
- Nutzerfeedback zum Build mit 76 %: die Verschiebung war sichtbar, aber noch zu gering. Gewünschte Position ist nun 90 % der Scope-Fläche.
- DAB-spezifischer Parameter `baselineFraction` in `RadioScreen.kt` von 0,76 auf 0,90 gesetzt. Damit liegt die horizontale Linie deutlich weiter unten; die Peaks schlagen weiterhin symmetrisch ober- und unterhalb aus.
- Peak-Höhe (0,20), Frequenzzonen, Bass-Transienten, Attack/Release, Farbe und Standalone NEBULA PULSE bleiben unverändert.
- Code-Commit auf `development`: `41034e1623f90dfb94f39aecc65b7348864a6c60`.
- CI-Build und Gerätetest ausstehend.


## DAB SPACE – Scope-Peaks über der unteren Bedienleiste (2026-12-04)
- Nutzerwunsch: Die äußeren Bass-Peaks sollen nicht nur bis an die untere Bedienleiste reichen, sondern sichtbar über deren Leiste hinweg in den Vordergrund schlagen.
- Umsetzung: DAB-SPACE-Scope aus dem Inhalts-Row herausgenommen und als transparente Fullscreen-Vordergrundebene nach der Cockpit-Column gezeichnet. Dadurch liegt der Scope über Logo, Metadaten und Bedienleiste.
- Die Bedienleiste bleibt darunter bestehen; der Scope-Overlay-Container hat keine Click-/Pointer-Belegung, sodass Play/Pause, Stop, SKINS, Timer und Wecker bedienbar bleiben.
- Baseline der äußeren Overlay-Fläche auf 0,76 und maximale Amplitude auf 0,22 gesetzt, damit die Linie ungefähr an ihrer bisherigen absoluten Position bleibt und die Peaks weiter nach unten über die Controls reichen.
- Nur DAB SPACE betroffen; NEBULA PULSE Standalone sowie andere Skins bleiben unverändert.
- Code-Commit auf `development`: `84a6520ee8573ca1b717f781085ebb0fa51ae68a`.
- CI-Build und Gerätetest ausstehend. Prüfen: Peaks sichtbar über der Leiste, Mittellinie nicht stark verschoben, alle fünf Bedienelemente weiterhin zuverlässig antippbar.


## NEBULA VIKING – Video-Skin eingebunden (2026-12-05)
- Repository-Sichtbarkeit wurde auf private geändert; GitHub API bestätigt visibility=private. Branch development ist weiterhin erreichbar. main blieb unangetastet.
- Videodatei in app/src/main/assets/skins/NEBULA_VIKING_SKIN_LOOP_43s.mp4 (20.211.013 Bytes) vorhanden.
- RadioVisualizerSkin um NEBULA_VIKING erweitert. Das Radio-Cockpit bietet den Skin als eigene Auswahl an; vorhandene Skins bleiben erhalten.
- Wiedergabe über separaten Media3-ExoPlayer, Asset-URI asset:///skins/NEBULA_VIKING_SKIN_LOOP_43s.mp4, stummgeschaltet, endlos wiederholend, ohne Player-Steuerung und mit Zoom-Fit. Der vorhandene Radio-Stream-Player und seine Audio-Visualisierung bleiben davon getrennt.
- Geänderte Dateien: RadioVisualizerSkins.kt und RadioScreen.kt.
- CI-Build und echter Gerätetest stehen noch aus. Prüfen: Video startet im NEBULA-VIKING-Skin, läuft stumm und wiederholt sich; beim Wechsel zu anderen Skins und beim Schließen des Cockpits wird der Video-Player freigegeben.
- Lizenz-/Rechtehinweis: Private Repository-Sichtbarkeit schützt den Test-Asset vor öffentlichem Repository-Zugriff, ersetzt aber keine erforderliche Nutzungserlaubnis für Ausgangsmaterial.


## NEBULA VIKING – Compile-Korrektur (2026-12-05)
- GitHub Actions Run #366 schlug nicht wegen Kontingent/Billing fehl, sondern beim Kotlin-Compile in RadioVisualizerSkins.kt:101 (`val cannot be reassigned`).
- Ursache: Receiver-Scope in PlayerView.apply; Zuweisung auf `this.player = player` korrigiert.
- Nächster Actions-Lauf soll bestätigen, dass Kotlin-Compile und APK-Build erfolgreich sind. Gerätetest weiterhin ausstehend.


## Aktueller NEBULA-VIKING-Stand im Repository music4ever2026-collab/Nebula2026 (2026-12-05)
- Für die laufende NEBULA-VIKING-Panel-Arbeit ist das private Repository `music4ever2026-collab/Nebula2026`, Branch `development`, maßgeblich. Das ältere Repository `firetvstick2k2-afk/NEBULA` ist hiervon zu unterscheiden; keine Änderungen daran im Rahmen dieser Arbeit.
- Nutzer bestätigt den echten Gerätetest der NEBULA-VIKING-Video-Skin-Integration als erfolgreich.
- Linkes Viking-Control-Panel in `RadioScreen.kt` umgesetzt; Commit `880251c70a6fb6fbb4a6782ea78217fd869600a7`.
- Tasten: Play, Stop, Skins, Timer, Wecker. Play/Stop und Skin-Auswahl nutzen bestehende Cockpit-Callbacks/-Seiten. Andere Skins behalten ihre bisherige untere Steuerleiste.
- Panel-Auto-Hide nach 3 Sekunden; Rune-Griff bleibt als sichtbarer Öffner. Timer-/Wecker-Seiten sind im Bestand Platzhalter und benötigen eine spätere echte Funktionsanbindung.
- GitHub Actions Run #6: https://github.com/music4ever2026-collab/Nebula2026/actions/runs/47478337678 – beim letzten Abruf pending; Ergebnis und Gerätetest des neuen Panels noch offen.
- Detailübergabe: `handoffs/NEBULA_VIKING_LEFT_CONTROL_PANEL_HANDOFF_2026-12-05.md`.


## NEBULA VIKING – Panel-Abnahme und Timer-/Wecker-Ausbau (2026-12-05)
- Nutzer bestätigt: Linkes Viking-Holz-Control-Panel sieht sehr gut aus und funktioniert im Gerätetest; Panel ist abgeschlossen. Keine weiteren Änderungen daran ohne neuen Wunsch.
- Nächster Funktionsschritt: die bisherigen Timer-/Wecker-Platzhalter zu echten, zentral implementierten Funktionen ausbauen.
- **Zusätzliche verbindliche Nutzeranforderung:** Timer und Wecker müssen sowohl über die NEBULA-VIKING-Steuerleiste als auch über den allgemeinen Bereich **Einstellungen** erreichbar und konfigurierbar sein.
- Beide Zugangswege müssen dieselben Funktionen und gespeicherten Einstellungen verwenden; keine getrennten Timer-/Wecker-Implementierungen.
- Timer: Dauer einstellen, starten, pausieren, fortsetzen, abbrechen.
- Wecker: Uhrzeit, Aktivierung/Deaktivierung, Wiederholungen und Alarmton konfigurieren.
- Timer-/Alarm-Auslösung soll soweit technisch und durch Android-Berechtigungen möglich auch bei nicht im Vordergrund befindlicher App zuverlässig funktionieren. Android-Alarm-/Notification-APIs, Berechtigungen, Persistenz und Neustartverhalten vorab prüfen.
- Vor Codeänderungen bestehende Timer-/Alarm-Komponenten, Settings-Navigation, Persistenz, Alarmtonverwaltung und Manifest-Berechtigungen untersuchen und vorhandene Infrastruktur wiederverwenden.
- Weiterhin ausschließlich Repository `music4ever2026-collab/Nebula2026`, Branch `development`; `main` bleibt unangetastet.
- Detailübergabe: `handoffs/NEBULA_VIKING_LEFT_CONTROL_PANEL_HANDOFF_2026-12-05.md`.


## Timer & Wecker – gemeinsame Bedienung in sämtlichen Skins (2026-12-05)
- Weitere verbindliche Nutzeranforderung: Die Timer- und Wecker-Bedienelemente sind in jedem Skin vorhanden und müssen in **allen Skins** tatsächlich funktionieren.
- Jeder Timer-/Wecker-Button in jedem Skin wird mit derselben zentralen Implementierung verbunden. Kein Button darf auf einer alten Platzhalterseite, einer nicht verbundenen Aktion oder einer separaten skin-eigenen Implementierung verbleiben.
- Timer und Wecker sind über alle Skins hinweg zustands- und einstellungsgleich. Änderungen oder laufende Timer/Wecker müssen unabhängig davon sichtbar bzw. bedienbar sein, über welchen Skin der Nutzer zugreift.
- Zugangswege: Timer-/Wecker-Buttons in jedem Skin, Viking-Holzpanel sowie allgemeiner Bereich **Einstellungen**. Alle drei Wege verwenden denselben zentralen Funktions- und Persistenzbestand.
- Vor Abschluss der Umsetzung jeden Skin und jede zugehörige Button-Aktion einzeln inventarisieren und testen. Die Viking-Panel-Abnahme bleibt bestehen; das Panel-Design soll nicht unnötig verändert werden.


## NEBULA-Wecker – erster Implementierungsstand und CI-Korrektur (2026-12-05)
- Zentrale Wecker-Implementierung liegt in `NebulaAlarm.kt`; die Alarm-Seite des Cockpits und der allgemeine Menü-Einstieg verwenden `NebulaAlarmSettingsPanel`.
- Enthalten: Zeitwahl, einmalig oder Wochentage, Android-Klingeltonauswahl, Aktivierung/Deaktivierung, `AlarmManager`, Boot-/Zeitänderungs-Neuplanung, Vordergrunddienst mit stoppbarer Alarm-Benachrichtigung.
- Manifest ergänzt um exakte Alarm-/Boot-/Benachrichtigungs-/Foreground-Service-/Wake-Lock-Berechtigungen und Receiver/Service-Deklarationen. Android-spezifische Freigaben müssen auf dem Gerät weiterhin vom Nutzer bestätigt werden.
- Der erste CI-Lauf `47481221941` scheiterte beim Kotlin-Compile in `NebulaAlarm.kt` Zeile 268: generischer Rückgabetyp des `getParcelableExtra` beim Klingelton-Picker war nicht inferierbar. In Commit `8fd1e95398540062b6325ec9a8ee0fd431361256` wurde das API-33-typisierte `Uri`-Overload plus kompatibler Legacy-Zweig ergänzt.
- Der korrigierte Stand benötigt einen frischen CI-Build; bis ein erfolgreicher Lauf und ein realer Gerätetest vorliegen, gilt der Wecker als Implementierung in Prüfung, nicht als fertig abgenommen.


## NEBULA Sleep Timer – erste zentrale Radio-Implementierung (2026-12-05)
- Nutzerpräzisierung: Gewünscht ist ein **Internetradio-Sleeptimer**, dessen zentrale Funktion später ebenfalls im Video- und MP3-/Audio-Player verwendet wird. Es soll keine getrennten Timer pro Skin oder Player geben.
- Zentrale Implementierung neu in `app/src/main/java/de/firetvstick2k2/nebulastream/NebulaSleepTimer.kt`.
- Gemeinsamer Zustand in SharedPreferences, ein app-weiter Timer mit Dauerwahl (Stunden/Minuten und Presets), Start, Pause, Fortsetzen und Abbrechen. Ablauf wird über Android `AlarmManager` ausgelöst; Timerzustand ist persistent und wird nach Geräte-Neustart über den vorhandenen Boot-Receiver neu eingeplant.
- Timer-UI ersetzt den bisherigen Radio-Timer-Platzhalter im gemeinsamen Cockpit. Da sämtliche Skin-Timer-Buttons dieselbe `RadioCockpitPage.TIMER` öffnen, verwenden alle Skins denselben Timer.
- Timer zusätzlich als „Radio-Sleeptimer einstellen“ im allgemeinen Bereich Einstellungen erreichbar; beide Zugangswege greifen auf dieselbe zentrale Implementierung zu.
- Aktuell ist die Radio-Wiedergabe angebunden: Bei Ablauf sendet der zentrale Timer eine app-interne Stop-Broadcast-Aktion; `NebulaRadioScreen` stoppt daraufhin seinen Media3-Player. Die zentrale Schnittstelle ist für spätere Registrierung des Video- und MP3-/Audio-Players vorbereitet; diese Player sind noch nicht angebunden.
- Receiver `.NebulaSleepTimerReceiver` im Manifest registriert. Exakte Alarmplanung wird versucht; wenn Android die Berechtigung verweigert, fällt die Planung auf `setAndAllowWhileIdle` zurück und kann verzögert ausgelöst werden.
- Relevante Commits auf `development`: `f1b03373651452819903f239e4ae721cfc812a25` (Timer-Kern/UI), `13100cfd139ec8b1bde1ac417595faf1503873e9` (Slider/Scrolling), `622c403d88827f3071c4eaccf09ee81b9326ae0c` (Manifest-Receiver), `23fa18bae7d17bdf81be65acde8af9d6619df9bf` (Neustart-Neuplanung), `4cf6a4073050f739fd60616ff5e60ae4c5c5f605` (Radio-Anbindung), `bbaadd71d900e27314cc1479761331486baa909a` (Einstellungen-Einstieg).
- Noch offen: CI-Build verifizieren und anschließend am Android-Gerät Start/Pause/Fortsetzen/Abbrechen, Ablauf mit Radio-Wiedergabe, Skinwechsel, Einstellungen-Zugriff sowie Verhalten bei App-Hintergrund/Neustart testen. Video- und Audio-Player-Anbindung folgt erst in deren jeweiligen Ausbauphasen.


## Untere Hauptnavigation – Android-Inset, kompaktere Icons und MP3-Platzhalter (2026-12-05)
- Nutzerwunsch anhand des Gerät-Screenshots: Die untere Navigationsleiste darf nicht hinter der Android-Systemnavigation liegen; alle NEBULA-Schaltflächen müssen vollständig sichtbar und antippbar bleiben.
- Die untere Leiste bleibt nahe am unteren Rand des App-Inhalts. Die Haupt-Column berücksichtigt jetzt zusätzlich zu den Statusleisten-Insets auch `WindowInsets.navigationBars`, sodass der App-Inhalt oberhalb der Android-Navigationsleiste endet.
- Navigations-Icons und Labels werden kompakter gruppiert und mittig angeordnet, statt über die gesamte Bildschirmbreite verteilt zu sein.
- Neue Hauptkategorie **MP3** als leerer Platzhalter ergänzt. Sie zeigt aktuell „Noch keine MP3-Dateien vorhanden.“; Wiedergabe-/Bibliotheksfunktionen sind damit ausdrücklich noch nicht implementiert.
- Bestehende Kategorien und ihre Reihenfolge bleiben erhalten; MP3 wird als zusätzlicher Eintrag nach Player angefügt.
- Commit auf `development`: `0a47823190232e918835a1b99f048c0b9bc85218`.
- CI-Build und Gerätetest stehen noch aus. Auf dem Gerät prüfen: Android-Navigationsleiste überdeckt keine NEBULA-Buttons; alle sieben Kategorien sind erreichbar und die kompaktere Anordnung wirkt stimmig.
- `main` wurde nicht verändert.


## Persönliche Nutzung, lokale Senderlogos und Aktuell-/TV-Cache (2026-12-07)
- **Verbindliche Nutzerentscheidung:** NEBULA ist ausschließlich für den privaten Eigengebrauch des Nutzers bestimmt. Stabilität und zuverlässiger Betrieb auf seinem Samsung-Smartphone (Android 16) haben Vorrang vor allgemeiner Geräte-/Massenmarktoptimierung.
- **Senderlogo-Quelle ausgewählt:** Sammlung Nr. 3 aus der besprochenen Auswahl: `cytec/tvlogos` auf GitHub. Diese Auswahl ist verbindlich für die geplante lokale Senderlogo-Bibliothek; vor Übernahme Lizenz-/Nutzungsbedingungen und Herkunft der einzelnen Markenlogos prüfen.
- Ziel: benötigte Senderlogos möglichst fest als App-Ressourcen mitliefern, damit sie ohne externen Iconprovider sofort und zuverlässig angezeigt werden. Fehlende Logos dürfen optional einmalig geladen und lokal gecacht werden; danach bevorzugt lokale Anzeige. Robustes neutrales Fallback-Icon, wenn kein Logo vorhanden ist.
- Keine dauernden externen Iconprovider-Abfragen beim Öffnen von Aktuell, TV oder Senderlisten. Senderzuordnung bevorzugt über stabile Sender-/Kanal-IDs, kontrollierter Namensfallback nur bei Bedarf.
- **Aktuell-/TV-Inhalte:** Nutzer wünscht eine konfigurierbare Aktualisierung nach 24 Stunden oder 7 Tagen sowie eine manuelle Aktualisierung. Bereits erfolgreich geladene Inhalte bleiben lokal gespeichert und werden beim Öffnen sofort aus dem Cache angezeigt. Aktualisierung läuft im Hintergrund, wenn das gewählte Intervall abgelaufen ist oder der Nutzer manuell aktualisiert.
- Bei Netzwerk-, Quellen- oder Iconprovider-Fehlern den letzten gültigen Inhalt und lokale Logos behalten; niemals vorhandene Daten durch leere/fehlerhafte Antworten ersetzen. Zeitpunkt der letzten erfolgreichen Aktualisierung sichtbar machen.
- Performance-/Stabilitätspriorität: keine blockierenden Netzwerk-/Bildladevorgänge im UI-Thread; begrenzte parallele Downloads, Timeouts, Bildgrößen-/Cache-Limits und saubere Fehlerbehandlung. Bestehende MP3-/Radio-Wiedergabe und Visualizer nicht durch Logo-/Aktuell-Ladevorgänge beeinträchtigen.
- Diese Anforderungen sind als geplante Umsetzung festgehalten, nicht als bereits implementierte oder getestete Funktion. Ausschließlich Branch `development`; `main`, Package-ID und Lizenzsystem bleiben unangetastet.

## Vollbackup, Wiederherstellung und Senderlogos – verbindlicher nächster Arbeitsblock (2026-12-07)

### Ausgangslage und Reihenfolge
- Der Nutzer hat die aktuelle NEBULA-Version lediglich aktualisiert, keine Neuinstallation durchgeführt und keine App-Daten gelöscht.
- Die aktuelle Version funktioniert nach dem Update vorerst wieder einschließlich Visualizer-Skins; bislang wurde kein weiterer Absturz beobachtet. Ein Berechtigungszusammenhang ist eine Vermutung, keine bestätigte Ursache.
- **Vor einer sauberen Neuinstallation muss ein vollständiges Backup erstellt und dessen Wiederherstellung geprüft werden.** Bis dahin keine App-Daten löschen und keine bestehende Favoriten-/Playlist-Datenbestände überschreiben.
- Alle Arbeiten ausschließlich auf `development`; `main`, Application ID `de.firetvstick2k2.nebulastream`, Lizenzsystem und geschützte Komponenten bleiben unangetastet.

### Export-/Importumfang
1. TV-Zeitung-Favoriten: Sender-IDs und die vom Nutzer festgelegte Reihenfolge exakt erhalten (insbesondere `nebula_tv_guide` / `selected_channel_order`; Legacy-`selected_channel_ids` berücksichtigen).
2. TV-Playlisten / M3U: alle importierten Playlisten und Sender inklusive Namen, URLs, Gruppen, Logo-URLs, tvgId und Playlist-Auswahl exportieren und importieren.
3. NEBULA Live TV: die gespeicherten Live-TV-Links bzw. deren vollständige M3U-Inhalte/Einträge exportieren; beim Restore wieder importierbar machen. Vorhandene Importfunktion beibehalten.
4. Internetradio: Favoriten inklusive Sender-ID, Name, Stream-URL, Land, Sprache, Tags, Bitrate, Favicon und Reihenfolge exportieren/importieren.
5. Browser: gespeicherte Favoriten inklusive Titel, URL und Reihenfolge exportieren/importieren.
6. Berechtigungs-/App-Einstellungen nur dort sichern, wo sie sinnvoll und sicher portabel sind. Keine privaten Schlüssel, Lizenzgeheimnisse, Zugangstokens oder sonstige Secrets in ein Backup schreiben. Lizenzzustand nach bestehendem Lizenzvertrag behandeln und nicht durch Backup/Restore umgehen.

### Backup-Vertrag und Bedienung
- Ein gemeinsames, versioniertes NEBULA-Backup als Datei mit Manifest, Versionskennung, Erstellungszeitpunkt und getrennten Datenbereichen; optional zusätzlich bereichsweise Exportdateien.
- Export/Import über Android Storage Access Framework (Dateiauswahl/Teilen), damit die Datei außerhalb des App-Speichers gespeichert werden kann und eine Neuinstallation überlebt.
- Import zuerst validieren (Formatversion, JSON-Struktur, Pflichtfelder, URL-/Datengrößenlimits). Bei Fehlern keine Teilüberschreibung.
- Vor Import klar anzeigen, welche Bereiche enthalten sind und ob zusammengeführt oder ersetzt wird. Standardmäßig sichere Wiederherstellung ohne stilles Löschen vorhandener Daten; Ersetzen nur nach ausdrücklicher Bestätigung.
- Reihenfolgen und stabile IDs bewahren; Dubletten anhand stabiler IDs/URLs kontrolliert behandeln.
- Backup nach Export erneut einlesen bzw. Strukturvalidierung durchführen; Restore in Tests gegen alle fünf Datenbereiche prüfen. Keine Meldung „Backup erfolgreich“, bevor Datei vollständig geschrieben und verifiziert wurde.
- Große Live-TV-Listen effizient verarbeiten; UI nicht blockieren. Fehlerbehandlung und verständliche Statusmeldungen vorsehen.
- Cache-/EPG-Programmdaten und große temporäre Dateien getrennt bewerten: Nutzerfavoriten und Zuordnungen müssen sicher erhalten bleiben; herunterladbare Programmdaten können optional separat/erneut abrufbar sein, ohne die Senderreihenfolge zu verlieren.

### Senderlogos – direkt Teil desselben Arbeitsblocks
- Vom Nutzer ausdrücklich ausgewählte Quelle: `cytec/tvlogos` auf GitHub.
- Vor Übernahme die Repository-Lizenz sowie Rechte/Herkunft der Logos prüfen; keine ungeprüfte pauschale Übernahme.
- Häufig verwendete Logos möglichst als lokale App-Ressourcen bereitstellen; fehlende Logos optional einmalig herunterladen und lokal cachen. Lokale Anzeige bevorzugen, Fallback-Icon bei fehlendem Logo.
- Stabile Senderkennungen (z. B. tvgId) für die Logo-Zuordnung bevorzugen; kontrollierter Namens-Fallback nur, wenn nötig.
- Logo-Zuordnungen und lokale, nutzerrelevante Logo-Dateien im Backup berücksichtigen bzw. nach Restore deterministisch wiederherstellen. Keine unnötig großen, reproduzierbaren Download-Caches in das Backup packen.
- Keine wiederholten externen Iconprovider-Aufrufe beim Öffnen von Aktuell/TV/Senderlisten. Timeouts, Größenlimits, Hintergrundladen und Fehler-Fallback verwenden.
- Logos dürfen Startzeit, Aktuell-Laden, Radio/MP3 oder Visualizer nicht beeinträchtigen.

### Abnahme vor sauberer Neuinstallation
- Exportdatei liegt außerhalb des App-Speichers.
- Backup lässt sich validieren und importieren.
- Alle fünf Bereiche sind nach Restore vorhanden; TV-Zeitungsfavoriten und Browser-/Radio-Favoriten behalten ihre Reihenfolge.
- TV-M3U und NEBULA-Live-TV-Links sind wieder nutzbar.
- Logo-Zuordnungen funktionieren lokal bzw. mit Fallback.
- Erst nach bestätigter Sicherung und erfolgreichem Restore-Test darf der Nutzer die App-Daten löschen und sauber neu installieren.
- Der Nutzer priorisiert ausdrücklich Stabilität auf seinem Samsung Android 16 vor zusätzlicher Funktionsmenge.


## NEBULA VIKING – echtes Vollbild und vollständiges Motiv (2026-12-10)
- Nutzer meldet im Personal APK, dass der Viking-Cockpit-Skin nicht mehr vollflächig dargestellt wird; oben links erscheint „NEBULA VIKING“, oben rechts eine Uhrzeit. Das Motiv der DJane/Lady ist oben am Kopf beschnitten.
- Gewünschtes Verhalten: Viking-Ansicht ohne Cockpit-Kopfzeile (Titel, Uhr und Schließen-Schaltfläche), Visualisierung über die gesamte Cockpit-Fläche; das vollständige Video-/Artwork-Motiv muss sichtbar bleiben.
- Umsetzung: NEBULA VIKING wird wie die Vollbild-Artwork-Ansicht behandelt: keine Cockpit-Außenabstände, keine Kopfzeile/Uhr, Visualizer erhält die volle verfügbare Fläche. Viking-Video-Player verwendet RESIZE_MODE_FIT statt ZOOM, damit das Motiv nicht durch Zoom-Cropping abgeschnitten wird. Falls Seitenverhältnis abweicht, sind dezente schwarze Letterbox-Ränder dem Abschneiden des Motivs vorzuziehen.
- Das linke Viking-Control-Panel bleibt als Bedien-Overlay erhalten; Share Edition und andere Skins sollen unverändert bleiben.
- CI-Ergebnis und echter Gerätetest nach dem nächsten Build separat dokumentieren.
