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
- **Build-/Actions-Regel nach Repository-Sichtbarkeit:** In öffentlichen Repositories dürfen konfigurierte GitHub Actions regulär durch Commits laufen. In privaten Repositories keine Builds/Actions starten, damit die knappen Build-Minuten gespart werden. Manuelle Workflow-Starts oder Reruns nur nach ausdrücklicher Freigabe.
- Build-/Teststatus nur nach tatsächlicher Prüfung melden.

## Arbeitsblock A – bestätigte UI-Korrekturen

Status: Teilumsetzung auf development; siehe Häkchen und offene Punkte.

### 1. eBook Reader

- [ ] Querformat als echtes Buch-Doppelseitenlayout: linke und rechte Buchseite nebeneinander.
- [ ] Der Textfluss soll passend auf zwei Seiten verteilt werden; nicht einfach eine Hochformatseite unverändert auf links kopieren. Je nach Inhalt darf der Seitenumbruch den Text sinnvoll über die Doppelseite verteilen.
- [ ] Querformat-Lesemodus ohne Statusleiste, Android-Navigationsleiste und NEBULA-Untermenü.
- [x] Bücherregal um zwei zusätzliche Regalreihen erweitern (jetzt fünf Reihen).
- [x] Vier Bücher pro Reihe; Buchabmessungen angepasst, damit die Cover weniger schmal wirken.
- [ ] Cover-Vorderseite bevorzugen, wenn im Buch vorhanden. Keine Rückseite und kein beliebiges Innenbild als Cover verwenden; bei fehlendem Cover eine passende Titel-/Autor-Ersatzdarstellung.

### 2. Explorer – kompakte Kopfzeile (Hoch- und Querformat)

- [ ] Hamburger-Menü und NEBULA-Explorer-Titel in der Hauptzeile beibehalten.
- [ ] Aktionen **Speicher**, **iADB**, **Kacheln** und **Drei-Punkte-Menü** in die Hauptzeile integrieren.
- [x] Zusätzliche Überschriftenzeilen „EXPLORER“ und „Dateiverwaltung“ im kompakten Explorer-Kopf entfernt.
- [ ] Aktionen Speicher, iADB, Kacheln und Drei-Punkte-Menü in die globale NEBULA-Hauptzeile verschieben.
- [ ] Kopfzeilenverhalten in Hoch- und Querformat vereinheitlichen.
- [ ] Gleiches Verhalten und Layoutprinzip im Querformat.

### 3. Aktuell / TV-Zeitung

- [x] Die Zusatzzeilen „TV-ZEITUNG“ und „Dein Fernsehprogramm“ sowie die Schließen-Aktion entfernt.
- [x] Programmansicht durch Entfernen der Überschrift nach oben gerückt.
- [x] Senderlogos, Programmzeilen und Programmtitel vergrößert; Zeilenhöhe erhöht.
- [ ] Weniger Sender gleichzeitig auf dem Bildschirm sind ausdrücklich in Ordnung, wenn dadurch Inhalte deutlich größer werden.
- [ ] Gleiches Prinzip im Querformat; Hochformat darf nicht regressieren.

### 4. Radio

- [x] Reihenfolge der Inhalte: **Player → Suche → Favoriten**.
- [x] Zusätzliche Überschrift „Radio“ und oberer doppelter Vollbildknopf entfernt; der Vollbildknopf im Player bleibt.
- [ ] Den bereits im Player vorhandenen Vollbildknopf beibehalten.
- [ ] Layout auch im Querformat passend gestalten.

### 5. MP3-Player und Musikbibliothek

- [x] Im Player die zweite Überschriftenebene „NEBULA MUSIC / MP3 PLAYER“ entfernt.
- [ ] Die Aktionen **Cover** und **Bibliothek** rechts in die globale NEBULA-Hauptzeile verschieben (aktuell noch in der Player-Kopfzeile).
- [x] In der Bibliothek die zweite Überschriftenebene „MUSIK-KARTEI / Bibliothek“ entfernt.
- [ ] Die Bibliotheksaktion in die globale NEBULA-Hauptzeile integrieren (aktuell bleibt sie im Bibliothekskopf).
- [ ] Gewonnenen vertikalen Platz dem eigentlichen Inhalt geben; Hoch- und Querformat berücksichtigen.

### 6. DivX

- [ ] Gleiches kompaktes Kopfzeilenprinzip wie bei den anderen Modulen.
- [x] Die Modulüberschrift „NEBULA DIVX“ als zusätzliche Zeile entfernt; der aktuelle Ordnername bleibt sichtbar.
- [ ] Info- und Aktualisieren-Aktionen sinnvoll in der Hauptzeile platzieren.
- [ ] Hoch- und Querformat berücksichtigen.

### 7. Discovery

- [x] Zweite Überschriftenebene „NEBULA DISCOVERY / Doküs, Reportagen & mehr entdecken“ entfernt.
- [x] Schließen-Aktion entfernt; die Modulnavigation übernimmt den Wechsel.
- [ ] Suchfeld und Themenauswahl bleiben gut erreichbar.
- [ ] Hoch- und Querformat berücksichtigen.

### 8. Browser

- [x] Startseitenüberschrift **„NEBULA“** in **„Startseite“** umbenannt.
- [x] Text „Was möchtest du finden?“ entfernt.
- [ ] Darstellungsfehler bei abgeschnittenen Webseiten-Inhalten (z. B. g-/p-Unterlängen) noch untersuchen und korrigieren. Die ausdrücklich ausgenommene Tastatur-/Resize-Änderung bleibt unberührt.
- [ ] Die vom Nutzer ausdrücklich ausgenommene Anpassung beim Einblenden der Tastatur **nicht** vornehmen; aktuelles Verhalten in diesem Punkt unverändert lassen.

### 9. Privater Bereich – Videoplayer

- [ ] Hochkant aufgenommene Videos müssen nach Drehung ins Querformat vollständig sichtbar bleiben (noch offen).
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


## Umgesetzt in der ersten Code-Runde

- [x] Browser-Startseite: Bezeichnung Startseite, Erklärungstext entfernt.
- [x] Discovery: redundanter Titelblock und Schließen-Aktion entfernt.
- [x] DivX: redundante Modulüberschrift entfernt.
- [x] Reader-Regal: fünf Reihen mit vier Büchern pro Reihe; Buchabmessungen angepasst.
- [x] Radio: Player → Suche → Favoriten; doppelter oberer Titel-/Vollbildblock entfernt.
- [x] MP3-Player: redundante Überschriftenzeile entfernt; Cover- und Bibliotheksaktionen bleiben vorerst in der Player-Kopfzeile.
- [x] Musikbibliothek: redundanter Titelblock entfernt; Zurück- und Playlist-Aktion bleiben erhalten.
- [x] Explorer: redundante Titelzeilen im kompakten Kopf entfernt.
- [x] Aktuell/EPG: Titel-/Schließen-Zeile entfernt; Senderlogos, Programmzeilen und Programmtitel vergrößert.
- [ ] Noch offen: EPUB-/PDF-Doppelseitenlayout und immersive Reader-Ansicht.
- [ ] Noch offen: Cover-Vorderseiten-Erkennung für EPUB/PDF.
- [ ] Noch offen: globale Kopfzeilenaktionen für Explorer/MP3/Bibliothek/DivX.
- [ ] Noch offen: Browser-Webseiten-Clipping und privater Videoplayer im Querformat.
- [ ] Noch offen: vollständige Sichtprüfung aller Module in beiden Orientierungen.

## Buildfehler und Korrektur – Run #1299

- [x] Fehlerursache im EPG identifiziert: `EpgSettingsScreen` verwendete `landscape`, obwohl die Variable in dieser Funktion nicht definiert ist.
- [x] Korrektur: Sender-Schriftgröße dort wieder auf `17.sp` gesetzt; die separate Querformat-Logik in `EpgScreen` bleibt unverändert.
- [x] Dokumentationsregel präzisiert: Actions in öffentlichen Repositories zulässig; private Repositories bleiben zum Sparen von Build-Minuten ohne Builds/Actions, sofern nicht ausdrücklich freigegeben.
- [ ] Nutzer soll den automatisch gestarteten Run prüfen und das Ergebnis zurückmelden.

## Code-Commits dieser Runde

- 283f37d2b7a2219f981737252133527795eca273 – Browser-Startseite
- 7d741b699b5160b5316838d7ea92b722b8e7001c – Discovery
- 1f1f720723c9d72c614e7abf980b98fd903a8c5f – DivX
- 0e827a68abc81b17fd0ce1ace94badb9588ebbec – Reader-Regal
- eb17101885facd4ae0a602ddf877951eab60031b – Radio-Reihenfolge
- cf2747d6aac1a3912ec0c399334d5ec195592847 – Radio-Kopf
- cda5d2e1a995a0274e25acf3b412a3622e34ca89 – MP3-Player
- 01389c0b26c6117bc57a50f0cb2e7b1d27ec1b2e – Musikbibliothek
- c323b8192d95120240f455d3f5febd9d14fa9361 – Explorer-Kopf
- 2ef77890e05ac270eb30663c4f003233c034a6bb – Aktuell/EPG

## Vorgesehene Reihenfolge

1. [x] Änderungswünsche aus Nutzerfeedback gesammelt und als Handoff dokumentiert.
2. [x] Betroffene Dateien für die erste Code-Runde einzeln abrufen und Blob-SHAs prüfen.
3. [ ] Offene Punkte aus Arbeitsblock A in weiteren Code-Runden umsetzen.
4. [x] Codeänderungen und Handoff gemeinsam dokumentiert; erledigte Punkte abgehakt, offene Punkte stehen gelassen.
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

## Nutzerfeedback nach erfolgreichem Run – Korrekturrunde 2

Screenshots vom Nutzer zeigen, dass die erste UI-Runde zwar redundante Überschriften entfernt hat, die zugehörigen Aktionszeilen aber weiterhin in den Modulen stehen. Dadurch entstand kaum nutzbarer Platz. Folgende Punkte sind deshalb weiterhin offen und ausdrücklich **nicht** als erledigt zu markieren:

- [ ] **Browser:** Unterlängen von „g“, „p“ sowie vermutlich „q“ und „y“ im Adressfeld werden abgeschnitten. Ursache im aktuellen Code: das `OutlinedTextField` ist fest auf `48.dp` begrenzt. Erste gezielte Korrektur: Mindesthöhe auf `56.dp`, vertikales Innenpadding und explizite Zeilenhöhe setzen. Auf dem Gerät prüfen, ob der interne Textcontainer weiterhin clippt.
- [ ] **DivX:** Die Zeile „VIDEOORDNER“ ist weiterhin sichtbar; Info- und Aktualisieren-Aktionen sitzen noch im eigenen Modul-Header. Gewünschtes Ziel: Titelzeile entfernen und Aktionen rechts in die gemeinsame NEBULA-Kopfzeile verlagern. Bei geöffnetem Unterordner muss die Zurück-Navigation erhalten bleiben.
- [ ] **MP3:** Cover-/Skin-Umschaltung und Bibliotheksaktion stehen weiterhin in einer eigenen oberen Zeile. In die globale NEBULA-Kopfzeile verschieben, ohne Player-Funktionen zu verlieren.
- [ ] **Explorer:** Speicher, iAdb, Kacheln und Sortier-/Drei-Punkte-Menü sind noch im Modul angeordnet (Hoch- und Querformat mit getrennten Layoutzweigen). In die globale Kopfzeile integrieren; Fenster-spezifische Navigation und Dateibefehle bleiben beim jeweiligen Dateifenster.

### Umsetzung dieser Korrekturrunde

- [x] Browser-Adressfeld: feste 48-dp-Höhe entfernt; Mindesthöhe, vertikales Innenpadding und Zeilenhöhe ergänzt.
- [ ] Browser-Unterlängen auf realem Gerät verifizieren.
- [ ] DivX-, MP3- und Explorer-Aktionen tatsächlich in die globale Kopfzeile verschieben.
- [ ] Nach Nutzerprüfung die vier Punkte einzeln abhaken; keine optische Änderung allein als erledigt werten.


## Globale Modul-Kopfzeile – Umsetzung in Etappen (21.12.2026)

Ziel: Die bisherigen Modul-Aktionszeilen werden in die globale NEBULA-Kopfzeile verlagert. Die vorhandenen Aktionen und ihr Verhalten müssen erhalten bleiben; Hoch- und Querformat werden gemeinsam berücksichtigt.

- [x] Aktuellen Stand auf `development` und Blob-SHAs der betroffenen Dateien geprüft.
- [x] Gemeinsame Registry für modulgebundene Kopfzeilenaktionen angelegt.
- [x] Globale NEBULA-Kopfzeile so erweitert, dass sie Aktionen des aktiven Moduls anzeigen kann.
- [ ] DivX: Ordner-Zurück, Info und Aktualisieren anbinden; „VIDEOORDNER“ entfernen.
- [ ] MP3: Cover-/Skin-Umschaltung und Bibliothek öffnen in die globale Kopfzeile verlagern.
- [ ] Musikbibliothek: kontextabhängiges Zurück und Playlist-Verwaltung global anbinden.
- [ ] Explorer: Speicherzugriff, iADB/Root-Auswahl, Kachel-/Listenansicht und vollständiges Sortiermenü global anbinden.
- [ ] Alte lokale Aktionszeilen in allen betroffenen Modulen entfernen.
- [ ] Hoch- und Querformat sowie Modulwechsel auf korrekte Aktionen und Menüverankerung prüfen.
- [ ] Automatische GitHub-Runs nach den Code-Etappen beobachten; Zwischenabbrüche/Fehler beheben.
- [ ] Abschließenden automatischen Run nach Fertigstellung prüfen und Ergebnis dokumentieren.
- [ ] Nutzerseitiger Geräte-/Orientierungstest steht nach Bereitstellung noch aus.

**Arbeitsregel für diese Etappe:** Commits erfolgen ausschließlich auf `development`. Automatische Actions dürfen durch Commits anlaufen und bei Zwischenständen fehlschlagen; es werden keine manuellen Builds oder Workflow-Starts ausgelöst.


### Etappe 2 – DivX und Musikaktionen in der globalen Kopfzeile

- [x] DivX: Zurück (nur bei geöffnetem Unterordner), Codec-Info und Aktualisieren in globale Kopfzeile verlagert.
- [x] DivX: lokale Aktions-/Ordnerüberschrift entfernt; „VIDEOORDNER“ wird nicht mehr als Modulzeile angezeigt.
- [x] MP3: Cover-/Skin-Umschaltung und Bibliothek öffnen in globale Kopfzeile verlagert; persistenter Umschaltzustand bleibt im Player.
- [x] Musikbibliothek: kontextabhängiges Zurück und Playlist-Verwaltung in globale Kopfzeile verlagert.
- [x] Lokale Aktionszeilen von DivX, MP3 und Musikbibliothek entfernt.
- [ ] Nutzerseitige Funktions- und Orientierungskontrolle nach Abschluss.


### Etappe 3 – Explorer-Aktionen in der globalen Kopfzeile

- [x] Speicherzugriff / SAF-Fallback in die globale Kopfzeile verlagert.
- [x] iADB verbinden bzw. erreichbare Root-Verzeichnisse öffnen in die globale Kopfzeile verlagert.
- [x] Kachel-/Listenansicht in die globale Kopfzeile verlagert.
- [x] Vollständiges Sortiermenü (Name, Datum, Größe, Typ, absteigend, Ordner zuerst) in der globalen Kopfzeile verankert.
- [x] Doppelte Werkzeugleisten für Hoch- und Querformat entfernt; die Aktionen verwenden dieselben Zustände und Handler.
- [ ] Hoch-/Querformat und Menüposition auf dem Gerät prüfen.


## Korrekturrunde nach Run #1304 und Explorer-Feedback (21.12.2026)

- [x] Ursache von Run #1304 anhand des Actions-Logs bestätigt: `NebulaBrowserScreen.kt` übergab `contentPadding` an die ältere `OutlinedTextField(value, onValueChange)`-Überladung; dieser Parameter ist in der verwendeten Material3-Version nicht vorhanden.
- [x] Nicht unterstützten Parameter entfernt; Mindesthöhe von 56 dp und Zeilenhöhe 21 sp bleiben erhalten, damit die Text-Unterlängen im Adressfeld ausreichend Platz bekommen.
- [x] Versteckten Sechsmal-Tipp-Auslöser aus dem leeren rechten Kopfzeilenbereich entfernt.
- [x] Sechsmal-Tipp-Auslöser auf den sichtbaren Schriftzug **„Explorer“** neben NEBULA verlegt; nur in der Personal Edition und nur im Explorer aktiv.
- [x] Bestehender 2,2-Sekunden-Zeitablauf, Zähler-Reset, Diagnoseprotokollierung und Öffnen des bestehenden VaultGateActivity-Ziels beibehalten.
- [ ] Automatischen GitHub-Actions-Run nach diesem Commit vollständig abwarten und Ergebnis prüfen.
- [ ] Auf dem Gerät kontrollieren: sechs zügige Tipps direkt auf „Explorer“ öffnen den privaten Bereich; Tipps auf den übrigen Kopfzeilenbereich lösen ihn nicht aus.
- [ ] Browser-Adressfeld auf dem Gerät auf abgeschnittene Unterlängen prüfen.

**Run #1304 – bestätigte Ursache:** Kotlin meldete `No parameter with name 'contentPadding' found` sowie dadurch folgende Überladungs-/Argumentfehler in Zeile 211. Beide Varianten (`compileShareDebugKotlin` und `compilePersonalDebugKotlin`) waren betroffen. Die Korrektur ist auf die tatsächlich unterstützte API begrenzt; keine Änderung an Package Name, Application ID, Lizenzierung, TSL1, Product Claim oder Ephemeriden-Engine.


## Feinschliff nach erfolgreichem Gerätetest (21.12.2026)

- [x] Nutzer bestätigt: Explorer-Aktionen und Funktionen aus der vorigen Runde funktionieren auf dem Gerät vollständig.
- [x] Run #1305 für Commit `0e2a54727cbf81052fa84ef1f2f9e48584a03142` erfolgreich abgeschlossen.
- [x] Browser-Adressfeld startet leer; der Platzhalter zeigt wie das Startseiten-Suchfeld **„Suchen“** statt `about:blank`.
- [x] Beim Zurückkehren zur Startseite und nach dem Löschen der Browserdaten wird das Adressfeld ebenfalls geleert; die WebView lädt weiterhin `about:blank` im Hintergrund.
- [x] Explorer-Kopfzeilenaktionen (Speicher, iADB, Kachel-/Listenansicht, Sortiermenü) auf kompakte 36-dp-Tippflächen gesetzt, damit der Titel **„Explorer“** vollständig sichtbar bleibt.
- [ ] Neuen automatischen Actions-Run abwarten und Ergebnis prüfen.
- [ ] Nutzerseitig prüfen, ob alle vier kompakten Explorer-Schaltflächen weiterhin bequem bedienbar sind und der vollständige Titel sichtbar ist.



## Neue Idee – NEBULA Reader: integrierte kostenlose eBook-Bibliothek (21.12.2026)

**Status: Idee aufgenommen, noch nicht implementiert.** Der Nutzer möchte neben dem persönlichen Bücherregal eine separate NEBULA-Seite zum Entdecken und Hinzufügen deutschsprachiger kostenloser eBooks.

### Gewünschtes Bedienkonzept

- [ ] Im freien Bereich oben rechts auf der Reader-Regalansicht einen gut sichtbaren Button **„Bibliothek“** ergänzen.
- [ ] Der Button öffnet eine eigenständige NEBULA-Seite innerhalb der App; das persönliche Bücherregal und der Lesestatus bleiben davon getrennt.
- [ ] Dropdown zur Genre-Auswahl, zunächst z. B. Krimi, Thriller, Abenteuer, Science-Fiction, Fantasy, Roman, Geschichte, Biografie und Wissen.
- [ ] Sortierung/Filter: A–Z, Z–A, Autor und Genre; optional neu hinzugefügte Titel.
- [ ] Buchdarstellung mit Cover (wenn verfügbar), Titel, Autor, kurzer Beschreibung und Dateiformat.
- [ ] Aktion **„Ins Regal hinzufügen“** lädt die ausgewählte Datei herunter und importiert sie anschließend direkt in das bestehende persönliche Bücherregal.
- [ ] Downloadstatus, Erfolg, bereits vorhandene Titel und verständliche Fehlerfälle anzeigen.
- [ ] Zunächst deutschsprachige Quellen priorisieren. Als erste mögliche Quelle wurde vom Nutzer MobileRead „Free eBooks-de“ genannt: https://wiki.mobileread.com/wiki/Free_eBooks-de/de

### Technische und rechtliche Leitplanken

- Vor Umsetzung Quellenstruktur, Nutzungsbedingungen, Lizenz-/Gemeinfreiheitsangaben und direkte Download-URLs prüfen. Nur Titel anbieten, deren Download und Weiterverwendung rechtlich zulässig sind.
- Keine Buchdateien ohne Erlaubnis auf eigene Server spiegeln oder bündeln; zunächst Quellenkatalog und direkte Downloads verwenden.
- EPUB und PDF als bestehende Reader-Formate wiederverwenden; Import in dieselbe Bücherregal-/Metadatenlogik integrieren, statt einen zweiten separaten Reader aufzubauen.
- Netzwerkfehler, ungültige Dateien, abgebrochene Downloads und Dubletten sauber behandeln.
- Vor Codeänderungen betroffene aktuelle Dateien und Blob-SHAs auf `development` abrufen.
- Keine Änderungen an Package Name/Application ID, Lizenzsystem, TSL1, Licence Studio, Product Claim, Topf-Secret-Admin-Aktivierung oder Ephemeriden-Engine.

### Noch zu entscheiden / nächste Schritte

- [x] Nutzer hat am 21.12.2026 anhand eines realen MobileRead-Forenbeitrags bestätigt: EPUB-Anhang lässt sich ohne Anmeldung/Registrierung herunterladen.
- [x] Screenshot bestätigt: Forenbeitrag enthält Buchmetadaten, ein angehängtes Cover/Vorschaubild und eine angehängte EPUB-Datei.
- [ ] MobileRead-Seitenstruktur und Nutzungsbedingungen technisch und rechtlich prüfen; Download nur bei passender Lizenz/Gemeinfreiheit anbieten.
- [ ] MobileRead zunächst als erste Quelle integrieren; spätere weitere deutschsprachige Quellen bleiben möglich.
- [ ] Parser muss vom Katalogeintrag zum Forenbeitrag navigieren und dort den EPUB-Dateianhang sowie das Vorschaubild erkennen; nicht voraussetzen, dass der Wiki-Link selbst direkt auf die EPUB-Datei zeigt.
- [x] UI-Richtung mit Nutzer abgestimmt: vier Buchcover nebeneinander, vertikal scrollbar, Genre-Dropdown und A–Z-Sortierung; bei fehlendem Cover ein NEBULA-Ersatzcover.
- [ ] UI-Entwurf für Quellenübersicht, Filter und Buchdetail-/Hinzufügen-Aktion erstellen.
- [ ] Vorhandene Importfunktion und Bücherregal-Repository untersuchen und Wiederverwendung planen.
- [ ] Erst nach Abstimmung mit dem Nutzer mit der Implementierung beginnen.


### MobileRead-Beispielablauf bestätigt durch Nutzer-Screenshot

- Wiki-/Katalogeintrag führt zum einzelnen MobileRead-Forenbeitrag.
- Der Beitrag zeigt Titel/Autor und einen Bereich „Attached Thumbnails“ mit Coverbild.
- Im Bereich „Attached Files“ ist die EPUB-Datei angehängt.
- Nutzer bestätigt, dass dieser EPUB-Anhang ohne Anmeldung/Registrierung erfolgreich heruntergeladen werden kann.
- Implementierungsziel: Beitrag auslesen, Cover übernehmen, EPUB-Anhang ermitteln und beim Klick auf **„Ins Regal hinzufügen“** herunterladen und in die vorhandene Reader-Bibliothek importieren.
- Technisch prüfen, ob Anhänge per stabiler URL erreichbar sind und ob ein automatischer Abruf mit den MobileRead-Regeln vereinbar ist. Bei fehlendem Cover NEBULA-Ersatzcover aus Metadaten rendern.


### Ergebnis der Quellen- und Rechteprüfung – MobileRead (21.12.2026)

- [x] Offizielle MobileRead-Policy geprüft: eBooks müssen nach geltendem Recht und mit entsprechenden Berechtigungen eingestellt sein.
- [x] MobileRead erklärt, dass es Uploads gemeinfreier und Creative-Commons-lizenzierter eBooks unterstützt.
- [x] MobileRead nennt für Uploads die Schutzfrist Leben + 70 Jahre; das ist grundsätzlich mit dem deutschen Grundprinzip Leben + 70 vereinbar.
- [x] MobileRead-Upload-Dokumentation bestätigt, dass der Katalog auf Original-Forenbeiträge verweist, in denen die Dateien direkt heruntergeladen werden können.
- [x] Genre-/Prefix-Metadaten werden laut MobileRead für die Uploads verwendet.
- [ ] Bei jedem angebotenen Buch Lizenz-/Gemeinfreiheitsangaben des konkreten Beitrags beachten; keine pauschale Garantie für jeden einzelnen Titel geben.
- [ ] Cover gesondert behandeln: Bildrechte können unabhängig vom Buchtext bestehen. Cover nur aus dem Beitrag anzeigen/nutzen, soweit dies rechtlich zulässig ist; ansonsten NEBULA-Ersatzcover erzeugen.
- [ ] Keine Weiterveröffentlichung oder Spiegelung der EPUB-Dateien; Abruf nur auf ausdrückliche Nutzeraktion zum privaten Import in das lokale Regal.
- [ ] MobileRead als erste externe Quelle technisch anbinden: Katalogeintrag → Forenbeitrag → EPUB-Anhang; Titel, Autor, Genre, Cover/Platzhalter und Downloadziel auslesen.
- [ ] Download robust durchführen, Dateityp validieren, lokale Datei in vorhandene EbookLibraryItem-Bibliothek übernehmen und Dubletten vermeiden.
- [ ] UI: vier Bücher je Reihe, vertikales Scrollen, Genre-Dropdown, A–Z-Sortierung, Buchdetails und „Ins Regal hinzufügen“.
- [ ] Automatische Actions nach Code-Commits beobachten; keine manuellen Workflow-Starts oder Builds auslösen.

**Quellen für die Prüfung:**
- https://wiki.mobileread.com/wiki/Policy
- https://wiki.mobileread.com/wiki/Public_Domain
- https://wiki.mobileread.com/wiki/E-book_uploads


## NEBULA Reader – MobileRead-Katalog (21.12.2026)

- [x] MobileRead-Quellstruktur geprüft: Wiki-Tabelle → einzelner Forenbeitrag → EPUB-Anhang.
- [x] Konkretes Beispiel geprüft: Forenbeitrag enthält Rechtehinweis, angehängtes Vorschaubild und EPUB-Datei.
- [x] Katalog-Unterseite im Reader: vier Titel pro Reihe, vertikales Scrollen, Genre-Filter und A–Z-Sortierung.
- [x] Cover aus dem Forenbeitrag laden; bei fehlendem Bild NEBULA-Ersatzcover anzeigen.
- [x] Vor Download konkreten Rechtehinweis des Beitrags prüfen; bei fehlendem Hinweis Download verweigern.
- [x] EPUB-Anhang laden, ZIP/EPUB-Signatur validieren und lokal im App-Speicher ablegen.
- [x] Download in bestehende EbookLibraryItem-Liste und SharedPreferences-Bibliothek übernehmen; Titel-Dubletten vermeiden.
- [ ] Android-Workflow/Actions-Ergebnis nach Commit prüfen; anschließend Gerätetest durch Nutzer.
- Hinweis: Keine pauschale Rechtsgarantie für jeden Eintrag; Rechtehinweis und lokale Rechtslage je Buch beachten. Coverrechte separat berücksichtigen.


## Neue Idee – Bücherregal verwalten (21.12.2026)

- [ ] In den NEBULA-Reader-Einstellungen eine Funktion „Bücher aus dem Regal entfernen“ ergänzen.
- [ ] Bücher einzeln aus der Bibliotheksliste entfernen können (optional mit Sicherheitsabfrage).
- [ ] Ausschließlich den Bibliothekseintrag entfernen: Die heruntergeladene EPUB-Datei bleibt im App-Speicher erhalten.
- [ ] Vorhandene Bücher-/Fortschrittsdaten anderer Titel unverändert lassen.
- [ ] Nach Umsetzung prüfen, dass das entfernte Buch nicht mehr im Regal erscheint und die Datei weiterhin vorhanden ist.


## Nutzerfeedback – MobileRead-Cover und zentriertes Reader-Regal (21.12.2026)

**Gerätetest des Nutzers:** Die MobileRead-Katalogseite lädt, zeigt die Titel, und das Hinzufügen von EPUB-Büchern ins persönliche Regal funktioniert. Der Nutzer hat zwei Screenshots geliefert und bestätigt, dass dieser Ablauf „wunderbar“ funktioniert.

### Optische Korrektur des Regals

- [ ] Bücher je Regalreihe als zusammenhängende Gruppe horizontal zentrieren.
- [ ] Vier Bücher gleichmäßig über die Regalmitte ausrichten; bei weniger Büchern ebenfalls zentrieren und keine linksbündige Darstellung erzwingen.
- [ ] Abstände links/rechts optisch ausbalancieren; Buchbreite und Regalbreite auf kleinen Displays berücksichtigen.
- [ ] Screenshot-/Gerätetest mit 1, 2, 3 und 4 Büchern pro Reihe.

### Cover-Problem – Diagnose und Umsetzung

- [ ] MobileRead-Katalogvorschau: Cover-Erkennung reparieren. Aktueller Code sucht ausschließlich nach `img[src]` mit `/attachments/`; das ist zu restriktiv und berücksichtigt weder Lazy-Load-Attribute noch Bildlinks/Thumbnail-Markup.
- [ ] Forenbeiträge können tatsächlich ohne eingebettetes Cover vorliegen. Beispiel „100 Anekdoten“ (Thread `t=290496`) zeigt einen EPUB-Anhang, aber im ausgelesenen Beitrag keinen eigenständigen Buchcover-Anhang. In solchen Fällen muss ein sauberer NEBULA-Ersatzumschlag bleiben.
- [ ] EPUB-Import: Cover-Metadaten und Cover-Bild aus dem EPUB-Container auslesen (OPF package metadata/manifest, cover-image property bzw. legacy cover metadata); Cover-Ressource anhand des ZIP-Pfads auflösen.
- [ ] Cover-Bild lokal neben bzw. mit einer stabilen Zuordnung zum EPUB speichern und in den Regal-Metadaten referenzieren, ohne das EPUB selbst zu verändern oder zu löschen.
- [ ] Regalansicht: vorhandenes Cover als Bild darstellen; bei fehlendem/ungültigem Cover die bisherige NEBULA-Rücken-/Ersatzdarstellung anzeigen.
- [ ] Bestehende manuell importierte EPUB-/PDF-Bücher ohne Cover-Metadaten weiterhin fehlerfrei anzeigen.
- [ ] Vorschau und Regal mit mindestens einem Beitrag mit Cover und einem Beitrag ohne Cover testen; Netzwerkfehler und defekte Bilddateien abfangen.

### Technische Hinweise aus der aktuellen Codeprüfung

- `NebulaEbookCatalogScreen.kt`: `loadMobileReadCover()` sucht aktuell nur ein `img[src]` mit `/attachments/`; Cover wird nicht lokal gespeichert.
- `downloadMobileReadEpub()` speichert ausschließlich die EPUB-Datei. Ein separater Cover-Extraktionsschritt fehlt.
- `EbookLibraryItem` enthält aktuell nur `uri`, `title` und `format`; für ein Cover wird eine rückwärtskompatible Erweiterung bzw. eine stabile lokale Cover-Zuordnung benötigt.
- Regalansicht in `NebulaEbookReaderScreen.kt` zeichnet derzeit ausschließlich farbige Buchrücken mit Text; es wird kein Cover-Bild geladen.
- MobileRead-Beispielprüfung: Thread „Roda Roda, Alexander: 100 Anekdoten“ enthält einen EPUB-Anhang und den Rechtehinweis, aber keinen eigenständigen Cover-Anhang. Nicht jedes Buch kann daher ein Quellcover liefern.

**Reihenfolge:** Zuerst Datenmodell und EPUB-Cover-Extraktion rückwärtskompatibel planen, dann Katalog-Cover-Erkennung verbreitern, danach Regal-Cover und Zentrierung umsetzen. Vor jeder Codeänderung aktuelle Dateien und Blob-SHAs auf `development` erneut abrufen. Keine manuellen Builds/Workflow-Starts; automatische Actions nach Commits beobachten.

### Konkretes MobileRead-HTML-Beispiel vom Nutzer (21.12.2026)

Der Nutzer hat die gespeicherte HTML-Quelldatei eines echten MobileRead-Threads bereitgestellt: „Abelsen, Olaf K.: 08 - Die Schwurhand der Jossi“, Thread `t=288305`, Beitrag `3547956`.

Das Cover ist im Markup unter `fieldset.fieldset` mit `legend` „Attached Thumbnails“ eingebunden:

- äußerer Link: `attachment.php?...&attachmentid=157722&d=1499198941` (Originalbild, `target=_blank`, Lightbox)
- Vorschaubild: `<img class="thumbnail" src="attachment.php?...&attachmentid=157722&stc=1&thumb=1&d=1499198941" ...>`
- EPUB-Datei steht separat unter „Attached Files“ und besitzt eine eigene `attachment.php?...&attachmentid=162177...`-URL.

**Konsequenz für den Parser:** Nicht nach `/attachments/` filtern. Stattdessen den Thumbnail-Bereich (z. B. `fieldset` anhand der Legende „Attached Thumbnails“) erkennen, darin `img.thumbnail` auslesen und bevorzugt den umschließenden `a[href]` als URL des größeren Covers verwenden. Relative `attachment.php`-URLs gegen die MobileRead-Forenbasis auflösen. Query-Parameter `s`/Sessionwerte nicht als dauerhafte Identität speichern; Bild-URL bei Bedarf aus dem Beitrag neu beziehen. Fallback auf `img[src]`/`data-src`/`data-original` im Thumbnail-Bereich.

**Wichtig:** Dieses Beispiel beweist, dass mindestens ein Teil der MobileRead-Cover als separater Thumbnail-Anhang und nicht als `/attachments/`-Pfad eingebunden ist. Es belegt nicht, dass jeder Beitrag ein Cover besitzt. EPUB-interne Cover-Extraktion bleibt deshalb als zweiter, unabhängiger Weg erforderlich.

**Nutzerwunsch bestätigt:** In denselben Umsetzungsschritt aufnehmen: Bücher einzeln aus dem Regal entfernen (mit Bestätigung), dabei ausschließlich den Bibliothekseintrag entfernen und EPUB-/PDF-Dateien auf dem Speicher unangetastet lassen; außerdem Regalreihen horizontal zentrieren.

## Ergänzende Reader-Kopfzeile und Regalverwaltung – Screenshot-Feedback (21.12.2026)

Der Nutzer hat zwei aktuelle Geräte-Screenshots geliefert und folgende UI-Anpassungen bestätigt:

- [ ] Reader-Hauptansicht: Aktion „Kostenlose Bibliothek“ aus dem Inhaltsbereich in die globale Kopfzeile rechts neben „NEBULA Reader“ verschieben.
- [ ] MobileRead-Katalog: die zweite Zeile „NEBULA BIBLIOTHEK“ entfernen; die Navigation „‹ Regal“ in der globalen Kopfzeile rechts platzieren.
- [ ] Reader-Hauptansicht und Katalog sollen das bestehende `NebulaHeaderActionRegistry`-Muster verwenden; keine zusätzliche lokale Ersatz-Kopfzeile aufbauen.
- [ ] Regal: Buchgruppe je Regalreihe horizontal zentrieren; bei 1–4 Büchern zentrierte Darstellung und bei vier Büchern gleichmäßige Abstände.
- [ ] Regalverwaltung in den Reader-Einstellungen zugänglich machen: einzelne Bücher auswählen/entfernen, Sicherheitsabfrage anzeigen.
- [ ] Bei heruntergeladenen MobileRead-Büchern: nach ausdrücklicher Bestätigung den Regal-Eintrag UND die zugehörige Datei im NEBULA-App-Speicher (`filesDir/ebooks`) löschen; danach zugehörige Cover-Datei und eindeutig zuordenbare Lesefortschrittsdaten bereinigen.
- [ ] Bei extern importierten Büchern (Android-Dateiauswahldialog / SAF-URI): NICHT die Originaldatei löschen. Nur den NEBULA-Regaleintrag entfernen und persistierte URI-Berechtigung nur dann freigeben, wenn kein anderer Eintrag dieselbe URI verwendet.
- [ ] Vor dem Löschen Herkunft/Ownership explizit und rückwärtskompatibel speichern bzw. erkennen. Bestehende Bibliothekseinträge ohne Herkunftskennzeichen standardmäßig als extern behandeln (sicherer Fallback: niemals fremde Dateien löschen).
- [ ] Fehlerfälle behandeln: Datei fehlt bereits, Datei nicht löschbar, doppelter URI, gemeinsam verwendetes Cover oder Lesefortschritt; UI darf keinen erfolgreichen Speicherrückgang vortäuschen.
- [ ] Cover-Fix wie oben beschrieben: MobileRead-`fieldset`/`img.thumbnail` samt äußerem Original-Link auswerten; EPUB-internes Cover aus OPF/Manifest extrahieren und in der Regalansicht anzeigen; NEBULA-Ersatzcover nur bei fehlendem/ungültigem Cover.

### Aktueller Integrationspunkt

- Globale Kopfzeile in `MainActivity.kt` rendert `NebulaHeaderActionRegistry.actions` rechts neben dem Modultitel.
- `NebulaEbookReaderScreen.kt` besitzt derzeit eigene Inhaltszeilen für „Kostenlose Bibliothek“ und „NEBULA BIBLIOTHEK / ‹ Regal“; diese sollen durch registrierte Header-Aktionen ersetzt werden.
- `EbookLibraryItem` und SharedPreferences `nebula_ebook_library` sind die zentrale Bücherliste. Aktuell persistiert das Modell `uri`, `title`, `format`; beim Entfernen muss derselbe Speicherpfad aktualisiert werden.
- Regal verwendet aktuell feste Buchbreite 72 dp und `Arrangement.spacedBy(4.dp)` ohne Zentrierung.

**Nutzer hat die bestehende MobileRead-Katalogfunktion und das Hinzufügen auf dem Gerät erfolgreich getestet.** Neue Änderungen benötigen nach dem Commit einen automatischen Actions-Lauf und anschließend erneuten Gerätetest durch den Nutzer. Keine manuellen Builds oder Workflow-Dispatches.

### Präzisierung der Löschfunktion – Speicherbereinigung (21.12.2026)

Der Nutzer hat ausdrücklich klargestellt, dass heruntergeladene Bücher nicht als verwaiste Dateien im internen NEBULA-App-Speicher verbleiben sollen. Die Löschfunktion muss deshalb bei App-eigenen Downloads die EPUB-Datei tatsächlich löschen und nicht nur den Regal-Link entfernen.

- MobileRead-Downloads: Eigentums-/Herkunftskennzeichen speichern (z. B. `storageType=APP_DOWNLOAD` plus relativer Dateiname unter `filesDir/ebooks`). Bei bestätigter Löschung Regalmetadaten und Datei löschen; außerdem Cover-Cache und eindeutig zugeordneten Lesefortschritt bereinigen.
- Android SAF-Import: Quelle über `ContentResolver.openInputStream(uri)` in eine eindeutige Datei unter `filesDir/ebooks` kopieren. Erst nach erfolgreichem und validiertem Kopiervorgang den Bibliothekseintrag auf die lokale Datei umstellen. Originaldatei nie löschen.
- Alte Einträge ohne Herkunftskennzeichen sicherheitshalber als extern behandeln. Keine URI-Pfade heuristisch als app-eigene Dateien einstufen.
- Sicherheitsdialog muss klar sagen, ob nur der NEBULA-Eintrag entfernt oder zusätzlich eine von NEBULA heruntergeladene Datei gelöscht wird.
- Nach der Löschung Liste und Persistenz synchron aktualisieren; Datei-Löschfehler sichtbar melden und nicht stillschweigend Erfolg anzeigen.

Diese neue Nutzerentscheidung ersetzt die frühere Vorgabe, EPUB-/PDF-Dateien beim Entfernen grundsätzlich unangetastet zu lassen. Ziel ist ein einheitlicher Import- und Speicherablauf: Alle Quellen werden in den App-Speicher kopiert; das Original außerhalb der App bleibt immer erhalten; beim Löschen werden Regalmetadaten und die lokale NEBULA-Kopie entfernt.

### Einheitlicher Speicherablauf für sämtliche Buchimporte – Nutzerentscheidung (21.12.2026)

Der Nutzer bestätigt ausdrücklich, dass ALLE importierten Bücher unabhängig von der Quelle zunächst in NEBULAs App-Speicher kopiert werden sollen. Beispiel: Ein Buch aus dem externen Downloads-Ordner wird in NEBULAs `filesDir/ebooks` kopiert; die Originaldatei bleibt im Downloads-Ordner bestehen.

- [ ] Einheitliches Datenmodell: Regalreferenz zeigt auf lokale App-Datei; keine dauerhafte Abhängigkeit von SAF-URIs für importierte Buchdateien.
- [ ] SAF-Import: über `ContentResolver.openInputStream(uri)` in temporäre Datei unter `filesDir/ebooks` kopieren, Größe/Format plausibilisieren, anschließend atomar auf finalen Dateinamen verschieben und erst dann Bibliothek aktualisieren.
- [ ] MobileRead-Download und manuelle Importe verwenden denselben internen Ablage-/Registrierungsmechanismus.
- [ ] Bei Kopierfehler oder zu wenig Speicher keine unvollständige Datei und keinen Regal-Eintrag hinterlassen; temporäre Datei aufräumen.
- [ ] Duplikate über stabile Kennung (z. B. normalisierter Titel plus Dateihash oder Quell-URI beim Import) erkennen; nicht versehentlich andere Bücher überschreiben.
- [ ] Originaldatei außerhalb der App wird niemals verändert oder gelöscht.
- [ ] Löschen aus dem Regal entfernt nach Bestätigung immer die zugehörige NEBULA-Kopie, Cover-Cache und eindeutig zugeordneten Lesefortschritt; die Originalquelle bleibt unberührt.
- [ ] Vorhandene Bibliothekseinträge mit SAF-URI rückwärtskompatibel migrieren: zunächst kopieren, dann Regalreferenz atomar umstellen, erst danach persistierte URI-Berechtigung freigeben.
- [ ] Bestehende interne MobileRead-Downloads nicht erneut kopieren; ihre lokale Datei-Zuordnung übernehmen.

**Wichtiger Ist-Zustand aus Codeprüfung:** `MainActivity.kt` speichert beim manuellen Import derzeit noch `uri.toString()` als `EbookLibraryItem.uri` und ruft `takePersistableUriPermission()` auf. Der aktuelle Code kopiert die ausgewählte Datei an dieser Stelle NICHT in den App-Speicher. Diese Lücke muss vor dem einheitlichen Löschverhalten geschlossen werden.

### Neue Nutzerentscheidung – Cover nachträglich hinzufügen und lokal speichern (21.12.2026)

Der Nutzer hat bestätigt: **Fehlt einem Buch ein Cover, soll es nachträglich manuell hinzugefügt werden können.** Die Bedienung erfolgt über einen langen Druck auf das Buch im Regal. Ein normaler kurzer Tipp öffnet weiterhin ausschließlich das Buch zum Lesen.

- [ ] Langer Druck auf einen Bucheintrag öffnet ein Buch-Aktionsmenü mit **„Cover hinzufügen/ändern“**.
- [ ] Zusätzlich dieselbe Funktion in der Buchverwaltung anbieten, damit sie auch auffindbar ist.
- [ ] Android-Dateiauswahl für ein Bild öffnen; Bildauswahl aus Galerie/Dateien unterstützen, soweit über den Android Photo Picker bzw. SAF verfügbar.
- [ ] Vorhandenes EPUB-Cover automatisch bevorzugen, wenn eines gültig extrahiert werden kann.
- [ ] Wenn kein Cover vorhanden ist, NEBULA-Ersatzcover anzeigen und die manuelle Cover-Auswahl anbieten.
- [ ] Ausgewähltes Bild in NEBULAs internem App-Speicher ablegen (eigener Cover-Ordner unter `filesDir`, z. B. `filesDir/ebook_covers`); nicht dauerhaft auf externe Bild-URIs verweisen.
- [ ] Cover-Datei eindeutig und stabil dem jeweiligen Buch zuordnen (Buch-ID/Hash statt nur Titel; gleiche Titel dürfen sich nicht gegenseitig überschreiben).
- [ ] Cover-Metadaten rückwärtskompatibel im Bibliotheksmodell persistieren; bestehende Einträge ohne Coverpfad bleiben gültig.
- [ ] Regal lädt das lokal gespeicherte Cover; bei fehlender/defekter Datei sauber auf EPUB-Cover bzw. NEBULA-Ersatzcover zurückfallen.
- [ ] Vorhandenes Cover austauschen oder entfernen können; Entfernen stellt die automatische EPUB-/NEBULA-Cover-Ermittlung wieder her.
- [ ] Beim Entfernen eines Buches auch dessen NEBULA-eigene Coverdatei löschen. Beim Ersetzen das alte Cover erst nach erfolgreichem Speichern des neuen Bildes entfernen.
- [ ] Originalbild außerhalb von NEBULA niemals verändern oder löschen.
- [ ] Bildformat und Dateigröße validieren, Bild bei Bedarf für die Regalansicht skalieren/komprimieren und Speicherfehler verständlich melden.
- [ ] Coverauswahl abbrechen können, ohne Buchmetadaten oder bisheriges Cover zu verändern.

**Verbindlicher Speichergrundsatz:** Nicht nur EPUB-/PDF-Bücher, sondern auch alle manuell ausgewählten Coverbilder werden in NEBULAs internen App-Speicher kopiert. Externe Originaldateien bleiben unverändert. Das Regal verwendet anschließend ausschließlich die NEBULA-eigene lokale Coverkopie.

### Aktualisierte Umsetzungsreihenfolge

1. [ ] Gemeinsames Buchmodell und interne Speicherverwaltung für Buchdateien und Coverdateien festlegen.
2. [ ] Einheitlichen Import inkl. sicherer Migration vorhandener SAF-Buch-URIs implementieren.
3. [ ] EPUB-interne Cover extrahieren und MobileRead-Cover zuverlässig erkennen.
4. [ ] Cover lokal speichern und in der Regalansicht darstellen; Ersatzcover als Fallback.
5. [ ] Manuelles Cover-Hinzufügen über langen Druck und Buchverwaltung integrieren.
6. [ ] Cover austauschen/entfernen und Bereinigung beim Löschen eines Buches ergänzen.
7. [ ] Regalreihen zentrieren sowie Header-Aktionen und Buchverwaltung integrieren.
8. [ ] Fehlerfälle, Migration, Speicherbereinigung und bestehende Lesefortschritte prüfen.
9. [ ] Änderungen und Testergebnisse dokumentieren; Nutzer führt Geräte-/Buildtest durch.



## Umsetzung begonnen – NEBULA Reader Speicherbasis (21.12.2026)

### Code-Etappe 1 – manueller Import in den internen App-Speicher

- [x] EbookLibraryItem rückwärtskompatibel um optionale Felder coverPath und sourceUri erweitert.
- [x] Gemeinsame Persistenzfunktion für die Bücherliste ergänzt; neue Metadaten werden mitgespeichert.
- [x] Manueller Android-Dateiimport kopiert die ausgewählte EPUB-/PDF-/TXT-Datei jetzt in filesDir/ebooks, statt dauerhaft nur die externe SAF-URI zu speichern.
- [x] Kopie erfolgt zunächst in eine temporäre .part-Datei und wird erst nach erfolgreicher Übertragung und Format-Signaturprüfung auf den endgültigen Dateinamen umbenannt.
- [x] Externe Originaldatei wird nicht verändert oder gelöscht.
- [x] Persistente SAF-Berechtigung wird für neue Importe nicht mehr benötigt, da NEBULA die eigene lokale Kopie verwendet.
- [ ] Legacy-SAF-Einträge beim App-Start sicher migrieren (copy-first, Metadaten erst nach erfolgreicher Kopie umstellen).
- [ ] MobileRead-Download in dieselbe zentrale Registrierungs-/Persistenzfunktion überführen und eindeutige Dateinamen/Fehlerbereinigung sicherstellen.
- [ ] Coverextraktion aus EPUB und lokales Cover-Caching ergänzen.
- [ ] Coverbilder aus MobileRead-Beiträgen korrekt erkennen und lokal kopieren.
- [ ] Manuelle Coverauswahl per langem Druck ergänzen; Cover in filesDir/ebook_covers ablegen.
- [ ] Regal-Coveranzeige, Buchverwaltung/Löschen und Fortschrittsbereinigung umsetzen.
- [ ] Reader-Kopfzeilenaktionen in NebulaHeaderActionRegistry integrieren und lokale Doppelzeilen entfernen.
- [ ] Regalreihen horizontal zentrieren.
- [ ] Nach Abschluss alle Änderungen und Fehlerfälle durchsehen; Nutzergerätetest steht aus.

Code-Commit: 0176c312397b006327a3baea3a9abebfecf2843f – MainActivity.kt (nur Branch development).
Automatischer Actions-Lauf: Run #1318 wurde durch den Push angelegt und war zum Zeitpunkt der Dokumentation noch pending. Kein manueller Build/Workflow-Start wurde ausgelöst.

Hinweis: Diese Etappe erledigt nur den manuellen Dateiimport in NEBULAs internen Speicher. Die gesamte Reader-Überarbeitung ist ausdrücklich noch nicht abgeschlossen.


### Nachtrag zur ersten Import-Etappe

- [x] MobileRead-Download-Callback auf die gemeinsame Bücherlisten-Persistenzfunktion umgestellt, damit die erweiterten Metadatenfelder konsistent serialisiert werden.
- [x] Zweiter Code-Commit: d81c3bba0a097d0956538e517e1585dc065865ef (MainActivity.kt, development).
- [x] Automatischen Actions-Run #1318 geprüft: Run wurde nach dem Start abgebrochen/cancelled; es liegt damit kein erfolgreicher Buildnachweis vor.
- [ ] Nächster Push kann den automatischen Run erneut anstoßen; keine manuelle Wiederholung auslösen.


## Umsetzungsetappe 2 – Regal, Cover und Migration (21.12.2026)

### Erledigt
- [x] Bestehende externe SAF-/Datei-Referenzen werden beim Öffnen der Reader-Ansicht copy-first in filesDir/ebooks migriert; Metadaten werden erst nach erfolgreicher Kopie aktualisiert. Originale bleiben unangetastet.
- [x] EPUB-Coverextraktion ergänzt: Container/OPF wird ausgewertet; `cover-image`-Property, ältere `meta name=cover`-Referenz und Cover-ID-Fallback werden unterstützt. Extrahierte Bilder landen lokal in filesDir/ebook_covers.
- [x] Covermodell rückwärtskompatibel erweitert: separates manuelles Cover (`coverPath`) und automatisches EPUB-Cover (`embeddedCoverPath`).
- [x] Manuelle Coverauswahl per langem Druck ergänzt. Bild wird mit Größenlimit in den internen Coverordner kopiert; externe Bilddatei bleibt unverändert.
- [x] Manuelles Cover kann zurückgesetzt werden; danach wird wieder das EPUB-Cover verwendet.
- [x] Regal zeigt manuelle Cover bevorzugt, danach das extrahierte EPUB-Cover; ohne Cover bleibt die NEBULA-Buchdarstellung als Fallback.
- [x] Regalreihen horizontal zentriert.
- [x] Langer Druck auf ein Buch öffnet Aktionen; normales Tippen öffnet weiterhin das Buch.
- [x] Buchentfernung mit Bestätigungsdialog ergänzt. Gelöscht werden nur Dateien, deren kanonischer Elternordner exakt filesDir/ebooks bzw. filesDir/ebook_covers ist. Lesefortschritt für den Buchschlüssel wird entfernt; externe Originaldateien bleiben erhalten.
- [x] MobileRead-Coverparser auf die reale `fieldset.fieldset`-/`legend Attached Thumbnails`-/`img.thumbnail`-Struktur umgestellt; Original-Link wird gegenüber Thumbnail bevorzugt.
- [x] MobileRead-Downloads erhalten eindeutige Dateinamen und atomisches Schreiben über temporäre Datei.
- [x] MobileRead-EPUB-Downloads werden ebenfalls auf die EPUB-Coverextraktion geführt.

### Noch offen / nächste Etappe
- [ ] MobileRead-Thumbnail/Originalcover beim Download zusätzlich lokal in filesDir/ebook_covers kopieren und als Quelle vor dem EPUB-Cover priorisieren.
- [ ] Header-Integration abschließen: „Kostenlose Bibliothek“ rechts neben „NEBULA Reader“; im Katalog „‹ Regal“ global oben rechts. Lokale Katalog-Doppelüberschrift wurde entfernt; die Rücknavigation ist vorerst als lokale Übergangslösung erhalten, bis die Registry-Aktion integriert ist.
- [ ] Buchverwaltung zusätzlich über Reader-Einstellungen erreichbar machen (neben langem Druck).
- [ ] Prüfen, ob Bilddateien vor dem Speichern dekodierbar sind; optional skalieren/komprimieren und ungültige Bilddateien ablehnen.
- [ ] Speicherplatz-/I/O-Fehler, fehlende EPUB-Dateien, doppelte Imports und Coverwechsel nach erfolgreichem Commit der neuen Metadaten nochmals gezielt absichern.
- [ ] Code-Review auf Kotlin-/Android-Kompatibilität und Datenmigration; erst nach vollständiger Implementierung den automatischen abschließenden Actions-Run beobachten.
- [ ] Nutzergerätetest nach dem finalen grünen Run.

**Hinweis zum CI:** Auf ausdrücklichen Wunsch des Nutzers werden während dieser zusammenhängenden Implementierungsphase keine Builds oder Actions manuell gestartet. Der abschließende automatische Run soll erst nach Abschluss aller Punkte bewertet werden.


## Umsetzungsetappe 3 – MobileRead-Cover und globale Reader-Kopfzeile (21.12.2026)

### Erledigt
- [x] MobileRead-Originalcover wird beim EPUB-Download aus dem Feld „Attached Thumbnails“ geladen und als NEBULA-eigene Datei unter filesDir/ebook_covers gespeichert.
- [x] Covermodell um catalogCoverPath erweitert; Regalpriorität: manuelles Cover, MobileRead-Cover, EPUB-internes Cover, NEBULA-Fallback.
- [x] Beim Löschen eines Buchs werden alle zugehörigen NEBULA-Coverkopien (manuell, MobileRead und EPUB) nur innerhalb des internen Coverordners entfernt.
- [x] Globale Kopfzeilenaktionen über die vorhandene NebulaHeaderActionRegistry integriert: „Kostenlose Bibliothek“ im Regal rechts im globalen Header; „‹ Regal“ im Katalog rechts im globalen Header.
- [x] Lokale Katalog-Rückzeile entfernt; doppelte Bibliotheksüberschrift bleibt entfernt.
- [x] Separate Bücherverwaltung im Reader ergänzt; Cover wählen, automatisches Cover wiederherstellen und Buch löschen sind auch dort erreichbar.
- [x] Manuelle Bildauswahl prüft MIME-Typ, Dateigröße und tatsächliche Bilddekodierbarkeit vor dem Speichern.
- [x] Automatische EPUB-Coverpfade werden separat von manuellen und MobileRead-Covern gehalten, sodass ein benutzerdefiniertes Cover zurückgesetzt werden kann.

### Vor finalem CI-Lauf noch zu prüfen
- [ ] Statische Quelltextprüfung: alle Kotlin-Imports, Callback-Signaturen, Compose-Overloads, Escape-/Pfadbehandlung und Android-Min-SDK-Kompatibilität.
- [ ] Import-/Migrationsfehlerfälle: fehlende SAF-Quelle, volles Gerät, defekte EPUB-/PDF-Datei, unlesbares Bild, abgebrochene Kopie und Metadatenpersistenz.
- [ ] Duplikat- und Aufräumverhalten prüfen, insbesondere wenn ein erneut importiertes Buch einen vorhandenen Titel ersetzt.
- [ ] Sicherstellen, dass ein fehlendes Cover/fehlender Anhang den EPUB-Download nicht verhindert und das EPUB-interne Cover weiter als Fallback dient.
- [ ] Abschließenden automatischen GitHub-Actions-Lauf nach Abschluss der Quelltextprüfung beobachten; kein manueller Build-/Workflow-Start.
- [ ] Nutzergerätetest nach dem finalen CI-Ergebnis.

**Arbeitsregel bestätigt:** Zwischen-Commits dürfen automatische Runs abbrechen lassen. Der finale Run wird erst nach Abschluss und Quelltextprüfung der zusammenhängenden Reader-Änderungen bewertet.


## Regression-Fix – MobileRead-Buchimport vor optionalem Cover (21.12.2026)

### Ursache eingegrenzt
- [x] Versionsvergleich: Der bisher funktionierende Katalog-Download lieferte nur die EPUB-Datei zurück.
- [x] In der späteren Änderung wurde die MobileRead-Coverbeschaffung in denselben Download-/Importpfad aufgenommen und das Ergebnis auf `Pair<File, String?>` erweitert.
- [x] Der Ablauf war dadurch unnötig gekoppelt: EPUB-Übernahme und Coverbehandlung waren nicht mehr getrennte Schritte. Die Nutzeranforderung ist ausdrücklich, dass ein fehlendes oder fehlerhaftes Cover niemals den Buchimport verhindern darf.

### Änderung auf `development`
- [x] `downloadMobileReadEpub()` liefert wieder ausschließlich die vollständig gespeicherte EPUB-Datei zurück.
- [x] Katalog übernimmt das EPUB unmittelbar nach erfolgreichem Download über den primären Import-Callback.
- [x] Erst danach wird die MobileRead-Seite erneut geladen und das optionale Cover separat lokal gespeichert.
- [x] Separater Cover-Callback aktualisiert anschließend nur den bereits vorhandenen Bibliothekseintrag anhand der eindeutigen lokalen Datei-URI.
- [x] EPUB-interne Coverextraktion erfolgt ebenfalls erst in der zweiten Phase; der Regal-Eintrag ist vorher bereits persistiert.
- [x] Ein fehlendes/ungültiges/nicht erreichbares MobileRead-Cover lässt den bereits gespeicherten Bucheintrag bestehen.
- [x] Änderungen ausschließlich auf Branch `development`; keine Änderungen an `main`, Paket-ID oder Lizenzsystem.

### Geänderte Dateien / Commits
- `NebulaEbookCatalogScreen.kt` – `14130a789fb66f59bb015818e7ea543a848a9464`
- `NebulaEbookReaderScreen.kt` – `b953bff4f2b816062186eb8e50b14228910eca29`
- `MainActivity.kt` – `9c4e7715f7b135ef27e02ed888e99efd95cd9cef`

### Noch offen / Verifikation
- [ ] Aktuelle drei Kotlin-Dateien nach Push erneut abrufen und Callback-Signaturen/Verwendungen kontrollieren.
- [ ] GitHub Actions automatisch durch die Commits laufen lassen; keinen manuellen Build oder Workflow-Dispatch starten.
- [ ] Actions-Ergebnis prüfen und nur tatsächlich verifizierte Ergebnisse als erfolgreich markieren.
- [ ] Nutzer testet danach: ein neues Buch hinzufügen, ein bereits vorhandenes Buch prüfen und ein Buch ohne MobileRead-Cover hinzufügen.
- [ ] Coveranzeige separat prüfen; Coverfehler darf den EPUB-Import nicht mehr rückgängig machen.


### Ablaufpräzisierung nach Quelltextprüfung
- [x] Der Katalog bleibt während der optionalen Coverphase geöffnet. Erst der zweite Callback (Coverpfad oder ausdrücklich `null`) beendet die Katalogansicht.
- [x] Damit wird verhindert, dass das Verlassen der Compose-Ansicht den Coroutine-Scope und damit den noch laufenden Coverabruf abbricht.
- [x] Der zweite Callback wird auch dann ausgelöst, wenn kein Cover gefunden wurde. Das EPUB bleibt bereits vorher gespeichert und der Nutzer kehrt danach regulär zum Regal zurück.
- [ ] Abschließende statische/CI-Prüfung und Gerätetest stehen weiterhin aus.


### Reader-Header – Bibliotheksaktion als kompakter Text (21.12.2026)
- [x] Große blaue Pillen-Schaltfläche „Kostenlose Bibliothek“ entfernt.
- [x] Durch direkt anklickbaren Text ersetzt; kompaktere Schrift (14sp), dezente hellblaue Hervorhebung und kleine Touch-Fläche.
- [x] Funktion und Zielaktion bleiben unverändert: Öffnet weiterhin den kostenlosen Bibliothekskatalog.
- [ ] Darstellung auf dem Gerät prüfen (Header-Breite, Zeilenumbruch und Touch-Bedienbarkeit).

## 25.12.2026 – Einstellungen und öffentliche M3U-Verwaltung
- [x] #1478 Android-Videothek grün: Share-/Personal-Unit-Tests, signierte APKs und Upload bestätigt; Geräteprüfung weiterhin offen.
- [x] Andre 20:16 Screenshot: oben E-Book und M3U waren dauerhaft aufgeklappt. Jetzt kompakte einheitliche Rubriken Medien, Radio/TV, App/System und eigene E-Book-/M3U-Unterseiten. Kontextgerechter Zurück-Knopf und frische Scrollposition pro Seite; TV-Zeitung, Wecker, Timer, Diagnose, Backup und Sprachen bleiben vollständig erhalten.
- [x] Jede gespeicherte M3U hat nun Umbenennen neben Löschen; gezielter Dialog für die gewählte stabile ID, auch nicht aktive Liste. Name eindeutig (max. 100 Zeichen), keine Änderung aktiver Auswahl, Gruppen, laufender Wiedergabe oder Sender-/Quellobjekte. JSON-Feld name wird in vorhandener Speicherung gezielt geändert, fremde/zusätzliche Daten bleiben bestehen; veralteter/defekter Index wird nicht überschrieben; Speicherung auf IO mit Rückmeldung. 5 neue Unit-Tests, 6 neue Texte je zehn Sprachen. Kein Wechsel von Signatur/Paket-ID, Main oder Lizenzlogik.
- [ ] Folge-CI und reale Touch-/Sprach-/M3U-Testfälle am Android-Gerät. Separate Personal-M3U-Verwaltung mit vorhandenem privaten Videoplayer folgt; keine Vermischung mit öffentlichen Listen.

## Android – drei Retro-Visualisierungen (25.12.2026)
- [x] #1485 DOM-Viewer mit TXT-Export grün, beide signierten Android-APKs veröffentlicht. WebView stellt ursprüngliche Serverantwort nicht separat bereit; reale Gerätetests offen.
- [x] Andre 21:44–21:48: drei eigene Winamp-Retro-inspirierte Designs für MP3 und Internetradio auf beiden Plattformen (Windows #121 bereits grün). Android RETRO LCD mit 24 realen FFT-Bändern, ANALOG RMS (analoge Zeigeroptik, tatsächliche Kanäle bei lokaler PCM-Musik, ehrlich MIX bei Radio), CRT SCOPE mit tatsächlichen 128 Zeit-Abtastwerten. Keine neue Musik/Bilder oder kopierte Winamp-Grafik. Radio vorhandene AudioSession-Visualizer-Kette nutzt zusätzlich Waveform nur für passende aktive Skins, AS_PLAYED, keine zweite Erfassung; bei fehlender Berechtigung/PCM neutral, alte Radio-Skins inkl. Android-DJane/Viking/Skull unverändert verfügbar. MP3 vorhandener PCM16-EQ-Prozessor erfasst nur solange der gewählte Retro-Skin im Vordergrund läuft einen kleinen 4096-Sample-Block, tatsächliche getrennte RMS-Kanäle, höchstens 15 Snapshots/s und ohne Änderung des PCM-Ausgangs. FFT außerhalb des Audiothreads nur im sichtbaren LCD, UI-Takt 80 ms nur bei aktiver Wiedergabe/Retro-Auswahl. Echter Audio-Snapshot mit Zeit/Lease gegen stale Daten, Pause/Hintergrund/Schließen beendet Erfassung. Auswahl im MP3-Header: Cover, vorhandener Skull und drei neue Designs, bisherige Skull-Präferenz übernommen; Originalgrafik bleibt. Zwei neue Textschlüssel je zehn Sprachen, sechs synthetische numerische Tests. Signatur/Paket-ID/Main/Lizenz unverändert.
- [ ] Folge-CI, tatsächlicher MP3/Radio/Audio-Session-/Pause-/Hintergrundtest am S22.
