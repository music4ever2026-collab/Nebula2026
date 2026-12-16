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
