# NEBULA NFC – Dateiformat-Spezifikation (Entwurf 1)

Stand: 15.12.2026  
Status: Architekturentwurf – noch keine produktive Implementierung

## Ziel

Eine einzelne Datei mit der Endung `.NFC` enthält mehrere Dateien und Verzeichnisse. NEBULA öffnet sie intern wie einen Dateimanager. Das Format ist ein eigenes Binärformat und kein umbenanntes ZIP-, RAR- oder 7z-Archiv.

Die äußere Darstellung soll neutral und unauffällig sein. Das ist eine optische Diskretion, keine Tarnung, die einer forensischen Untersuchung standhält.

## Abgrenzung zum Explorer

- Die vorhandenen ZIP-, 7z- und RAR-Funktionen des normalen NEBULA Explorers bleiben unverändert.
- NFC erhält eine eigene Implementierung und eigene Tests.
- Es werden keine alten Vault-Header, NFAULT01-Kennungen, Schlüsselumschläge, Manifeste oder Speicherabläufe übernommen.

## Produktziele

- Eine physische `.NFC`-Datei pro Container.
- Interne Ordnerstruktur und beliebig viele Einträge innerhalb der festgelegten Größen-/Ressourcengrenzen.
- Keine Komprimierung in der ersten Formatversion; Inhalte werden unverändert gespeichert.
- Passwortgeschützter, authentifizierter verschlüsselter Inhalt.
- Streaming-Zugriff auf große Dateien; keine Notwendigkeit, den gesamten Container in den RAM zu laden.
- Beschädigte oder unvollständige Änderungen dürfen den letzten gültigen Stand nicht überschreiben.
- Unbekannte/neuere Formatversionen werden sicher abgewiesen, nicht automatisch verändert.
- Dateinamen und Verzeichnisstruktur liegen ebenfalls verschlüsselt vor.

## Kryptografische Leitplanken

Vorgesehener Ansatz für die erste produktive Version:
- Passwortableitung: Argon2id mit pro Container zufälligem Salt und versionierten Parametern.
- Datenverschlüsselung: AES-256-GCM in unabhängig authentifizierten Blöcken.
- Zufällige Nonces/IDs über einen kryptografisch sicheren Zufallszahlengenerator.
- Jede verschlüsselte Einheit bindet Formatversion, Container-ID, Objekt-ID und Blocknummer als authentifizierte Zusatzdaten ein.
- Inhaltsverzeichnis/Metadaten werden ebenfalls authentifiziert verschlüsselt.
- Schlüssel und Passwort-Zwischenwerte werden nach Gebrauch so gut wie auf der Plattform möglich aus Speicherbereichen entfernt.

Die konkreten Argon2id-Parameter, Blockgröße, Nonce-Aufteilung, Schlüsselableitung und Bibliotheksversion werden vor der Implementierung festgelegt und auf Zielgeräten gemessen. Keine selbst entworfenen Kryptoprimitiven. Wenn eine kryptografische Bibliothek eingesetzt wird, wird ihre Lizenz und Android-Kompatibilität vor Einbindung geprüft.

## Vorgesehene logische Struktur

1. Kleiner fester Format-Präfix mit Versions-/Featurekennung und zufälliger Container-ID.
2. Versionierte, begrenzte Header-Metadaten mit Salt und KDF-Parametern.
3. Verschlüsselte Inhaltsverzeichnis-Datensätze mit Pfad, Typ, Größe und Objektkennung.
4. Verschlüsselte Datei-Datenblöcke mit Authentifizierungstag.
5. Versionierter Commit-/Abschlussdatensatz, der einen vollständigen Schreibstand bestätigt.

Die endgültige binäre Bytebelegung ist noch offen. Der Header soll keine ZIP-/RAR-/7z-Signaturen imitieren oder enthalten.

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

1. Format-Spezifikation und kryptografische Parameter finalisieren.
2. Reine Kotlin/JVM-Kernschicht mit Reader/Writer, Limits und Validierung entwickeln.
3. Unit-Tests: Roundtrip, falsches Passwort, manipulierte Blöcke, abgeschnittene Datei, ungültige Längen/Pfade, doppelte IDs, alte/neue Versionen, Absturz vor/nach Commit.
4. Android-Speicheradapter für SAF/iAdb ergänzen, ohne Explorer-Archivcode zu verändern.
5. Erstellen/Öffnen-Oberfläche und später unauffällige Darstellung integrieren.
6. Erst nach ausdrücklicher Freigabe Build/Test aufsetzen; keine unnötigen GitHub Actions.

## Noch nicht entschieden

- Finale KDF-Parameter und Bibliotheksversion.
- Exakte Blockgröße und Header-Layout.
- Maximale Containergröße und Limits für Einträge/Metadaten.
- Strategie für zufälligen Direktzugriff und Updates großer Dateien.
- Ob spätere Versionen optionale Komprimierung pro Datei unterstützen sollen (Version 1 bleibt STORE/uncompressed).
- Passwortänderung und Wiederherstellung sind nicht Teil des ersten Minimalumfangs.
