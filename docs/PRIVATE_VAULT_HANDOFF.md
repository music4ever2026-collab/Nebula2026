# NEBULA – Neustart des privaten Containers

Stand: 15.12.2026

## Verbindlicher Neustart

Der bisherige Private Vault wurde aus der aktiven App-Implementierung entfernt. Es wird keine bestehende Tresor-Datei, kein bisheriges Containerformat und keine bisherige Verschlüsselungs- oder Speicherarchitektur weiterverwendet.

### Was bleibt

- Der versteckte Einstieg über sechs Berührungen oben rechts im Explorer.
- Die bestehende Verknüpfung von diesem Einstieg zur Activity `VaultAccessActivity`.
- Eine eigenständige Startoberfläche mit der Schaltfläche **„Container erstellen“**.
- Die übrige NEBULA-App bleibt unverändert.

### Neues Dateiformat

- Festgelegte Dateiendung: **`.NFC`**.
- Eine einzelne `.NFC`-Datei enthält später mehrere Dateien und Verzeichnisse.
- Das Format wird eigenständig entwickelt und ist kein umbenanntes ZIP-, RAR- oder 7z-Archiv.
- Die vorhandenen ZIP-, 7z- und RAR-Funktionen des normalen Explorers bleiben unverändert.
- Verschlüsselung mit Passwort ist für das neue Format vorgesehen; Dateiinhalte und Inhaltsverzeichnis sollen authentifiziert verschlüsselt sein.
- Keine Übernahme von NFAULT01, alten Headern, Schlüsselumschlägen, Kryptoparametern, SAF-Updateverfahren oder alten Manifesten.
- Der äußere Dateiname und das Symbol sollen später neutral/unauffällig sein. Das ist optische Diskretion, keine Garantie forensischer Unsichtbarkeit.

## Arbeitsregeln

- Repository: `music4ever2026-collab/Nebula2026`
- Ausschließlich Branch `development`; `main` bleibt unangetastet.
- Package/Application ID bleibt `de.firetvstick2k2.nebulastream`.
- Lizenzsystem, TSL1, Licence Studio, Product Claim, Topf-Secret-Admin-Activation und Ephemeriden-Engine bleiben unangetastet.
- Vor jeder Dateiänderung aktuellen Branch-HEAD und Blob-SHA der betroffenen Datei abrufen.
- Keine unnötigen Builds oder GitHub-Actions starten.
- Keine Build-, Test- oder Geräteerfolge behaupten, ohne sie tatsächlich geprüft zu haben.
- Vorhandene alte Containerdateien des Benutzers niemals automatisch verändern oder löschen.

## Neustart-Audit / erledigt

- Die alte Container-Engine `NebulaVaultContainer` wurde entfernt.
- Die alte SAF-Speicher- und Update-Engine `VaultSafContainerStore` wurde entfernt.
- Die alten Schlüssel-/Krypto-Komponenten `VaultCryptoStore` und `VaultBiometricKeyStore` wurden entfernt.
- Die alte Dateiregistrierung, Dateiauswahl und Medienansicht wurden entfernt.
- Die alten Crypto-/Container-Tests und Format-/Restart-Spezifikationen wurden entfernt.
- Nachträglich entdeckte Android-Krypto-Kompatibilitäts- und Argon2-Benchmark-Spike-Tests wurden ebenfalls entfernt.
- Bouncy Castle 1.87 ist inzwischen als Laufzeitabhängigkeit für Argon2id eingebunden; dies ist neu für NFC und unabhängig von den unveränderten Explorer-Archivabhängigkeiten.
- `VaultAccessActivity` ist weiterhin nur eine Startoberfläche mit deaktiviertem Button „Container erstellen“.
- Der Sechs-Tap-Einstieg in `MainActivity.kt` wurde nicht verändert.
- Package/Application ID und Lizenz-/Aktivierungslogik wurden nicht verändert.
- Die Archivimplementierung `NebulaExplorerArchive`, die zugehörigen Explorer-Tests und ZIP/7z/RAR-Abhängigkeiten bleiben unverändert.

## NFC-Formatentwurf

- Neue Spezifikation: `docs/NFC_FORMAT_SPEC.md`.
- Festgehalten sind Zielbild, Abgrenzung zum Explorer, unkomprimierte Speicherung in Version 1, verschlüsselte Metadaten, blockweise authentifizierte Datenverschlüsselung, Absturzsicherheit und Implementierungsphasen.
- Kryptografie-Grundbausteine wurden neu angelegt: Argon2id v1.3 (64 MiB, 3 Iterationen, Parallelität 1) und AES-256-GCM (96-Bit-Nonce, 128-Bit-Tag).
- Implementierung: `vault/nfc/NfcCrypto.kt`; Unit-Testdatei: `vault/nfc/NfcCryptoTest.kt`.
- Bouncy Castle 1.87 ist als Laufzeitabhängigkeit für Argon2id eingebunden; die Explorer-Archivabhängigkeiten bleiben unverändert.
- Die Kryptografie-Bausteine sind noch nicht durch einen Build oder Tests verifiziert.
- Das Version-1-Binärlayout wurde spezifiziert: fester Header, blockweise verschlüsselte Nutzdaten, authentifiziert verschlüsseltes Inhaltsverzeichnis und Footer mit Manifest-Offset/Länge.
- Erste Kotlin-Grundbausteine: `NfcFormat.kt` mit Header-/Footer-Codecs, festen Limits und strikter relativer Pfadvalidierung; Unit-Tests in `NfcFormatTest.kt`.
- Blockgröße: maximal 1 MiB; Dateiinhalte werden unkomprimiert gespeichert.
- Festgelegte Grenzen: maximal 10 GiB pro NFC-Container und 10.000 Einträge (Dateien und Ordner zusammen). Die Gesamtzahl der Container ist nicht künstlich begrenzt.
- Schreibmodell: vollständige temporäre Neuschreibung und atomare Ersetzung, sofern der Provider dies unterstützt; kein unsicheres In-Place-Update.
- `NfcManifest.kt` implementiert ein begrenztes Binärschema für Einträge und Blockreferenzen samt Pfad-, ID-, Elternordner-, Größen-, Index- und Überlappungsprüfung.
- `NfcManifestRecord.kt` verschlüsselt das Inhaltsverzeichnis als eigenen AES-GCM-Datensatz; die AAD bindet Version, Datensatztyp und Container-ID.
- Unit-Tests: `NfcManifestTest.kt` und `NfcManifestRecordTest.kt`.
- `NfcDataBlock.kt` implementiert den 41-Byte-Datenblock-Header, zufällige GCM-Nonce, AES-GCM-Ciphertext und AAD-Bindung an Version, Container-ID, Objekt-ID, Blockindex, Klartextlänge und Datensatztyp.
- Der Codec prüft die erwarteten Manifestdaten und die exakte Datensatzlänge; Tests liegen in `NfcDataBlockTest.kt`.
- `NfcContainer.kt` implementiert den JVM-Streaming-Writer (OutputStream) und Seekable-Reader. Dateien werden in höchstens 1-MiB-Blöcken geschrieben und extrahiert; Manifest/Footer werden beim Öffnen validiert.
- Der Writer prüft Pfade, Elternordner, Quellgrößen und Containerlimits. Der Reader löscht den abgeleiteten Schlüssel bei `close()`.
- Tests liegen in `NfcContainerTest.kt` (Roundtrip mit Datei über 1 MiB, leere Datei, falsches Passwort, abgeschnittene Datei und fehlerhafte Quelldatenströme). Noch nicht ausgeführt.
- Die Spezifikation bleibt ein Architekturentwurf, bis das vollständige Format festgelegt ist.

## Nächste Schritte

1. Eigenständigen Kotlin/JVM-Kern für NFC-Reader/Writer mit begrenztem Speicher und Blockstreaming entwickeln.
2. Unit-Tests für den vollständigen Container ergänzen: Roundtrip, falsches Passwort, manipulierte/trunkierte Daten, ungültige Längen/Pfade und unterbrochene Schreibvorgänge.
3. Kryptografie-/Formatcode nach dem ersten lokalen Build/Test härten.
4. Android-SAF/iAdb-Speicheradapter ergänzen.
5. Erstellungs-/Öffnungsoberfläche integrieren.
6. Später neutrale äußere Darstellung und Dateisymbol gestalten.

## Verifizierungsstatus

- Der vorherige Signed-Release-Run wurde vom Benutzer als grün bestätigt.
- In diesem Arbeitsschritt wurden keine Builds, Tests oder GitHub Actions gestartet.
- Die neuen NFC-Spezifikationsdatei und Bereinigungen sind committed; Kompilierung und Geräteverhalten sind nicht geprüft.


## Sichere lokale NFC-Transaktionen

- `NfcContainerFileStore.kt` ergänzt die lokale Transaktionsschicht: temporäre Datei im Zielverzeichnis, Flush/ `force(true)`, erneutes Öffnen und vollständige Authentifizierung aller Datenblöcke vor der Übernahme.
- Es wird ausschließlich atomar ersetzt; ein nicht-atomarer Fallback ist ausgeschlossen. Fehler führen zur Bereinigung der temporären Datei.
- `NfcContainerFileStoreTest.kt` deckt erfolgreiche Ersetzung, unverändertes Original bei fehlerhaftem Quellstrom sowie nicht unterstützte atomare Ersetzung inklusive Temp-Bereinigung ab.
- Die Tests sind noch nicht ausgeführt. Android-SAF/iAdb und provider-spezifische Wiederherstellung bleiben offen.


## Android-SAF-Ersetzung und Wiederherstellung – verbindliche Entscheidung

- Vorhandene SAF-Dokumente werden niemals direkt und blind überschrieben.
- Der neue NFC-Container wird zuerst vollständig lokal erstellt und authentifiziert, dann als temporäres SAF-Dokument geschrieben und zurückgelesen/geprüft.
- Vor dem Entfernen eines vorhandenen Zieldokuments wird im selben Elternverzeichnis eine Sicherungskopie angelegt und geprüft.
- Erst nach bestätigter Sicherung darf das Original entfernt und das neue Dokument finalisiert werden.
- Die Sicherung bleibt bestehen, bis der finale Eintrag erneut geprüft wurde.
- Scheitert Sicherung oder Prüfung, wird abgebrochen und das Original nicht angetastet. Scheitert die Finalisierung nach dem Entfernen, wird aus der Sicherung wiederhergestellt; falls der Provider dies verhindert, bleibt die Sicherung erhalten und der Fehler wird deutlich gemeldet.
- Provider ohne ausreichende sichere Dokumentoperationen erhalten keinen unsicheren Ersetzungs-Fallback.
- Dieser SAF-Ablauf ist beschlossen, aber noch nicht implementiert oder getestet.


## Android-SAF-Transaktionsschicht – erster Code-Stand

- `NfcSafContainerStore.kt` wurde neu angelegt.
- Der lokale NFC-Container wird vor dem SAF-Schreibvorgang vollständig geöffnet und alle Datenblöcke werden authentifiziert.
- SAF-Staging-Dokument wird im gewählten Elternverzeichnis erstellt, beschrieben, zurückgelesen, per SHA-256 mit der Quelle verglichen und erneut als NFC-Container vollständig geprüft.
- Bei einer Ersetzung wird das bestehende Dokument zunächst in eine separate Sicherung kopiert; die Sicherung wird per SHA-256 geprüft, bevor das Original gelöscht werden darf.
- Der finale Eintrag wird separat neu angelegt und aus dem Staging-Dokument kopiert; danach folgen erneutes Rücklesen, Hashvergleich und vollständige NFC-Authentifizierung.
- Bei Fehlern nach dem Entfernen des Originals wird aus der Sicherung wiederhergestellt. Wenn das fehlschlägt, bleibt die Sicherung bestehen und wird über `ReplacementException.recoveryDocument` gemeldet.
- Staging wird separat gehalten und bei Abschluss bereinigt. Sicherungen werden nur nach erfolgreichem Commit oder sicherem Abbruch mit vorhandenem Original entfernt.
- Der Code ist noch nicht kompiliert oder getestet. Fake-Provider-Tests und echte SAF-Provider-Prüfungen fehlen. Der Adapter ist noch nicht mit der UI verbunden.


## Aktualisierung nach Run #1112 – 16.12.2026

- Der GitHub-Actions-Run #1112 auf `development` wurde vollständig mit `success` abgeschlossen.
- Der Schritt `Run unit tests` war erfolgreich. Android-Emulator-/Gerätekompatibilitätstests und Release-/APK-Schritte wurden gemäß der vereinbarten Testphase übersprungen; es wurde keine Release-APK veröffentlicht.
- Die SAF-Transaktionslogik ist in einen plattformunabhängigen Koordinator (`NfcSafContainerTransaction.kt`) und einen Android-Adapter (`NfcSafContainerStore.kt`) getrennt.
- Fake-Provider-Tests decken Erstellung/Prüfung, Wiederherstellung nach fehlgeschlagener Finalisierung, abgelehnte Löschung und Erhalt einer Sicherung bei fehlgeschlagener Wiederherstellung ab.
- Zusätzlich wird jetzt ein mehrdeutiger Löschfehler simuliert: Der Provider entfernt das Original und wirft danach einen Fehler. Der Koordinator muss in diesem Fall aus der zuvor verifizierten Sicherung wiederherstellen. Dieser zusätzliche Test ist committed; sein Ergebnis wird im nächsten Actions-Run geprüft.
- Echte Android-SAF-Provider, unterschiedliche Cloud-/Dokumentanbieter, Strom-/Prozessabbrüche und das Verhalten auf einem realen Gerät sind weiterhin offen. Die UI ist noch nicht angebunden.

## Aktueller Stand nach Run #1121 – 16.12.2026

Dieser Abschnitt ist maßgeblich und aktualisiert ältere, oben dokumentierte Zwischenstände, in denen Implementierung oder Tests noch als offen bezeichnet wurden.

### Implementierung

- Der neue NFC-Kern ist implementiert: Format/Header/Footer, Argon2id/AES-256-GCM, verschlüsseltes Manifest, authentifizierte Datenblöcke sowie Streaming-Writer und Seekable-Reader.
- Die lokale Dateispeicherung verwendet eine temporäre Datei, Flush/Force, vollständiges erneutes Öffnen und Authentifizieren aller Datenblöcke sowie ausschließlich atomare Ersetzung.
- Die SAF-Transaktion ist in einen plattformunabhängigen Koordinator und einen Android-ContentResolver/DocumentsContract-Adapter getrennt.
- SAF-Staging, Backup und finale Datei werden zurückgelesen und geprüft. Fehler nach dem Entfernen des Originals lösen einen Wiederherstellungsversuch aus; bei nicht möglicher Wiederherstellung bleibt die Sicherung als Recovery-Dokument erhalten.
- Die SAF-Schicht ist noch nicht mit der Vault-Oberfläche verbunden. Die Oberfläche „Container erstellen“ bleibt daher weiterhin ohne aktive Erstellung.
- Reale SAF-Provider (lokaler Speicher und Cloud-/Dokumentanbieter), Geräteverhalten und die Android-Krypto-Kompatibilität sind noch nicht praktisch verifiziert.

### JVM-Tests und GitHub Actions

- Die JVM-Unit-Tests für den NFC-Kern, die lokale Transaktionsschicht und die SAF-Transaktionslogik wurden in GitHub Actions erfolgreich ausgeführt.
- Die Fake-SAF-Provider-Tests decken unter anderem erfolgreiche Erstellung, Backup-Prüfung, verweigerte oder mehrdeutige Löschung, fehlgeschlagene Kopien, nicht lesbare oder beschädigte Staging-/Backup-/Finaldokumente, Wiederherstellung und Erhalt einer Recovery-Sicherung ab.
- Preflight-Prüfungen stellen sicher, dass falsche Passwörter und ungültige Dokumentnamen abgewiesen werden, bevor SAF-Dokumente angelegt werden.
- Im Run #1120 war die Erwartung eines Tests für ein falsches Passwort falsch: Der NFC-Reader weist den falschen Schlüssel korrekt direkt mit `AEADBadTagException` zurück. Die Test-Erwartung wurde angepasst; Produktionscode wurde dafür nicht geändert.
- Run #1121 auf Commit `782dfdd4b1c188ba82891a4f0b2e18a54ffc8fb5` wurde mit `success` abgeschlossen. Der Schritt `Run unit tests` war erfolgreich.
- Run #1121: https://github.com/music4ever2026-collab/Nebula2026/actions/runs/49679942503
- Korrektur-Commit: https://github.com/music4ever2026-collab/Nebula2026/commit/782dfdd4b1c188ba82891a4f0b2e18a54ffc8fb5
- Android-API-26-/API-36-Kompatibilitätstests sowie Release-Signing, APK-Build und Veröffentlichung wurden in diesem Run übersprungen. Es wurde keine APK gebaut oder veröffentlicht.

### Nächste Phase

1. Android-SAF-Adapter und Transaktionsablauf auf realen Geräten und mit konkreten Dokumentprovidern prüfen.
2. Dabei insbesondere URI-Persistenz, Schreib-/Leseverhalten, Umbenennen/Löschen, Fehlerantworten und Wiederherstellung je Provider testen.
3. Erst danach die Erstellung und das Öffnen in die Vault-Oberfläche integrieren.
4. Vor echten Android-/Gerätetests die dafür vorgesehenen Workflow-Optionen gezielt manuell aktivieren; Release-Veröffentlichung bleibt bis zur ausdrücklichen Freigabe deaktiviert.

### Verbindliche Grenzen

- Weiterhin ausschließlich `development`; `main` bleibt unangetastet.
- Keine Release-APK und keine Veröffentlichung in der aktuellen JVM-Testphase.
- Keine Behauptung, dass reale Android-/SAF-Provider bereits getestet seien.

---
# Verbindliche Fortsetzung – Vault-UI, Explorer-Import und Ordnerrechte
Stand: 16.12.2026

Dieser Abschnitt ist die aktuelle, maßgebliche Übergabe. Die nachfolgende Zieloberfläche ist noch NICHT vollständig implementiert.

## 1. Verbindliche UI-Referenzen

Die zwei vom Nutzer bereitgestellten Screenshots und die schriftliche Ablaufbeschreibung sind verbindlich. Nicht erneut frei gestalten und nicht auf eine vereinfachte technische Testoberfläche ausweichen.

### Ansicht 1 – NEBULA VAULT / Tresorübersicht (vor dem Entsperren)
- Oben steht „NEBULA VAULT“ mit Schloss-Symbol.
- Eine große Karte „PRIVATER BEREICH / Deine Tresore“ zeigt die Anzahl vorhandener Tresore.
- Darunter wird jeder vorhandene Tresor als eigene Karte angezeigt.
- Antippen eines Tresors öffnet den Passwort-/Biometrie-Entsperrvorgang.
- Unten befindet sich „Weiteren Tresor erstellen“.
- Die Tresorübersicht listet die .NFC-Dateien im einmalig festgelegten Tresor-Speicherordner auf.

### Ansicht 2 – Geöffneter Tresor (nach erfolgreicher Entsperrung)
- Oben Zurück-Pfeil und Name des geöffneten Tresors.
- Drei große Kacheln nebeneinander: Bilder – Anzahl; Videos – Anzahl; Dateien – Anzahl.
- Darunter ein großer Button „Dateien hinzufügen“.
- Antippen einer Kategorie zeigt deren enthaltene Dateien.
- Der Nutzer muss den Tresor ausdrücklich schließen/aushängen können. Dabei sind Schlüssel und temporäre Klartextkopien zuverlässig freizugeben/löschen.

## 2. Verbindlicher Importablauf
1. „Dateien hinzufügen“ öffnet den bestehenden NEBULA-Explorer im Auswahlmodus.
2. Der bestehende Explorer und seine normale Speicher-/Ordnernavigation werden wiederverwendet.
3. Der Nutzer navigiert durch seine normalen Android-Ordner.
4. Gewünschte Dateien werden markiert.
5. Auswahl bestätigen.
6. Anschließend wählt der Nutzer das Ziel: Bilder, Videos oder Dateien.
7. Import wird verschlüsselt in den bereits geöffneten .NFC-Container übernommen.
8. Eine sichtbare Fortschrittsanzeige informiert während des Imports.
9. Nach erfolgreichem Import werden die drei Kategorie-Anzahlen und die Dateiansicht aktualisiert.
10. Vorhandene Containerinhalte müssen erhalten bleiben. Beim Ergänzen wird ein sicherer neuer Container erstellt und nach vollständiger Prüfung sicher ersetzt; niemals blindes In-Place-Überschreiben.

Dateien werden nach der vom Nutzer gewählten Zielkategorie abgelegt. Dateinamen sollen erhalten bleiben; bei Namenskonflikten muss der Nutzer eine verständliche Rückmeldung erhalten. Keine stillen Überschreibungen.

## 3. Bereits vorhandene Explorer-Berechtigung – besonders wichtig

Der Nutzer hat NEBULA im normalen Explorer bereits über den Button „Speicher“ Zugriff auf /storage/emulated/0 gegeben.

Daher gilt:
- Der Vault darf keinen zweiten, unabhängigen Dateiauswahl-/Speicherzugriff für den normalen Import erfinden.
- „Dateien hinzufügen“ muss den vorhandenen NEBULA-Explorer mit dessen bereits eingerichteter Speicherberechtigung verwenden.
- Der Nutzer soll nicht erneut jeden Ordner einzeln freigeben müssen.
- Die vorhandene Explorer-Navigation, Ordnerzugriffe und SAF-/Dateizugriffsroutinen sind zu untersuchen und wiederzuverwenden.
- Nicht ungeprüft annehmen, dass MANAGE_EXTERNAL_STORAGE, ein SAF-Tree-Grant und ein Uri-Grant dasselbe sind. Der bereits eingerichtete Explorer-Zugriff ist konkret im vorhandenen Code zu identifizieren.
- Separat davon darf der Vault seinen eigenen Speicherordner für .NFC-Container einmalig über SAF auswählen. Diese Tree-URI und die persistente Lese-/Schreibberechtigung werden gespeichert und bei jedem Start wiederhergestellt.
- Bei gültiger gespeicherter Berechtigung keine erneute Auswahlabfrage. Nur bei widerrufener/ungültiger Freigabe den Nutzer zur erneuten Auswahl auffordern.

## 4. Technische Umsetzung – Sicherheitsvorgaben
- .NFC bleibt ein eigenständiges, verschlüsseltes Containerformat.
- Die bestehende NFC-Kryptografie und das Binärformat nicht ändern, nur um UI oder Import zu vereinfachen.
- Beim Import vorhandene Dateien aus dem alten Container blockweise authentifiziert lesen und blockweise in den neu geschriebenen Container übernehmen; keine großen Klartextdateien im Speicher oder als dauerhafte Cache-Dateien ablegen.
- Bei Fehlern den bisherigen Tresor unverändert lassen.
- Backup-/Recovery- und SAF-Transaktionslogik weiterverwenden.
- Passwort und Schlüssel niemals protokollieren.
- Temporäre Klartextkopien vermeiden und, soweit vorhanden, nach Nutzung sicher schließen/löschen.
- Keine automatische Löschung oder Migration vorhandener .nfault-/sonstiger Dateien. Bestehende Daten nicht ohne ausdrückliche Nutzerentscheidung verändern.

## 5. Aktueller Repository-Stand / was tatsächlich erledigt ist

Branch development, aktueller bekannter HEAD zum Zeitpunkt dieser Übergabe:
4f8b0acb2ec37133451b74d6da5ea6db103ce2bc

Wichtige Dateien:
- app/src/personal/java/de/firetvstick2k2/nebulastream/vault/VaultAccessActivity.kt
- app/src/main/java/de/firetvstick2k2/nebulastream/NebulaExplorerScreen.kt
- app/src/main/java/de/firetvstick2k2/nebulastream/vault/nfc/NfcContainer.kt
- app/src/main/java/de/firetvstick2k2/nebulastream/vault/nfc/NfcContainerFileStore.kt
- app/src/main/java/de/firetvstick2k2/nebulastream/vault/nfc/NfcSafContainerStore.kt
- app/src/main/java/de/firetvstick2k2/nebulastream/vault/nfc/NfcSafContainerTransaction.kt
- app/src/test/java/de/firetvstick2k2/nebulastream/vault/nfc/

Vorhanden:
- NFC-Format/Krypto/Manifest/Datenblock-Codec und Streaming-Reader/Writer.
- Lokale sichere Transaktionsschicht.
- SAF-Transaktionskoordinator mit Backup-/Recovery-Verhalten.
- Fake-Provider-Tests für zahlreiche Fehlerfälle.
- In VaultAccessActivity Diagnose-Logging für Erstellen und Öffnen synchron geschrieben, ohne Passwort-/Schlüsseldaten.
- Eine erste Zwischenstufe mit gespeicherter Speicherordner-URI, Anzeige vorhandener .NFC-Dateien, Passwortöffnung und einer Schließen-Funktion wurde committed.

Wichtig: Die letzte Zwischenstufe ist noch nicht das vereinbarte endgültige UI. Die aktuelle Oberfläche ist nicht vollständig an die zwei Referenzscreenshots und den Importablauf angepasst. Der normale Explorer ist noch nicht als Auswahlmodus an den Vault-Import angebunden. Es gibt noch keinen vollständig integrierten Kategorieimport mit sichtbarer Fortschrittsanzeige.

Ein späterer größerer Umbauversuch wurde vorbereitet, ist aber mit einem Skriptfehler abgebrochen, bevor Änderungen im Repository geschrieben wurden. Daher darf nicht behauptet werden, dieser größere Umbau sei committed oder gebaut.

## 6. Nächste konkrete Entwicklungsaufgaben
1. development-HEAD und Blob-SHAs aller betroffenen Dateien erneut abrufen.
2. VaultAccessActivity.kt anhand der beiden Referenzansichten neu strukturieren: Tresorübersicht vor Entsperrung; Passwort-/Biometrie-Entsperrung pro Tresor; geöffnete Tresoransicht mit drei Kategorie-Kacheln und Anzahl; Kategorie-Dateiansicht; „Dateien hinzufügen“ und „Tresor schließen/aushängen“.
3. Den vorhandenen NebulaExplorerScreen analysieren und einen echten Auswahlmodus ergänzen, ohne den normalen Explorerbetrieb zu verändern. Auswahlmodus muss ausgewählte Dateien mit Name, MIME-Typ, Größe und erneut öffnungsfähigem Stream an den Vault zurückgeben.
4. Die vorhandene Explorer-Speicherberechtigung wiederverwenden. Keine zweite Speicherfreigabe für /storage/emulated/0 anfordern.
5. Die einmalige SAF-Freigabe nur für den .NFC-Tresor-Speicherordner dauerhaft speichern und beim Neustart wiederherstellen.
6. Kategorieauswahl nach Bestätigung der Explorer-Auswahl anzeigen.
7. NFC-Import so implementieren, dass vorhandene Einträge erhalten bleiben und neue Dateien blockweise verschlüsselt ergänzt werden. Vorhandene Dateien blockweise streamen, keine unbeschränkte Klartextpufferung.
8. Fortschrittsanzeige und korrekte Zähleraktualisierung integrieren.
9. Explizites Schließen/Aushängen: Reader/Streams schließen, Schlüssel freigeben, temporäre lokale Kopie löschen und zur Tresorübersicht zurückkehren.
10. Tests ergänzen für Import in leeren Container; Import in bestehenden Container ohne Verlust bisheriger Dateien; Namenskonflikte; Abbruch/Fehler während des Imports mit unverändertem Original; Kategorie-Zähler; Explorer-Auswahlmodus bei unverändertem Normalbetrieb; Wiederherstellung gespeicherter SAF-Tree-URI.
11. Erst nach echter Codeprüfung JVM-Tests ausführen. Android-/APK-Test nur gemäß Workflow-Einstellungen und Nutzerabsprache. Keine Release-Veröffentlichung.
12. Commit- und Actions-Links an den Nutzer senden.

## 7. Strikte Projektregeln
- Ausschließlich development.
- main bleibt unangetastet, bis der Nutzer ausdrücklich „Please Main überschreiben“ sagt.
- Vor jeder Änderung Branch-HEAD und aktuelle Blob-SHAs der betroffenen Dateien abrufen.
- Application ID de.firetvstick2k2.nebulastream nicht ändern.
- Lizenzsystem, TSL1, Licence Studio, Product Claim, Topf-Secret-Admin-Activation und Ephemeriden-Engine nicht verändern.
- Bestehende Explorer-Archivfunktionen ZIP/7z/RAR nicht beschädigen.
- Keine automatischen GitHub-Releases oder Release-APK-Veröffentlichungen.
- Builds und Tests nicht als grün melden, bevor die tatsächlichen Ergebnisse geprüft wurden.
- Der Nutzer möchte direkte Links zu jedem Commit und jedem tatsächlichen Actions-Run.

## 8. Referenz und Zusammenarbeit

Die beiden vom Nutzer gesendeten Vault-Screenshots und die oben dokumentierte Importsequenz sind die verbindliche UI-Referenz. Keine neue UX erfinden und nicht unnötig weitere Entscheidungen vom Nutzer verlangen.

Der Nutzer hat ausdrücklich bestätigt, dass NEBULA im normalen Explorer bereits über den Button „Speicher“ Zugriff auf /storage/emulated/0 erhalten hat.

Daraus folgt: Der vorhandene Explorer-Zugriff muss für die Dateiauswahl genutzt werden. Der separate Tresor-Speicherordner wird nur einmalig über SAF festgelegt.

Ziel: Tresor antippen, entsperren, Kategorie-Kacheln sehen, „Dateien hinzufügen“, Dateien im vorhandenen NEBULA-Explorer auswählen, Zielkategorie wählen, Importfortschritt sehen – fertig.

---

## CB-Erweiterung im Vault – 17.12.2026

- Der versteckte Sechs-Tap-Einstieg auf „PRIVATER BEREICH“ schaltet den CB-Button frei.
- Der CB-Button sitzt direkt unter der Kachel „Dateien“ und oberhalb des Vault-Erklärungstextes.
- Neue Implementierung: `vault/CbRoomDirectory.kt`.
- Die CB-Ansicht zeigt vor dem Laden eine Altersbestätigung (18+).
- Nach Bestätigung wird eine aktuelle Liste öffentlicher Räume über die öffentliche Raumlisten-Schnittstelle geladen. Angezeigt werden Benutzername, Vorschaubild, Zuschauerzahl und – falls vorhanden – Betreff.
- Die Raumliste kann manuell aktualisiert werden. Stream-Adressen werden nicht dauerhaft gespeichert.
- Beim Start eines ausgewählten Raums wird die HLS-Adresse erst dann angefordert und in einem eigenen Media3/ExoPlayer-Fenster wiedergegeben.
- Der CB-Bereich ist ausschließlich in der Personal-Vault-Oberfläche erreichbar.
- Die technische API-Domain bleibt in Netzwerkaufrufen erhalten; sichtbare Projektbezeichnungen verwenden ausschließlich „CB“.
- Noch nicht verifiziert: tatsächliche API-Erreichbarkeit, CDN-/HLS-Kompatibilität auf Android und Wiedergabe auf einem realen Gerät.
- In diesem Arbeitsschritt wurden keine Builds, Tests oder GitHub Actions gestartet.

## 25.12.2026 – Separate private M3U-Verwaltung
- [x] #1479 öffentliche Android-Einstellungen/M3U-Umbenennung grün, beide signierten APKs veröffentlicht; keine Änderung privater Daten.
- [x] Wunsch Andre 20:16: private M3U zusätzlich zum vorhandenen privaten Videoplayer, ohne Vermischung mit öffentlichen TV-Listen. Neuer Personal-only-Metadatenkern PrivateM3uStore/PrivateM3u (Share-Quellset unverändert): 50 Listen, 10.000 eindeutige HTTP(S)-Kanäle je Liste, 8 MiB Import, 16 MiB je gespeicherter Liste. Index enthält nur ID/Name/Anzahl, die ausgewählte Liste wird separat gelesen; atomare Speicherung, eindeutige Namen, Umbenennen behält ID und Kanäle, Entfernen nur eigene Metadaten. Keine Dateipfade, fremde URI-Schemata oder Zugangsdaten im URI-Host; absolute Streamadressen inklusive vorhandener Query unverändert, normale relative Referenzen einer expliziten Remote-Liste auflösen. HLS wird als einzelner Remote-Manifeststream behandelt (keine Segmente als Sender). Kein Netzwerkzugriff/Player/Verlauf im Kern. Acht synthetische Tests im Personal-Testquellset. Separater noBackup-App-Ordner wird bei UI-Verknüpfung genutzt, keine neue Einbindung in bisherige NFC-Dateisicherungen oder öffentliche Bibliothek.
- [ ] Folge-CI, dann eigene Kategorie/Datei-/URL-Import, begrenzte Antwort und gleicher privater Player mit Auto-Mute, Freigabe und Stop/Zurück. Kein tatsächlicher Anbieterabruf während Entwicklung; reale Streams am Handy testen. Main/Signaturen/Lizenz bleiben unverändert.

- [x] #1480 fehlgeschlagen, bevor Unit-Tests ausgeführt wurden: GitHub-Raw antwortete HTTP 503 für die bereits zuvor verwendete iAdb-API aidl-release.aar. Keine Aussage über die neuen M3U-Tests möglich. Download jetzt höchstens vier Versuche mit 2/4/8 s Wartezeit bei temporären HTTP-429/5xx- oder I/O-Fehlern; feste Upstream-Revision und exakte Git-Blob-Prüfsummen unverändert, 32 MiB Obergrenze, erst nach SHA-Prüfung atomar veröffentlichen. Keine M3U-Logik, Signatur oder Lizenz geändert. Folge-CI läuft automatisch.

- [x] #1481 Gradle-Skriptkompilierung vor Tests fehlgeschlagen: DSL-Eigenschaft `java` verdeckte den vollqualifizierten Aufruf `java.io.File.createTempFile`. Expliziter Import `java.io.File`, Aufruf `File.createTempFile`. Retry-/Prüfsummenlogik und M3U-Kern unverändert; Unit-Tests erneut per automatischer Folge-CI offen.

- [x] #1482 verifiziert: gepinnter iAdb-Download erfolgreich, Personal-Testkompilierung und Unit-Tests erfolgreich, Share-Tests aus gültigem Cache, beide signierten APKs veröffentlicht.
- [x] Android Personal-M3U-Oberfläche: separate Übersicht mit Listenname/Senderanzahl, expliziter Dateiimport per SAF (einmal lesen, keine persistente Leseberechtigung) oder HTTP(S)-URL nach Namensbestätigung; URL-Feld verdeckt, 8 MiB / begrenzte Zeit / max. drei gewöhnliche Weiterleitungen (kein HTTPS-Downgrade, keine Nutzerinformationen im Host), keine Hintergrundabfragen und keine URL-Logs. Separate noBackupFilesDir/nebula_private_playlists; keine öffentliche Playlist-/Verlaufsintegration und nicht Teil des bisherigen .NFC-Dateibackups. Jeweils nur ausgewählte Liste geladen, Suche Titel/Gruppe und 100 Einträge pro Seite, Umbenennen/Löschen bestätigt. Tatsächlicher HLS-Manifesttyp gespeichert, Media3-MIME gesetzt. Wiedergabe in genau vorhandenem privaten Video-Dialog mit demselben ExoPlayer/Zoom/Bildformat/Auto-Mute-Dialog; neue Streams beginnen mit Player-Lautstärke 0, Ton erst nach dreifacher Freigabe, für Streams keine globale Systemlautstärke geändert. Stop/Zurück/Hintergrund setzt Stream frei. 10 neue Personal-only Textschlüssel je zehn Sprachen, HLS-Test aktualisiert plus eine neue synthetische Persistenzprüfung. Keine Live-Provider-Inhalte während Entwicklung geladen. Share enthält weder Personal-Quellklasse noch deren neue Ressourcen. Bestehende Signaturen/IDs/Lizenz und Main unverändert.
- [ ] Folge-CI, echte private M3U-Datei/URL, HLS, Vollbild/Zurück und Auto-Mute am S22 prüfen. Android-System-/Provider-Spuren können nicht absolut ausgeschlossen werden. Danach größere private Video-Vorschaukacheln wie vereinbart.

## Android – Video-Vorschau im privaten Ordner (25.12.2026)
- [x] #1483 verifiziert: private M3U-Verwaltung und HLS-Typverarbeitung, Personal-Tests erfolgreich, Share validierter Cache, beide signierten APKs veröffentlicht. Reale Streams weiter offen.
- [x] Wunsch Andre 10:04: im Hochformat fehlte eine Video-Vorschau; Querformat hatte kleine Kacheln ohne Einzelaktionen. Neue gemeinsame Video-Karten: große dominante echte Vorschau (Hochformat einspaltig, Querformat adaptive ≥220 dp), Markierfeld, gut lesbarer Dateiname/Größe, Export/Löschen kompakt, Coverklick öffnet vorhandenen privaten Videoplayer. Ursprüngliche Löschbestätigung und Export/Multi-Auswahl bleiben. Entfernt die bisherige ungebremste eager Thumbnail-Map. Nur sichtbare/lazy Karten dekodieren über eine sequenzielle IO-Semaphore, native skalierte Frameabfrage API27+, maximal 360 Pixel Kantenlänge, Quellen ≤8192 Pixel/36 MP, API26 neutraler Platzhalter statt riskanter Vollbilddekodierung. Keine Dateikopie, kein Vorschaubild auf Platte/kein Galerie-Export, nur eigener Videos-Ordner, Größe/Zeitstempelprüfung. Beim Kategorienwechsel keine veralteten Dateilisten aus anderen Bereichen. Drei zusätzliche synthetische Größen-/Grenzentests im Personal-Testset, drei Texte je zehn Personal-Sprachkataloge. Share-Quellset, Main, Signatur und Lizenz unverändert.
- [ ] Folge-CI, reale Video-Codecs/Thumbnail-Sichtbarkeit, Auswahl/Export und Touch auf dem S22 prüfen.

### Übersicht: Schließen-Knopf sichtbar (26.12.2026)
- [x] Andre bestätigt Android #1488 M3U-Export und -Import am Samsung. Screenshot des Privatbereichs zeigt unten abgeschnittenen Schließen-Knopf wegen doppelter Hinweise; er wollte die Korrektur erst nach lauffähiger Windows-Version. Windows #133 Personal startet nachweislich am PC (Screenshot 08:19 MEZ).
- [x] Personal-Übersicht erhält eine begrenzte, gewichtete vertikale Scrollfläche für Kopfzeile, Backup, Kategorien, private M3U, vorhandene Schnellzugriffe und Status. Der Schließen-Knopf sitzt unabhängig davon fest unter der Scrollfläche innerhalb der Systemleisten-Paddings. Kein gewichteter Leerraum innerhalb des Scrollbereichs.
- [x] Nur ein kurzer Speicherhinweis, kein doppelter Anfangsstatus; tatsächliche Backup-/Dateioperationen melden weiterhin ihren Status. Speicherhinweis und Schließen-Knopf in zehn Personal-only Sprachkatalogen. Unveränderte Kategorie-Listen, Aktionen, Schließen-/Datei-/Backup-Logik, Datenpfade und Signaturen.
- [ ] Automatische CI und echter S22-Layout-/Scrolltest mit großer Schrift und Querformat.


## Dev-Korrektur: Bildschirm-Timeout im privaten Videoplayer
Basis `11517a0225b0945f3ddc9afa62b0c78b20190898`, Tree `8c24e26efe4ac468f25982218021838a173fcb83`, Main `e9ee37e7c9941902ea47ea05547603eb9144341d`. Andre meldet, dass beim laufenden privaten Video nach zwei Minuten der Bildschirm ausgeht. Statische Prüfung von VaultAccessActivity: Media3-PlayerView im Compose-Dialog, kein explizites Keep-Screen-On; normaler Android-Bildschirm-Timeout ist damit eine plausible Ursache. Android-Referenz https://developer.android.com/develop/background-work/background-tasks/awake/screen-on ; Media3-Zustände https://developer.android.com/media/media3/exoplayer/listening-to-player-events .
- [x] In der Personal-Edition private Vorschau lokaler Videos und private M3U-Videovorschau: separater Playback-Status aus tatsächlichen Media3-Ereignissen. Bildschirm nur bei aktivem Spielen oder beabsichtigtem Puffern, ohne Fehler/Unterdrückung und nur bei sichtbarer Activity sowie Video-Dialog wach halten. Compose-Dialog-Window erhält FLAG_KEEP_SCREEN_ON; ausschließlich selbst gesetzte Flag beim Verlassen, Pause, Ende oder Fehler freigeben. Falls Dialog-Window nicht bereitsteht, sichtbarer PlayerView.keepScreenOn als enger Fallback.
- [x] Kein globaler WakeLock, keine Berechtigung, keine Änderung an Player-Mute, Codec, Stream-URL, Vollbild- oder Private-Space-Sicherheitsregeln. Vorhandenes Stop-Verhalten für private Streams bleibt erhalten. Windows unangetastet. Gemeinsame Android-Videoabsicherung getrennt dokumentiert.
- [x] Sechs neue gemeinsame JUnit-Prüffälle für Playback-/Sichtbarkeitsregeln im gemeinsamen Test-Source-Set. Statische Code-/Blob-Prüfung abgeschlossen, kein lokaler APK-Build; automatische Dev-CI ausstehend.
- [ ] Gerätetest mit 2 Minuten Android-Timeout: lokales privates Video und reguläre private Videovorschau länger spielen lassen; Bildschirm bleibt an. Pause/Ende/Schließen: Timeout wieder wirksam. Kein Aktivhalten in Bild-/Dateiübersicht oder Hintergrund.

- Erweiterter Nutzerwunsch ausdrücklich auf drei Videobereiche beschränkt: zusätzlich normaler DivX-Player (Media3 tatsächliche Wiedergabe/beabsichtigtes Puffern, LibVLC tatsächliches Playing) und normaler Browser. Gemeinsame VideoScreenWakePolicy in Main; keine globalen App- oder System-Timeout-Änderungen. Im Browser wird ausschließlich ein begrenzter sichtbarer HTML-video-Wiedergabestatus als Zahl geprüft, keine URLs, Cookies, Dateninhalte, fremden Frames oder Sicherheitsausnahmen. Lesemodus und bekannte pausierte/abgelaufene Videos halten nicht wach; native Vollbildansicht ist bei nicht beobachtbarem fremdem Video die enge Ausnahme bis zum Verlassen des Vollbilds. Ausblenden/Fehler/Navigation beenden die Anzeigehaltung; lokale Prüfungen auf dem Gerät offen. Normales Live-TV/Radio und andere Menüs bleiben unverändert.

- Die konkrete Browser-JavaScript-Routine wurde mit neun synthetischen DOM-Fällen ausgeführt (Leseseite, Wiedergabe, Pause, Ende, verborgenes Video, zulässiger gleichherkunftiger Frame, nicht zugänglicher Fremdframe, Audio ohne Videospur, kleines Video); alle grün. Keine echten Streams oder privaten Dateien abgerufen. Browser-Abfrage alle 2,5 Sekunden nur im fokussierten sichtbaren Fenster; kleine/verborgene Medienelemente zählen nicht.

## 30.12.2026 – VS-Videoplayer: fehlende Display-Wachhaltung
- [x] Basis `ce95e8abeec464e293cb08192d1025a48fbd6f58` (Build #1494), Main `e9ee37e7c9941902ea47ea05547603eb9144341d`. Rückmeldung von Andre nach Gerätetest: VS-Videoplayer fällt weiterhin in den Bildschirm-Timeout. VS besitzt einen eigenen Compose-Dialog und ExoPlayer unabhängig von der privaten Datei-/M3U-Vorschau; der Wachhalte-Code aus #1494 war dort nicht angebunden.
- [x] Sichtbarkeitsstatus der Vault-Activity an VS übergeben. Ausschließlich Wiedergabestatus des aktuellen Players über Media3 onEvents, bestehende VideoScreenWakePolicy, eigenes Dialog-Window FLAG_KEEP_SCREEN_ON mit Freigabe bei Pause, Fehler, Ende, Schließen und Hintergrund; PlayerView.keepScreenOn nur als Fallback. Keine Änderung an Quellen, Abruf, Medienauflösung, Player-Konfiguration, Berechtigungen oder anderen Bereichen. Android-Referenz: https://developer.android.com/develop/background-work/background-tasks/awake/screen-on .
- [x] Zusätzlicher synthetischer JUnit-Regressionstest für Sichtbarkeit/Wiedergabe/Fehler/Unterdrückung. Statische Prüfung der geänderten Stellen; kein Gerätetest und kein manuell gestarteter Build.
- [ ] Automatische Dev-CI prüfen; Personal-APK signiert verifizieren. Gerätetest: normales Testvideo über 2 Minuten spielen lassen, anschließend Pause/Ende/Zurück/Hintergrund und normalen Timeout bestätigen. Keine privaten Medien/Quelldaten für Tests abrufen.

### Ergänzende Prüfung der privaten Videobereiche (30.12.2026)
- [x] Basis `a836c52ece95c545550a94417416aced43a6253b` mit VS-Korrektur, Main `e9ee37e7c9941902ea47ea05547603eb9144341d`. CB ebenfalls eigener Media3-Player in eigenem Dialog; bisher ohne Screen-Wake. Sichtbarkeit der Activity übergeben, Media3-Zustand initial und bei Ereignissen beobachten, vorhandene VideoScreenWakePolicy auf Dialog-Flag bzw. PlayerView-Fallback anwenden. Listener beim Wechsel/Schließen vor Player-Release entfernen; keine Veränderung an Quellen, Abruf, Wiedergabe-Konfiguration oder Berechtigungen. Die Listen bleiben beim normalen Timeout. Der bereits vorhandene synthetische Regressionstest der gemeinsamen Regel deckt diese Zustände mit ab; kein Gerätetest durchgeführt.
- [x] SC ist eine Verzeichnisansicht, die für die Wiedergabe per Android ACTION_VIEW an einen Browser übergibt; kein eigener Player, kein globales Keep-Screen-On in RMC. Externe Browser bleiben selbst zuständig. Lokale private Video- und M3U-Vorschau bereits in #1494, VS in vorigem Commit. Vorschaubilder, Dateiübersicht und Menüs unverändert.
- [ ] Folge-CI prüfen und auf einem Gerät mit eigenem zulässigen Testmaterial die Wiedergabe, Pause/Ende, Verlassen und Hintergrund prüfen (2-Minuten-Timeout). Keine privaten Medien/Quelldaten für Tests abrufen.


## 01.01.2027 — Personal-Verzeichnis: A–Z, Suche und lokale Favoriten
- [x] Andrés Wunsch 02:45–02:51 MEZ: Personen-/Rubrikfilter nebeneinander als Dropdowns; Initialliste endet ungefähr bei C. Im bestehenden Quellcode ist tatsächlich nur `page=1&limit=100&sort=ht` konfiguriert. Keine externen Verzeichnisse, Bilder oder realen Medien zu Diagnose-/Testzwecken abgerufen.
- [x] Personen-Dropdown mit unveränderten Codes Alle/Frauen/Männer/Paare/Trans. Separater Rubrik-Dropdown: A–Z in vier Spalten, 0–9/Sonstige, Alle Rubriken und Alle/Suche. Buchstabe öffnet das gefilterte Untermenü mit sichtbarem „‹ A–Z“-Rückweg, Suchfeld nach Teilzeichenfolge in geladenen Rubriken, sichtbarer Zahl geladener Treffer, höchstens 60 Einträge pro Anzeigeseite (weitere Anzeige per Vor/Zurück). Auswahl lädt Raumliste mit bisheriger Filterkombination; echte Filterwechsel setzen bisherigen Listen-Scrollzustand zurück, Player-Rückkehr behält bisherigen Listen-Scrollzustand.
- [x] Nur die erste Katalogseite automatisch; beim Einstieg in einen Buchstaben bei Bedarf bis zu vier Anbieterseiten schrittweise nachladen. Späterer bereits geladener Buchstabe ist lediglich Abrufhinweis, kein Vollständigkeitsbeweis. „Weitere Rubriken laden“ bleibt explizit verfügbar, auch bei Suche; maximal 50 Anbieterseiten/5.000 eindeutige Rubriken, sichtbare Grenze, Stopp bei leeren/wiederholten Seiten, nicht allein bei kurzer Seite. Abgewiesene/ungültige Namen und Duplikate case-insensitiv ausfiltern. Anbieter hat keinen hier verifizierten direkten Buchstaben- oder Suchparameter; Suchfeld filtert deshalb nur geladene Rubriken. Geschlechts-/Rubrikwechsel und Aktualisierung nutzen an den gewählten Filter gebundene Coroutine-Lebenszyklen; keine späten Ergebnisse eines vorherigen Filters übernehmen. Bestehende öffentliche Stream-Auflösung, HLS- und Player-Regeln unverändert. Zurück zum A–Z-Menü, Auswahl oder Schließen des Rubrik-Untermenüs beendet weitere Seitenanforderungen. Kein ungefragtes Hintergrund-Nachladen aller Rubriken.
- [x] Private Favoriten: im Player „☆ Merken“ bzw. „★ Gemerkt“; Verzeichnis-Schaltfläche „★ Favoriten (Anzahl)“ öffnet ausschließlich lokale Liste unter Personal/CB. Explizites Antippen eines gespeicherten Raumnamens benutzt die bereits vorhandene aktuelle öffentliche Stream-Auflösung; ein nicht öffentlich verfügbarer Raum liefert weiterhin eine Meldung. Entfernen in Favoritenliste oder über Stern. Kein automatischer Abruf der Favoriten, keine Hintergrund-/Online-Überwachung, kein Stream-URL-/Token-/Bild-/Themen-/Verlaufs-/Zeitstempel-Speicher. Nur bis 256 validierte Raumkennungen, case-insensitiv eindeutig, versionierte atomare Datei `personal-cb-favorites-v1.txt` im App-privaten No-Backup-Verzeichnis, nicht im öffentlichen Favoriten-/Datei-/Backup-Export. Fehlerhafte Datei nicht überschreiben. Speicherung ausdrücklich opt-in und nicht verschlüsselt; App-Deinstallation kann lokale Favoriten entfernen. Keine Erweiterung vorhandener Zugriffs-/Alters-/Sicherheitsregeln oder Übertragung privater Daten. Shared-Flavour ohne neue Dateien.
- [x] Neun neue synthetische JUnit-Fälle für Katalog-Paginierung/Repetition/Kurzseite/Limit, A–Z/Suche, Dubletten und lokale explizite Favoriten-IDs/Format/Corruption/Größenlimit. Keine realen Plattformdaten/Streams abgerufen. Statische Codeprüfung; automatische Dev-CI ausstehend; kein manueller Build oder Test.
- [ ] Android Personal-Gerätetest: beide Dropdowns nebeneinander, A→C→D samt Rückweg, Z über weitere Seiten, Suchfeld, Filterwechsel und schnelle Taps, Listenposition nach Player; Stern speichern, Favoritenliste, neu starten, gespeichertes Element öffnen sofern öffentlich verfügbar, entfernen und erneut starten. Prüfen, dass App-Standardbereich und öffentliche Favoriten unverändert bleiben. Keine privaten Raumnamen, Bilder oder Links in Test-Logs/README.
- Basis: Development `6759165aa44c35e914211c60d33ff6c2fb34efe0`, Baum `341c0820fe9e0d8d4c676390b19b918d2934bba0`, Main `e9ee37e7c9941902ea47ea05547603eb9144341d`. CbRoomDirectory.kt Blob `6327aef63ecb393c21d0636965108340819243c2`, Handoff `5108e2ef2f87acbc890923897c01c4714c63884c`, VaultAccessActivity, Personal-M3U-Speicher und Gradle vor Änderung gelesen. Neue Policy-, Store- und Testdateien vorab im Basisbaum nicht existent. Standard-Quellset, Main, Windows, Player-Wachhaltung, Paketkennung, Versionierungs-/Signing-Konfiguration unverändert.
