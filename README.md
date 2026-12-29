# Rocky Media Center

Ehemals **NEBULA Stream**. Eigenständiges Android-Mediacenter mit Kotlin, Jetpack Compose und Media3. Da bereits andere Medien-Apps Nebula heißen, erhält unser gemeinsames Projekt den neuen Namen **Rocky Media Center**.

## Funktionen

- Live-TV, M3U-Dateien und URL-Listen, Senderkategorien und TV-Zeitung.
- Internetradio mit Favoriten, Wecker und Sleep-Timer; MP3-Player mit Equalizer, Bass-Lab, Albumcover, Playlists und Widgets.
- Originale Skins (Viking, Skull u. a.) und drei zusätzliche Retro-Visualisierungen: RETRO LCD, ANALOG RMS und CRT SCOPE.
- DivX-Videoplayer mit Media3 und LibVLC-Ausweichweg, lokale Videothek mit Filmregalen, manuellen und erkannten Covers, Suche und Weiterschauen ohne Kopie der Filme.
- E-Book-Regal, Browser mit lokaler DOM-Ansicht und Suche/Kopieren/TXT-Export, Commander-Dateimanager und Archive.
- Integrierter Browser: frei wählbare Startseite, optionales Merken der letzten Webseite (Standard EIN), direkte Favoritenliste im Browser-Menü. Nur die URL wird wiederhergestellt, keine Cookies oder Formular-/Tab-Sitzung. Automatischer Start bleibt aus, wenn die bisherige Zertifikatsprüfung-Aus-Option aktiv ist.
- Übersichtlich gruppierte Einstellungen; gespeicherte M3U-Listen umbenennen.
- Personal enthält zusätzlich den getrennten privaten Bereich, interne Mediavorschauen und eigene M3U-Verwaltung. Share enthält diesen Bereich nicht.
- Zehn Sprachkataloge: Deutsch, Englisch, Französisch, Arabisch, Türkisch, Amharisch, Russisch, Tschetschenisch, Persisch und Lettisch.

## Editionen und Aktualisierung

| Edition | APK |
| --- | --- |
| Share | `Rocky-Media-Center-Share.apk` |
| Personal | `Rocky-Media-Center-Personal.apk` |

**Version 1.2 / versionCode 3**. Bestehende Installationen der jeweils gleichen Edition von NEBULA Stream sollen durch eine normale Aktualisierung erhalten bleiben. **Nicht deinstallieren.** Die Anwendungs-ID `de.firetvstick2k2.nebulastream`, die vorhandene Release-Signaturkonfiguration, Lizenz-/TSL1-Identität, App-Datenpfade, Backupformate und Widget-/Komponenten-IDs bleiben unverändert. Share und Personal teilen die technische Anwendungs-ID und können deshalb nicht gleichzeitig im selben Android-Profil installiert werden.

Der automatische Build prüft zusätzlich jede signierte APK auf Paket-ID, Versionscode, sichtbaren Editionsnamen und vorhandene Signatur. Die Übereinstimmung der beiden aktuellen Signaturzertifikate wird geprüft; die reale Aktualisierung einer bereits installierten früheren APK muss am Gerät getestet werden. Kein automatischer Geräteflash.

Originale Grafiken, Videos und App-Symbol bleiben erhalten. Historische technische Pfade (z. B. `Downloads/NEBULA`), Dateiformate und Schlüssel werden nicht umbenannt, damit vorhandene Daten und Sicherungen weiterverwendet werden können.

## Build und Entwicklung

- Android 8 (API 26) oder neuer; Android SDK 36.1, Gradle 9.6.0.
- `:app` – Android-Anwendung, `.github/workflows/android.yml` – automatischer CI-Build und signierte Entwicklungsreleases, `handoffs/` – Dokumentation.
- Öffentliche [Entwicklungsreleases](https://github.com/music4ever2026-collab/Nebula2026/releases). Alte NEBULA-Releases bleiben unverändert; die bestehenden Tags `nebula-run-…` werden aus Kompatibilitätsgründen weiter genutzt.
- Ausschließlich Branch `development`. `main` bleibt unangetastet, solange Andre nicht ausdrücklich „Please Main überschreiben“ sagt. Keine manuell ausgelösten Builds oder Gerätetests durch den Assistenten. Automatisch ausgelöste CI-Ergebnisse werden überprüft.
- Öffentlicher Entwicklungsstand: Android #1486 verifiziert vor Umbenennung; der neue Marken-Build folgt. Reale Geräteabnahme, Codecs, Radio/MP3, Vorschauen, M3U, Browser-Export und Upgrade bleiben getrennte Tests.

Die ursprüngliche Referenz `firetvstick2k2-afk/NEBULA` und der bestehende Repositoryname bleiben unangetastet. Historische Dokumentation darf weiterhin den damaligen Namen enthalten.

Entwickelt gemeinsam von Andre Schlüter und Robo-Rocky. 🤝


### M3U-Export (26.12.2026)
- [x] Gespeicherte TV-/Radio-M3U-Playlisten als portable UTF-8-M3U-Datei direkt aus der lokalen Bibliothek exportieren, auch ohne ursprüngliche Import-URL. Die Liste bleibt unverändert; mehrere gespeicherte Quellen werden als einzelne Einträge ausgegeben; Namen, Gruppen, Logo, TVG-ID/-Typ und Stream-Adressen werden übernommen (Steuerzeichen und Anführungszeichen in Metadaten normalisiert).
- [x] Ziel durch System-Dateidialog wählen; Hinweis auf möglicherweise enthaltene Zugangsdaten. Kein erneuter Netzwerkabruf; kein automatischer Upload; private Playlist-Verwaltung bleibt getrennt.
- [x] Begrenzte, dateibasierte Ausgabe und synthetische Export-/Import-Tests ergänzt.
- [ ] Automatische CI und echter Export-/Reimport-Test am Gerät prüfen. Es können nur bereits gespeicherte Stream-Adressen exportiert werden, nicht verloren gegangene ursprüngliche Listen-URLs oder nicht gespeicherte Zusatzheader. Abgelaufene Links werden durch Export nicht erneuert.

### Übersicht: Schließen-Knopf sichtbar (26.12.2026)
- [x] Andre bestätigt Android #1488 M3U-Export und -Import am Samsung. Screenshot des Privatbereichs zeigt unten abgeschnittenen Schließen-Knopf wegen doppelter Hinweise; er wollte die Korrektur erst nach lauffähiger Windows-Version. Windows #133 Personal startet nachweislich am PC (Screenshot 08:19 MEZ).
- [x] Personal-Übersicht erhält eine begrenzte, gewichtete vertikale Scrollfläche für Kopfzeile, Backup, Kategorien, private M3U, vorhandene Schnellzugriffe und Status. Der Schließen-Knopf sitzt unabhängig davon fest unter der Scrollfläche innerhalb der Systemleisten-Paddings. Kein gewichteter Leerraum innerhalb des Scrollbereichs.
- [x] Nur ein kurzer Speicherhinweis, kein doppelter Anfangsstatus; tatsächliche Backup-/Dateioperationen melden weiterhin ihren Status. Speicherhinweis und Schließen-Knopf in zehn Personal-only Sprachkatalogen. Unveränderte Kategorie-Listen, Aktionen, Schließen-/Datei-/Backup-Logik, Datenpfade und Signaturen.
- [ ] Automatische CI und echter S22-Layout-/Scrolltest mit großer Schrift und Querformat.
