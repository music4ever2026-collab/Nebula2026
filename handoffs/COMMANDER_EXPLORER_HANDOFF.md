# Nebula Commander / Explorer – Arbeitsstand

Stand: 21.12.2026  
Repository: https://github.com/music4ever2026-collab/Nebula2026  
Arbeitsbranch: `development` ausschließlich.

## Ziel

Den vorhandenen Nebula Explorer als vollständigen Commander mit zwei Dateifenstern im Querformat fertigstellen. Anschließend erfolgt **ein gemeinsamer Live-Test auf dem Samsung S22 Ultra**. Erst nach erfolgreicher Prüfung und Fehlerbehebung wird der Commander offiziell abgeschlossen.

## Bereits umgesetzt / im aktuellen Stand vorhanden

- [x] Querformat: klassisches Zwei-Fenster-Layout; Hochformat bleibt beim bisherigen Explorer-Aufbau.
- [x] Aktives Fenster ist Quelle, gegenüberliegendes Fenster ist Ziel.
- [x] Dateiauswahl und Touch-Aktionsleiste; Aktionsleiste erscheint nur bei Auswahl.
- [x] Aktionen im Commander: Info, Name, Kopieren, Verschieben, Neu und Löschen.
- [x] Übergeordneter Ordner `..` als erster Eintrag der Dateiliste; Navigation je Fenster.
- [x] Größen-/Datumsinformationen, Dateiicons/Vorschaubilder und Sortierung.
- [x] Direkter Android-Dateizugriff als primärer Weg; kein erzwungener SAF-Dialog und kein automatischer iADB-Verbindungsversuch.
- [x] SAF bleibt als bewusst wählbare Zugriffsmethode verfügbar.
- [x] iADB wird nur als letzte Alternative im tatsächlichen Fehlerzustand angeboten.
- [x] Leere Ordner und fehlgeschlagene Lesevorgänge werden getrennt behandelt.
- [x] Kopier-/Verschiebeoperationen im Querformat halten Quelle und Ziel während des Vorgangs fest; beim Verschieben werden Quellen erst nach dem Kopieren aller ausgewählten Einträge entfernt.
- [x] Statusmeldungen und Aktualisierung der beteiligten Fenster nach Dateioperationen.
- [x] Fehlerrückmeldung für bekannte geschützte Android-Verzeichnisse ergänzt: Schloss-Symbol und Hinweis **SYSTEMGESCHÜTZT** für Android/data, Android/obb und Android/sandbox, wenn ein Zugriffsfehler erkannt wurde.
- [x] Schutz gegen rekursives Kopieren/Verschieben eines Ordners in sich selbst oder in einen eigenen Unterordner ergänzt (direkter Dateipfad, iADB-Pfad und erkennbare SAF-Dokumentpfade).
- [x] Namen für neue Ordner, Umbenennen und Archiv-Ausgaben werden auf einzelne sichere Dateinamen begrenzt; Pfadtrenner, Punktpfade und Nullzeichen werden abgewiesen.
- [x] Neue Ordner werden mit exklusiver Anlage erstellt (kein stiller Erfolg, wenn der Ordner bereits existiert).
- [x] Vorhandene gleichnamige Einträge werden vor Anlage/Umbenennung bzw. Archiv-Erstellung erkannt; direkte Datei-/iADB-Umbenennungen prüfen zusätzlich das Ziel.
- [x] Geschützte Verzeichnisse werden nicht pauschal anhand ihres Namens als gesperrt dargestellt: Ohne konkreten Lesefehler erscheint weiterhin der normale Ordnerzustand; leere Ordner bleiben leer.

## Änderung vom 21.12.2026

Commit: `f5607a23ce6f206ed670f420e89da328367529b1`

Datei: `app/src/main/java/de/firetvstick2k2/nebulastream/NebulaExplorerScreen.kt`

- [x] Helper `isKnownProtectedExplorerAccess(...)` ergänzt.
- [x] Bekannte Android-Schutzbereiche werden nur zusammen mit einer erkannten Zugriffs-/Lesefehler-Rückmeldung als SYSTEMGESCHÜTZT angezeigt.
- [x] Normale Fehlerdarstellung für alle anderen nicht erreichbaren Ordner bleibt bestehen.
- [x] Keine Umgehung von Android-Schutzmechanismen, kein Root-Zugriff und keine Änderung an VaultGate, Paket-ID oder Lizenzierung.

## Ergänzung vom 21.12.2026 – Schutz vor Ordner-Selbstkopie

Commit: `a3cc0210dde0f73bb51099c00822bcda563dfc37`

Datei: `app/src/main/java/de/firetvstick2k2/nebulastream/NebulaExplorerScreen.kt`

- [x] Vor rekursivem Kopieren wird geprüft, ob das Zielverzeichnis mit dem Quellordner identisch ist oder innerhalb davon liegt.
- [x] Prüfung für direkte Dateipfade und iADB-Pfade über normalisierte kanonische Pfade.
- [x] Prüfung für SAF, soweit die Dokument-ID eine erkennbare hierarchische Beziehung abbildet.
- [x] Unsichere Operation wird mit verständlicher Fehlermeldung abgebrochen, bevor Dateien angelegt oder Quellen gelöscht werden.
- [ ] Im integrierten Live-Test mit zwei Fenstern gezielt testen: Ordner in sich selbst, in Unterordner und in ein unabhängiges Ziel kopieren/verschieben.

## Änderung vom 22.12.2026 – Teilkopien bei Verzeichnisoperationen

Code-Commits:
- `160c9cc1765d378a57d6c09694da522b73337cf1` – unvollständige direkte Datei-/Ordnerkopien werden beim Fehler nach Möglichkeit entfernt.
- `658e99a5f27e0211bcaf41640b32be2461c0ecf3` – SAF-Rollback verwendet die Dokument-URI des neu angelegten Zielordners.

Datei: `app/src/main/java/de/firetvstick2k2/nebulastream/NebulaExplorerScreen.kt`

- [x] Bei direkten Dateisystem-Kopien wird ein bereits teilweise angelegtes Ziel bei einem Fehler wieder entfernt.
- [x] Bei rekursiven SAF/iADB-/gemischten Verzeichniskopien wird der neu angelegte Zielordner bei einem Fehler als Transaktionsbereich zurückgenommen.
- [x] Verschieben bleibt zweiphasig: Zuerst werden alle ausgewählten Einträge kopiert; erst nach Abschluss aller Kopien beginnt das Löschen der Quellen.
- [x] Einzelne SAF-Dateien werden nach einem Schreib-/Lesefehler über die beim Anlegen erhaltene Dokument-URI wieder gelöscht.
- [x] Einzelne iADB-Dateien werden nach einem Fehler über den zuvor festgehaltenen Zielpfad zurückgenommen; auch ein Fehler beim Öffnen nach möglicher Anlage löst den Rollback-Versuch aus.
- [x] Direkte Dateisystem-Ziele werden nur nach erfolgreichem exklusivem Anlegen beschrieben und bei einem Fehler wieder entfernt.
- [x] Mehrfachauswahl beim Verschieben meldet einen Fehler während der Quelllöschphase jetzt ausdrücklich als Teilabschluss mit Anzahl bereits entfernter und noch vorhandener Quelleinträge sowie Hinweis auf mögliche Zielkopien.
- [ ] Prüfen, ob die jeweilige SAF-/iADB-Anbieterimplementierung das Löschen neu angelegter Ziele zuverlässig unterstützt; Rollback-Fehler werden als zusätzliche Fehlerursache erhalten.
- [ ] Live-Test: Abbruch/Fehler während Kopieren und Verschieben auf direktem Speicher, SAF und iADB; prüfen, dass Originale erhalten bleiben und Teilziele soweit möglich verschwinden.
- Android Build Run [#1429](https://github.com/music4ever2026-collab/Nebula2026/actions/runs/50942653085) wurde abgebrochen; Run [#1430](https://github.com/music4ever2026-collab/Nebula2026/actions/runs/50942674805) ebenfalls `cancelled` vor verwertbarem Testresultat. Die Codeänderungen sind daher noch nicht CI-bestätigt.

## Ergänzung vom 22.12.2026 – Datei-Rollback und Teilabschluss beim Verschieben

Code-Commits:
- `4819cdebdfdc1413e9cfd5fb6140210cb07efab0` – dateiweise Kopiertransaktion für direkte Ziele, SAF und iADB ergänzt; bei Fehler wird ausschließlich das neu angelegte Ziel zurückgenommen.
- `cb8598c3c2afbb6df03708426f7aad39db8dc3bb` – iADB-Zielpfad bereits vor dem Öffnungsversuch protokolliert, damit auch ein Fehler nach möglicher Dateianlage einen Rollback-Versuch auslöst.

Datei: `app/src/main/java/de/firetvstick2k2/nebulastream/NebulaExplorerScreen.kt`

- [x] Einzelne SAF-Dateien werden nach Fehlern mit `DocumentsContract.deleteDocument(...)` zurückgenommen.
- [x] Einzelne iADB-Dateien werden nach Fehlern über den festgehaltenen Zielpfad gelöscht.
- [x] Direkte Dateisystem-Ziele werden exklusiv angelegt und bei Fehlern entfernt.
- [x] Beim Verschieben wird die Quelllöschphase gezählt. Ein Fehler nennt jetzt die Zahl bereits entfernter Quellen, die verbleibenden Quelleinträge und weist auf möglicherweise vorhandene Zielkopien hin.
- [ ] Anbieterabhängiges Rollback-Verhalten und Fehlerfälle auf echtem Gerät mit direktem Speicher, SAF und iADB prüfen.
- [ ] Nach einem fehlgeschlagenen Verschieben kontrollieren, dass die Statusmeldung und beide Fenster den tatsächlichen Zustand korrekt widerspiegeln.

Hinweis: Ein Rollback wird bestmöglich versucht. Wenn ein SAF-/iADB-Anbieter selbst das Löschen verweigert oder nicht zuverlässig implementiert, kann Nebula die Teilkopie nicht garantiertermaßen entfernen; der Rollback-Fehler wird dem ursprünglichen Fehler hinzugefügt. Es wird kein Quellobjekt gelöscht, bevor alle ausgewählten Einträge vollständig kopiert wurden.

## Änderung vom 22.12.2026 – sichere Namen und Pfadvalidierung

Code-Commits:
- `09d1129412020abd9ae4d2d9f0bbc8bb4122e43c` – erste Absicherung der Namen bei Ordneranlage und Umbenennen.
- `a9a05c594520e95db099507f9482b7579be8ef98` – Escape-Korrektur in der Zeichenprüfung.
- `40109bb7c0963c25b737816fa1cb466e6fa97a14` – Archiv-Ausgaben ebenfalls abgesichert.

Datei: `app/src/main/java/de/firetvstick2k2/nebulastream/NebulaExplorerScreen.kt`

- [x] Gemeinsame Validierung für einzelne Namen: keine leeren Namen, `.`, `..`, Slash, Backslash oder Nullzeichen.
- [x] Verhindert, dass eine Eingabe wie ein relativer Pfad aus dem aktiven Ordner herausführt.
- [x] Ordneranlage verwendet `mkdir()` statt `mkdirs()`, damit kein unbeabsichtigter Unterordnerpfad angelegt und ein bereits existierender Ordner nicht als Erfolg gemeldet wird.
- [x] Namenskonflikte werden vor der Anlage bzw. Umbenennung erkannt; bei direkten Datei-/iADB-Pfaden wird das Umbenennungsziel zusätzlich geprüft.
- [x] Archiv-Ausgaben verwenden dieselbe sichere Namensprüfung und prüfen auf vorhandene Einträge.
- [ ] Im Live-Test ungültige Namen (`../...`, verschachtelte Pfade, Backslash, leerer Name) sowie Namenskonflikte auf direktem Speicher, SAF und iADB prüfen.

## CI-Verifikation

- [x] Android Build Run [#1422](https://github.com/music4ever2026-collab/Nebula2026/actions/runs/50908770381) vom Nutzer gemeldet und von uns geprüft: Job `Build and test` erfolgreich; Unit Tests, signierter Release-APK-Build und Release-Veröffentlichung erfolgreich.
- [ ] Die nachfolgenden Änderungen zur Namens-/Pfadvalidierung benötigen noch einen eigenen vollständigen CI-Lauf.
- Android Build Run [#1426](https://github.com/music4ever2026-collab/Nebula2026/actions/runs/50931208117) für den Code-Commit #40109bb wurde als `cancelled` beendet, bevor Job-Schritte ausgeführt wurden; kein Testergebnis für diese Änderung.
- Frühere abgebrochene Runs #1419 und #1421 sind historisch dokumentiert; sie werden durch den späteren erfolgreichen Run #1422 überholt.

## Paket A – technische Gesamtdurchsicht (22.12.2026)

Code-Commit: `5a799e9806d6291abda85a57f616d73c983a915a`

Datei: `app/src/main/java/de/firetvstick2k2/nebulastream/NebulaExplorerScreen.kt`

- [x] Asynchrones Neuladen gegen veraltete Ergebnisse abgesichert: Jedes Fenster besitzt eine eigene Refresh-Generation. Nur der jüngste Auftrag darf seine Liste, Fehlermeldung und den Ladezustand aktualisieren; zusätzlich muss der gelesene Pane-Zustand noch dem aktuell geöffneten Pfad entsprechen.
- [x] Hochformat-Verschieben an das sichere zweiphasige Verfahren des Commanders angeglichen: Erst werden alle ausgewählten Zielkopien fertiggestellt, danach beginnt das Löschen der Quellen.
- [x] Fehler während der Quelllöschphase werden als Teilabschluss mit bereits entfernten und noch vorhandenen Quelleinträgen gemeldet; mögliche Zielkopien werden ausdrücklich erwähnt.
- [ ] Weitere systematische Prüfung der Navigations-, Auswahl-, Sortier-, Datei-, Archiv- und Lifecycle-Pfade abschließen.
- [ ] Batch-Kopierfehler prüfen: Bereits vollständig kopierte frühere Zieleinträge können bestehen bleiben, wenn ein späterer Eintrag fehlschlägt; die Quellen bleiben in diesem Fall erhalten. Entscheidung über eine zusätzliche Rücknahme der gesamten Batch-Zielkopien folgt in Paket B.

Hinweis: Diese Änderungen sind committet. Es wurde kein Build und keine GitHub Action manuell gestartet; GitHub Actions Run [#1438](https://github.com/music4ever2026-collab/Nebula2026/actions/runs/50967350741) wurde durch den Push automatisch angelegt, aber während `Set up job` abgebrochen (`cancelled`); Build- und Testschritte wurden nicht ausgeführt. Damit liegt weiterhin keine CI-Bestätigung für diesen Code-Commit vor.

## Noch offen – Commander vor dem Live-Test

- [ ] Gesamten Commander-Code nochmals auf Fehler in Navigation, Dateiauswahl, Sortierung, Kopieren, Verschieben, Löschen, Umbenennen, Ordneranlage und Archivfunktionen prüfen.
- [ ] Prüfen, dass Ordner-Kopier-/Verschiebevorgänge bei Fehlern keine Quelldaten verlieren und Teilkopien verständlich gemeldet werden.
- [ ] Alle Zugriffspfade prüfen: direkter interner Speicher, geschützte Android-Verzeichnisse, SAF, iADB-Fallback sowie SD-/USB-Speicher soweit vom Gerät und Anbieter bereitgestellt.
- [ ] Prüfen, dass Pane-Wechsel, Zurück-Navigation und Wiederaufnahme der App keine veralteten Pfade oder Auswahlen verwenden.
- [ ] Querformat-Shell prüfen: keine globale Kopf-/Fußnavigation und keine Android-Systemleisten im Commander; nach Verlassen korrekte Wiederherstellung.
- [ ] Lesbarkeit und Touch-Ziele auf dem S22 Ultra im Querformat beurteilen.
- [ ] Danach genau einen integrierten Live-Test mit allen Kernfunktionen durchführen.
- [ ] Gefundene Fehler gesammelt beheben und erst dann Commander als abgeschlossen markieren.

## Regeln für die weitere Arbeit

- Ausschließlich Branch `development`; `main` bleibt unangetastet, solange nicht ausdrücklich „Please Main überschreiben“ gesagt wird.
- Vor jeder Dateiänderung den aktuellen Inhalt und Blob-SHA aus GitHub abrufen und genau diesen SHA beim Update verwenden.
- Code und Dokumentation in sinnvollen Paketen committen.
- GitHub Actions/Builds nicht manuell starten. Der Nutzer führt Geräte-Builds und Live-Tests selbst aus.
- Keine grünen Builds oder bestandenen Tests behaupten, solange sie nicht tatsächlich geprüft wurden.
- Keine Root- oder Sicherheitsgrenzen umgehen. Android-Zugriffsbeschränkungen ehrlich anzeigen.
- VaultGate, Tresorinhalt/-sicherheit, Paket-ID und Lizenzierung bleiben unangetastet.

## Nach Abschluss

- [ ] Commander offiziell schließen.
- [ ] Danach ACDSee-Galerie und Bildbetrachter als nächstes großes Arbeitspaket beginnen.
- [ ] Storage Analysis erst nach Commander und ACDSee umsetzen.


### Paket A – weitere Prüfergebnisse (22.12.2026)

- [x] Vollbild-Lifecycle in `MainActivity.kt` geprüft: Im Commander-Querformat werden Systemleisten ausgeblendet und bei Verlassen bzw. Disposal wieder eingeblendet; `WindowCompat.setDecorFitsSystemWindows` wird ebenfalls zurückgesetzt.
- [x] Pane-Lifecycle und Refresh-Observer geprüft: Der Lifecycle-Observer wird an die aktuellen Pane-Zustände gebunden und beim Wechsel korrekt entfernt/neu registriert.
- [x] Auswahl- und Navigationspfade in beiden Fenstern geprüft: Pane-Wechsel und Navigation setzen die Auswahl zurück; Quelle/Ziel werden beim Start einer Dateioperation festgehalten.
- [x] Sortier- und Filterzustände geprüft; Sortierwechsel leert die bisherige Auswahl.
- [ ] **Batch-Kopieren:** Wenn mehrere Einträge nacheinander kopiert werden und ein späterer Eintrag fehlschlägt, können zuvor vollständig kopierte Zieleinträge bestehen bleiben. Die Quelle bleibt erhalten. Paket B soll eine Rücknahme der gesamten Batch-Zielkopien einschließlich aussagekräftiger Rücknahmefehler ergänzen.
- [ ] **iADB-Verzeichnis-Kopie:** `NebulaIadbUserService.copy(...)` liefert bei einem Fehler während `copyRecursively` zwar `false`, entfernt aber einen eventuell bereits angelegten Teil-Zielordner nicht. Das muss im iADB-Service selbst transaktional abgesichert werden.
- [ ] **Archiv-Zielausgabe:** `openExplorerTargetOutput(...)` legt ZIP-/7Z-/Extraktionsziele direkt an, ohne einen zentralen Rollback-Handle zurückzugeben. Ein Fehler während Erstellung/Entpacken kann daher Teilziele hinterlassen. Paket B soll Archiv-Ausgaben und Extraktion mit derselben Rollback-Strategie absichern.
- [x] **Info-Berechnung:** Geprüft; der Größenabruf läuft in einem `LaunchedEffect`, dessen Schlüssel den Eintrag und Pane-Zustand enthalten. Bei Dialog-/Eintragswechsel wird der vorherige Effekt abgebrochen; kein zusätzlicher Generation-Guard nötig.
- [ ] iADB-Kopier-/Verschiebeimplementierung vollständig prüfen; der Explorer nutzt derzeit die getrennte Kopier-/Löschphase, die Service-Methode `move(...)` darf nicht unbesehen als sicher gelten.

Diese Punkte sind konkrete Review-Ergebnisse aus den aktuellen Dateien auf `development`. Für diese Prüfrunde wurde kein Code geändert und kein Build/Workflow manuell gestartet.

### Abschluss der statischen Prüfrunde Paket A (22.12.2026)

- [x] Navigationspfade beider Commander-Fenster geprüft: Öffnen, Zurück, Parent-Eintrag, Storage-Wechsel und Pane-Aktivierung setzen die Auswahl passend zurück und aktualisieren den jeweiligen Pane-Zustand.
- [x] Auswahlmodell geprüft: Auswahl ist auf das aktive Fenster bezogen; beim Aktivieren des jeweils anderen Fensters wird die alte Auswahl verworfen.
- [x] Sortierung, Ordner-voran, Abwärtsreihenfolge, Suchfilter und Listen-/Rasteransicht geprüft.
- [x] Datei-Info-Lifecycle geprüft: Größenberechnung ist an Eintrag und Pane gebunden; beim Wechsel wird der vorherige `LaunchedEffect` abgebrochen.
- [x] Commander-Vollbild-Lifecycle in `MainActivity.kt` geprüft: Systemleisten und Insets-Verhalten werden beim Verlassen/Disposal zurückgesetzt.
- [x] Lifecycle-Refresh und Berechtigungsprüfung bei `ON_RESUME` geprüft.
- [ ] **Sicherheitsprüfung RAR:** RAR wird zunächst mit `Junrar.extract(..., extractedRoot)` in den temporären Ordner entpackt; die Pfad-/Symlink-Prüfung erfolgt anschließend beim Import. Vor dem Entpacken muss geklärt bzw. abgesichert werden, dass ein manipuliertes Archiv nicht bereits während des Bibliotheks-Extracts außerhalb des temporären Zielordners schreiben kann.
- [ ] **Paket B – Kopiertransaktionen:** Batch-Rollback für bereits erfolgreich kopierte frühere Einträge bei späterem Fehler ergänzen.
- [ ] **Paket B – iADB:** Teilziel-Rollback in `NebulaIadbUserService.copyRecursively` ergänzen und Fehlerzustände sauber zurückmelden.
- [ ] **Paket B – Archive:** Ausgabe-/Extraktionsziele für ZIP, 7Z und RAR über einen nachvollziehbaren Rollback-Mechanismus absichern.

**Paket-A-Status:** Die statische Prüfung der Navigations-, Auswahl-, Sortier- und Lifecycle-Pfade ist abgeschlossen. Die gefundenen Transaktions- und Archiv-Sicherheitsarbeiten sind bewusst als zusammenhängendes Paket B offen. Kein Code wurde in dieser Prüfrunde geändert; kein Build und keine GitHub Action manuell gestartet.

## Paket B – Transaktionssicherheit (Beginn 22.12.2026)

Code-Commits:
- `7abcebdf983ffb05253d4d4c3447ca8ac56d8e2c` – Batch-Kopiertransaktion für Commander-Kopieren, Hochformat-Verschieben und Einfügen; iADB-Service-Rollback bei fehlgeschlagener rekursiver Kopie.
- `e18a9935ad604cc7fb20a1e7aca2fe01d9ebdaef` – iADB-Service-Commit (Teil der obigen Paketänderung).
- `1615448d8b429ae97762654a216b164a81db7076` – Hochformat-Verschieben ebenfalls auf die Batch-Transaktion umgestellt.

### Erledigt
- [x] Mehrfachkopieren kopiert die ausgewählten Einträge als Batch. Schlägt ein späterer Kopiervorgang fehl, werden bereits erfolgreich angelegte Zieleinträge in umgekehrter Reihenfolge zurückgenommen.
- [x] Hochformat- und Querformat-Verschieben verwenden dieselbe Batch-Kopierphase. Erst wenn alle Zielkopien abgeschlossen sind, beginnt die Quelllöschung.
- [x] Einfügen aus der Zwischenablage verwendet die Batch-Transaktion je Quell-Pane.
- [x] iADB-Service versucht bei einem Fehler während rekursiver Kopie, das ausschließlich für diesen Vorgang neu angelegte Zielobjekt rekursiv zu entfernen.
- [x] Rollback löscht bei der Batch-Rücknahme nur Zielobjekte, die nach erfolgreicher Kopie im Zielordner erneut gefunden und damit als neu angelegt registriert wurden.

### Noch offen / Einschränkungen
- [ ] **Batch-Tracking bei Provider-Lesefehler:** Nach einer erfolgreichen Kopie wird der Zieleintrag über die Zielordnerliste ermittelt. Verweigert ein SAF-/iADB-Provider unmittelbar danach das Auflisten, kann der gerade kopierte Eintrag nicht in die Rollback-Liste aufgenommen werden. Diesen Sonderfall durch einen expliziten Rückgabe-/Rollback-Handle aus den einzelnen Backend-Kopierfunktionen schließen.
- [ ] **iADB-Rollback-Fehler sichtbar machen:** Die Service-Schnittstelle liefert aktuell nur Boolean. Ein fehlgeschlagener Rollback wird intern als Suppressed Exception angehängt, kann aber über die bestehende AIDL-Antwort nicht strukturiert an die UI weitergegeben werden. Fehlervertrag bei Gelegenheit erweitern.
- [ ] **Archiv-Erstellung:** ZIP-/7Z-Zieldateien müssen bei Fehlern während Anlage/Schreiben/Schließen zuverlässig entfernt werden.
- [ ] **ZIP-/7Z-Extraktion:** Bereits angelegte Dateien und Ordner müssen bei einem späteren Eintragsfehler als gesamte Extraktions-Transaktion zurückgenommen werden; direkte Dateisystem-, SAF- und iADB-Backends berücksichtigen.
- [ ] **RAR-Sicherheit:** Die aktuelle Junrar-Extraktion schreibt zunächst in einen temporären Ordner; die Pfad-/Symlink-Prüfung erfolgt erst nach dem Bibliotheks-Extract. Vor Freigabe muss die Bibliotheks-Extraktion selbst vor Path Traversal/Symlink-Ausbruch abgesichert werden. Bis dahin keine Sicherheitsgarantie behaupten.
- [ ] **Gerätetest:** Fehlerfälle und Rollback auf direktem Speicher, SAF und iADB testen; insbesondere Kopierfehler nach mehreren erfolgreichen Einträgen und Provider-Ausfälle.

Wichtige Semantik beim Verschieben: Scheitert die Batch-Kopierphase, bleiben alle Quellen erhalten und bereits angelegte Zielkopien werden zurückgenommen (soweit der Provider das Löschen zulässt). Scheitert erst die anschließende Quelllöschphase, wird **nicht** die Zielkopie zurückgenommen, da bereits gelöschte Quellen sonst verloren gehen könnten. Die bestehende Teilabschlussmeldung nennt die Zahl gelöschter und noch vorhandener Quelleinträge.

Es wurde kein Build und keine GitHub Action manuell gestartet. Die automatisch durch Commits ausgelösten Runs werden nicht als erfolgreich gewertet, solange sie nicht geprüft wurden.

### Paket B – Archiv-Transaktionen (Fortschritt 22.12.2026)

Code-Commits:
- `ce5331c40b243f047a5f0f61421041971cee2d96` – erste ZIP-/7z-Transaktionsintegration.
- `cd4e4f9442347b144873796891ffec9569c70535` – Transaktions-Lebensdauer korrigiert; RAR-Import ebenfalls mit Rollback-Journal verbunden.

### Erledigt
- [x] Gemeinsames Rollback-Journal für neu angelegte Archivziele ergänzt.
- [x] ZIP- und 7z-Archiv-Erstellung entfernen eine neu angelegte, unvollständige Archivdatei bei Schreib-/Abschlussfehlern.
- [x] ZIP- und 7z-Extraktion registrieren neu angelegte Dateien und Ordner; bei einem späteren Fehler erfolgt Rücknahme in umgekehrter Erstellungsreihenfolge.
- [x] Direkter Dateisystem-, iADB- und SAF-Zielpfad verwenden backend-spezifische Löschaktionen im Rollback.
- [x] RAR-Import nach der temporären Extraktion verwendet dasselbe Rollback-Journal für alle in den Zielordner importierten Dateien und Ordner.
- [x] SAF-/iADB-/Dateisystem-Ordneranlage für Archivvorgänge ist in einer gemeinsamen Funktion zusammengefasst.

### Noch offen / Sicherheitsbewertung
- [ ] Batch-Kopierfunktion: explizite Rückgabe des neu erstellten Ziel-Handles statt nachträglicher Suche in der Zielordnerliste. Damit wird auch ein direkt nach der Kopie auftretender Provider-Listfehler korrekt zurückgerollt.
- [ ] iADB-Service-Rollback-Fehler strukturiert an die UI weitergeben; aktuelle Boolean-Schnittstelle kann die Ursache nicht darstellen.
- [ ] RAR-Extraktion separat prüfen: Das Projekt pinnt Junrar **8.1.2**. Die veröffentlichten Junrar-Hinweise nennen 8.1.2 als behobene Version für die bekannten RAR5-Link-Pfadprobleme; die Extraktion wird weiterhin in einen isolierten Cache-Ordner durchgeführt. Die zusätzliche Prüfung nach dem Extract bleibt Defense-in-Depth und ersetzt keine Bibliotheksprüfung. Vor Abschluss die konkreten Header-/Link-Fälle und die tatsächliche 8.1.2-Implementierung nachvollziehen.
- [ ] Prüfen, ob beim RAR-Extract unerwartete Link-/Spezialdatei-Einträge bereits durch Junrar abgefangen oder als normale Dateien materialisiert werden; keine Freigabe allein aufgrund der nachgelagerten Symlink-Prüfung.
- [ ] Geräte-Fehlertests auf direktem Speicher, SAF und iADB nach Abschluss aller Codeänderungen.

### Transaktionssemantik
- Die Rollback-Aktionen werden direkt nach erfolgreicher Zielanlage registriert, bevor der Inhalt geschrieben wird.
- Rollback läuft rückwärts: zuerst Dateien, danach die zuvor angelegten Elternordner.
- Nur Ziele, die im aktuellen Vorgang neu angelegt wurden, werden registriert. Bereits vorhandene Ziele werden nicht überschrieben und nicht in die Rollback-Liste aufgenommen.
- Rollback-Fehler werden als Suppressed Exceptions an den ursprünglichen Fehler angehängt, statt den ursprünglichen Fehler zu verdecken.

Kein Build und keine GitHub Action manuell gestartet. Der Code ist noch nicht als gerätegetestet oder build-verifiziert markiert.



### Paket B – explizite Ziel-Handles für Batch-Rollback (22.12.2026)

Code-Commits:
- `988f5c94e37ad05c189b35c6f6f4b9eaa58f858e` – Kopierfunktionen geben den konkret neu angelegten Ziel-Eintrag zurück; Batch-Rollback benötigt kein erneutes Auflisten des Zielordners mehr.
- `e75fa8c847eb491a8316f47ebe813d3d383a8fe5` – iADB-Verzeichnis-Handle für den Rollback auf den tatsächlich angelegten iADB-Pfad korrigiert.

Datei: `app/src/main/java/de/firetvstick2k2/nebulastream/NebulaExplorerScreen.kt`

- [x] `copyExplorerEntryBetween(...)` liefert nach erfolgreicher Kopie den neu angelegten Zieleintrag zurück.
- [x] `copyExplorerFileBetween(...)` liefert den konkreten Ziel-Handle aus direktem Dateipfad, iADB-Pfad oder SAF-Dokument-URI.
- [x] Direkte Datei-/Ordnerkopien verwenden den tatsächlich erzeugten Zielpfad; SAF verwendet die beim Anlegen erhaltene Dokument-ID.
- [x] Rekursive Ordnerkopien geben den Handle des neu angelegten Zielordners zurück. Bei einem Fehler wird der Teilordner weiterhin sofort zurückgenommen.
- [x] Batch-Rollback registriert jeden Ziel-Handle unmittelbar nach erfolgreicher Kopie und entfernt ihn bei späterem Fehler in umgekehrter Reihenfolge.
- [x] Der bisherige zusätzliche `listExplorerChildren(...)`-Aufruf nach jeder Kopie entfällt. Ein nachträglicher Provider-Lesefehler kann daher nicht mehr verhindern, dass ein bereits erfolgreich kopiertes Ziel in der Rollback-Liste landet.
- [ ] Statische Prüfung der geänderten Rückgabepfade und der SAF-/iADB-Handle-Erzeugung fortsetzen.
- [ ] iADB-Service-Rollback-Fehler weiterhin strukturiert an die UI weitergeben; aktuelle Service-Schnittstelle liefert nur Boolean.
- [ ] RAR-Link-/Spezialdatei-Verhalten anhand der gepinnten Junrar-Version weiter prüfen.
- [ ] Geräte-Fehlertests auf direktem Speicher, SAF und iADB nach Abschluss der Commander-Codeprüfung.

Kein Build und keine GitHub Action manuell gestartet. Keine Aussage über Build- oder Geräte-Teststatus.


Korrektur-Commit innerhalb derselben Arbeitseinheit:
- `0f67a75d49be5e5e4919dc5abbce6be5d518c46a` – iADB-Zielordner wird sowohl beim normalen Rückgabepfad als auch beim Fehler-Rollback über den tatsächlich gespeicherten `adbPath` adressiert; der leere `filePath`-Wert wird nicht mehr als Zielpfad verwendet.

Ergänzende statische Prüfung:
- [x] Rückgabe-Handle für direkte Datei- und Ordnerkopien geprüft.
- [x] Rückgabe-Handle für iADB-Datei- und Ordnerkopien geprüft; iADB-Unterordner verwenden den vollständigen `adbPath`.
- [x] SAF-Dateien verwenden die beim `createDocument` erhaltene URI bzw. Dokument-ID; SAF-Ordner verwenden die bei Anlage zurückgegebene Dokument-ID.
- [x] Rollback der bereits erfolgreich kopierten Batch-Einträge läuft weiterhin in umgekehrter Reihenfolge.
- [ ] Provider-Fehler und tatsächliches Löschen auf Geräten bleiben Live-Test-Punkte; statische Prüfung ersetzt keinen SAF-/iADB-Gerätetest.


## Paket B – iADB-Fehlervertrag und RAR-Vorabprüfung (22.12.2026)

Code-Commits:
- `50801e85e718da67a002af6c62172ce6d3d4753d` – iADB-Service gibt Fehler bei rekursiver Kopie einschließlich Rollback-Fehler als aussagekräftige Runtime-Exception über Binder zurück.
- `e1ac7e29055bf4c7ba1fbe02f2606859f3595968` – RAR-Header-Vorabprüfung vor dem Dateisystem-Extract ergänzt; absolute/relative Ausbruchspfade und Redirect-/Link-Einträge werden abgewiesen.
- `ea5614e950d4abbde72e08cdff4f565640f091f3` – iADB-Kopiervalidierung meldet fehlende Quelle/Ziel, nicht vorhandene Quelle, bestehendes Ziel und Selbst-/Unterordnerkopien konkret.

### iADB
- [x] Vor der Kopie werden Quelle und Ziel validiert; vorhandene Ziele werden nicht überschrieben.
- [x] Bei einem Fehler während rekursiver Kopie wird ausschließlich das neu angelegte Zielobjekt zurückgenommen.
- [x] Ein Fehler beim Rücknehmen des Teilziels wird zusätzlich zur ursprünglichen Kopieursache in einer nutzerlesbaren Meldung genannt.
- [x] Die Service-Schnittstelle aus der iADB-Bibliothek bleibt unverändert. Statt einer nichtssagenden Boolean-Antwort wird bei einem echten Kopierfehler eine `IllegalStateException` mit Detailmeldung über den Binder-Aufruf weitergegeben.
- [x] Der Explorer verwendet bereits `runOperation(...)`, das die Exception-Nachricht in die Statusmeldung übernimmt. Der Fehler wird damit in der vorhandenen Oberfläche angezeigt.
- [ ] Verhalten der konkreten iADB-Bibliotheks-/Binder-Version auf einem Android-Gerät prüfen; Remote-Runtime-Exception und Rollback-Fehleranzeige sind statisch nachvollzogen, aber nicht live getestet.

### RAR
- [x] Vor dem ersten Dateisystem-Extract werden die Archiv-Header mit `Archive(File[, password])` gelesen.
- [x] Leere, absolute, laufwerksbasierte und mit `.`/`..` ausbrechende Pfade werden vor dem Extract abgewiesen.
- [x] Die kanonische Zielpfadprüfung stellt sicher, dass jeder Eintrag innerhalb des temporären Entpackordners liegt.
- [x] RAR5-Redirect-/Link-Einträge werden bewusst abgewiesen und nicht an den Dateisystem-Extractor übergeben. Diese Funktion ist für den Explorer nicht erforderlich.
- [x] Die bestehende zusätzliche Prüfung nach dem Extract (kanonische Pfadgrenze und keine symbolischen Links beim Import) bleibt als Defense-in-Depth bestehen.
- [x] Junrar ist auf Version 8.1.2 gepinnt. Die Release-Notizen nennen Korrekturen für RAR5-Link-Pfadbehandlung; siehe https://github.com/junrar/junrar/blob/master/CHANGELOG.md und Sicherheitsmeldung https://github.com/junrar/junrar/security/advisories/GHSA-ccq9-hw6f-p9cm.
- [ ] RAR-Header-API und das Verhalten mit realen/verschlüsselten Archiven auf Geräte-/Testdaten verifizieren; keine Build- oder Laufzeitbestätigung behaupten.
- [ ] Tests mit absichtlich manipulierten Traversal-Pfaden und Redirect-Headern durchführen; der Nutzer führt Builds und Geräteprüfungen aus.

### Verifikation und Grenzen
- [x] Änderungen erfolgen ausschließlich auf `development`; `main` wurde nicht verändert.
- [x] Vor jedem Update wurde die aktuelle Datei aus `development` geholt und deren aktueller Blob-SHA für das Update verwendet.
- [x] Commander-Fehlermeldungen laufen über den bestehenden `runOperation`-Statuspfad.
- [ ] Android-Build, Unit-Tests, GitHub Actions und Geräteprüfungen bleiben offen. Es wurde nichts manuell gestartet.
- [ ] Nach Abschluss der statischen Codeprüfung folgt später ein integrierter Gerätetest; gemäß Projekt-Roadmap erst nach Abschluss von Commander und ACDSee.



---

# Übergabe für den nächsten Arbeitschat – Stand 22.12.2026

## Aktueller Ausgangspunkt

- Repository: `music4ever2026-collab/Nebula2026`
- Ausschließlicher Arbeitsbranch: `development`
- Letzter dokumentierter Übergabe-/Arbeitsstand: Paket B – Transaktionssicherheit und Archiv-Schutz.
- Letzter bekannter Stand der zentralen Dateien:
  - `app/src/main/java/de/firetvstick2k2/nebulastream/NebulaExplorerScreen.kt` – Blob SHA `7b7b7f4d7870d6dbb4a5766cfd966733082f08df`
  - `app/src/main/java/de/firetvstick2k2/nebulastream/NebulaIadbUserService.kt` – Blob SHA `80f8bf8bc1dcfbd283251d737fb9004e76a87183`
- Diese SHAs sind ein Orientierungspunkt. **Vor jeder weiteren Änderung müssen Branch-Head, Dateiinhalt und Blob-SHA erneut direkt aus GitHub abgerufen werden.**

## Zuletzt umgesetzte Sicherheitsarbeiten

### Kopier- und Verschiebetransaktionen
- [x] Batch-Kopieren und Einfügen verwenden eine gemeinsame Transaktionslogik.
- [x] Beim Verschieben werden zuerst alle Zielkopien erstellt; erst danach beginnt die Quelllöschung.
- [x] Bei einem Fehler in der Kopierphase werden zuvor angelegte Zielobjekte in umgekehrter Reihenfolge zurückgenommen, soweit das jeweilige Backend das Löschen zulässt.
- [x] Kopierfunktionen liefern konkrete Ziel-Handles zurück. Das Rollback ist nicht mehr von einem nachträglichen Auflisten des Zielordners abhängig.
- [x] SAF-, iADB- und direkte Dateisystem-Ziele verwenden backend-spezifische Handles.
- [x] Bei Fehlern in der Quelllöschphase bleiben Zielkopien bewusst bestehen, damit bereits gelöschte Quellen nicht durch ein nachträgliches Löschen der Ziele verloren gehen.

### iADB
- [x] Quelle und Ziel werden vor der rekursiven Kopie validiert.
- [x] Ein neu angelegtes Teilziel wird bei einem Kopierfehler rekursiv zurückgenommen.
- [x] Fehler beim Rollback werden zusätzlich zur ursprünglichen Fehlerursache weitergegeben.
- [x] Der Service wirft bei Kopierfehlern eine aussagekräftige Runtime-Exception; die bestehende Explorer-Statusbehandlung zeigt die Fehlermeldung an.
- [ ] Binder-/Bibliotheksverhalten und tatsächliches Rollback auf dem Gerät verifizieren.

### ZIP / 7z / RAR
- [x] ZIP-/7z-Erstellung entfernt unvollständige neu angelegte Archive bei Schreib-/Abschlussfehlern.
- [x] ZIP-/7z-Extraktion und RAR-Import registrieren neu angelegte Ziele in einem Rollback-Journal.
- [x] Rollback läuft rückwärts; Rollback-Fehler verdecken den ursprünglichen Fehler nicht.
- [x] RAR-Header werden vor dem ersten Dateisystem-Extract geprüft.
- [x] Absolute Pfade, Laufwerkspfade, leere/ungültige Pfade und Traversal-Komponenten werden abgewiesen.
- [x] RAR5-Redirect-/Link-Einträge werden vor dem Extract abgewiesen.
- [x] Nachgelagerte kanonische Pfad- und Symlink-Prüfungen bleiben als zusätzliche Schutzschicht erhalten.
- [x] Junrar ist auf Version `8.1.2` gepinnt.
- [ ] API-/Laufzeitverhalten der tatsächlich eingebundenen Junrar-Version mit echten und verschlüsselten Archiven prüfen.
- [ ] Manipulierte RAR-Testarchive mit Traversal-Pfaden und Redirect-Headern prüfen.

## Nächster Arbeitsschritt – noch keine neue Implementierung starten

Zuerst eine **abschließende statische Gesamtdurchsicht von Commander/Explorer** durchführen. Dafür die aktuellen Dateien auf `development` frisch abrufen und insbesondere diese Bereiche systematisch nachvollziehen:

1. Kopier- und Verschiebepfade: direkte Dateioperationen, rekursive Ordner, Batch-Auswahl, Einfügen und Fehler während der Quelllöschung.
2. Rollback-Journal: Registrierung unmittelbar nach Zielanlage, Reihenfolge der Rücknahme, SAF-/iADB-Löschpfade und Verhalten bei Rollback-Fehlern.
3. Archivpfade: ZIP, 7z und RAR – Anlage, Schreiben, Schließen, Extraktion, temporäre Dateien und Bereinigung.
4. RAR-Preflight: Junrar-8.1.2-API-Kompatibilität, Header-Normalisierung, Redirect-/Link-Erkennung und kanonische Pfadgrenzen.
5. iADB: Service-Validierung, rekursive Kopie, Teilziel-Rollback, Exception-Transport über Binder und Explorer-Fehleranzeige.
6. Navigation und Lifecycle: Pane-Wechsel, Parent-Navigation, Refresh-Generationen, Auswahlzustand, App-Wiederaufnahme und Berechtigungswechsel.
7. Querformat-Shell: Ausblenden und Wiederherstellen von globalem Header, Bottom-Navigation, Systemleisten und Insets.
8. Keine Änderungen an VaultGate, Tresorinhalt/-sicherheit, Paket-ID oder Lizenzierung.

**Ergebnis der Durchsicht:** Nur konkret belegte Fehler korrigieren. Änderungen gebündelt und mit aktueller Blob-SHA absichern; passende Dokumentation im selben Arbeitspaket ergänzen. Wenn kein Fehler gefunden wird, den Review-Stand dokumentieren und keine unnötigen Codeänderungen erzeugen.

## Danach: geplanter Ablauf

- [ ] Statische Gesamtdurchsicht abschließen und Befunde dokumentieren.
- [ ] Falls erforderlich, gefundene Fehler gesammelt beheben und erneut statisch prüfen.
- [ ] Commander-Status erst nach vollständiger Prüfung als statisch abgeschlossen markieren.
- [ ] Danach gemäß Projektplanung genau einen integrierten Gerätetest auf dem Samsung S22 Ultra mit direktem Speicher, SAF und iADB sowie Datei-/Archiv-Fehlerfällen durchführen.
- [ ] Gefundene Gerätefehler gebündelt beheben; erst nach erfolgreicher Nutzerprüfung Commander offiziell schließen.
- [ ] Anschließend ACDSee-Galerie und Bildbetrachter als nächstes Arbeitspaket beginnen.
- [ ] Storage Analysis erst nach Commander und ACDSee angehen.
- [ ] MP3-Tag-Editor, Hex-Editor, HTML-Viewer und weitere Browser-/Videoanbieter bleiben spätere Ideen und werden nicht vorgezogen.

## Verbindliche Arbeits- und Testgrenzen

- Ausschließlich `development`; `main` bleibt unangetastet.
- Vor jeder Dateiänderung aktuellen Inhalt und Blob-SHA frisch abrufen; genau diesen SHA beim Update verwenden.
- Jeden Arbeitsschritt in einer passenden Markdown-Datei dokumentieren; erledigte Punkte abhaken, offene Punkte und neue Ideen festhalten.
- Keine GitHub Actions, Builds, Flash-Vorgänge oder Hardwaretests eigenständig starten.
- Automatisch durch Push ausgelöste Actions nicht als erfolgreich werten, solange ihr Ergebnis nicht tatsächlich geprüft wurde.
- Statische Codeprüfung, CI-Build und echter Gerätetest klar voneinander unterscheiden.
- Stabilität und Datenerhalt haben Vorrang. Kein Rollback von Zielkopien nach bereits teilweise erfolgter Quelllöschung.
- Keine Root-Nutzung und keine Umgehung von Android-/Provider-Sicherheitsgrenzen.

## Aktueller Verifikationsstatus

- Statische Implementierungsarbeiten zu Paket B sind dokumentiert.
- Die jüngsten iADB- und RAR-Änderungen wurden statisch nachvollzogen.
- **Kein bestätigter Build-/Teststatus für die letzten Änderungen.**
- **Keine Geräteverifikation** der SAF-/iADB-Provider, Binder-Exception-Übertragung oder Archiv-Fehlerfälle.
- Die im älteren Verlauf dieser Datei aufgeführten offenen Punkte zu Batch-Rollback, expliziten Ziel-Handles, iADB-Fehlerweitergabe und RAR-Vorabprüfung sind durch die oben dokumentierten späteren Paket-B-Arbeiten teilweise erledigt. Maßgeblich für den nächsten Chat ist diese konsolidierte Übergabe; die zugehörigen Live-/Build-Prüfungen bleiben offen.


## Paket B – Schutz vor symbolischen Links (22.12.2026)

Code-Commits:
- `ac41d07704af5555e67a14c54a552f3c1ebefc45` – Link-Erkennung und sichere Behandlung in Explorer/iADB.
- `d52ab527a121e20713b46ca782aea95ca70591d8` – Bild-/Datei-Öffnung zusätzlich blockiert und Sortierung korrigiert.

### Statisch festgestelltes Risiko

- File.isDirectory folgt symbolischen Links. Die bisherige direkte Explorer-Auflistung und die rekursive iADB-Kopierfunktion unterschieden Links nicht zuverlässig von normalen Verzeichnissen.
- Ein Link auf ein Verzeichnis konnte dadurch wie ein normaler Ordner geöffnet bzw. rekursiv traversiert werden. Bei einem Link zurück in einen übergeordneten Ordner bestand zusätzlich das Risiko einer Rekursionsschleife.
- Beim iADB-Löschen konnte eine rekursive Traversierung eines Links unbeabsichtigt dessen referenzierten Inhalt erreichen.

### Umgesetzt

- [x] ExplorerEntry kennzeichnet symbolische Links ausdrücklich.
- [x] Direkte Speicherauflistung erkennt Links vor der Verzeichnis-Typbestimmung; Links werden nicht als Ordner dargestellt.
- [x] iADB-Auflistung liefert symbolicLink separat und behandelt Links nicht als Ordner.
- [x] Das Öffnen, Kopieren, Verschieben und Lesen/Archivieren markierter Links wird im Explorer abgewiesen.
- [x] Direkte Speicherlöschung entfernt bei einem Link nur den Link selbst.
- [x] iADB prüft den Quellpfad und jede Ebene der rekursiven Kopie auf symbolische Links.
- [x] iADB-Löschung entfernt einen Link selbst, statt seinem Ziel zu folgen.
- [x] Der iADB-Service-Move-Pfad weist einen symbolischen Quell-Link ebenfalls ab.

### Verbleibende Prüfung

- [x] Statische Prüfung der neuen Link-Erkennung auf Android API 26+ und der JSON-Kompatibilität zwischen Explorer und iADB-Service abgeschlossen; API-Minimum und Feldübergabe stimmen überein.
- [ ] Gerätetest mit einem symbolischen Link auf eine Datei, einem Link auf einen Ordner und einem Link zurück in einen übergeordneten Ordner.
- [ ] Kopieren, Archivieren, Größenberechnung und Löschen mit solchen Einträgen auf direktem Speicher und iADB prüfen.
- [ ] SAF-Verhalten separat prüfen; SAF-Provider liefern Dokumente und keine verlässlich erkennbaren Dateisystem-Symlink-Metadaten.

### Verifikation

- Statische Codeänderung und Dokumentation gemeinsam auf development.
- Kein Build, keine GitHub Action manuell gestartet und kein Gerätetest durchgeführt.
- Keine Build-/Testfreigabe behauptet.
- main, VaultGate, Tresorinhalt/-sicherheit, Paket-ID und Lizenzierung bleiben unverändert.

- [x] Ergänzende Sichtprüfung: Der direkte Bild-/Datei-Öffnungspfad weist markierte symbolische Links jetzt ebenfalls ab; zuvor hätte die Bildvorschau die URI unabhängig vom Stream-Helper laden können.
- [x] Symbolische Links werden in direkter Speicher- und iADB-Auflistung konsistent hinter echten Verzeichnissen sortiert.



## Paket B – Lifecycle-Refresh und sichere direkte Rekursion (23.12.2026)

Code-Commit:
- `56a108528102a41fc04a4f2d67f95e70971fa69e` – SAF-/iADB-Panes bei App-Wiederaufnahme aktualisieren und symbolische Links in direkten rekursiven Dateioperationen sicher behandeln.

### Statisch festgestellte Befunde

1. **Lifecycle / Wiederaufnahme**
   - Der bisherige `ON_RESUME`-Pfad aktualisierte gespeicherte Ordner nur, wenn `filePath` gesetzt war.
   - SAF-Panes und iADB-Panes verwenden stattdessen `tree/documentId` bzw. `adbPath`; nach Rückkehr in die App blieben ihre Listen daher möglicherweise veraltet.
   - Korrektur: Beide Pane-Zustände werden anhand von `ready` aktualisiert. Nur wenn das linke Pane nicht bereit ist und direkter Speicherzugriff verfügbar wird, wird der Standardordner initialisiert.

2. **Direkte rekursive Kopie / Löschung**
   - Die vorherige Symlink-Schutzmaßnahme erkannte Links als einzelne Explorer-Einträge. Die direkte Ordnerkopie verwendete darunter jedoch weiterhin `File.copyRecursively`; dadurch war die Link-Prüfung innerhalb eines kopierten Unterbaums nicht explizit abgesichert.
   - Korrektur: Eigene rekursive Kopierfunktion prüft jede Quellebene mit `Files.isSymbolicLink`, bevor sie den Dateityp bestimmt oder Kinder auflistet. Ein Link im Unterbaum bricht die Kopie ab; das neu angelegte Teilziel wird anschließend sicher zurückgenommen.
   - Direkte rekursive Löschung und Archiv-Rollback von temporären Zielordnern verwenden jetzt ebenfalls eine eigene Funktion: Links werden selbst gelöscht und ihre Ziele nicht traversiert.

### Erledigt

- [x] SAF- und iADB-Panes werden nach `ON_RESUME` aktualisiert.
- [x] Link-Prüfung greift auch auf jeder Ebene direkter rekursiver Ordnerkopien.
- [x] Teilkopie-Rollback verwendet dieselbe link-sichere Löschroutine.
- [x] Direkte Ordnerlöschung folgt symbolischen Links nicht.
- [x] Archiv-Ordner-Rollback verwendet die link-sichere Löschroutine.
- [x] Statische Nachprüfung: keine verbleibende Verwendung von `File.copyRecursively` oder `target.deleteRecursively()` im Explorer-Operationspfad.
- [x] Änderung und Dokumentation erfolgen ausschließlich auf `development`; `main` bleibt unangetastet.

### Weiter offen / Geräteprüfung

- [ ] S22 Ultra: direkter Speicher – Ordnerkopie mit einem Link auf Datei, Ordner und übergeordnetes Verzeichnis; Kopie muss sauber abbrechen und Teilziel entfernen.
- [ ] S22 Ultra: Löschen eines Ordners mit enthaltenem Symlink darf nur den Link selbst entfernen, nicht dessen Zielinhalt.
- [ ] S22 Ultra: SAF-Ordner nach App-Wechsel und Rückkehr aktualisieren.
- [ ] S22 Ultra: iADB-Ordner nach App-Wechsel und Rückkehr aktualisieren.
- [ ] ZIP/7z/RAR mit realen und absichtlich fehlerhaften Testarchiven sowie Rollback bei Provider-Fehlern prüfen.
- [ ] Android-Build und automatisierte Tests bleiben unbestätigt; es wurde nichts manuell gestartet.

### Statische Review-Grenzen

- ZIP4J-Extraktion bleibt stream-/callback-basiert; normalisierte Pfade und doppelte normalisierte Einträge werden vor dem Schreiben geprüft.
- 7z-Extraktion verwendet normalisierte Pfade und doppelte Eintragsprüfung; 7z-Link-Metadaten werden nicht als Dateisystem-Links materialisiert, sondern über die Stream-Ausgabe als regulärer Inhalt behandelt.
- RAR-Header-Vorabprüfung weist Redirect-Einträge zurück; Junrar bleibt auf 8.1.2 gepinnt. Das ersetzt keine Tests mit echten, verschlüsselten und manipulierten Archiven.
- SAF-Provider können Symlink-Metadaten nicht zuverlässig als Dateisystem-Links bereitstellen; dieses Backend muss separat auf dem Gerät geprüft werden.
- Die Querformat-Shell verwendet einen auf den Explorer-Querformatzustand begrenzten `DisposableEffect`; Systemleisten werden beim Verlassen wieder eingeblendet. Das tatsächliche Verhalten und Insets bleiben Gerätetestpunkte.

Kein Build, keine GitHub Action, kein Flash- und kein Hardwaretest wurde gestartet. Der Code ist statisch nachgeprüft, aber nicht build- oder geräteverifiziert.



### Ergänzende iADB-Move-Prüfung (23.12.2026)

Code-Commit:
- `c6890bd5f55b14c5ab37a7ef3e362cc79f40d7d6` – unvollständige Zielkopien beim iADB-Move-Fallback zurücknehmen.

- [x] Statisch festgestellt: Wenn `renameTo` nicht möglich war und die anschließende rekursive Kopie fehlschlug, konnte der bisherige Move-Fallback ein unvollständiges Ziel zurücklassen.
- [x] Vor der Quelllöschung wird weiterhin zuerst die vollständige Zielkopie erstellt.
- [x] Bei einem Fehler in der Kopierphase wird das ausschließlich neu angelegte Teilziel zurückgenommen; ein Rollback-Fehler wird an die ursprüngliche Ursache angehängt.
- [x] Erst nach vollständiger Zielkopie beginnt die Quelllöschung.
- [x] Wenn die Quelllöschung fehlschlägt, bleibt die vollständige Zielkopie bewusst erhalten; die Fehlermeldung weist auf den möglichen Doppelbestand hin, statt die einzige vollständige Kopie zu entfernen.
- [ ] iADB-Move-Fallback und Fehlertransport über Binder auf dem S22 Ultra prüfen.

Auch diese Änderung ist nur statisch geprüft. Kein Build, keine GitHub Action und kein Gerätetest wurde gestartet.



## CI-Korrektur nach Run #1470 (23.12.2026)

Fehlgeschlagener Lauf:
- [Android Build #1470](https://github.com/music4ever2026-collab/Nebula2026/actions/runs/51202287660)
- Commit des Laufs: `052d639cb9c48da447ce2c7641c42d18f6bc0d3a`
- Fehler in beiden Varianten: `NebulaIadbUserService.kt:132:5 Missing return statement`

Ursache:
- Die Methode `copy` gibt `Boolean` zurück.
- Nach dem Umbau auf Transaktions-/Rollback-Behandlung stand der `try/catch`-Ausdruck am Ende des Blockkörpers, aber ohne explizites `return`.
- Kotlin verlangt hier eine Rückgabe; deshalb brachen `compileShareDebugKotlin` und `compilePersonalDebugKotlin` ab. Der Emulator-/API-Kompatibilitätstest und APK-Schritte wurden übersprungen.

Korrektur:
- [x] `try/catch`-Ausdruck explizit mit `return try` zurückgeben.
- [x] Korrektur ausschließlich auf `development`.
- [x] Keine Änderung an `main`.
- [x] Keine erneute Action und kein Build durch den Assistenten gestartet.

Fix-Commit:
- `350f9d1f2930d256ad358c1b60ecbbdf5b607595` – `fix(iadb): return transactional copy result`

Offen:
- [ ] Nächsten vom Nutzer gestarteten CI-Lauf auswerten.
- [ ] Bei grünem Build S22 Ultra-Gerätetests gemäß obiger Checkliste durchführen.

Status: Fehlerursache anhand des tatsächlichen GitHub-Joblogs bestätigt und Korrektur committed. Der Fix ist noch nicht durch einen neuen Build verifiziert.


## S22-Gerätetest – asymmetrischer Commander-Speicherzugriff (23.12.2026)

- Nutzer meldet: Links ist direkter interner Speicher sichtbar, rechts bleibt *Noch kein Speicher ausgewählt*; das Antippen erzwingt SAF.
- Ursache am getesteten development-Stand `680fa3c` nachvollzogen: Nur das linke Fenster nutzte beim Initialisieren den direkten Standardordner. Das rechte Fenster startete ohne gespeicherten Ordner leer. Alle drei `onPickRoot`-Pfade (links/rechts/hochkant) starteten unabhängig von der globalen Android-Speicherberechtigung direkt `OpenDocumentTree`.
- Korrektur: Beide Fenster verwenden dieselbe Initialisierungslogik. Bereits ausdrücklich ausgewählte SAF-/iADB-Pfade und gültige gespeicherte direkte Pfade bleiben erhalten. Bei bereits erteiltem direktem Zugriff werden beide leeren Fenster auf den direkt lesbaren internen Speicher gesetzt. Auch beim Zurückkehren aus Androids Berechtigungseinstellungen werden uninitialisierte Fenster symmetrisch berücksichtigt.
- Die Speicher-Schaltflächen zeigen in beiden Ausrichtungen eine gemeinsame Auswahl: **Interner Speicher (direkt)** oder ausdrücklich **Ordner / SD-Karte / USB (SAF)**. SAF wird ausschließlich durch dessen eigene Auswahl gestartet; bei verweigertem direktem Zugriff kein stiller SAF-Wechsel. iADB bleibt unverändert eine manuell gewählte letzte Fehleralternative. Android-Schutzgrenzen bleiben unangetastet.
- Ergebnisse des SAF-Dialogs und der Android-Berechtigungseinstellungen werden dem Fenstereingang zugeordnet, der den Dialog gestartet hat, nicht einem später eventuell anderen aktiven Fenster.
- Regressionstests: beide leeren Fenster, gespeicherter linker direkter Pfad + leeres rechtes Fenster, explizite SAF/iADB-Auswahl und Start ohne Direktberechtigung.
- Nächste Prüfung: automatischen Android-Build dieses Änderungspakets prüfen. Auf S22 mit erteilter Berechtigung Commander im Querformat öffnen; beide Fenster müssen direkt den internen Speicher zeigen, Ordner unabhängig navigieren, Speicherwahl links/rechts direkt wechseln; SAF nur nach bewusster Auswahl öffnen. Hochformat-Fensterwechsel ebenfalls prüfen.
- Vor Build-Verifikation keine Geräte- oder Build-Freigabe behauptet. Keine Änderung an main, VaultGate, Paket-ID, Lizenzierung oder Dateioperationen.
