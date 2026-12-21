# NEBULA Commander – Explorer im Norton-Commander-Stil

Stand: 21.12.2026  
Repository: https://github.com/music4ever2026-collab/Nebula2026  
Arbeitsbranch: `development` ausschließlich.

## Ziel

Der vorhandene NEBULA Explorer erhält im Querformat einen dedizierten Zwei-Fenster-Modus im Stil klassischer Dateimanager wie Norton Commander. Die bestehende Explorer-Logik bleibt die technische Grundlage; kein zweiter Dateimanager und keine parallele Speicherimplementierung.

## Verbindliche Arbeitsregeln

- [x] Ausschließlich `development`; `main` bleibt unangetastet.
- [x] Vor jeder Änderung aktuelle Datei und Blob-SHA abrufen.
- [x] Bestehende Storage-/SAF-/iADB-/Archivfunktionen erhalten.
- [x] Keine manuellen Builds oder Actions-Starts. Commits lösen Actions automatisch aus.
- [x] Actions-Lauf #1380 nach Nutzerbestätigung als grün dokumentiert; neue Änderungen weiterhin automatisch prüfen.
- [ ] Geräteprüfung durch den Nutzer dokumentieren.
- Package Name/Application ID, Lizenzsystem, VaultGate und bestehende Sicherheitslogik bleiben unverändert.

## Zielbild und Bedienung

### Querformat – NEBULA Commander
- [ ] Explorer nutzt die verfügbare Fläche ohne globale NEBULA-Kopfzeile und ohne untere Modulnavigation.
- [x] Android-Status- und Navigationsleisten im Commander-Modus per WindowInsetsController ausblenden (temporär per Wischgeste einblendbar) und beim Verlassen zuverlässig wiederherstellen.
- [x] Zwei unabhängige Dateifenster nebeneinander (bestehende linke/rechte Pane-Zustände und Speicherorte weiterverwenden).
- [x] Erste klassische dunkle Commander-Oberfläche mit klarer aktiver Fenster-Markierung umgesetzt.
- [x] Jedes Fenster zeigt Speicher/Root und aktuellen Pfad in einer kontrastreicheren, besser lesbaren Pfadleiste.
- [ ] Ordner und Dateien kompakt und gut unterscheidbar; Auswahl gut sichtbar.
- [ ] Klick auf ein Fenster aktiviert es; Öffnen eines Ordners navigiert nur in diesem Fenster.
- [x] Quelle ist immer das Fenster, in dem zuletzt eine Datei/Ordner markiert oder geöffnet wurde; das gegenüberliegende Fenster ist automatisch das Ziel. Es gibt keine manuelle Quelle/Ziel-Auswahl.
- [x] Markieren/Öffnen im linken oder rechten Fenster aktiviert dieses Fenster unmittelbar und setzt die Auswahl für die zugehörigen Dateiaktionen.
- [x] F5/F6 arbeiten von der aktiven Markierung zum gegenüberliegenden Fenster.
- [x] Touch-Funktionsleiste standardmäßig ausblenden; sie erscheint erst, sobald mindestens ein Eintrag markiert ist.
- [x] Kurze Beschriftungen ohne F-Tastennummern: „Info“, „Name“, „Kop.“, „Vers.“, „Neu“, „Lösch.“.
- [x] Bedienung ist auf Touch-Geräte wie das Samsung S22 Ultra ausgelegt; keine Hardware-F-Tasten voraussetzen.
- [ ] Archiv-Aktion und weitere kontextabhängige Aktionen bei Bedarf ergänzen.
- [x] Commander-Auswahlzeile zeigt Anzahl und Gesamtgröße der aktuell markierten Einträge; Operationsstatus/Progress bleiben sichtbar.
- [x] Mehrfach-Kopieren und Mehrfach-Verschieben im Commander; Quell-/Zielfenster beim Start fixieren und Verschieben erst nach vollständigem Kopieren löschen.

### Hochformat
- [ ] Bestehende Explorer-Einzelfensterbedienung bleibt erhalten und wird nicht durch Commander-Vollbild erzwungen.

## Vorhandene technische Basis (Bestandsaufnahme 21.12.2026)

- Hauptdatei: `app/src/main/java/de/firetvstick2k2/nebulastream/NebulaExplorerScreen.kt`
- Einstieg: `MainActivity.kt`, Modul `Explorer`.
- `NebulaExplorerScreen` besitzt bereits unabhängige linke/rechte Pane-Zustände, persistierte Speicherorte, aktive Fensterwahl und bei erkannter Landscape-Konfiguration zwei nebeneinanderliegende `ExplorerPane`-Ansichten.
- Vorhandene Funktionen: SAF-Verzeichniswahl, direkter Speicherzugriff, iADB-Roots, Liste/Grid, Sortierung, Suche, Mehrfachauswahl, Kopieren, Einfügen, Verschieben, Löschen, Umbenennen, Info, ZIP/7Z/RAR-Archivaktionen sowie Datei-/Bildvorschau.
- Die aktuelle globale App-Kopfzeile und untere Modulnavigation werden in `MainActivity.kt` unabhängig vom Explorer weiterhin gerendert. Diese Hülle muss für Commander-Landscape ausgeblendet werden.
- Die aktuelle Explorer-Aktionsleiste ist eine generische Symbol-/Textleiste und noch keine Norton-Commander-Funktionsleiste.

## Umsetzungsschritte

1. [x] Bestehende Explorer-Architektur und vorhandene Funktionen untersuchen.
2. [x] Diese Spezifikation im Repository anlegen.
3. [x] Commander-Landscape-Modus in der App-Hülle freistellen (globale Kopfzeile/Navigation ausblenden; Insets sauber behandeln).
4. [ ] Zwei Pane-Ansichten optisch als Commander-Fenster ausarbeiten (Pfad-/Fensterkopf, aktive Seite, Auswahl).
5. [x] Erste Funktionstastenleiste ergänzen und Kopieren/Verschieben vom aktiven Fenster ins Gegenfenster abbilden.
6. [x] Android-Systemleisten im Commander-Modus kontrolliert ausblenden und beim Verlassen wiederherstellen.
7. [ ] Portrait-Regressionsprüfung und statische Quelltextprüfung.
8. [ ] Automatischen Actions-Lauf beobachten; keine manuelle Workflow-Auslösung.
9. [ ] Nutzer-Gerätetest: Hochformat, Querformat, zwei Speicherorte, Mehrfachauswahl, Kopieren, Verschieben, Löschen, SAF/iADB und Zurücknavigation.

## Neue Ideen / spätere Erweiterungen

- [ ] Tastaturbedienung mit F-Tasten und Pfeiltasten für Geräte mit Hardwaretastatur.
- [ ] Schnellwechsel zwischen internem Speicher, SD/USB und iADB-Roots.
- [x] Änderungsdatum und Dateigröße als kompakte Metadatenzeile in der Commander-Listenansicht ergänzt (21.12.2026); Raster-/Hochformatdarstellung bleibt unverändert.
- [ ] Größen-/Datumsspalten und optionaler kompakter Detailmodus.
- [ ] Drag-and-drop zwischen den beiden Fenstern nur prüfen, wenn Touch-Bedienung dadurch nicht komplizierter wird.

## Dateityp-Icons – 21.12.2026

- [x] Commander-Listenansicht um farbige, typabhängige Dateisymbole ergänzt: Ordner gelb, APK grün, PDF rot, Archive blau, Audio violett, Video orange, Quelltext türkis/blau, Office-/Textdokumente blau; unbekannte Dateien neutral. Bilddateien behalten ihre vorhandene Miniaturvorschau. Raster und Hochformat unverändert.
- [ ] Icon-Größen, Kontrast und Zuordnung auf dem Gerät im Querformat prüfen.
- [ ] Spätere Erweiterung: zusätzliche Dateiendungen/MIME-Typen und bei Bedarf feinere Office-/E-Book-Kategorien ergänzen.

## CI-Reparatur – Dateityp-Icons (21.12.2026)

- [x] Roten Actions-Lauf #1377 und Job-Logs geprüft.
- [x] Ursache festgestellt: `ImageFileIcon` war als Icon importiert/verwendet, ist in der eingebundenen Compose-Material-Icons-Version aber nicht verfügbar; beide Varianten (Share und Personal) scheiterten dadurch beim Kotlin-Compile.
- [x] Fehler auf `development` behoben: nicht unterstützte Referenz entfernt und durch das bereits verfügbare `InsertDriveFile`-Icon als Bilddatei-Fallback ersetzt. Die eigentliche Bildvorschau bleibt in der Listenansicht erhalten.
- [ ] Neuen automatischen Actions-Lauf abwarten und beide Varianten kontrollieren.
- [ ] Nach erfolgreichem Build Icon-Darstellung auf dem Gerät prüfen.

## Änderungsprotokoll

- 21.12.2026: Erste Implementierung auf development: Explorer-Querformat blendet globale App-Kopfzeile und untere Modulnavigation aus. Die untere Aktionsleiste zeigt im Querformat F3–F8 im Commander-Stil; Kopieren und Verschieben laufen direkt vom aktiven ins gegenüberliegende Fenster. Portrait-Aktionsleiste bleibt unverändert. Android-Systemleisten werden im Commander-Landscape-Modus ausgeblendet (temporär per Wischgeste einblendbar) und beim Verlassen wieder eingeblendet.
- 21.12.2026: Commander-Fensterköpfe überarbeitet: linkes Fenster wird als „L QUELLE“, rechtes als „R ZIEL“ gekennzeichnet; aktives Fenster erhält stärkere Umrandung und hervorgehobenen Kopf, Pfadzeile erhält eigenen dunklen Streifen und größere Schrift. Dateioperationen unverändert gelassen.
- 21.12.2026: Bestandsaufnahme abgeschlossen. Die bestehende Explorer-Komponente hat bereits zwei getrennte Fenster im Querformat; der Schwerpunkt liegt daher auf dediziertem Commander-Vollbild, Bedienlogik und visueller Überarbeitung statt auf einem vollständigen Neuaufbau.
- 21.12.2026: Commander-Listenansicht um eine kompakte Metadatenzeile ergänzt. Dateien zeigen formatierte Größe plus lokalisiertes Kurzdatum; Ordner zeigen „Ordner · Datum“. Unbekannte Änderungszeit wird über die vorhandene lokalisierte Ressource dargestellt. Zeile bleibt einzeilig mit Ellipsize; Grid und Portrait wurden nicht verändert.


### Vollbild-Ergänzung
- [x] Android-Status- und Navigationsleisten werden im Commander-Querformat ausgeblendet.
- [x] Systemleisten können bei Bedarf temporär per Wischgeste eingeblendet werden.
- [x] Beim Verlassen des Commander-Modus werden Systemleisten und normales Window-Fit-Verhalten wiederhergestellt.


### CI-Korrektur – Window-Referenz (21.12.2026)
- [x] Roten Actions-Lauf #1363 untersucht: Kotlin-Compilerfehler `Unresolved reference: window` in `MainActivity.kt` bei der neuen Immersive-Mode-Steuerung.
- [x] Ursache: Die Activity-Window-Referenz war innerhalb des Compose-Scopes nicht explizit qualifiziert.
- [x] Korrektur: Window-Zugriffe auf `this@MainActivity.window` qualifiziert.
- [ ] Neuen automatischen Actions-Lauf abwarten und Ergebnis prüfen.


### CI-Korrektur – Compose-Activity-Zugriff (21.12.2026)
- [x] Roten Lauf #1365 geprüft: beide Debug-Varianten scheiterten bei Kotlin-Kompilierung in `MainActivity.kt` mit `Unresolved label` an `this@MainActivity`.
- [x] Ursache: Die Vollbildsteuerung liegt in einer eigenständigen Composable-Funktion und nicht im Scope der Activity-Klasse; der Activity-Label-Verweis ist dort ungültig.
- [x] Korrektur: Host-`ComponentActivity` aus `LocalContext` ermitteln und das `Window` innerhalb des Effects null-sicher verwenden. Beim Verlassen weiterhin Systemleisten einblenden und normales Insets-Verhalten wiederherstellen.
- [ ] Neuen automatischen Actions-Lauf abwarten; beide Varianten müssen die Kotlin-Kompilierung passieren.


### Bedienlogik Quelle/Ziel – 21.12.2026
- [x] Nutzerentscheidung festgehalten: keine manuelle Auswahl von Quelle und Ziel.
- [x] Markierung/Auswahl in einem Fenster aktiviert dieses Fenster automatisch als Quelle.
- [x] Das gegenüberliegende Fenster ist automatisch das Ziel für F5 Kopieren und F6 Verschieben.
- [x] Öffnen eines Eintrags aktiviert ebenfalls das betreffende Fenster; Ordnernavigation bleibt auf dieses Fenster begrenzt.
- [x] Auswahl-/Aktivierungs-Callbacks in `NebulaExplorerScreen.kt` angepasst.
- [ ] Automatischen Actions-Lauf des Commits prüfen; keine manuelle Auslösung.
- [ ] Bedienung auf Gerät mit Markierung links/rechts sowie Kopieren/Verschieben testen.


### Dateiauswahl – 21.12.2026
- [x] Markierte Dateizeile im Listenmodus mit stärkerem Kontrast-Hintergrund hervorheben.
- [x] Markierte Dateizeile mit gut sichtbarem 2-dp-Akzentrahmen kennzeichnen; nicht markierte Zeilen bleiben optisch ruhig.
- [ ] Auswahl links/rechts und Sichtbarkeit auf dem Zielgerät prüfen.
- [x] In der Commander-Listenansicht zweite Metadatenzeile ergänzt: Dateien zeigen Größe und lokalisiertes Datum; Ordner zeigen „Ordner · Datum“. Fehlendes Datum verwendet die vorhandene lokalisierte Beschriftung „unbekannt“.
- [x] Darstellung auf eine einzelne, abgeschnittene Zeile begrenzt, damit schmale Pane-Fenster nicht überladen werden. Änderung ist auf den Listenmodus beschränkt; Rastermodus und Hochformat bleiben unverändert.
- [ ] Platzbedarf und Lesbarkeit auf dem Gerät in beiden Commander-Fenstern prüfen.
- [ ] Automatischen Actions-Lauf des Commits prüfen; keine manuelle Auslösung.

- 21.12.2026: Commander-Listenansicht um farbige Dateityp-Icons ergänzt. Die Zuordnung erfolgt lokal anhand MIME-Typ und Dateiendung; Bilddateien zeigen weiterhin ihre Vorschau. Rasteransicht und Hochformat bleiben unverändert. Geräteprüfung der Symbolgrößen und Farben ist noch offen.

- 21.12.2026: CI-Reparatur der Dateityp-Icons: nicht verfügbares `ImageFileIcon` entfernt und auf unterstütztes `InsertDriveFile`-Fallback umgestellt; Bild-Miniaturvorschau bleibt bestehen. Ursache war ein Kotlin-Compilefehler in ShareDebug und PersonalDebug.


### Auswahl-Scope und Auswahlstatus – 21.12.2026

- [x] Fehlerquelle behoben: Beim Markieren im jeweils anderen Commander-Fenster werden vorherige Markierungen des anderen Fensters verworfen; Mehrfachauswahl bleibt innerhalb des aktiven Fensters.
- [x] Auswahlstatus ergänzt: Bei aktiver Markierung werden Anzahl und aufsummierte Dateigröße unter der Aktionsleiste angezeigt.
- [x] Bestehende Operationsmeldung und Fortschrittsanzeige bleiben erhalten.
- [ ] Automatischen Actions-Lauf für Commit `7d3aab0` prüfen; keine manuelle Auslösung.
- [ ] Auswahl links/rechts, Mehrfachauswahl und Statuszeile später auf dem S22 Ultra prüfen.

### Touch-Funktionsleiste – Nutzerentscheidung (21.12.2026)
- [x] Nutzerwunsch dokumentiert: Aktionsleiste im Commander-Landscape standardmäßig im Hintergrund/ausgeblendet.
- [x] Leiste wird erst eingeblendet, wenn mindestens ein Eintrag markiert ist.
- [x] F3–F8-Beschriftungen entfernt; stattdessen kurze Touch-Texte: Info, Name, Kop., Vers., Neu, Lösch.
- [x] Keine Hardware-F-Tasten voraussetzen; Bedienung für Smartphone-Touch optimieren.
- [ ] Sichtbarkeit, Platzbedarf und Bedienbarkeit mit einer und mehreren Markierungen auf dem S22 Ultra prüfen.
- 21.12.2026: Umsetzung auf development: Commander-Aktionsleiste wird nur bei aktiver Auswahl gerendert; Aktionen bleiben an die bestehende Auswahl-/Quelle-Ziel-Logik gebunden.

- 21.12.2026: Commander-Auswahl korrigiert und Statuszeile ergänzt. Markierungen sind jetzt auf das aktive Fenster begrenzt; beim Wechsel ins andere Fenster startet die Auswahl dort neu. Die Statuszeile zeigt die Anzahl und Gesamtgröße der markierten Einträge.

### Mehrfachaktionen – Sicherheit beim Verschieben (21.12.2026)
- [x] Auswahl für Kopieren/Verschieben beim Antippen der Aktion als feste Momentaufnahme erfassen; spätere UI-Auswahländerungen beeinflussen den laufenden Auftrag nicht.
- [x] Beim Verschieben zuerst alle markierten Einträge ins Zielfenster kopieren und erst nach erfolgreichem Abschluss aller Kopiervorgänge die Quellen löschen.
- [x] Dadurch bleiben bei einem Kopierfehler alle Quelldateien erhalten; bereits angelegte Teildateien im Ziel können bei einem Fehler weiterhin manuell geprüft/entfernt werden.
- [ ] Automatischen Actions-Lauf des Code-Commits prüfen; keine manuelle Auslösung.
- [ ] Mehrfach-Kopieren und Mehrfach-Verschieben mit unterschiedlichen Dateitypen/Ordnern auf dem Gerät testen.

Änderung auf `development`: Code-Commit `6f94f52e22b8c5679dca66226c559edbc1f7acbf` (`fix(explorer): make Commander batch moves safer`).

### Operationsstatus und Fenster-Refresh – 21.12.2026
- [x] Quelle und Ziel einer laufenden Dateioperation anhand der beim Start aktiven Fensterseite festhalten.
- [x] Nach Abschluss gezielt beide beteiligten Fenster aktualisieren – unabhängig davon, ob währenddessen die aktive Seite gewechselt wurde.
- [x] Fehlermeldungen zeigen zusätzlich zur allgemeinen Aktionsmeldung, soweit verfügbar, den konkreten Fehlertext (z. B. Namenskonflikt oder fehlender Zugriff).
- [x] Mehrfach-Kopieren/-Verschieben bleibt auf die beim Start markierte Auswahl begrenzt.
- [ ] Prüfen, ob Android-/SAF-/iADB-Anbieter konkrete Fehlermeldungen liefern und ob diese auf dem Gerät lesbar bleiben.
- [ ] Automatischen Actions-Lauf des Code-Commits prüfen; keine manuelle Auslösung.

Änderung auf `development`: Code-Commit `074d03c2e49635ae019037a061f3de8709a02ff3` (`fix(explorer): report operation errors and refresh stable panes`).


### Commander-Fensterkopf und Touch-Ziele – 21.12.2026
- [x] Rollenanzeige dynamisch an die aktive Seite gebunden: aktives Fenster = „QUELLE“, gegenüberliegendes Fenster = „ZIEL“ (links/rechts bleibt zusätzlich erkennbar).
- [x] Zur besseren Bedienbarkeit im Querformat die Kopfaktionen Zurück, Aktualisieren und Speicherwahl auf 38-dp-Touchflächen vergrößert.
- [x] Pfadleiste auf 12 sp angehoben; vorhandene Breadcrumb-/Pfadanzeige bleibt erhalten.
- [x] Aktualisieren bleibt direkt im jeweiligen Fensterkopf verfügbar; kein Einblenden der Auswahl-Aktionsleiste nötig.
- [ ] Rollenwechsel links/rechts, Lesbarkeit und Touch-Trefferflächen auf dem S22 Ultra prüfen.
- [ ] Automatischen Actions-Lauf des Code-Commits beobachten; keine manuelle Auslösung.

Änderung auf `development`: Code-Commit `56d3c38f74dffe187d1bda4b7afc7e341d7f0174` (`fix(explorer): clarify active Commander pane and touch targets`).


### Oberer Commander-Abstand und Zurück-Zeile – 21.12.2026

- [x] Im Querformat den zusätzlichen oberen Abstand entfernen: keine vertikale Außenpolsterung und kein zusätzlicher Spacer oberhalb der beiden Commander-Fenster.
- [x] Horizontale Außenpolsterung im Commander auf 6 dp reduzieren, damit mehr nutzbare Fensterbreite bleibt.
- [x] Die funktionalen Fensterköpfe mit Quelle/Ziel sowie Zurück, Aktualisieren und Speicherwahl bleiben bestehen.
- [x] Wichtig: Der erste Dateilisteneintrag „..“/„…“ für den übergeordneten Ordner bleibt erhalten und ist weiterhin die oberste Zeile der Dateiliste.
- [x] Hochformat unverändert: bisherige Außenabstände und Spacer bleiben dort bestehen.
- [ ] Auf dem S22 Ultra prüfen, ob „..“ in beiden Fenstern direkt sichtbar ist und die Commander-Fläche wie gewünscht am oberen Rand beginnt.

Änderung auf `development`: Code-Commit `601aff8929676d43c48584fc84d495ed85119d77` (`fix(explorer): remove extra top gap in Commander landscape`).


### Klassischer Parent-Eintrag „..“ – 21.12.2026

- [x] Im Commander-Landscape wird der Eintrag „..“ als erste Zeile der Dateiliste angezeigt, sobald das jeweilige Fenster eine übergeordnete Ebene erreichen kann.
- [x] „..“ ist kein separater Button und kein zusätzlicher Fensterkopf, sondern ein normaler Listeneintrag im Norton-Commander-Stil.
- [x] Antippen navigiert ausschließlich im jeweiligen Fenster eine Ebene nach oben; Quelle/Ziel-Aktivierung und Auswahl werden dabei wie bei der übrigen Ordnernavigation behandelt.
- [x] Der Parent-Eintrag wird nicht als Datei markiert und nicht in Mehrfachaktionen aufgenommen.
- [x] Die Änderung ist auf die beiden Commander-Fenster im Querformat begrenzt; Hochformat bleibt unverändert.
- [ ] Automatischen Actions-Lauf des Code-Commits prüfen; keine manuelle Auslösung.
- [ ] Auf dem S22 Ultra prüfen: Eintrag steht in beiden Fenstern ganz oben, funktioniert für internen Speicher, SAF und iADB und erscheint nicht am jeweiligen Wurzelverzeichnis.

Code-Commits auf `development`:
- `1e9e1970df6efb763f9fd227551c57c7fc063ec2` – synthetischen Parent-Eintrag ergänzt.
- `053264cd65830a3928d9f3ce073c035f4bac9f18` – Antippen mit der jeweiligen Fenster-Zurücknavigation verbunden.

### Zielbild: maximaler Android-Dateizugriff ohne Root und ohne iADB – 21.12.2026

Nutzerentscheidung / neue Produktanforderung:
- [x] Zielrichtung festgehalten: Nebula Commander soll so weit wie Android ohne Root technisch und regulär möglich in die Verzeichnishierarchie navigieren können – einschließlich erreichbarer System-/Speicherwurzeln und möglichst vieler zugänglicher App-Verzeichnisse.
- [x] iADB darf keine Voraussetzung sein. Der Commander soll im normalen Betrieb ohne iADB nutzbar sein.
- [x] SAF soll nicht pauschal als Startverzeichnis oder zwingender Einstieg vorgeschaltet werden. Direkter Zugriff soll dort Standard sein, wo Android und die erteilten Berechtigungen ihn erlauben.
- [x] SAF und andere zulässige Android-Zugriffswege bleiben als optionale Ergänzung/Fallback erhalten, wenn ein Bereich ohne sie nicht zugänglich ist.
- [x] Kein Root-Zwang und keine Umgehung von Android-Sicherheitsgrenzen. Nicht zugängliche Bereiche müssen klar als geschützt/nicht verfügbar angezeigt werden, statt leere Inhalte oder falsche Zugriffserfolge vorzutäuschen.
- [ ] Bestehende Explorer-Zugriffsschicht vollständig inventarisieren: direkte File-API, Storage Access Framework, App-spezifische Verzeichnisse, iADB-Anbindung und Berechtigungsprüfung.
- [ ] Für Android-Versionen und Speicherbereiche eine Zugriffsmatrix erstellen (z. B. gemeinsamer Speicher, Android/data, Android/obb, /data, app-interner Speicher, Wechselmedien): technisch erreichbar, erforderliche Berechtigung, Einschränkungen.
- [ ] FV File Explorer nur als Vergleichsreferenz untersuchen; keine Annahme über dessen interne Implementierung ohne belastbaren Nachweis.
- [ ] Architekturvorschlag erstellen, der direkten Zugriff priorisiert und SAF/iADB nur bei tatsächlichem Bedarf nutzt.
- [ ] VaultGate, Tresor-Speicherort, bestehende Sicherheitslogik und vorhandene Datenmigration unangetastet lassen, bis eine separate Prüfung und ausdrückliche Freigabe vorliegt.
- [ ] Umsetzung erst nach Prüfung der Android-Rechte, Play-Store-Richtlinien und Kompatibilität planen; keine geschützten Verzeichnisse durch Tricks oder nicht autorisierte Methoden öffnen.

Wichtige Beobachtung aus den Nutzer-Screenshots: FV File Explorer kann auf dem nicht gerooteten Gerät normale erreichbare Speicherbereiche einschließlich sichtbarer Einträge unter `Android/data` darstellen. Beim Aufruf von `/data` zeigt die App selbst einen Hinweis, dass dieser Bereich auf nicht gerooteten Geräten geschützt ist und Root Explorer erfordert. Das ist ein Hinweis auf die Grenze zwischen normalem Dateizugriff und Root-Zugriff – kein Beleg für die konkrete interne Implementierung von FV.

### Technische Bestandsaufnahme: direkter Speicherzugriff ohne Root/iADB – 21.12.2026

- [x] Manifest geprüft: `MANAGE_EXTERNAL_STORAGE` ist bereits deklariert; ältere Leseberechtigung ist bis API 32 begrenzt.
- [x] Explorer-Zugriffscode geprüft: direkter Zugriff über `java.io.File`, `Environment.getExternalStorageDirectory()` und `File.listFiles()` ist bereits vorhanden.
- [x] Berechtigungsprüfung geprüft: `canUseDirectInternalStorage()` verlangt auf Android 11+ aktuell `Environment.isExternalStorageManager()` und testet anschließend den externen Speicherstamm.
- [x] Problem im Start-/Fallback-Verhalten identifiziert: Wenn direkter Zugriff nicht verfügbar ist, startet `LaunchedEffect(directStorageUsable, left.ready)` derzeit automatisch den SAF-Ordnerdialog. Das widerspricht dem neuen Produktziel „kein verpflichtender SAF-Start“.
- [x] Zusätzlicher Fallback identifiziert: Nach abgelehnter/fehlgeschlagener All-Files-Einstellung wird ebenfalls unmittelbar SAF geöffnet.
- [x] Navigation im direkten Dateipfad ist bereits pfadbasiert; `parentExplorerFolder()` und der synthetische `..`-Eintrag ermöglichen das Hochwandern bis zur tatsächlichen Dateisystemgrenze, sofern der jeweilige Elternpfad erreichbar und lesbar ist.
- [ ] Berechtigungsstatus beim Wiederaufnehmen der Explorer-Ansicht aktualisieren (Settings-Return/Lifecycle), statt ihn ausschließlich über einmalig gemerkte Werte zu bestimmen.
- [ ] SAF-Autostart entfernen: ohne All-Files-Zugriff zunächst eine klare, freiwillige Berechtigungsaktion anbieten; SAF nur nach bewusster Auswahl als alternative Zugriffsmethode öffnen.
- [ ] Direkten Startpfad so gestalten, dass nach gewährtem All-Files-Zugriff automatisch `/` als Navigationsstart geprüft wird; falls `/` nicht lesbar ist, auf den höchsten tatsächlich erreichbaren Elternpfad zurückfallen, ohne Fehlermeldung zu verschlucken.
- [ ] Fehlerzustände unterscheiden: nicht vorhanden, nicht lesbar/geschützt, Berechtigung fehlt und tatsächlich leer.
- [ ] Android-API-/Geräteprüfung für `MANAGE_EXTERNAL_STORAGE`, Richtlinien und Store-Distribution dokumentieren.
- [ ] Bestehende SAF- und iADB-Funktionen als optionale zusätzliche Zugriffswege erhalten.
- [ ] VaultGate, Tresorpfade und vorhandene Sicherheitslogik nicht verändern.

**Erste technische Schlussfolgerung:** Nebula besitzt die wesentliche direkte Dateisystemtechnik und deklariert bereits `MANAGE_EXTERNAL_STORAGE`. Der erste sinnvolle Umbau ist daher nicht ein kompletter neuer Dateimanager, sondern die Berechtigungs- und Startlogik: SAF darf nicht mehr automatisch erzwungen werden. Danach folgen Root-Navigation und präzise Fehlerdarstellung. Noch keine Codeänderung in diesem Audit-Schritt.

### Umsetzung 1: Freiwilliger SAF-Fallback und höchster erreichbarer Startpfad – 21.12.2026

- [x] Automatischen SAF-Ordnerdialog beim Explorer-Start entfernt, wenn direkter Speicherzugriff nicht verfügbar ist.
- [x] SAF-Aufruf nach abgelehnter All-Files-Berechtigung entfernt.
- [x] SAF-Aufruf bei fehlgeschlagenem Öffnen der Android-Berechtigungseinstellungen entfernt.
- [x] SAF bleibt über die explizite Root-/Ordnerauswahl der jeweiligen Explorer-Seite freiwillig erreichbar.
- [x] Nach gewährtem All-Files-Zugriff wird der Startpfad vom externen Speicher aus schrittweise nach oben erweitert, solange der jeweilige Elternordner lesbar ist und `listFiles()` erfolgreich liefert.
- [x] Ist das Dateisystemwurzelverzeichnis `/` tatsächlich lesbar, wird es als Startpunkt verwendet; andernfalls bleibt Nebula beim höchsten nachweislich erreichbaren Pfad.
- [x] Root-Bezeichnung wird bei echtem Start unter `/` als „Dateisystem“ angezeigt.
- [ ] Auf dem Samsung S22 Ultra prüfen, welcher höchste Pfad tatsächlich erreichbar ist und ob `/` gelistet werden kann.
- [ ] Nach Rückkehr aus Android-Einstellungen Berechtigungsstatus und Pane-Startpfad auf dem Gerät verifizieren.
- [ ] Noch offene Fehlerdarstellung (geschützt/nicht lesbar vs. leer) als nächsten Code-Schritt verbessern.
- [ ] MANAGE_EXTERNAL_STORAGE-/Store-Richtlinien und Android-Versionen separat prüfen.

**Code-Commit:** `b316b6e4ca96162268e68b0f0c3b51a5d5d60ba2`

**Hinweis:** Die neue Startpfad-Ermittlung versucht ausschließlich normale Android-Dateizugriffe. Sie umgeht weder Scoped-Storage-Grenzen noch App-Sandbox-/Root-Schutz. Ein nicht lesbarer Elternordner wird nicht als erreichbar ausgegeben.

### Umsetzung 2: Berechtigungs-Resume und eindeutige Lesefehler – 21.12.2026

- [x] Explorer beobachtet den Activity-Lifecycle und prüft bei `ON_RESUME` den tatsächlichen All-Files-Zugriffsstatus erneut.
- [x] Nach Rückkehr aus den Android-Einstellungen wird ein zuvor noch nicht initialisierter linker Dateibaum bei erteilter Berechtigung automatisch auf den höchsten lesbaren Startpfad gesetzt.
- [x] Bereits geöffnete direkte Dateipfade werden beim Wiederaufnehmen erneut eingelesen.
- [x] Lesefehler werden pro Pane separat gespeichert; ein fehlgeschlagenes Listing wird nicht mehr als normal leerer Ordner dargestellt.
- [x] Fehleransicht zeigt „Ordner nicht erreichbar“, den konkreten Fehlertext sowie Aktionen zum erneuten Versuch und zur Wahl eines anderen Speichers.
- [x] Fehleranzeige gilt sowohl für Commander-Landschaft als auch Portrait-Explorer.
- [ ] Geräteprüfung auf S22 Ultra: Einstellungen öffnen, Berechtigung erteilen/entziehen und Rückkehr in den Explorer.
- [ ] Prüfen, ob Android auf dem konkreten Gerät `/` lesbar macht; andernfalls höchsten erreichbaren Pfad dokumentieren.
- [ ] SAF-Providerfehler und iADB-Fehler bei Bedarf mit eigenen, spezifischen Statusmeldungen differenzieren.
- [ ] Berechtigungs-/Play-Store-Richtlinien und Android-API-Kompatibilität separat bewerten.

**Code-Commits:**
- `8a3572a03184c8669993f5180a12ebd4b8661cff` – Lifecycle-Refresh und Lesefehleranzeige
- `e39b73ecfc5483ded8a378f83de76cf53e3418d8` – aktuelle Pane-Zustände beim Resume und Portrait-Fehleranzeige

**Sicherheit:** Keine Änderungen an VaultGate, Tresorpfaden, Root-/iADB-Mechanismen oder geschützten Android-Verzeichnissen.


### Neue UI-Idee: Nebula-Schutzschild für systemgeschützte Ordner – 21.12.2026

Nutzeridee anhand der Explorer- und Referenz-Screenshots:

- [ ] Für Ordner, deren Inhalt Android/Nutzerrechte tatsächlich nicht zugänglich machen, eine eigene Nebula-Schutzschild-Grafik als Ordner-/Statussymbol gestalten.
- [ ] Optik an das Commander-Design anpassen: dunkler, kontrastreicher Schild mit Nebula-Blau und einem klaren Schloss-/Schutzmotiv.
- [ ] Darunter eine kurze, gut lesbare Kennzeichnung wie „SYSTEMGESCHÜTZT“ und optional den Hinweis „Android lässt hier keinen weiteren Zugriff zu“ anzeigen.
- [ ] Geschützte Ordner eindeutig von tatsächlich leeren Ordnern unterscheiden; niemals einen fehlgeschlagenen Lesezugriff als „Leer“ darstellen.
- [ ] Das Schild nur bei nachgewiesenem Zugriffsschutz bzw. einer passenden Berechtigungsverweigerung anzeigen, nicht pauschal bei jedem leeren oder unbekannten Ordner.
- [ ] Keine Root-/iADB-Umgehung und keine Änderung an Android-Sicherheitsgrenzen; die Anzeige erklärt nur die vorhandene Systemgrenze.
- [ ] Darstellung für Commander und Portrait konsistent prüfen; zunächst als UI-Konzept vormerken, Umsetzung nach Abschluss der Zugriffsschicht.



### Zugriffsaudit 3: SAF-Provider darf „keine Antwort“ nicht als leeren Ordner ausgeben – 21.12.2026

- [x] Direkte Datei-API geprüft: File.listFiles() == null wird bereits als Lesefehler behandelt.
- [x] SAF-Abfrage geprüft: Ein null-Cursor wurde bisher stillschweigend wie eine erfolgreiche, aber leere Ordnerliste behandelt.
- [x] SAF-Abfrage korrigiert: Gibt der DocumentsProvider keinen Cursor zurück, wird jetzt ein konkreter Lesefehler ausgelöst und von der vorhandenen Pane-Fehleranzeige dargestellt.
- [x] Damit bleiben ein tatsächlich leerer SAF-Ordner und eine fehlgeschlagene Provider-Abfrage unterscheidbar.
- [ ] Automatischen Actions-Lauf des Code-Commits beobachten; keine manuelle Auslösung.
- [ ] Auf dem Gerät mit internem Speicher und mindestens einem SAF-Anbieter prüfen: leerer Ordner bleibt leer, Provider-/Zugriffsfehler werden als Fehler angezeigt.
- [ ] iADB-Antwortverhalten separat prüfen; dessen JSON-Schnittstelle muss ebenfalls Fehler und leere Listen eindeutig unterscheiden.

Code-Commit: c2bf4eb52232f3a2f5d5b04c9f05ac8671c63eb9 (fix(explorer): treat missing SAF cursor as read failure)



### Zugriffsaudit 4: iADB-Fehler und Android-Zugriffsgrenzen – 21.12.2026

- [x] iADB-Dateilisting im Explorer separat umschlossen: Verbindungs-/Berechtigungsfehler erhalten nun den Präfix „iADB-Dateizugriff fehlgeschlagen“.
- [x] Ungültige JSON-Antworten des iADB-Dienstes werden als Provider-/Antwortfehler gemeldet und nicht als leerer Ordner interpretiert.
- [x] Leere oder fehlende iADB-Pfade werden im User-Service nicht mehr als gültige leere Liste akzeptiert.
- [x] Eine echte `SecurityException` aus Android-Zugriffen wird in der Pane-Fehleranzeige als verweigerter Android-Zugriff kenntlich gemacht.
- [ ] iADB-Verbindungsabbruch, fehlende Freigabe und ungültige Antwort auf einem Gerät gezielt prüfen.

#### Android-Zugriffsmatrix – technische Leitplanken

| Bereich | Erwartung / Leitplanke |
| --- | --- |
| Gemeinsamer interner Speicher (`/storage/emulated/0`) | Mit erteilter All-Files-Berechtigung weitreichender direkter Zugriff auf gemeinsam genutzte Dateien. |
| Tatsächliche Dateisystemwurzel (`/`) | Nur verwenden, wenn normales Listing nachweislich gelingt; sonst höchsten lesbaren Elternpfad verwenden. |
| `Android/data` und `Android/obb` anderer Apps | Android schränkt den Zugriff auch mit All-Files-Berechtigung ein; nicht als pauschal zugänglich versprechen. |
| Eigene App-spezifische Verzeichnisse | Im Rahmen der Android-Sandbox und der jeweiligen App-Berechtigungen; nicht mit fremden privaten Daten verwechseln. |
| `/data`, `/data/user/0/...` anderer Apps | Private App-Sandbox; ohne Root bzw. ausdrücklich gewährten Systemzugriff nicht zugänglich. Nicht umgehen. |
| SAF-Ordner | Nur innerhalb der vom Nutzer ausdrücklich erteilten URI-Freigabe; Providerfehler getrennt von leerem Inhalt anzeigen. |
| iADB | Separater, vom Nutzer freizugebender Zugriffspfad; kein Root-Versprechen und kein Ersatz für Android-Sicherheitsgrenzen. Fehler getrennt ausweisen. |
| SD-/USB-/eingebundene Medien | Nur anzeigen/verwenden, wenn Android bzw. der jeweilige Provider oder iADB den Pfad tatsächlich erreichbar macht. |

- [x] Produktziel bestätigt: maximaler legitimer Android-Zugriff ohne Root und ohne iADB-Pflicht.
- [x] Android-Schutzgrenzen werden akzeptiert; keine Umgehung, kein Root-Zwang und keine Änderung an VaultGate oder Tresorpfaden.
- [ ] Offizielle Android-Dokumentation und mögliche Google-Play-Verteilungsanforderungen für `MANAGE_EXTERNAL_STORAGE` vor einer Store-Entscheidung separat verifizieren.
- [ ] Auf dem Samsung S22 Ultra die tatsächlich erreichbaren Pfade erfassen; die Matrix beschreibt Systemleitplanken, keine Garantie für jedes Herstellergerät.

**Code-Commits:**
- `13d81788da96e3b0dd5772f63008fb8b3bfa8753` – Android- und iADB-Lesefehler im Explorer unterscheiden
- `ca6efe0e867cc98cdc6414921763ccadf7cc8c79` – leere iADB-Pfade als Fehler zurückweisen



### Architekturentscheidung: iADB bleibt optional, kein Standardzugriff – 21.12.2026

- [x] Nutzer hat bestätigt, iADB bislang nicht verwendet zu haben.
- [x] Primärer Explorer-Zugriff bleibt `MANAGE_EXTERNAL_STORAGE` mit direkter Datei-API, sofern Android den jeweiligen Pfad zulässt.
- [x] iADB wird nicht automatisch gestartet, nicht vorausgesetzt und nicht als notwendiger Schritt für den Explorer dargestellt.
- [ ] Vorläufige Entscheidung: iADB als optionale Zusatzfunktion behalten, bis ein konkreter, reproduzierbarer Mehrwert gegenüber dem regulären Zugriff nachgewiesen ist.
- [ ] Später gezielt vergleichen, ob iADB auf dem Zielgerät zusätzliche legitime Pfade oder Funktionen bereitstellt, die `MANAGE_EXTERNAL_STORAGE` nicht bietet.
- [ ] Falls kein belastbarer Mehrwert entsteht, iADB-Integration und zugehörige UI/Abhängigkeiten in einem separaten, dokumentierten Schritt zur Entfernung vorschlagen.
- [x] Keine Root- oder Android-Sicherheitsgrenzen umgehen; keine Aussage, dass iADB garantiert Zugriff auf private App-Verzeichnisse ermöglicht.



### Umsetzung: iADB nur noch als letzte Ausweichmöglichkeit – 21.12.2026

- [x] iADB-Schaltfläche aus der regulären Explorer-Kopfzeile entfernt; iADB wird nicht mehr als gleichrangiger Standardzugriff angeboten.
- [x] Primärer Zugriff bleibt direkte Datei-API mit `MANAGE_EXTERNAL_STORAGE`, sofern Android den jeweiligen Pfad zulässt.
- [x] Nutzer kann bei Bedarf zunächst den regulären Speicherzugriff bzw. SAF ausdrücklich auswählen.
- [x] iADB-Ausweichaktion erscheint erst in der Fehleransicht eines nicht lesbaren Ordners („iADB als letzte Alternative“).
- [x] Commander links/rechts und Portrait erhalten denselben Fallback-Pfad; die betroffene Pane wird beim Öffnen der iADB-Root-Auswahl aktiv.
- [x] iADB wird nicht automatisch verbunden oder gestartet.
- [ ] Prüfen, ob beim ersten Fallback-Tipp (Verbindungsaufbau) und nach erteilter iADB-Freigabe eine klare Rückmeldung erscheint; gegebenenfalls automatisches Nachladen der Roots nach erfolgreicher Verbindung ergänzen.
- [ ] Auf Gerät verifizieren: regulärer Explorer funktioniert ohne installierte/gestartete iADB-App; iADB erscheint erst nach einem tatsächlichen Zugriffsfehler.

**Code-Commit:** `9af10810c76ed2a2610a867764790b16071643f1` (`refactor(explorer): keep iADB as last-resort fallback`)



### Neue Funktionsidee: Speicheranalyse und Aufräumhilfe – 21.12.2026

Ausgehend von der Referenzansicht der Speicherbelegung in FV File Explorer wurde folgende Erweiterung für Nebula Commander aufgenommen. Ziel ist nicht nur die Anzeige des freien Gesamtspeichers, sondern das Auffinden großer Speicherverbraucher und ihrer Speicherorte.

- [ ] Eigener Einstieg „Speicheranalyse“ im Explorer/Commander.
- [ ] Gesamtspeicher, belegter Speicher und freier Speicher übersichtlich und grafisch darstellen.
- [ ] Ordner rekursiv analysieren und nach belegter Größe sortieren; Größe und Pfad jedes Ordners anzeigen.
- [ ] Größte Einzeldateien finden und nach Größe sortieren.
- [ ] Speicherverbrauch nach Dateitypen/Kategorien aufschlüsseln (z. B. Bilder, Videos, Audio, Dokumente, Archive und Sonstiges), soweit die zugänglichen Dateien zuverlässig klassifiziert werden können.
- [ ] Von einem Analyseergebnis direkt zum jeweiligen Ordner bzw. zur Datei im Commander springen.
- [ ] Mehrfachauswahl und vorhandene Dateiaktionen zum gezielten Aufräumen wiederverwenden.
- [ ] Keine automatische Löschung: Analyse ist zunächst ausschließlich lesend; jede Löschaktion braucht eine bewusste Nutzerentscheidung und die vorhandene Bestätigung.
- [ ] Zugriffsfehler und geschützte Verzeichnisse ausdrücklich kennzeichnen; unzugängliche Bereiche dürfen nicht als leer oder vollständig analysiert erscheinen.
- [ ] Scanfortschritt, Abbruchmöglichkeit und verständliche Fehler-/Teil-Ergebnisanzeige vorsehen.
- [ ] Große Speicheranalysen effizient und möglichst ohne UI-Blockade durchführen; Ergebnisse bei Bedarf zwischenspeichern und nach Dateiänderungen aktualisieren.
- [ ] Datenschutz beachten: Analyse bleibt lokal auf dem Gerät; keine Datei-Inhalte hochladen oder übertragen.
- [ ] Umsetzung nach Abschluss der aktuellen Commander-Zugriffsschicht planen; zunächst Architektur und Datenmodell prüfen, bevor UI/Scan-Code ergänzt wird.

**Produktgedanke:** „Finden, was Speicher frisst – sehen, wo es liegt – selbst entscheiden, was weg kann.“


### CI-Rückmeldung nach Aufnahme der Speicheranalyse-Idee – 21.12.2026

- [x] Nutzer hat bestätigt, dass der zugehörige GitHub-Actions-Run grün durchgelaufen ist.
- [x] Dokumentationsänderung zur Speicheranalyse-Idee ist damit vom Nutzer als erfolgreich bestätigt.
- [ ] Konkrete Run-Nummer/URL bei Bedarf ergänzen, sobald sie im Gespräch vorliegt.


### Priorisierung: Commander und ACDSee vor Speicheranalyse – 21.12.2026

- [x] Nutzerentscheidung: Die neue Speicheranalyse/Aufräumhilfe wird ausdrücklich zurückgestellt, bis der Explorer/Commander und ACDSee fertiggestellt sind.
- [ ] Zuerst Commander-Funktionen, Zugriffsschicht, Bedienoberfläche und Regressionen abschließen.
- [ ] ACDSee-Funktionen anschließend bzw. im abgestimmten Projektumfang fertigstellen.
- [ ] Erst danach Speicheranalyse (Ordnergrößen, größte Dateien, Dateitypen, grafische Speicherkarte und gezieltes Aufräumen) umsetzen.
- [x] Keine vorgezogene Speicheranalyse-Implementierung während der Commander-/ACDSee-Fertigstellung.


### Verbindliche Fertigstellungsreihenfolge: Commander → ACDSee/Galerie → MP3-Tag-Editor – 21.12.2026

#### 1. Commander / Explorer
- [x] Nutzerentscheidung: Erst den Commander/Explorer vollständig fertigstellen.
- [ ] Danach den Commander als zusammenhängendes Paket auf dem Gerät testen: Oberfläche, Navigation, Quelle/Ziel, Mehrfachauswahl, Kopieren, Verschieben, Löschen, Speicherzugriff, SAF-Fallback, iADB-Notfallpfad und Fehler-/Schutzanzeigen.
- [ ] Erkannte Fehler beheben und erforderliche Regressionen erneut prüfen.
- [ ] Erst wenn Funktionen und Gerätetest erfolgreich sind, Commander/Explorer ausdrücklich abschließen.

#### 2. ACDSee – Galerie und Bildbetrachter
- [x] Nutzerentscheidung: ACDSee wird erst nach erfolgreichem Abschluss des Commander-/Explorer-Tests begonnen.
- [ ] Danach Galerie und Bildbetrachter als eigenen Arbeitsschwerpunkt integrieren und fertigstellen.

#### 3. MP3-Player – Zukunftsplanung: leistungsfähiger MP3-Tag-Editor
- [x] Neue Nutzeridee aufgenommen: Ein integrierter, umfangreicher Tag-Editor für den MP3-Player.
- [ ] Einzelne Audiodateien bearbeiten: Interpret, Titel, Album, Tracknummer, Jahr, Genre und weitere unterstützte Metadaten.
- [ ] Mehrere Dateien gleichzeitig bearbeiten (Batch-Tagging), insbesondere alle Dateien eines Ordners.
- [ ] Gemeinsame Werte auf markierte Dateien anwenden, z. B. denselben Interpreten oder Albumtitel.
- [ ] Cover direkt in die Audiodatei einbetten, soweit das jeweilige Audioformat und Tag-Format dies unterstützen; nicht nur ein loses Bild daneben ablegen.
- [ ] Vorhandene Cover anzeigen, ersetzen und entfernen können.
- [ ] Änderungen vor dem Schreiben in einer Vorschau kontrollieren; Mehrfachänderungen gezielt auf ausgewählte Dateien anwenden.
- [ ] Originaldateien bei Schreibfehlern möglichst schützen; sichere Schreibstrategie und verständliche Fehlermeldungen vorsehen.
- [ ] Unterstützte Audioformate und deren Tag-Standards vor der Implementierung festlegen (z. B. MP3/ID3 sowie weitere Formate nur nach technischer Prüfung).
- [ ] Ordner-/Mehrfachauswahl und Bedienkonzept mit dem bestehenden Explorer abstimmen.
- [ ] Umsetzung erst nach Commander-Abschluss und ACDSee/Galerie gemäß Projektpriorität planen.

**Leitlinie:** Keine parallele Vorziehung der MP3-Tag-Editor- oder Speicheranalyse-Implementierung, solange Commander/Explorer und danach ACDSee/Galerie noch nicht abgeschlossen sind.


### Neue Zukunftsidee: NEBULA Hex Editor im Bereich „Werkzeuge“ – 21.12.2026

- [x] Nutzeridee aufgenommen: Einen eigenen Hex-Editor als spätere Nebula-Funktion entwickeln.
- [ ] Datei bytegenau in einer Hexadezimalansicht mit Offset-Spalte darstellen.
- [ ] Lesbare ASCII-/Textdarstellung parallel zu den Hex-Werten anzeigen.
- [ ] Einzelne Bytes bearbeiten sowie Bytes an definierten Positionen einfügen und löschen.
- [ ] Suche und Ersetzen sowohl für Hex-Werte als auch für Text unterstützen.
- [ ] Änderungen vor dem Schreiben anzeigen und Undo/Redo vorsehen.
- [ ] Große Dateien speicherschonend bearbeiten; nicht die gesamte Datei unnötig in den Arbeitsspeicher laden.
- [ ] Sicheres Speichern mit temporärer Datei/atomarem Ersetzen soweit vom jeweiligen Speicheranbieter unterstützt; Original bei Fehlern schützen.
- [ ] Android-Zugriffsrechte und geschützte Verzeichnisse respektieren; keine Zugriffsumgehung.
- [ ] Unterstützte Dateigrößen, Provider-Grenzen und Fehlerfälle technisch festlegen.
- [ ] Als eigenständiges Werkzeug im geplanten Nebula-Bereich „Werkzeuge“ einordnen, zusammen mit späteren Datei-/Speicherwerkzeugen.
- [ ] Umsetzung erst nach Abschluss und Gerätetest von Commander/Explorer sowie nach ACDSee/Galerie beginnen; keine Vorziehung in die aktuelle Entwicklungsphase.

**Abgrenzung:** Der Hex-Editor ist ein allgemeines Werkzeug zur Analyse und Bearbeitung von Bytes. Er ist nicht als Mittel zum Umgehen von Zugangsschutz, Lizenzprüfungen oder sonstigen Sicherheitsmechanismen vorgesehen.
