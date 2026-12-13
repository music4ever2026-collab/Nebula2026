# NEBULA2026 – FEATURE HANDOFF
## PRIVATE VAULT / VERSCHLÜSSELTER DATEICONTAINER

**Planungsstand:** 12.12.2026  
**Repository:** https://github.com/music4ever2026-collab/Nebula2026  
**Zielbranch:** `development`  
**Status:** Architekturentwurf erstellt – ausdrücklich noch nicht implementiert  
**Lokalisierungsentscheidung:** Der aktuelle Stand ist für den Praxistest ausreichend. Eine weitere breite Übersetzungsrunde blockiert Vault nicht; neue Vault-Texte werden von Beginn an in allen zehn Sprachen ergänzt.  
**Technische Spezifikation:** `docs/PRIVATE_VAULT_FORMAT_SPEC.md` (Entwurf vom 12.12.2026).

---

## 1. Ziel

NEBULA erhält einen versteckten, vollständig verschlüsselten Private Vault nach dem Prinzip eines VeraCrypt-Dateicontainers. Alle geschützten Inhalte liegen in einer portablen Containerdatei.

**Standard-Dateiname:** `nebula.nfault` (Benutzer darf bei Erstellung einen eigenen Basisnamen wählen; `.nfault` bleibt fest.)

Der Tresor soll Bilder, Videos, Musik, Dokumente und beliebige weitere Dateien aufnehmen. Außerhalb des geöffneten Tresors dürfen die Inhalte nicht in normalen Android-Galerien, Videoplayern oder Dateimanagern erscheinen bzw. zugänglich sein.

## 2. Versteckter Zugang im Explorer

- Zugang im freien Bereich oben rechts im bestehenden NEBULA Explorer.
- Sechsmaliges Tippen auf diesen Bereich öffnet die Authentifizierung.
- PIN/Kennwort-Abfrage; Fingerabdruck als optionale zusätzliche Entsperrmethode.
- Kein normal sichtbarer Menüpunkt.
- Bestehende Explorer-Funktionen und das vorhandene Layout nicht beeinträchtigen.

## 3. Container und Speicherort

Bevorzugter Speicherort: gemeinsamer Android-Downloads-Ordner, beispielsweise:

`Download/nebula.nfault` (oder `Download/<Benutzername>.nfault`)

Anforderungen:

- Eine einzelne Containerdatei.
- Bei Erstellung eigenen Basisnamen wählen; Standard `nebula.nfault`, Endung `.nfault` wird fest angefügt.
- Äußere Containerdatei später umbenennen können, ohne Nutzdaten neu zu verschlüsseln; SAF-Rename-Fähigkeit prüfen, andernfalls nur sicher kopieren, verifizieren und erst nach Bestätigung die Quelle löschen.
- Benutzer wählt bei der Ersteinrichtung die gewünschte maximale Kapazität (z. B. 1, 5, 10 oder 20 GB).
- Speicherplatz möglichst dynamisch belegen; nicht die gesamte Kapazität sofort reservieren.
- Container muss kopierbar und extern sicherbar sein.
- Container darf nicht ausschließlich im privaten App-Speicher liegen.

Die genaue Containertechnik und das Dateisystemformat sind vor der Implementierung zu evaluieren. Android bindet nicht ohne Weiteres eine Containerdatei als Windows-Laufwerk ein; NEBULA benötigt daher eine interne virtuelle Dateisystem-/Containerverwaltung.

## 4. Automatische Erkennung und Ersteinrichtung

Bei NEBULA-Start soll die App prüfen, ob der Container am bekannten bzw. vom Benutzer freigegebenen Ort vorhanden ist.

**Container vorhanden:**
- Vorhandenen Tresor erkennen und zum Entsperren anbieten.
- Bestehende Daten niemals ungefragt überschreiben oder neu initialisieren.

**Kein Container vorhanden:**
- Tresorerstellung anbieten.
- Benutzer wählt Kapazität und legt ein starkes Kennwort/eine PIN fest.
- Containerdatei erstellen.

**Nach Neuinstallation:**
- Containerdatei im gemeinsamen Downloads-Speicher soll erhalten bleiben.
- Automatische Erkennung versuchen.
- Falls Android den Zugriff bzw. frühere Storage-Access-Framework-Berechtigungen nicht wiederherstellt, muss die Datei über einen Dateiauswahldialog erneut ausgewählt werden können.
- Wiederherstellung darf nicht von einem nur lokal vorhandenen Geräteschlüssel abhängen.

## 5. Kryptografie und Sicherheitsanforderungen

Sicherheit hat Vorrang vor Komfort.

- Bewährtes authentifiziertes Verschlüsselungsverfahren, z. B. AES-256-GCM oder eine nach Prüfung geeignete Alternative.
- Sichere Schlüsselableitung aus einem Benutzergeheimnis mit geeignetem Passwort-KDF und individuellen Salt-/Nonce-Werten.
- Integritätsprüfung und Erkennung manipulierter bzw. beschädigter Containerdaten.
- Keine Kennwörter oder Schlüssel im Klartext speichern.
- Kryptografisch sichere Zufallswerte verwenden.
- Keine unverschlüsselten Vorschaubilder, Thumbnails, temporären Dateien oder Medien-Caches außerhalb des Tresors hinterlassen.
- Schlüsselmaterial nach dem Sperren so weit wie möglich aus dem Arbeitsspeicher entfernen.
- Android Keystore darf nicht die einzige Grundlage für den dauerhaft wiederherstellbaren Container-Schlüssel sein. Ein nach Deinstallation verlorener Geräteschlüssel darf die portable Sicherung nicht unbrauchbar machen.
- Fingerabdruck ist eine Komfort-/Zusatzentsperrung, kein Ersatz für das wiederherstellbare Kennwort.

Das konkrete Containerformat und die Kryptografie müssen vor dem Bau geprüft und dokumentiert werden; keine Eigenbau-Kryptografie.

## 6. Dateiverwaltung und Medien

Eigene interne Tresoroberfläche mit folgenden Kategorien:

- Bilder und Fotos
- Videos
- Musik und Audio
- Dokumente
- Archive
- Sonstige Dateien

Funktionen:
- Importieren und Exportieren
- Ordner erstellen
- Dateien umbenennen und löschen
- Speicherbelegung anzeigen
- Tresor sicher schließen/sperren

Externe Apps dürfen keine unverschlüsselten Dateien oder Vorschaudaten aus dem Tresor erhalten, außer der Benutzer löst ausdrücklich einen Export aus.

## 7. Integrierter Videoplayer – verbindliche Tonregel

Videos im integrierten NEBULA-Player starten grundsätzlich stumm.

Beim Versuch, den Ton einzuschalten, muss eine zusätzliche Bestätigung erscheinen:

**„Möchtest du wirklich den Ton einschalten?“**

Aktionen:
- **Abbrechen** – Video bleibt stumm.
- **Ton einschalten** – Audio wird erst nach ausdrücklicher Bestätigung aktiviert.

Auch das nächste Video startet wieder standardmäßig stumm. Diese Regel gilt für den integrierten Player; keine Änderung an der allgemeinen Android-Gerätelautstärke.

## 8. Automatische Sperrung

- Beim Verlassen der geschützten Ansicht sperren.
- Sperren bei App-Wechsel und nach konfigurierbarer Inaktivität.
- Keine sensiblen Inhalte in Android-Recent-Screenshots/App-Vorschauen anzeigen.
- Nach Sperrung dürfen keine ungeschützten Medienreste zugänglich bleiben.

## 9. Backup und Wiederherstellung

Zentrales Ziel ist Portabilität:

1. Benutzer legt Dateien im Tresor ab.
2. `nebula.nfault` wird auf einen anderen Speicher kopiert.
3. NEBULA kann deinstalliert und neu installiert werden.
4. Benutzer wählt den vorhandenen Container aus, falls automatische Erkennung nicht greift.
5. Kennwort eingeben.
6. Alle gespeicherten Inhalte sind wieder verfügbar.

Die Containerdatei darf nicht an eine einzelne Installation oder ein einzelnes Gerät gebunden sein. Beschädigungs- und Stromausfallverhalten sowie sichere Schreib-/Commit-Vorgänge müssen getestet werden.

## 10. Mehrsprachigkeit

Von Beginn an alle zehn vorhandenen NEBULA-Sprachen berücksichtigen:

- Deutsch
- Englisch
- Arabisch
- Französisch
- Türkisch
- Amharisch
- Russisch
- Tschetschenisch
- Persisch
- Lettisch

Alle Dialoge, Fehlermeldungen, PIN-/Kennwortabfragen, Statusmeldungen und Einstellungen lokalisieren. Bestehende Locale-IDs nicht verändern. RTL-Unterstützung für Arabisch und Persisch beachten.

## 11. Architektur – Vorschlag, noch nicht festgelegt

Mögliche getrennte Komponenten:

- `NebulaVaultManager`
- `NebulaVaultContainer`
- `NebulaVaultCrypto`
- `NebulaVaultStorage`
- `NebulaVaultAuthentication`
- `NebulaVaultFileManager`
- `NebulaVaultMediaPlayer`

Vor Implementierung vorhandene NEBULA-Architektur untersuchen und Schnittstellen passend festlegen. Das Feature möglichst modular halten und bestehende Explorer-, Player- und Backup-Funktionen nicht unnötig verändern.

## 12. Vorgesehene Entwicklungsreihenfolge

1. Architektur und Android-Storage-Verhalten untersuchen.
2. Containerformat, Kryptografie und Wiederherstellungsmodell festlegen.
3. Container erstellen, öffnen, schließen und wiederherstellen.
4. Downloads-/Dateiauswahl-Integration.
5. PIN/Kennwort und Fingerabdruck.
6. Versteckten Sechs-Tipp-Zugang integrieren.
7. Interne Dateiverwaltung.
8. Galerie und Medienwiedergabe.
9. Stumme Videowiedergabe mit ausdrücklicher Tonbestätigung.
10. Automatische Sperrung und Cache-Schutz.
11. Alle zehn Sprachen integrieren.
12. Sicherheits-, Beschädigungs-, Neuinstallations- und Wiederherstellungstests.
13. GitHub Actions prüfen und Handoff aktualisieren.

## 13. Verbindliche Projektregeln

- Ausschließlich Branch `development`; `main` bleibt unangetastet.
- Package Name und Android Application ID nicht verändern.
- Vor Änderungen aktuellen Branch-Stand und Datei-SHAs prüfen.
- Änderungen nachvollziehbar und in kleinen Paketen committen.
- Nach relevanten Änderungen GitHub Actions kontrollieren.
- Keine grünen Builds behaupten, ohne Runs tatsächlich zu prüfen.
- Bestehende NEBULA-Funktionen erhalten.

## 14. Startbedingung und Status

**Dieses Feature ist jetzt der nächste Entwicklungsschwerpunkt.** Die Lokalisierung ist für den aktuellen Praxistest ausreichend. Zuerst werden die offenen Kryptografie-, SAF-, Random-Access- und Crash-Recovery-Spikes geprüft. Die technische Umsetzung beginnt erst nach Freigabe des Containerformats und Sicherheitskonzepts.

**Kurzfassung der verbindlichen Wünsche:**
- Versteckter Zugang: sechsmal tippen oben rechts im Explorer.
- Authentifizierung: PIN/Kennwort und optional Fingerabdruck.
- Eine portable, verschlüsselte Datei: `nebula.nfault`.
- Bevorzugter Speicherort: gemeinsamer Downloads-Ordner.
- Beim Start nach vorhandenem Container suchen; wenn keiner vorhanden ist, Erstellung mit benutzergewählter Größe anbieten.
- Neuinstallation und manuelle Wiederherstellung müssen unterstützt werden.
- Videos standardmäßig stumm; Ton nur nach zusätzlicher ausdrücklicher Bestätigung.

**Projektziel:** Ein portabler, sicher verschlüsselter und versteckter Datentresor als integrierter Bestandteil von NEBULA2026.


## 15. Architekturfortschritt – 12.12.2026

- Branch `development` und Ausgangs-Head `b6bcac97968cda32e3d8b39eb7e5d5a0922b1bbd` geprüft; Run #860 SUCCESS.
- `docs/PRIVATE_VAULT_FORMAT_SPEC.md` als Architekturentwurf ergänzt.
- Bestehende Explorer-, Player-, Manifest- und Gradle-Struktur untersucht.
- Noch keine Vault-Kotlin-Klassen, keine Gradle-Abhängigkeiten und keine Manifest-Berechtigungen hinzugefügt.
- Nächste technische Prüfungen: Tink AES-256 Streaming AEAD auf API 26+, Argon2id-Bibliothek/Parameter, SAF-Provider-Fähigkeiten für positioniertes Schreiben und Synchronisierung, Crash-Injection für Commit-Slots, Wiederherstellung ohne alten Keystore.
- Vor Implementierung muss das Byteformat anhand der Prototyp-Ergebnisse finalisiert und einem Sicherheitsreview unterzogen werden.


## 16. Technischer Fortschritt – 12.12.2026

- Aktueller Branch-Head vor den Dokumentationsupdates: `1c7c77c6755ac0b7a7d59d7a652324db8eae6598`; Run #868 SUCCESS (Unit-Tests und Release-APK erfolgreich).
- Isolierte Testabhängigkeiten Tink Android 1.24.0 und Bouncy Castle 1.87 sind ausschließlich als `testImplementation` eingebunden; keine Vault-Kryptobibliothek ist derzeit Bestandteil der App-Laufzeit.
- Streaming-AEAD-Smoke-Test deckt mehr als ein Segment, Roundtrip und Ciphertext-Manipulation ab. Zusätzliche Tests für falsche Associated Data und abgeschnittene Streams wurden ergänzt; der neue CI-Lauf muss diese Ergänzungen noch bestätigen.
- Argon2id-Test ist weiterhin nur ein API-/Salt-Smoke-Test mit absichtlich schwachen Testparametern, keine Produktionskonfiguration.
- Dateiname: Standard `nebula.nfault`; eigener Basisname bei Erstellung; Endung `.nfault` fest. Späteres äußeres Umbenennen ohne Neuverschlüsselung ist verbindliche Anforderung.
- Keine produktiven Vault-Klassen, keine Manifeständerungen und keine Änderungen an geschützten Bereichen vorgenommen.

### Nächste Schritte

1. Neuen CI-Lauf für die zusätzlichen Negativtests prüfen.
2. Tink-Keyset-Serialisierung/-Persistenz und Streaming-API genauer testen.
3. Argon2id-Bibliotheksprüfung und realistische Parameter-Benchmarks auf Zielgeräten vorbereiten; Testparameter niemals übernehmen.
4. SAF-/Datei-Backend-Prototyp für Seek, Write, Flush/Sync, Reopen und Rename planen; bei nicht unterstützten Provider-Fähigkeiten fail closed.
5. Crash-Injection für jeden Commit-Schritt und Recovery des vorherigen gültigen Manifests ergänzen.
6. Erst danach Byteformat finalisieren und Implementierung nach Sicherheitsreview beginnen.


## 17. Keyset-Persistenz-Spike – 12.12.2026

- Isolierter Tink-Keyset-Persistenztest ergänzt: verschlüsselte Serialisierung, Wiederherstellung und Ablehnung eines falschen Wrapping-Keys.
- GitHub Actions Run #876 (Commit `5b5a315`) SUCCESS. Run #875 schlug wegen fehlender `AeadConfig.register()`-Initialisierung im Test fehl; Registrierung ergänzt und bestätigt.
- Der Keyset-Test allein ist noch keine produktive Master-Key-Speicherung. Die vorgeschlagene Passwort-/KEK-/VMK-Hierarchie und der neue Test-Spike stehen in Abschnitt 18.
- Gradle-Abhängigkeiten bleiben `testImplementation`; keine Vault-Kryptografie ist in die App-Laufzeit eingebunden.

### Nächster Prüfpunkt

1. CI-Ergebnis für den neuen Keyset-Persistenztest abwarten und alle Schritte prüfen.
2. Bei Erfolg den Entwurf der Schlüsselhierarchie (Passwort → Argon2id → KEK → VMK sowie getrennte Daten-Keysets) gegen portable Wiederherstellung und Passwortwechsel prüfen.
3. Danach SAF-Backend-Prototyp und dessen Provider-Fähigkeiten untersuchen; keine Produktionsschreibvorgänge, bevor Crash-Recovery und sichere Commit-Semantik nachgewiesen sind.



## 18. Schlüsselhierarchie und neuer Test-Spike – 12.12.2026

### Vorgeschlagene portable Schlüsselhierarchie

- Benutzerkennwort (Eingabenormalisierung/UTF-8 muss versioniert festgelegt werden).
- Argon2id v1.3 + individueller 16-Byte-Salt und begrenzte, versionierte Parameter → 32-Byte KEK.
- KEK schützt ausschließlich den zufällig erzeugten Tink-VMK-Keyset mit AES-256-GCM über Android/JVM JCA (96-Bit-Nonce, 128-Bit-Tag).
- VMK-Keyset schützt getrennte Tink-Keysets für Dateiobjekte und Protokollzwecke.
- Jedes Dateiobjekt erhält einen eigenen Tink Streaming-AEAD-Keyset.
- Associated Data bindet Umschläge an Formatversion, Vault-ID, Schlüsselzweck und Objekt-ID.
- Passwortwechsel soll nur den VMK-Umschlag mit neuem Salt/KEK erneuern; Dateien und Objekt-Keysets bleiben unverändert.
- Android-Keystore/Biometrie ist nur optionaler lokaler Komfortzugang. Die portable Wiederherstellung bleibt über Containerdatei + Benutzerkennwort möglich.

Details und Grenzen stehen in docs/PRIVATE_VAULT_FORMAT_SPEC.md, Abschnitt 18. Die Hierarchie ist noch ein Entwurf, keine Produktionsfreigabe.

### Test-Spike ergänzt

Der Test passwordDerivedKekWrapsVmkAndVmkWrapsObjectKeyset prüft:
- Argon2id-Test-KEK verpackt den zufälligen VMK-Keyset über einen JCA-AES-GCM-Adapter.
- Korrektes Passwort stellt VMK wieder her; falsches Passwort wird abgewiesen.
- VMK verpackt einen separaten Streaming-AEAD-Datei-Keyset.
- Wiederhergestellter Datei-Keyset besteht den Stream-Roundtrip.
- Falscher Objektkontext wird abgewiesen.

Der Testadapter delegiert AES-GCM an JCA; er implementiert keine eigene AES-/GCM-Primitive. Die Argon2id-Testparameter bleiben absichtlich schwache Smoke-Test-Werte (1 Iteration, 8 MiB), ausdrücklich keine Produktionsparameter.

### Nächste Schritte

1. CI für den neuen Test-Spike prüfen und eventuelle Fehler korrigieren.
2. JCA AES-GCM/Tink auf API 26 und aktuellen Android-Geräten testen.
3. Argon2id-Parameter auf realen Zielgeräten benchmarken; Headerwerte strikt begrenzen.
4. Passwortnormalisierung, binäre AAD-Kodierung, GCM-Nonce-Regeln und Schlüssel-Nutzungsgrenzen festlegen.
5. Tests für Passwortwechsel, manipulierten Header, falsche Vault-ID und beschädigten Umschlag ergänzen.
6. Danach SAF-/Random-Access-Backend und Crash-Recovery-Spike fortsetzen.
7. Keine Produktions-Vault-Klassen und keine Laufzeit-Kryptoabhängigkeiten vor Abschluss der Sicherheitsprüfung.

### Aktueller Stand nach diesem Arbeitspaket

- Aktiver Branch bleibt development; main wurde nicht verändert.
- Keine produktiven Vault-Klassen, keine Manifeständerungen, keine Änderung an Package/Application ID.
- Tink und Bouncy Castle bleiben testImplementation; keine Vault-Kryptografie ist in die App-Laufzeit eingebunden.
- Neue Test- und Dokumentationsänderungen müssen noch durch den aktuellen GitHub Actions Run bestätigt werden.


## 19. Android-Krypto-Kompatibilität auf Emulatoren – 12.12.2026

- CI-Run #883 (Commit `5893347`) schlug nicht wegen eines Kryptotests fehl: Der API-26-Emulator wurde vom Runner nicht als ADB-Gerät bereitgestellt und lief in den Boot-Timeout. Unit-Tests waren erfolgreich; Emulator- und Release-Schritte wurden dadurch übersprungen.
- Workflow-Fix in Commit `f4200d6`: KVM-Gruppenberechtigungen vor dem Emulatorstart setzen, Emulator-Boot-Timeout auf 600 Sekunden und Job-Timeout auf 35 Minuten begrenzen.
- CI-Run #884 für Commit `f4200d6` SUCCESS. Vollständig bestätigt: Unit-Tests, Android-API-26-Krypto-Kompatibilität, Android-API-36-Krypto-Kompatibilität, signierter Release-Build, Edition-APKs, Release-Metadaten und Veröffentlichung.
- Damit ist der aktuelle Tink-/JCA-/Argon2id-Testpfad auf API 26 und API 36 im Emulator erfolgreich. Das ist ein Kompatibilitätsnachweis für die isolierten Test-Spikes, keine Freigabe der noch nicht implementierten Vault-Produktionsarchitektur.

### Nächste Schritte

1. Kryptotest-Spike um Passwortwechsel, manipulierten Header, falsche Vault-ID und beschädigten Key-Umschlag erweitern.
2. Argon2id-Parameter auf echten Zielgeräten benchmarken; Smoke-Testwerte keinesfalls übernehmen.
3. Passwortnormalisierung, binäre AAD-Kodierung, GCM-Nonce-Regeln und Schlüssel-Nutzungsgrenzen festlegen.
4. SAF-/Random-Access-Backend auf Seek, Write, Flush/Sync, Reopen und Rename prüfen; unsichere Provider-Fähigkeiten müssen fail closed behandelt werden.
5. Crash-Recovery und Commit-Slots mit gezielter Unterbrechung testen.
6. Erst nach Sicherheitsreview die Formatversion finalisieren und produktive Vault-Klassen beginnen.

### Unverändert geltende Grenzen

- Branch `development` bleibt aktiv; `main` wurde nicht verändert.
- Keine produktiven Vault-Klassen und keine Vault-Kryptografie im App-Runtime-Classpath.
- Package/Application ID und geschützte Lizenz-/Aktivierungsbereiche bleiben unverändert.


## 20. Key-Umschlag-Regressionstests – 13.12.2026

### Erledigt

- Run #886 auf dem vorherigen Stand eb809016 vollständig SUCCESS: Unit-Tests, API 26, API 36, signierter Release-Build und Release-Publish.
- Neue test-only Datei app/src/test/java/de/firetvstick2k2/nebulastream/vault/VaultKeyEnvelopeSpikeTest.kt in Commit a7184f4.
- Vier isolierte Prüfungen ergänzt:
  1. Passwortwechsel: VMK-Keyset mit neuem Salt/KEK umschlagen; altes Kennwort darf nicht mehr öffnen, neues Kennwort muss denselben VMK wiederherstellen.
  2. Unveränderte Dateiobjekte: Ein vor dem Passwortwechsel verschlüsseltes Objekt muss mit dem wiederhergestellten VMK weiter entschlüsselbar sein; kein Re-Encrypt der Objektdaten.
  3. Vault-ID-Bindung: abweichende Vault-ID muss den Umschlag unbrauchbar machen.
  4. Integrität/KDF-Manipulation: veränderte Ciphertext-/Tag-Bytes sowie veränderte Argon2id-Iterationsparameter müssen scheitern.
- Argon2id-Testwerte sind absichtlich schwach (1/2 Iterationen, 8 MiB) und dürfen keinesfalls als Produktionsparameter übernommen werden.
- Neue Tests sind API-/Architektur-Spikes. Sie implementieren weder Containerheader noch produktive Schlüsselverwaltung.

### CI-Status

- Für den neuen Testcommit und die nachfolgenden Dokumentationscommits muss GitHub Actions noch vollständig geprüft werden. Keine grüne Bestätigung vor tatsächlichem Abschluss aller Jobs.

### Nächste Schritte

1. CI des neuen Testpakets vollständig abwarten und alle Schritte prüfen.
2. Testfehler korrigieren, falls vorhanden.
3. Argon2id-Parameter auf realen Zielgeräten benchmarken; KDF-Parametergrenzen und Unicode-Normalisierung festlegen.
4. SAF-/Random-Access-Backend auf positioniertes Lesen/Schreiben, Flush/Sync, Reopen und Rename untersuchen.
5. Crash-Recovery/Commit-Slots mit gezielter Unterbrechung testen.
6. Erst nach Sicherheitsreview das Containerformat finalisieren.

### Projektgrenzen

- Ausschließlich Branch development; main bleibt unangetastet.
- Package Name/Application ID unverändert.
- Keine produktiven Vault-Klassen, keine Manifeständerungen, keine Vault-Kryptografie im App-Runtime-Classpath.
- Bestehender Explorer, normaler Player und geschützte Lizenz-/Aktivierungsbereiche bleiben unverändert.


## 21. Opt-in Argon2id-Gerätebenchmark – 13.12.2026

### Erledigt

- Neue Instrumentationstestdatei `app/src/androidTest/java/de/firetvstick2k2/nebulastream/vault/VaultArgon2BenchmarkTest.kt` in Commit `80d3392`.
- Benchmark läuft nur mit explizitem Argument `vaultArgon2Benchmark=true`; normale CI-Läufe überspringen ihn regulär.
- Kandidaten: 16 MiB/2 Iterationen, 32 MiB/2 Iterationen, 64 MiB/2 Iterationen, 32 MiB/3 Iterationen; Parallelität 1.
- Ein Warm-up plus drei Messungen je Kandidat; Ausgabe enthält API, Gerätekennung, ABI/Prozessoranzahl und Median/Min/Max-Zeit. Keine Passwörter oder Schlüssel werden geloggt.
- Eingaben sind auf 16–64 MiB und 1–3 Iterationen begrenzt. Das sind ausschließlich Messkandidaten, keine Produktionsparameter.
- Dokumentation enthält einen adb-Aufruf und den Logcat-Tag `NebulaVaultKdfBench`.

### Noch zu prüfen

1. GitHub Actions für den neuen Commit vollständig prüfen.
2. Sicherstellen, dass der opt-in Benchmark in regulären CI-Läufen übersprungen wird und keine anderen Android-Tests blockiert.
3. Benchmark später auf echten Geräten ausführen; Emulatorwerte reichen nicht für die Produktionsentscheidung.
4. Geräteklasse, RAM-Reserve, Temperatur/Drosselung und Kalt-/Warmmessungen bei der Bewertung berücksichtigen.

### Projektgrenzen

- Branch development only; main unverändert.
- Keine Runtime-Kryptobibliotheken, keine produktiven Vault-Klassen, keine Änderung an Package/Application ID oder geschützten Bereichen.
- Keine Produktions-KDF-Parameter festlegen, bevor echte Gerätedaten und ein dokumentiertes Sicherheitsreview vorliegen.

## 22. Handy-only Argon2id-Benchmark – 13.12.2026

### Umsetzung begonnen

- Da der Benutzer aktuell ausschließlich ein Android-Handy und keinen PC-Zugriff hat, wird der bisherigen adb-/Instrumentation-Benchmark durch eine direkt startbare, separate Debug-Test-App ergänzt.
- Neue Debug-Activity: `app/src/debug/java/de/firetvstick2k2/nebulastream/vault/VaultBenchmarkActivity.kt`.
- Debug-Manifest ergänzt: `app/src/debug/AndroidManifest.xml`; die Testoberfläche erscheint als eigener Launcher-Eintrag „NEBULA Vault-Test“.
- Die Debug-Variante erhält die Application-ID-Endung `.vaultbench`. Dadurch wird die normale signierte NEBULA-App nicht überschrieben; beide Installationen können nebeneinander bestehen.
- Bouncy Castle 1.87 wird ausschließlich über `debugImplementation` eingebunden. Release-APK und normale NEBULA-Laufzeit erhalten dadurch keine neue Vault-Kryptobibliothek.
- Die Testoberfläche misst dieselben vier Kandidaten (16 MiB/2, 32 MiB/2, 64 MiB/2, 32 MiB/3), jeweils ein Warm-up und drei Messungen. Gerät, Android-Version, ABI sowie Median/Min/Max werden angezeigt; Messwerte können in die Zwischenablage kopiert werden.
- Es werden keine Dateien angelegt, kein Vault-Container erstellt und keine Kennwörter/Schlüssel protokolliert oder gespeichert. Das verwendete Kennwort ist ein festes Benchmark-Testkennwort; alle abgeleiteten Testwerte werden nach der Messung verworfen.
- Der Test ist ausdrücklich keine Produktions-KDF-Freigabe. Kandidatenwerte bleiben Messwerte und werden erst nach Bewertung realer Gerätedaten und Sicherheitsreview diskutiert.

### Build-/Verteilungsweg

- Workflow `.github/workflows/android.yml` baut zusätzlich `assemblePersonalDebug`.
- Bei Push-Läufen wird `app/build/outputs/apk/personal/debug/app-personal-debug.apk` als GitHub Actions Artifact `nebula-vault-benchmark-<Runnummer>` für 14 Tage hochgeladen.
- Das Benchmark-APK wird nicht als NEBULA-Release veröffentlicht und ersetzt keines der beiden normalen Release-APKs.
- Nach erfolgreichem Run muss das Artifact separat geladen und auf dem Handy installiert werden. Android kann die Installation aus der Download-Quelle bestätigen lassen.
- Anschließend im App-Drawer den separaten Eintrag „NEBULA Vault-Test“ öffnen, Benchmark starten und nach Abschluss „Messwerte kopieren“ verwenden.

### Noch offen / Prüfpflicht

1. Den durch die letzten Commits ausgelösten GitHub-Actions-Lauf vollständig prüfen; insbesondere Unit-Tests, API-26/API-36-Tests, Debug-Benchmark-APK, signierte Release-APKs und Release-Publish.
2. Prüfen, dass das Debug-APK tatsächlich als Artifact vorhanden ist und die normale Release-Application-ID unverändert bleibt.
3. APK erst nach erfolgreichem Build an den Benutzer geben; Installationsanleitung anhand des tatsächlichen Artifact-Namens/Run-Links liefern.
4. Benutzer führt Messung auf seinem realen Gerät aus und sendet den kopierten Bericht.
5. Aus Messwerten keine Produktionsparameter automatisch ableiten; Akku-/Temperatur-/RAM-Reserve und weitere Zielgeräte berücksichtigen.

### Projektgrenzen

- Ausschließlich Branch `development`; `main` bleibt unangetastet.
- Package Namespace und Release Application ID `de.firetvstick2k2.nebulastream` bleiben unverändert.
- Nur die Debug-Variante erhält `.vaultbench` als Application-ID-Suffix.
- Keine produktiven Vault-Klassen, keine Änderungen an Manifest-Berechtigungen, Explorer, Player oder geschützten Lizenz-/Aktivierungsbereichen.
- Die bisherige adb-Instrumentation-Benchmarkdatei bleibt als opt-in CI-/Entwicklerprüfung bestehen.


## 23. Reales Argon2id-Benchmark-Ergebnis – Samsung Galaxy S22 Ultra – 13.12.2026

### Gerät und Testbedingungen
- Gerät: Samsung SM-S908B (Galaxy S22 Ultra), Android 16 / API 36.
- ABIs: arm64-v8a, armeabi-v7a, armeabi; 8 Prozessoren.
- Durchlauf A: Chrome mit drei geöffneten Seiten, NEBULA Explorer und ChatGPT waren nebenbei geöffnet.
- Durchlauf B: Hintergrund-Apps wurden vorher beendet.
- Je Kandidat: ein Warm-up und drei Messungen; Zeiten in Millisekunden.

### Messergebnisse

| Kandidat | Apps nebenbei geöffnet | Apps beendet |
|---|---:|---:|
| 16 MiB / 2 Iterationen | 246 (227–292) | 179 (178–189) |
| 32 MiB / 2 Iterationen | 387 (375–426) | 426 (414–431) |
| 64 MiB / 2 Iterationen | 880 (834–885) | 869 (851–884) |
| 32 MiB / 3 Iterationen | 613 (605–620) | 616 (606–620) |

Parallelität jeweils 1. Diese Werte sind Messkandidaten, keine Produktionsparameter.

### Bewertung und vorläufige Entscheidung
- Hintergrund-Apps beeinflussten die Kandidaten nicht einheitlich. 64 MiB/2 und 32 MiB/3 blieben nahezu konstant; 32 MiB/2 war im zweiten Durchlauf etwas langsamer.
- CPU-Takt, Temperatur, Scheduling, Speicherverwaltung und Messrauschen können die Werte beeinflussen. Zwei Durchläufe mit je drei Samples reichen nicht für eine statistisch belastbare Charakterisierung.
- Vorläufiger Favorit für weitere Sicherheits- und Kompatibilitätsprüfung: 64 MiB / 2 Iterationen / Parallelität 1 (Median 869–880 ms).
- Alternative: 32 MiB / 3 Iterationen / Parallelität 1 (Median 613–616 ms).
- Beide Kandidaten bleiben unverbindlich. RAM-Budget, KDF-Parametergrenzen, Schwachgeräte-Kompatibilität, thermische Dauerlast und Offline-Angriffsmodell müssen vor einer Produktionsfreigabe bewertet werden. Keine stille automatische KDF-Absenkung.

### CI und nächster Arbeitsschritt
- GitHub Actions Run #898, ID 49045628873, Commit 9ccd7ccd806bd7e845359e7c8812e262424e958f: SUCCESS.
- Erfolgreich: Unit-Tests, Android-Krypto-Kompatibilität API 26 und API 36, Phone-only-Benchmark-APK und Artifact-Upload, signierter Release-Build, Edition-APKs und Release-Publish.
- Nächster Schwerpunkt: KDF-Sicherheits-/RAM-Budget und Header-Grenzen spezifizieren; anschließend SAF-Random-Access-/Flush-/Sync-Prototyp und Crash-Recovery fortsetzen.

### Projektgrenzen
- Branch development only; main unverändert.
- Package/Application ID und geschützte Bereiche unverändert.
- Tink und Bouncy Castle bleiben außerhalb der App-Runtime, bis die Sicherheitsprüfung die Einbindung freigibt.


## 24. RFC-9106-Argon2id-Profil auf dem Galaxy S22 Ultra – 13.12.2026

### Fünfter Messkandidat

- Gerät: Samsung SM-S908B (Galaxy S22 Ultra), Android 16 / API 36, 8 Prozessoren; ABIs arm64-v8a, armeabi-v7a, armeabi.
- Neu hinzugefügter Kandidat: Argon2id 64 MiB / 3 Iterationen / Parallelität 4 (RFC-9106-Speicherprofil).
- Messung: ein Warm-up und drei Samples; Median 1.393 ms, Minimum 1.343 ms, Maximum 1.456 ms.
- Vollständige aktuelle Messmatrix:

| Profil (MiB / Iterationen / Parallelität) | Median | Min–Max |
|---|---:|---:|
| 16 / 2 / 1 | 279 ms | 266–312 ms |
| 32 / 2 / 1 | 443 ms | 417–455 ms |
| 64 / 2 / 1 | 912 ms | 909–929 ms |
| 32 / 3 / 1 | 651 ms | 640–701 ms |
| 64 / 3 / 4 | 1.393 ms | 1.343–1.456 ms |

### Einordnung und Nutzerentscheidung

- Der RFC-9106-Kandidat benötigt auf dem S22 Ultra rund 1,4 Sekunden. Die drei Messungen liegen relativ eng beieinander; das ist ein positives erstes Laufzeitsignal auf diesem Gerät.
- Die Werte sind ein einzelner weiterer Messdurchlauf und keine statistisch vollständige Gerätecharakterisierung.
- Der Benutzer hat klargestellt, dass Vault ausschließlich für den persönlichen Gebrauch vorgesehen ist. Primäres Referenzgerät ist das Galaxy S22 Ultra; als mögliches zukünftiges Gerät wurde das Galaxy S26 Ultra genannt.
- Daher muss keine breite Gerätepalette optimiert werden. Priorität haben Schutz, zuverlässige Wiederherstellung und komfortable Bedienung auf den eigenen Geräten. Das S26 Ultra kann bei einem späteren Wechsel separat vermessen werden.
- 64 MiB / 3 / 4 bleibt ein ernsthafter Kandidat, aber noch keine endgültige Produktionsentscheidung. Vor Freigabe müssen insbesondere RAM-Spitzenlast, Implementierungsparameter, Eingabegrenzen und Fehlerverhalten geprüft werden. Keine automatische KDF-Absenkung.

### CI

- GitHub Actions Run #902, ID 49047257172, Commit f9b0128ecb5301c41d35d6b51c5cb7c2c70b7381: SUCCESS.
- Erfolgreich: Unit-Tests, Android-Krypto-Kompatibilität API 26 und API 36, Phone-only-Benchmark-APK-Build und Artifact-Upload, signierter Release-Build, Edition-APKs, Release-Metadaten und Release-Publish.
- Artifact: `nebula-vault-benchmark-902`, gültig bis 20.12.2026.

### Nächste Schritte

1. KDF-Speicherbudget und harte Headerparameter-Grenzen festlegen; die 64-MiB-/3-/4-Konfiguration auf realistische Peak-RAM-Anforderungen prüfen.
2. Danach SAF-Random-Access-/Flush-/Sync-Prototyp und Crash-Recovery fortsetzen.
3. Erst nach Sicherheitsreview Produktionsformat und Laufzeitabhängigkeiten freigeben.

### Projektgrenzen

- Ausschließlich Branch development; main bleibt unverändert.
- Keine produktiven Vault-Klassen und keine Vault-Kryptografie im App-Runtime-Classpath.
- Package/Application ID und geschützte Lizenz-/Aktivierungsbereiche unverändert.


## 25. SAF-/Storage-Architekturprüfung – 13.12.2026

### Untersuchte Bestandsdateien (Branch development)

- `NebulaExplorerScreen.kt`, SHA `50e7b0887201ca2fb668ebb981f205c3df7f4c98`.
- `NebulaExplorerArchive.kt`, SHA `c1e8117332d0b351afdb0eb2a514412a0cb42e7a`.
- `AndroidManifest.xml`, SHA `5064381ea30d830a6e17fc3db19b81c6959410f0`.

### Festgestellter Ist-Zustand

- Explorer verwendet Android Storage Access Framework mit `OpenDocumentTree` und persistierbarer Tree-URI-Berechtigung.
- Dateizugriffe laufen über `ContentResolver`, `DocumentsContract`, `openInputStream` und `openOutputStream`.
- Erstellen, Umbenennen und Löschen bestehender Explorer-Dateien erfolgen über `DocumentsContract.createDocument`, `renameDocument` und `deleteDocument`.
- Der Explorer-Code belegt damit streamorientierten SAF-Zugriff, aber keine allgemeine Seek-/Random-Access-, Flush-/fsync- oder atomare Replace-Garantie für beliebige DocumentProvider.
- `NebulaExplorerArchive` benötigt für 7z/ZIP4J teils Random Access und verwendet dafür temporäre Dateien im App-Cache. Das ist ein bestehendes Archivmuster, darf für Vault-Klartext nicht übernommen werden.
- Das Manifest enthält bestehende breite Speicherberechtigungen. Für Vault wird daraus keine neue Berechtigungsentscheidung abgeleitet; bestehende Berechtigungen bleiben unangetastet.

### Konsequenz für Vault

- Vault erhält einen separaten Storage-Adapter; bestehende Explorer-Storage-Pfade werden nicht umgebaut.
- SAF-Provider-Fähigkeiten müssen zur Laufzeit für den konkret gewählten Container geprüft werden. Ein erfolgreicher Stream-Open allein reicht nicht als Random-Access-Nachweis.
- Keine Klartext-Staging-Dateien, unverschlüsselten Cache-Dateien oder temporären Medienartefakte für Vault-Daten.
- Provider ohne nachweisbar geeignete Schreib-/Seek-/Sync-Semantik werden für schreibenden Vault-Betrieb abgelehnt oder zunächst nur in einem ausdrücklich sicheren, eingeschränkten Modus unterstützt.
- Erstellen/Umbenennen/Ersetzen darf nicht auf `ACTION_CREATE_DOCUMENT`-Duplikatverhalten oder nicht atomare Provideroperationen vertrauen.

### Nächster Spike

1. Separaten, isolierten SAF-Prototyp bauen, der vom Benutzer eine neu erstellte Testdatei über den SAF-Picker erhält.
2. Für den gewählten Provider Öffnen im benötigten Modus, Seek/Positionierung, Schreiben, Flush/fsync soweit unterstützt, Schließen und erneutes Öffnen mit Byte-für-Byte-Verifikation untersuchen.
3. Providerfehler, nicht unterstützte Modi, Pipes/Proxy-Deskriptoren und fehlende Synchronisationsgarantien explizit erfassen.
4. Crash-/Unterbrechungstests erst auf Wegwerf-Testdateien ausführen; niemals eine vorhandene Nutzdatei als Testziel verwenden.
5. Aus dem Ergebnis eine klare Provider-Kompatibilitätsmatrix und Fail-Closed-Regel ableiten.

### Projektgrenzen

Keine Änderung am bestehenden Explorer, Player, Manifest, Package/Application ID oder Lizenz-/Aktivierungsbereichen. Keine Vault-Produktionsklassen und keine Klartext-Staging-Dateien.
