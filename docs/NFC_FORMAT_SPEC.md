# NEBULA NFC – Dateiformat-Spezifikation (Entwurf 1)

Stand: 15.12.2026  
Status: Architekturentwurf; Streaming-Container-Writer/Reader und lokale temporäre Transaktionsschicht sind angelegt, noch nicht kompiliert oder getestet

## Ziel

Eine einzelne Datei mit der Endung `.NFC` enthält mehrere Dateien und Verzeichnisse. NEBULA öffnet sie intern wie einen Dateimanager. Das Format ist ein eigenes Binärformat und kein umbenanntes ZIP-, RAR- oder 7z-Archiv.

Die äußere Darstellung soll neutral und unauffällig sein. Das ist eine optische Diskretion, keine Tarnung, die einer forensischen Untersuchung standhält.

## Abgrenzung zum Explorer

- Die vorhandenen ZIP-, 7z- und RAR-Funktionen des normalen NEBULA Explorers bleiben unverändert.
- NFC erhält eine eigene Implementierung und eigene Tests.
- Es werden keine alten Vault-Header, NFAULT01-Kennungen, Schlüsselumschläge, Manifeste oder Speicherabläufe übernommen.

## Produktziele

- Eine physische `.NFC`-Datei pro Container.
- Maximale Containergröße: 10 GiB (10 × 1024³ Byte).
- Maximal 10.000 Einträge pro Container (Dateien und Verzeichnisse zusammen).
- Die Anzahl der Container insgesamt ist nicht künstlich begrenzt.
- Interne Ordnerstruktur innerhalb dieser Grenzen.
- Keine Komprimierung in der ersten Formatversion; Inhalte werden unverändert gespeichert.
- Passwortgeschützter, authentifizierter verschlüsselter Inhalt.
- Streaming-Zugriff auf große Dateien; keine Notwendigkeit, den gesamten Container in den RAM zu laden.
- Beschädigte oder unvollständige Änderungen dürfen den letzten gültigen Stand nicht überschreiben.
- Unbekannte/neuere Formatversionen werden sicher abgewiesen, nicht automatisch verändert.
- Dateinamen und Verzeichnisstruktur liegen ebenfalls verschlüsselt vor.

## Kryptografische Leitplanken

Vorgesehener Ansatz für die erste produktive Version:
- Passwortableitung: Argon2id v1.3, 64 MiB Speicher, 3 Iterationen, Parallelität 1, pro Container zufälliger 16-Byte-Salt, 32-Byte-Ausgabeschlüssel.
- Datenverschlüsselung: AES-256-GCM mit 96-Bit-Nonce und 128-Bit-Authentifizierungstag; jede Nutzdateneinheit wird unabhängig authentifiziert.
- Zufällige Nonces/IDs über einen kryptografisch sicheren Zufallszahlengenerator.
- Jede verschlüsselte Einheit bindet Formatversion, Container-ID, Objekt-ID und Blocknummer als authentifizierte Zusatzdaten ein.
- Inhaltsverzeichnis/Metadaten werden ebenfalls authentifiziert verschlüsselt.
- Schlüssel und Passwort-Zwischenwerte werden nach Gebrauch so gut wie auf der Plattform möglich aus Speicherbereichen entfernt.

Die Argon2id-Parameter und kryptografischen Grundbausteine sind im Code festgelegt. Bouncy Castle 1.87 wird für Argon2id verwendet; die Abhängigkeit und Android-Kompatibilität müssen im Build bestätigt werden. Jeder Datensatz erhält eine kryptografisch zufällige 96-Bit-GCM-Nonce. Keine selbst entworfenen Kryptoprimitiven.

## Binäres Layout – Entwurf Version 1

Alle Mehrbyte-Zahlen sind unsigned Big Endian. Parser müssen vor jeder Speicherreservierung Längen und Grenzen prüfen. Unbekannte Versionen/Flags werden abgewiesen.

### Fester Header

- 4 Byte Kennung: ASCII `NFCF` (eigene Formatkennung, keine Archivsignatur).
- 2 Byte Formatversion: `1`.
- 2 Byte Flags: in Version 1 müssen alle Bits 0 sein.
- 4 Byte Headerlänge: exakt die definierte Länge für Version 1.
- 16 Byte zufällige Container-ID.
- 16 Byte zufälliger Argon2id-Salt.
- 4 Byte Argon2id-Speicher in KiB.
- 4 Byte Argon2id-Iterationen.
- 4 Byte Argon2id-Parallelität.

Version 1 akzeptiert ausschließlich die festgelegten Parameter 65536 KiB, 3 Iterationen und Parallelität 1. Abweichungen werden nicht stillschweigend übernommen.

### Datenblöcke

Dateiinhalte werden unkomprimiert in Blöcke von höchstens 1 MiB geteilt. Jeder Blockdatensatz enthält:
- 1 Byte Datensatztyp (Dateiblock).
- 16 Byte Objekt-ID.
- 4 Byte Blockindex.
- 4 Byte Klartextlänge.
- 12 Byte zufällige GCM-Nonce.
- 4 Byte Länge der verschlüsselten Nutzlast.
- Ciphertext einschließlich 16-Byte-GCM-Tag.

Der Datenblock-Codec ist in `vault/nfc/NfcDataBlock.kt` implementiert. Die AAD umfasst Formatversion, Container-ID, Objekt-ID, Blockindex, Klartextlänge und Datensatztyp. Der Codec prüft Datensatztyp, erwartete Objekt-ID, Blockindex, Klartextlänge, Ciphertext-Länge und exakte Datensatzgröße vor bzw. nach der Authentifizierung. Blockindex und Objekt-ID müssen innerhalb eines Objekts eindeutig sein. Ein Datensatz darf niemals mit derselben Kombination aus Schlüssel und Nonce erneut verschlüsselt werden.

### Verschlüsseltes Inhaltsverzeichnis

Das Inhaltsverzeichnis folgt nach den Datenblöcken als einzelner authentifizierter Datensatz. Es enthält mindestens:
- Schema-Version.
- Für jeden Eintrag: zufällige Objekt-ID, relativer Pfad, Typ (Datei/Verzeichnis), Dateigröße und geordnete Blockreferenzen (Offset, Datensatzlänge, Blockindex).
- Keine absoluten Pfade, keine Pfadsegmente `.` oder `..`, keine doppelten normalisierten Pfade und keine doppelten Objekt-IDs.

Das Inhaltsverzeichnis wird mit eigener zufälliger GCM-Nonce verschlüsselt. Der Manifest-Datensatz besteht aus 1 Byte Datensatztyp, 12 Byte Nonce, 4 Byte Ciphertext-Länge und Ciphertext einschließlich 16-Byte-GCM-Tag. Seine AAD bindet Formatversion, Container-ID und den Datensatztyp „Manifest“; der Datensatztyp ist zusätzlich im Klartext-Header enthalten.

Das entschlüsselte Manifest ist ein begrenztes Binärschema: 4 Byte Schema-Version, 4 Byte Eintragsanzahl, danach je Eintrag Typ (1 Byte), Objekt-ID (16 Byte), UTF-8-Pfadlänge (2 Byte), Pfad, Dateigröße (8 Byte), Blockanzahl (4 Byte) und je Block Offset (8 Byte), Datensatzlänge (4 Byte), Blockindex (4 Byte) sowie Klartextlänge (4 Byte). Der Decoder prüft doppelte IDs/Pfade, übergeordnete Verzeichnisse, Blockanzahl, lückenlose Blockindizes, Größen, Überschneidungen und Dateigrenzen.

#### JVM-Container-Kern (Implementierungsstand)

- `NfcContainer.write` schreibt Header, Datenblöcke, verschlüsseltes Manifest und Footer sequenziell in einen vom Aufrufer bereitgestellten `OutputStream`.
- Quelldateien werden mit bekannter Länge in höchstens 1-MiB-Blöcken gelesen; zu kurze und zu lange Eingabeströme werden abgewiesen.
- `NfcContainer.open` benötigt einen `SeekableByteChannel`, validiert Header/Footer/Manifest und stellt einen Reader bereit.
- `Reader.extract` entschlüsselt und schreibt eine Datei blockweise in einen `OutputStream`; der gesamte Container wird nicht in den Speicher geladen.
- Der Kern übernimmt weder das Schließen des OutputStreams noch des Channels. Der Reader löscht seinen abgeleiteten Schlüssel bei `close()`.
- `NfcContainerFileStore.createOrReplace` schreibt in eine temporäre Datei neben dem Ziel, erzwingt einen Flush über `FileChannel.force(true)`, öffnet den Container erneut und authentifiziert durch vollständiges blockweises Lesen sämtliche Dateiinhalte, bevor eine atomare Ersetzung versucht wird.
- Ist eine atomare Ersetzung nicht verfügbar, wird ohne nicht-atomaren Fallback abgebrochen; das bisherige Ziel bleibt unangetastet. Temporäre Dateien werden bei Fehlern entfernt.
- Die lokale JVM-Dateisystemschicht ist angelegt, aber noch nicht kompiliert oder getestet. Ein erster Android-SAF-Adapter mit Staging, Rückleseprüfung, Sicherungskopie und Wiederherstellung ist angelegt; noch nicht kompiliert oder getestet.



### Android-SAF-Ersetzung mit Sicherung (Architekturentscheidung)

Für SAF-Dokumentanbieter wird kein direktes Überschreiben des bestehenden Dokuments vorausgesetzt. Der geplante Ablauf ist:

1. Den vollständigen neuen NFC-Container zunächst lokal im privaten temporären Arbeitsbereich schreiben und vollständig authentifizieren.
2. Als neues temporäres Dokument im selben SAF-Elternverzeichnis anlegen und den geprüften Container hineinkopieren.
3. Das temporäre SAF-Dokument soweit technisch möglich zurücklesen und erneut vollständig validieren, bevor das Original verändert wird.
4. Falls ein Zieldokument existiert, zunächst eine Sicherungskopie im selben Elternverzeichnis anlegen und deren vollständige Kopie prüfen.
5. Erst nach bestätigter Sicherung das Original entfernen und den finalen Eintrag separat neu anlegen und aus dem geprüften temporären Dokument kopieren. Das Staging-Dokument bleibt bis zum Ende separat, damit seine Bereinigung keine providerabhängigen URI-Änderungen auslösen kann.
6. Den endgültigen Eintrag erneut prüfen. Bei Fehlern den neuen Eintrag entfernen und das Original aus der Sicherung wiederherstellen, soweit der Provider die nötigen Operationen unterstützt.
7. Die Sicherung erst löschen, wenn der neue finale Eintrag erfolgreich geprüft wurde.

Ein SAF-Provider kann einzelne Operationen ablehnen oder während einer Operation ausfallen. Deshalb darf die Oberfläche „sicher ersetzt“ nur melden, wenn der finale Inhalt geprüft wurde. Kann die Sicherung nicht angelegt und geprüft werden, bleibt das Original erhalten und der Vorgang wird abgebrochen. Ist nach dem Löschen des Originals auch die Wiederherstellung nicht möglich, muss NEBULA die verbliebene Sicherung sichtbar erhalten und darf sie nicht automatisch entfernen. Provider ohne ausreichende Dokumentoperationen erhalten keinen unsicheren Ersetzungs-Fallback.

`NfcSafContainerStore.kt` implementiert den ersten SAF-Ablauf mit lokalem Container-Preflight, temporärem SAF-Dokument, Rücklese-/Hash-/NFC-Authentifizierungsprüfung, geprüfter Sicherungskopie, kontrollierter Neuanlage des finalen Dokuments und Wiederherstellungsversuch. Scheitert die Wiederherstellung, wird die Backup-URI über `ReplacementException.recoveryDocument` zur manuellen Rettung erhalten. Der Code ist noch nicht kompiliert oder getestet; Fake-Provider-Tests für Abbruch an jeder Stufe und Tests mit ausgewählten echten Providern sind erforderlich.

## Abschlussdatensatz

Ein fester Footer am Dateiende enthält:
- 8 Byte Kennung `NFCEND01`.
- 8 Byte Offset des verschlüsselten Inhaltsverzeichnisses.
- 8 Byte Länge des Manifest-Datensatzes.
- 8 Byte erwartete Gesamtdateilänge einschließlich Footer.

Der Footer wird nur akzeptiert, wenn alle Offsets und Längen innerhalb der tatsächlichen Datei liegen, der Manifest-Datensatz vollständig gelesen und authentifiziert wurde und sämtliche referenzierten Blöcke innerhalb des Datenbereichs liegen. Das authentifizierte Manifest ist die Quelle der Wahrheit; Footer-Werte allein sind nicht vertrauenswürdig.

### Erstellungs- und Aktualisierungsmodell

Version 1 schreibt einen vollständigen neuen Container in eine temporäre Zieldatei. Erst nach erfolgreichem Schreiben, Flush und erneuter struktureller Prüfung wird die temporäre Datei atomar an die Stelle der Zieldatei verschoben, soweit der Speicheranbieter dies unterstützt. Der bestehende Container wird vorher nicht verändert. SAF-Anbieter ohne atomare Ersetzung benötigen einen separaten, getesteten Sicherungs-/Wiederherstellungsablauf; bis dahin darf dort kein In-Place-Update angeboten werden.

Der Header soll keine ZIP-/RAR-/7z-Signaturen imitieren oder enthalten.

## Schreib- und Absturzsicherheit

- Änderungen werden zunächst als neuer Commit-Bereich geschrieben; der vorherige gültige Commit bleibt bis zur erfolgreichen Fertigstellung referenzierbar.
- Daten werden vor dem Commit vollständig geschrieben und geprüft.
- Ein Commit-Datensatz wird zuletzt geschrieben.
- Beim Öffnen wird ausschließlich ein vollständig validierter Commit akzeptiert.
- Bei Fehlern wird nicht stillschweigend überschrieben oder repariert; NEBULA meldet den Zustand und bietet sichere Wiederherstellung/Abbruch an.
- Speichern über Android SAF muss später mit dokumentierten Einschränkungen für nicht-seekable Provider umgesetzt werden. Ein sicherer temporärer Arbeitsbereich oder ein append-only Ablauf wird geprüft.

## Grenzen und Diskretion

- Die Dateiendung und ein neutrales Symbol beeinflussen nur den ersten visuellen Eindruck.
- Ein eigener Header verhindert nicht, dass Fachleute das Format durch Analyse erkennen.
- Die Verschlüsselung schützt Inhalte und Metadaten ohne Passwort; sie verbirgt nicht zwingend Dateigröße, Änderungszeit, Vorhandensein der Datei oder Nutzungsspuren außerhalb der Datei.
- Kein Versprechen vollständiger Anonymität oder forensischer Unsichtbarkeit.

## Implementierungsphasen

1. Kryptografie-Grundbausteine Argon2id/AES-GCM ergänzen (Code vorhanden, noch nicht ausgeführt oder getestet).
2. Version-1-Header/Footer-Codecs, Formatlimits und Pfadvalidierung ergänzen (Code vorhanden, noch nicht ausgeführt oder getestet).
3. Binärcodec und authentifizierten Verschlüsselungsdatensatz für das Inhaltsverzeichnis ergänzen (Code vorhanden, noch nicht ausgeführt oder getestet).
4. Datenblock-Codec und Tests ergänzen (Code vorhanden, noch nicht ausgeführt oder getestet).
5. Container-Reader/Writer entwickeln.
6. Kotlin/JVM-Reader/Writer mit verschlüsseltem Inhaltsverzeichnis und Blockstreaming entwickeln.
7. Unit-Tests: Roundtrip, falsches Passwort, manipulierte Blöcke, abgeschnittene Datei, ungültige Längen/Pfade, doppelte IDs, alte/neue Versionen, Absturz vor/nach Commit.
9. Android-Speicheradapter für SAF/iAdb ergänzen, ohne Explorer-Archivcode zu verändern.
10. Erstellen/Öffnen-Oberfläche und später unauffällige Darstellung integrieren.
11. Builds/Tests nur nach Abstimmung; keine unnötigen GitHub Actions.

## Noch nicht entschieden

- Finale KDF-Parameter und Bibliotheksversion.
- Finale Grenzwerte für Pfadlängen und Blockanzahl sowie Speicher-/Metadatenbudgets.
- Konkrete Bibliotheks- und Android-Laufzeitkompatibilität muss im Build bestätigt werden.
- Ob spätere Versionen optionale Komprimierung pro Datei unterstützen sollen (Version 1 bleibt STORE/uncompressed).
- Passwortänderung und Wiederherstellung sind nicht Teil des ersten Minimalumfangs.
