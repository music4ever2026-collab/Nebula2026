# NEBULA2026 – UI- und Querformat-Überarbeitung

**Datum:** 20.12.2026  
**Repository:** `music4ever2026-collab/Nebula2026`  
**Arbeitsbranch:** `development`  
**Baseline vor diesem Handoff:** `5b951e5f6f19a49c302c0bfe070c38a2ae1367fb`

> Dieses Dokument sammelt die vom Nutzer bestätigten UI-Änderungen. Die Implementierung erfolgt gebündelt nach Prüfung der jeweiligen aktuellen Quelldateien und Blob-SHAs. Dieses Dokumentations-Commit allein ändert keinen App-Code.

## Verbindliche Arbeitsregeln

- Ausschließlich `development`; `main` bleibt unangetastet.
- Package Name / Application ID `de.firetvstick2k2.nebulastream` nicht ändern.
- Lizenzsystem, TSL1, Licence Studio, Product Claim, Topf-Secret-Admin-Aktivierung und Ephemeriden-Engine nicht verändern.
- Vor jeder Codeänderung aktuellen Dateiinhalt und Blob-SHA abrufen.
- Änderungen sinnvoll bündeln und dokumentieren.
- **Keine Builds und keine GitHub Actions starten.** Der Nutzer führt Builds selbst aus.
- Build-/Teststatus nur nach tatsächlicher Prüfung melden.

## Arbeitsblock A – bestätigte UI-Korrekturen

Alle Punkte sind Anforderungen und noch nicht als implementiert zu betrachten.

### 1. eBook Reader

- [ ] Querformat als echtes Buch-Doppelseitenlayout: linke und rechte Buchseite nebeneinander.
- [ ] Der Textfluss soll passend auf zwei Seiten verteilt werden; nicht einfach eine Hochformatseite unverändert auf links kopieren. Je nach Inhalt darf der Seitenumbruch den Text sinnvoll über die Doppelseite verteilen.
- [ ] Querformat-Lesemodus ohne Statusleiste, Android-Navigationsleiste und NEBULA-Untermenü.
- [ ] Bücherregal um zwei zusätzliche Regalreihen erweitern.
- [ ] Ungefähr vier Bücher pro Reihe; Buchabmessungen harmonisieren, damit die Cover nicht schmal und langgezogen erscheinen.
- [ ] Cover-Vorderseite bevorzugen, wenn im Buch vorhanden. Keine Rückseite und kein beliebiges Innenbild als Cover verwenden; bei fehlendem Cover eine passende Titel-/Autor-Ersatzdarstellung.

### 2. Explorer – kompakte Kopfzeile (Hoch- und Querformat)

- [ ] Hamburger-Menü und NEBULA-Explorer-Titel in der Hauptzeile beibehalten.
- [ ] Aktionen **Speicher**, **iADB**, **Kacheln** und **Drei-Punkte-Menü** in die Hauptzeile integrieren.
- [ ] Zusätzliche Überschriftenzeilen „EXPLORER“ und „Dateiverwaltung“ entfernen, damit der Dateibereich höher/größer wird.
- [ ] Gleiches Verhalten und Layoutprinzip im Querformat.

### 3. Aktuell / TV-Zeitung

- [ ] Die Zusatzzeilen „TV-ZEITUNG“ und „Dein Fernsehprogramm“ sowie die Schließen-Aktion entfernen.
- [ ] Programmansicht nach oben rücken.
- [ ] Senderlogos, Programmkacheln und Texte größer und besser lesbar darstellen.
- [ ] Weniger Sender gleichzeitig auf dem Bildschirm sind ausdrücklich in Ordnung, wenn dadurch Inhalte deutlich größer werden.
- [ ] Gleiches Prinzip im Querformat; Hochformat darf nicht regressieren.

### 4. Radio

- [ ] Reihenfolge der Inhalte: **Player → Suche → Favoriten**.
- [ ] Zusätzliche Überschrift „Radio“ und oberer doppelter Vollbildknopf entfernen.
- [ ] Den bereits im Player vorhandenen Vollbildknopf beibehalten.
- [ ] Layout auch im Querformat passend gestalten.

### 5. MP3-Player und Musikbibliothek

- [ ] Im Player die zweite Überschriftenebene „NEBULA MUSIC / MP3 PLAYER“ entfernen.
- [ ] Die Aktionen **Cover** und **Bibliothek** rechts in die obere Hauptzeile verschieben.
- [ ] In der Bibliothek die zweite Überschriftenebene „MUSIK-KARTEI / Bibliothek“ entfernen.
- [ ] Die Bibliotheksaktion in die obere Hauptzeile integrieren.
- [ ] Gewonnenen vertikalen Platz dem eigentlichen Inhalt geben; Hoch- und Querformat berücksichtigen.

### 6. DivX

- [ ] Gleiches kompaktes Kopfzeilenprinzip wie bei den anderen Modulen.
- [ ] Die Modulüberschrift „NEBULA DIVX / VIDEOORDNER“ nicht als zusätzliche Inhaltszeile unter der Hauptzeile wiederholen.
- [ ] Info- und Aktualisieren-Aktionen sinnvoll in der Hauptzeile platzieren.
- [ ] Hoch- und Querformat berücksichtigen.

### 7. Discovery

- [ ] Zweite Überschriftenebene „NEBULA DISCOVERY / Doküs, Reportagen & mehr entdecken“ entfernen.
- [ ] Schließen-Aktion entfernen; die Modulnavigation übernimmt den Wechsel.
- [ ] Suchfeld und Themenauswahl bleiben gut erreichbar.
- [ ] Hoch- und Querformat berücksichtigen.

### 8. Browser

- [ ] Startseitenüberschrift **„NEBULA“** in **„Startseite“** umbenennen.
- [ ] Text „Was möchtest du finden?“ entfernen, da das Suchfeld bereits den Zweck erklärt.
- [ ] Darstellungsfehler korrigieren, bei dem der untere Teil von Webseiten im Browserfenster abgeschnitten/zu stark gezoomt erscheint (Beispiel Google-Seite; Buchstabenunterlängen wie g und p müssen vollständig sichtbar sein).
- [ ] Die vom Nutzer ausdrücklich ausgenommene Anpassung beim Einblenden der Tastatur **nicht** vornehmen; aktuelles Verhalten in diesem Punkt unverändert lassen.

### 9. Privater Bereich – Videoplayer

- [ ] Hochkant aufgenommene Videos müssen nach Drehung ins Querformat vollständig sichtbar bleiben.
- [ ] Seitenverhältnis respektieren und den Bildinhalt passend einpassen, statt nur einen vergrößerten mittleren Ausschnitt zu zeigen.
- [ ] Verhalten im Hochformat erhalten.

## Arbeitsblock B – ausdrücklich zurückgestellt

### Norton-Commander-Modus für den Explorer im Querformat

**Nicht zusammen mit Arbeitsblock A implementieren.** Zuerst A umsetzen und vom Nutzer testen lassen. Danach als separater Entwicklungsschritt:

- [ ] Explorer im Querformat als echtes Vollbild ohne Android-Status-/Navigationsleiste und ohne NEBULA-Untermenü.
- [ ] Zwei Dateifenster nebeneinander, klassisch am Norton Commander orientiert.
- [ ] Gut lesbare, größere Schrift, klare Dateizeilen und deutliche Ordnersymbole.
- [ ] Aktives Fenster klar hervorheben; beide Fenster unabhängig navigierbar.
- [ ] Markierungen pro Fenster erhalten, auch wenn zwischen den Fenstern gewechselt wird.
- [ ] Kopieren: links markierte Dateien/Ordner werden in den rechts geöffneten Zielordner kopiert; bei umgekehrter Aktivität funktioniert es ebenso in Gegenrichtung.
- [ ] Verschieben analog zur Quell-/Ziel-Fensterlogik.
- [ ] Mehrfachauswahl unterstützen.
- [ ] Bei Namenskonflikten verständliche Rückfrage anbieten.
- [ ] Bestehende Speicher-, SAF- und iADB-Funktionen erhalten.

## Vorgesehene Reihenfolge

1. [x] Änderungswünsche aus Nutzerfeedback gesammelt und als Handoff dokumentiert.
2. [ ] Betroffene Dateien für Arbeitsblock A einzeln vollständig abrufen und Blob-SHAs prüfen.
3. [ ] Änderungen in logisch zusammengehörigen Gruppen umsetzen.
4. [ ] Codeänderungen und diesen Handoff gemeinsam aktualisieren; erledigte Punkte abhaken, offene Punkte klar stehen lassen.
5. [ ] Commit ausschließlich auf `development`; keine Builds/Actions auslösen.
6. [ ] Nutzer baut und testet; gemeldete Ergebnisse anschließend dokumentieren.
7. [ ] Erst nach Abnahme von Arbeitsblock A den Norton-Commander-Modus (Arbeitsblock B) beginnen.

## Technische Baseline / zunächst relevante Dateien

Die folgenden Dateien wurden am Baseline-Branch-Head identifiziert; vor jeder Änderung müssen Inhalt und Blob-SHA erneut direkt abgerufen werden:

- `MainActivity.kt` – Navigation, TV-Zeitung und Modulrahmen
- `DiscoveryScreen.kt`
- `NebulaBrowserScreen.kt`
- `NebulaDivxScreen.kt`
- `NebulaMp3Widget.kt`
- `NebulaMusicPlayerScreen.kt`
- `NebulaMusicLibraryScreen.kt`
- `RadioScreen.kt`
- `NebulaPlayerScreen.kt` und `PrivateSpaceActivity.kt` – privater Videoplayer / Wiedergabe
- `NebulaEbookReaderScreen.kt`
- `NebulaExplorerScreen.kt`

Keine Änderungen an Lizenz-/TSL1-/Product-Claim-/Ephemeriden-Komponenten im Rahmen dieses Arbeitsblocks.
