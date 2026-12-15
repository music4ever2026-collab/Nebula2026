

## 26. SAF-Speichertest auf echtem Gerät – 13.12.2026

- Isolierter Debug-Speichertest auf dem Samsung SM-S908B durchgeführt. Der Test legt ausschließlich eine neue Wegwerfdatei über ACTION_CREATE_DOCUMENT an und prüft rw-Schreibzugriff, Positionsschreiben/Überschreiben, FileChannel.force(true), Schließen/erneutes Öffnen und Bytevergleich über 65.536 Bytes.
- Beide vom Benutzer angelegten Testdateien bestanden den Test. Android erzeugte für den zweiten Lauf automatisch den Namen nebula-vault-saf-test (1).bin.
- Benutzer löschte die zuletzt ausgewählte Datei (mit (1)); die erste Datei blieb erhalten. Dies bestätigt die gewünschte gezielte Löschsemantik: ausschließlich die aktuell ausgewählte Datei wird gelöscht, andere Dateien bleiben unangetastet.
- Verbindliche Vault-Anforderung: Löschvorgang nur für den konkret ausgewählten Container; vor Löschen eines echten Tresors Bestätigung mit Dateiname; keine Sammellöschung ohne ausdrückliche Auswahl und Bestätigung.
- Grenzen: force(true) wurde akzeptiert, beweist aber keine atomaren Commits oder physische Dauerhaftigkeit bei Stromausfall. Crash-Recovery ist separat zu prüfen. Der Test gilt nur für den konkret ausgewählten Provider.
- Debug-Tester-UI wurde präzisiert: Button „Ausgewählte Testdatei löschen“ und Hinweis, dass andere Testdateien unberührt bleiben. Die Activity verwaltet nur die zuletzt in der Sitzung ausgewählte URI; frühere Dateien können manuell im Dateimanager entfernt werden.
- Run #908 (ID 49053115516, Commit c128c729ed3cd308a5b10035c4ff3b972b661dbc) vollständig SUCCESS. Der UI-Klarstellungs-Commit 048d70049f0bbe5a5226d857cb4c1e112dc10394 wurde mit Run #910 (ID 49054946337, Versuch 2) vollständig SUCCESS geprüft. Der nachfolgende reine Handoff-Commit 81c727e95a5bb27bfe54f7f3700e36fbad0f6307 änderte keine App-Dateien.

### Nächste Schritte
1. Crash-Recovery/Commit-Slots zunächst als reines JVM-Testmodell mit Wegwerfdateien prüfen.
2. Fehlerfälle und Grenzen dokumentieren; insbesondere ist ein bestandener lokaler Test keine Aussage über SAF-Provider oder Stromausfall-Dauerhaftigkeit.
3. Erst danach klären, wie atomare Slot-Updates und sichere Recovery auf dem konkreten Provider erreicht oder fail-closed abgelehnt werden.
4. Keine Produktions-Vault-Klassen und keine Laufzeit-Kryptobibliotheken vor Sicherheitsreview.


## 27. Crash-Recovery-Spike – Testmodell vorbereitet – 13.12.2026

- Neuer isolierter JVM-Test: `app/src/test/java/de/firetvstick2k2/nebulastream/vault/VaultCrashRecoverySpikeTest.kt`.
- Das Modell verwendet ausschließlich temporäre Testdateien mit der Endung `.nfault-test`; es greift weder auf echte Benutzerdateien noch auf SAF oder einen Vault zu.
- Simuliert werden Unterbrechungen nach Objektanhang, nach Manifestanhang, während eines teilweise geschriebenen inaktiven Commit-Slots sowie nach vollständigem Slot-Schreiben vor der Rückleseprüfung.
- Zusätzliche Fälle prüfen beschädigten neuesten Slot, beschädigtes neuestes Manifest und fail-closed-Verhalten, wenn kein gültiger Commit mehr vorhanden ist.
- Erwartetes Verhalten: Vor dem vollständigen Commit bleibt der vorherige gültige Stand wiederherstellbar. Nach vollständig geschriebenem Slot kann der neue Stand beim erneuten Öffnen bereits gültig sein, selbst wenn die UI den Abschluss nicht mehr bestätigen konnte; dieser Fall ist ein bewusst behandelter unklarer Commit-Ausgang.
- Wichtige Einschränkung: Der Spike verwendet SHA-256-Prüfsummen nur zur Erkennung von Testdatenkorruption. Das ist keine Authentifizierung, keine Verschlüsselung und keine Produktions-Kryptografie.
- Der Test verwendet lokale JVM-Dateioperationen. Er beweist weder SAF-Provider-Semantik noch atomare Writes oder physische Dauerhaftigkeit bei Stromausfall. Diese Eigenschaften bleiben offen und müssen später am konkreten Provider separat geprüft werden.
- Keine Änderung an Produktionscode, Manifest, Berechtigungen, Explorer, Player, Application ID oder Runtime-Kryptobibliotheken.

### Nächste Schritte
1. JVM-Testmodell und CI-Ergebnis sind dokumentiert.
2. Als Nächstes separaten Android-/SAF-Fehlertest auf Wegwerfdatei entwerfen.
3. Keine Produktionsimplementierung, bevor Format- und Storage-Sicherheitsreview abgeschlossen sind.


## 28. Crash-Recovery-Spike – JVM-Tests erfolgreich – 13.12.2026

### CI-Ergebnis
- Run #912 (ID 49060352784, Commit b9c284022cc0b1af9dfb924dc6635377ce4ba20a) scheiterte ausschließlich beim Kompilieren des neuen Testcodes: `decodeRecord()` liefert nullable `ByteArray?`, der Rückgabewert wurde zunächst nicht abgesichert.
- Korrektur in Commit dc385c90d149a1c13832e2c39cb19c95d51dc517: ungültig decodierte Manifeste werden beim Recovery übersprungen.
- Run #913 (ID 49060777110, Commit dc385c90d149a1c13832e2c39cb19c95d51dc517) vollständig SUCCESS. Der Workflow-Schritt „Run unit tests“ sowie API-26-/API-36-Kompatibilitätstests, Debug-Benchmark-APK, Release-Build und Publish-Schritte waren erfolgreich.

### Sieben geprüfte Testfälle
1. Unterbrechung nach Objektanhang: vorheriger Commit bleibt wiederherstellbar.
2. Unterbrechung nach Manifestanhang: vorheriger Commit bleibt wiederherstellbar.
3. Teilgeschriebener inaktiver Slot: anderer gültiger Slot bleibt wiederherstellbar.
4. Vollständig geschriebener Slot vor Read-back: neuer Commit wird beim Neustart erkannt (unklarer Commit-Ausgang).
5. Beschädigter neuester Slot: Recovery fällt auf den älteren gültigen Stand zurück.
6. Beschädigtes neuestes Manifest: Recovery fällt auf den älteren gültigen Stand zurück.
7. Kein gültiger Slot: Recovery verweigert das Öffnen als vermeintlich leeren/neuen Tresor (fail closed).

### Aussagekraft und offene Grenzen
- Alle sieben Fälle sind im JVM-Testmodell erfolgreich.
- Das Modell prüft die Reihenfolge der Schreiboperationen und die Recovery-Entscheidung mit lokalen temporären Dateien.
- SHA-256 dient hier ausschließlich als Test-Prüfsumme. Es ist keine Authentifizierung und kein Ersatz für AEAD.
- Es wurde kein echter Stromausfall, kein tatsächlicher Prozessabbruch mitten in einem Kernel-/Provider-Schreibvorgang und kein SAF-Provider-Fehler unter realen Bedingungen nachgewiesen.
- Das Modell beweist insbesondere nicht, dass ein SAF-Provider einen 64-Byte-Slot atomar oder dauerhaft schreibt. Der bisherige Gerätetest belegte nur, dass positioniertes Schreiben und `force(true)` beim ausgewählten Provider akzeptiert wurden.
- Der Test ist daher ein positiver Protokoll-Spike, keine Freigabe der Zwei-Slot-Architektur oder des produktiven Storage-Backends.

### Nächster Schritt: SAF-Fehler-Spike auf Wegwerfdatei
1. Einen ausschließlich im Debug-Build verfügbaren Testablauf für eine neu angelegte, eindeutig benannte `.nfault-test`-Datei vorbereiten.
2. Auf dieser Wegwerfdatei die Schreibphasen getrennt ausführen und nach jeder Phase schließen sowie frisch erneut öffnen.
3. Gezielte Abbrüche/Teilwrites an Objekt-, Manifest- und Slot-Positionen simulieren; die ursprüngliche Testdatei bleibt unangetastet.
4. Nach jedem Fehler prüfen, ob der vorherige gültige Commit lesbar bleibt oder Recovery sicher fail closed reagiert.
5. Providerfehler, nicht unterstützte Operationen und unklare Persistenz als Ablehnungsgrund behandeln. Kein Test an einem echten Vault und keine produktiven Vault-Klassen.


## 29. SAF-Crash-Recovery-Probe – Testprotokoll vor Implementierung – 13.12.2026

### Ziel und Sicherheitsgrenzen
- Der nächste Schritt ist ein ausschließlich im Debug-Build verfügbarer Android-/SAF-Test auf einer neu angelegten, eindeutig benannten Wegwerfdatei mit der Endung `.nfault-test`.
- Die Datei wird ausschließlich über den SAF-Dialog `ACTION_CREATE_DOCUMENT` neu angelegt. Der Test darf keine vorhandene Datei öffnen, auswählen, überschreiben oder löschen.
- Ein Testlauf arbeitet nur auf der URI dieser einen, gerade neu erstellten Wegwerfdatei. Keine Suche nach ähnlich benannten Dateien, keine Sammeloperationen und keine automatische Bereinigung anderer Dateien.
- Vor jedem Szenario muss die Datei kontrolliert in einen bekannten Ausgangszustand gebracht werden. Wenn der Provider dafür kein nachweislich unterstütztes Öffnen/Trunkieren/Schreiben bietet, wird der Lauf abgebrochen und der Provider nicht für den Recovery-Test freigegeben.
- Kein Zugriff auf echte Vault-Dateien, private Medien, Explorer-Daten oder Benutzerpasswörter. Keine Produktions-Vault-Klassen und keine Laufzeit-Kryptobibliotheken.

### Geplanter Ablauf
1. Neue Testdatei über SAF erstellen und den tatsächlichen Anzeigenamen protokollieren.
2. Schreib-/Lesezugriff, Seek/Positioned Write, Truncate-Verhalten, Schließen und erneutes Öffnen erneut prüfen. `force(true)` darf nicht als Beweis für Atomizität oder Stromausfall-Dauerhaftigkeit gewertet werden.
3. Einen kleinen bekannten Ausgangsstand mit zwei Commit-Slots und einem gültigen Manifest schreiben, schließen und über eine frisch geöffnete URI-Verbindung zurücklesen.
4. Je Szenario einen kontrollierten Abbruch simulieren: nach Objektanhang, nach Manifestanhang, während eines partiellen inaktiven Slot-Writes, nach vollständigem Slot-Write vor Read-back sowie mit beschädigtem Slot/Manifest.
5. Nach jedem simulierten Abbruch alle Deskriptoren schließen, die Datei frisch öffnen und prüfen, ob der vorherige gültige Stand wiederhergestellt wird, ein vollständig geschriebener neuer Stand erkannt wird oder Recovery sicher fail closed reagiert.
6. Ergebnisse pro Szenario mit erwarteter und tatsächlicher Recovery-Entscheidung ausgeben. Bei unerwartetem Ergebnis, Providerfehler oder nicht unterstützter Operation sofort abbrechen.
7. Ausschließlich die aktuell ausgewählte Wegwerfdatei kann nach explizitem Tastendruck gelöscht werden. Andere Dateien bleiben unangetastet.

### Aussagekraft
- Ein im Android-Prozess ausgelöster Fehler mit anschließendem Schließen der Deskriptoren ist eine kontrollierte Fehler-Injektion. Er ist kein echter Stromausfall und kein Beweis für einen abrupten Prozessabbruch mitten in einem Kernel-/Provider-Schreibvorgang.
- Der Test kann das beobachtete Verhalten des konkret ausgewählten SAF-Providers dokumentieren. Er kann keine allgemeine Garantie für alle Android-Dateianbieter oder Geräte liefern.
- Selbst ein vollständig grüner Probe-Lauf gibt die Zwei-Slot-Architektur nicht automatisch für Produktion frei. Format-, Kryptografie-, Integritäts-, Persistenz- und Wiederherstellungsreview bleiben erforderlich.

### Status
- [x] Protokoll und Sicherheitsgrenzen festgelegt.
- [ ] Debug-only Android-/SAF-Recovery-Probe implementieren.
- [ ] CI-Build und Tests prüfen.
- [ ] Probe auf dem Samsung SM-S908B mit neu angelegter Wegwerfdatei ausführen.
- [ ] Ergebnisse und Grenzen dokumentieren.
- [ ] Erst danach Storage-Entscheidung treffen; bei unzuverlässigem Provider fail closed.


## 30. Android-/SAF-Crash-Recovery-Probe implementiert – 13.12.2026

### Debug-Implementierung
- Neuer Helper: `app/src/debug/java/de/firetvstick2k2/nebulastream/vault/VaultSafRecoveryProbe.kt`.
- Die bestehende Debug-Speichertest-Activity bietet jetzt zusätzlich „Crash-Recovery-Dummy starten“ an.
- Der Recovery-Lauf fordert über `ACTION_CREATE_DOCUMENT` eine neu angelegte Datei `nebula-vault-recovery-test.nfault-test` an. Es wird ausschließlich die zurückgegebene URI verwendet.
- Keine Suche nach Dateinamen, kein Öffnen vorhandener Dateien, keine automatische Löschung. Die ausgewählte Wegwerfdatei bleibt für die Ergebnisprüfung erhalten und kann nur über den bestehenden expliziten Löschbutton entfernt werden.
- Vorprüfung verlangt, dass SAF-Modus `rwt` die Wegwerfdatei tatsächlich trunciert; anschließend wird erneutes Öffnen und Bytevergleich geprüft. Bei fehlender Unterstützung wird fail closed abgebrochen.
- Die Probe führt sieben Szenarien auf derselben Wegwerfdatei aus. Vor jedem Szenario wird nur diese URI neu initialisiert, Baseline Generation 1 geschrieben und nach Schließen/frischem Öffnen verifiziert.
- Szenarien: Objektanhang ohne Commit, Manifestanhang ohne Commit, partieller inaktiver Slot, vollständiger Slot vor Rückleseprüfung, beschädigter neuester Slot, beschädigtes neuestes Manifest und kein gültiger Slot.
- Recovery validiert Slot-Magic/Version, Slot-Prüfsumme, Manifestbereich, Manifest-SHA-256 und Generation. SHA-256 ist hier ausschließlich Test-Korruptionserkennung und keine Authentifizierung oder Produktions-Kryptografie.
- Debug-Activity und Debug-Manifest bleiben im Debug-Source-Set; keine Produktions-Vault-Klassen, keine Release-Berechtigungen, keine Runtime-Kryptobibliotheken und keine Änderungen an Explorer/Player.

### Aussagekraft / Grenzen
- Der Test erzeugt kontrollierte unvollständige Schreibzustände und schließt anschließend Deskriptoren, bevor die Datei frisch geöffnet und Recovery geprüft wird.
- Das ist keine echte Prozessbeendigung mitten in einer Provideroperation, kein echter Stromausfall und kein Beweis für physische Dauerhaftigkeit oder Atomizität.
- Das Modell ist ein technischer Spike auf dem konkreten ausgewählten SAF-Provider. Es gibt keine allgemeine Garantie für andere Anbieter oder Geräte.
- Ein grüner Lauf ist keine Produktionsfreigabe für die Commit-Slot-Architektur oder das Vault-Format.

### Status
- [x] SAF-Recovery-Probe im Debug-Build implementiert.
- [ ] CI-Build und Tests prüfen.
- [ ] Probe auf dem Samsung SM-S908B mit neu angelegter Wegwerfdatei ausführen.
- [ ] Ergebnis-Screenshot/Report auswerten und tatsächliche Providerbeobachtungen dokumentieren.
- [ ] Erst danach Storage-Entscheidung treffen; bei unzuverlässigem Provider fail closed.


## 31. SAF-Recovery-Probe – CI-Compilefehler und Korrektur – 13.12.2026

- Run #917 (ID 49125168675, Commit a0c3daf9aa4da354f2c86179439c530cfab218e0) ist fehlgeschlagen.
- Ursache laut Kotlin-Compiler: In `VaultStorageTestActivity.kt` fehlte der Import `java.nio.ByteBuffer`. Die Folgefehler bei `hasRemaining()` und numerischen Vergleichen waren Folge des nicht aufgelösten Typs.
- Der Job „Run unit tests“ schlug bereits beim Kompilieren der Debug-Varianten fehl. API-26-/API-36-Kompatibilitätstests, Debug-APK, Release-Build und Publish-Schritte wurden deshalb übersprungen.
- Korrektur: fehlenden `java.nio.ByteBuffer`-Import ergänzt. Keine Änderung an der Recovery-Logik, dem Debug-Manifest oder Produktionscode.
- Der Fehler wurde aus den vollständigen GitHub-Actions-Joblogs abgeleitet; kein Lauf auf dem Android-Gerät hat stattgefunden.

### Status
- [x] Compile-Ursache identifiziert.
- [x] Fehlenden Import korrigiert.
- [ ] Korrigierten Commit durch vollständigen GitHub-Actions-Run prüfen.
- [ ] Erst nach grünem CI Debug-APK auf dem Samsung SM-S908B installieren und Recovery-Probe mit neu angelegter Wegwerfdatei ausführen.


## 32. SAF-Recovery-Probe – reales Geräteergebnis und Bereinigung – 13.12.2026

### GitHub Actions
- Commit `a9e999a748b592fec4795a3dfb85de3fddafe407` auf `development`: fehlender Import `java.nio.ByteBuffer` in der Debug-Test-Activity korrigiert.
- Run #918 (ID `49125540778`) vollständig SUCCESS.
- Erfolgreiche Schritte: Unit-Tests, Android-API-26-Krypto-Kompatibilität, Android-API-36-Krypto-Kompatibilität, Phone-only-Benchmark-APK-Build und Artifact-Upload, signierter Release-Build, Edition-APKs, Metadaten und Release-Publish.
- Artifact: `nebula-vault-benchmark-918`.

### Reales S22-Ultra-Ergebnis
- Gerät: Samsung SM-S908B, Android 16 / API 36.
- Datei: neu angelegte SAF-Wegwerfdatei `nebula-vault-recovery-test.nfault-test`.
- SAF-Vorprüfung: rwt lesen/schreiben/trunkieren, `force(true)`, schließen und erneutes Öffnen erfolgreich.
- Alle sieben Szenarien bestanden:
  1. Objektanhang ohne Commit → Generation 1.
  2. Manifestanhang ohne Commit → Generation 1.
  3. Partieller inaktiver Slot → Generation 1.
  4. Vollständiger Slot vor Rückleseprüfung → Generation 2.
  5. Beschädigter neuester Slot → Generation 1.
  6. Beschädigtes neuestes Manifest → Generation 1.
  7. Kein gültiger Slot → Generation 0, fail closed.
- Der Benutzer löschte anschließend die ausgewählte Wegwerfdatei ausdrücklich über den UI-Löschbutton. Die UI bestätigte, dass andere Testdateien unverändert blieben.

### Aussagekraft
- Positiver Funktionsnachweis für die kontrollierten Szenarien auf genau diesem Gerät und dem ausgewählten SAF-Provider.
- Kein echter Stromausfall, kein abrupt erzwungener Prozessabbruch mitten in einer Provideroperation und kein Beweis für atomare oder physisch dauerhafte Commits.
- SHA-256 in der Probe ist ausschließlich Test-Korruptionserkennung; keine AEAD-Authentifizierung und keine Verschlüsselung.
- Keine Produktionsfreigabe des Containerformats oder Storage-Backends.

### Aktueller nächster Schritt
1. Kryptografie-Spikes und Key-Envelope-Tests gezielt reviewen: Argon2id-Eingabenormalisierung, Parametergrenzen, GCM-Nonce-Regeln, AAD-Binärkodierung und Fehlerverhalten.
2. Peak-RAM-/Speicherbudget für die auf dem S22 Ultra gemessenen Argon2id-Kandidaten festlegen; kein Kandidat ist bisher als Produktionsparameter freigegeben.
3. Danach den ersten isolierten, formatversionierten Container-Prototyp planen. Produktionsklassen und Runtime-Abhängigkeiten erst nach bestandenem Review und klarer Freigabe.


## 33. Kennwort-Encoding und Argon2id-Header-Policy – Testpaket – 13.12.2026

### Änderung
- `VaultKeyEnvelopeSpikeTest.kt` erweitert; keine Produktionsklassen und keine Runtime-Abhängigkeiten hinzugefügt.
- NFC-Regressionstest: zusammengesetztes `é` und `e + combining acute` ergeben dieselben UTF-8-Bytes.
- UTF-8-Encoder ist strikt konfiguriert (`REPORT`); ungepaarte Surrogate werden abgewiesen statt stillschweigend ersetzt.
- Header-Validator prüft Argon2 v0x13, Speicher 8–128 MiB, Iterationen 1–10, Parallelität 1–4, Salt 16–64 Byte und die algorithmische Mindestbedingung für Speicher/Parallelität.
- Gültige Minimal-/Maximalgrenzen sowie ungültige Werte sind als JVM-Tests ergänzt.
- Die Validierung selbst führt keine Argon2-Ableitung und keine speicherintensive Allokation aus.

### Wichtige Einschränkungen
- Die Grenzwerte sind vorläufige defensive Testgrenzen, keine Produktionsparameter.
- Java NFC-Normalisierung erzeugt intern einen unveränderlichen String; der Spike ist deshalb keine produktive Geheimnisverarbeitung und garantiert kein vollständiges Löschen von Kennwortkopien.
- Keine Änderung an Release-Runtime-Classpath, Package/Application ID, Explorer, Player, Manifest, Berechtigungen oder geschützten Lizenzbereichen.
- GitHub Actions muss für den neuen Commit noch vollständig geprüft werden; bis zur bestätigten Ausführung wird kein Testergebnis als grün bezeichnet.

### Nächste Schritte
1. Vollständigen CI-Lauf für das Paket prüfen.
2. Falls CI grün: als nächsten unabhängigen Testbaustein AAD-Binärkodierung und Feld-/Längenvalidierung mit festen Testvektoren untersuchen.
3. Danach GCM-Nonce-/Key-Usage-Design und S22-Ultra-Peak-RAM-Budget bewerten.
4. Erst nach Review und bewusster Freigabe mit einem formatversionierten Container-Prototyp fortfahren.


## 34. KDF-Header-Test – CI-Fehleranalyse und Testkorrektur – 13.12.2026

- Run #922 (ID 49167033640, Commit 732220c6d6f7a18b5b28b7384f1c4cf770979dda) schlug im Schritt „Run unit tests“ fehl; 35 Tests wurden ausgeführt, genau einer schlug fehl.
- Betroffener Test: `argon2idHeaderPolicyAcceptsOnlyBoundedParametersWithoutDeriving`, Assertion in `VaultKeyEnvelopeSpikeTest.kt` Zeile 260.
- Ursache: Der negative Testfall verwendete 8 MiB Speicher bei Parallelität 4. Das ist kein ungültiger Argon2-Wert: 8 MiB entsprechen 8192 KiB und liegen deutlich über der algorithmischen Mindestanforderung von 8 KiB je Lane (bei Parallelität 4 also 32 KiB). Die allgemeine Policy-Untergrenze von 8 MiB macht diese zusätzliche Mindestbedingung für alle erlaubten Parallelitätswerte 1–4 redundant.
- Korrektur: Der fälschlich als ungültig markierte Testfall wurde entfernt. Der Boundary-Test prüft zusätzlich die minimale Speichergrenze von 8 MiB mit allen erlaubten Parallelitätswerten 1–4.
- Die Validator-Bedingung bleibt als defensive Konsistenzprüfung bestehen. Keine Änderung an den vorläufigen Policy-Grenzwerten, Produktionscode oder Runtime-Abhängigkeiten.
- Die Grenzwerte bleiben reine Test-/Review-Kandidaten und sind keine Produktionsparameter.
- Der korrigierte Commit benötigt einen vollständigen GitHub-Actions-Lauf; Ergebnis bis dahin offen.

### Nächster Schritt
1. Vollständigen CI-Lauf für den Korrektur-Commit abwarten und alle Test-/Kompatibilitäts-/Build-Schritte prüfen.
2. Nur bei grünem Lauf mit AAD-Binärkodierung und Feld-/Längenvalidierung fortfahren.


## 35. AAD-Binärkodierung – isolierter JVM-Test-Spike – 14.12.2026

### Änderung
- Neue Testdatei: `app/src/test/java/de/firetvstick2k2/nebulastream/vault/VaultAadEncodingSpikeTest.kt`.
- Test-only Wire-Layout: Magic `NVAD`, Version u16 Big-Endian, Purpose u16, Feldanzahl u16, danach Feld-ID u16, Wertlänge u32 und Wertbytes.
- Zwei Zwecke: VMK-Keyset (Vault-ID, 16 Byte) und Object-Keyset (Vault-ID und Object-ID, jeweils 16 Byte).
- Strikte Feldregistrierung/Reihenfolge; fehlende, doppelte, unbekannte oder unsortierte Felder werden abgewiesen.
- Decoder prüft Magic, Version, Zweck, Feldanzahl, abgeschnittene Daten, Längenlimits, Feldlängen, nachgestellte Bytes und kanonische Re-Serialisierung.
- Feste Hex-Testvektoren für beide Zwecke sowie Roundtrip- und Negativtests ergänzt.

### Grenzen
- Ausschließlich JVM-Testcode; keine Produktionsklassen, keine Runtime-Abhängigkeiten und keine Änderung an Explorer, Player, Manifest, Berechtigungen, Application ID oder Lizenzbereichen.
- Magic, Feldregister, Zwecke, Limits und Layout sind vorläufige Spike-Vorschläge, keine Freigabe des Containerformats.
- Die bisherigen String-AAD-Kontexte im Key-Envelope-Spike werden noch nicht ersetzt. AAD-Felder für Header, Manifest, Commit-Slots und Dateiobjekte sowie Generation/Offset/Länge/Segmentbindung bleiben offen.
- Testvektoren belegen deterministische Serialisierung, nicht kryptografische Sicherheit oder Produktionsreife.

### Nächste Schritte
1. Vollständigen GitHub-Actions-Lauf prüfen; Unit-Tests, API-26-/API-36-Kompatibilität, Benchmark-APK und Release-Pipeline kontrollieren.
2. Falls CI grün: AAD-Feldregister und Bindungsumfang gegen die geplanten Container-Datensätze reviewen.
3. Danach GCM-Nonce-/Key-Usage-Design und Peak-RAM-Budget auf dem S22 Ultra bewerten.
4. Keine Produktions-AAD- oder Containerimplementierung ohne separates Format-/Sicherheitsreview und bewusste Freigabe.


## 33. Vereinfachter Container-Prototyp begonnen – 14.12.2026

### Richtungsentscheidung
- Der frühere umfangreiche Architekturentwurf wird für den ersten funktionsfähigen Meilenstein zurückgestellt. Er bleibt als Historie und technische Erkenntnis erhalten, ist aber keine Voraussetzung, um den ersten Container zum Laufen zu bringen.
- Ziel ist ein privater Dateischrank für normale persönliche Dateien auf dem eigenen Smartphone – keine überdimensionierte Hochsicherheitsarchitektur.
- Neue Vault-Klassen bleiben vollständig separat. Bestehende Private-Space-, Explorer-, Player- und sonstige Funktionen werden nicht umgebaut. Im Zweifel lieber klar abgegrenzten Code doppeln, statt bestehende Abläufe zu riskieren.

### Neue Dateien auf development
- `app/src/main/java/de/firetvstick2k2/nebulastream/vault/NebulaVaultContainer.kt`: isolierter Container-Prototyp mit ZIP-Nutzlast, AES-256-GCM-Verschlüsselung, PBKDF2-HMAC-SHA-256, zufälligem Salt und Nonce. Der komplette ZIP-Datenstrom inklusive Dateinamen liegt verschlüsselt vor.
- `app/src/test/java/de/firetvstick2k2/nebulastream/vault/NebulaVaultContainerTest.kt`: Tests für Erstellen/Wiederöffnen, Byte-identische Wiederherstellung, falsches Passwort, Manipulationserkennung und Schutz vor Überschreiben.
- Es werden keine unverschlüsselten ZIP-Zwischendateien angelegt. Vor der Extraktion wird die GCM-Authentizität in einem vollständigen ersten Durchlauf geprüft.

### Unverändert
- `PrivateSpaceActivity`, Explorer, Player, Manifest, Package/Application ID und bestehende Lizenzbereiche wurden nicht geändert.
- Noch keine UI, keine Verknüpfung in der Hauptnavigation und keine Änderungen an vorhandenen Funktionen.

### Nächste Schritte
1. CI-Ergebnis der neuen Kotlin-Klasse und Unit-Tests prüfen; bei Fehlern nur die neuen Vault-Dateien korrigieren.
2. API-26-/API-36-Kompatibilität sicherstellen.
3. Nach grünem CI einen einfachen Android-Gerätetest durchführen: Container erstellen, App schließen, mit Passwort wieder öffnen, Datei wiederherstellen und vergleichen.
4. Erst danach die kleine Vault-Oberfläche planen und die Texte ab dem ersten UI-Schritt in allen zehn App-Sprachen ergänzen.
5. Den Container-Prototyp vor Produktivfreigabe nochmals gezielt auf Fehlerfälle, Speicherverhalten und Formatstabilität prüfen.

### CI
- Die Code-Commits wurden auf `development` erstellt. Der abschließende Workflow-Status ist zum Zeitpunkt dieses Handoff-Eintrags noch offen und wird nach dem Run ergänzt.


- CI-Nachtrag 14.12.2026: Die durch die einzelnen Dateicommit-Schritte gestarteten Runs #926 und #927 wurden durch nachfolgende Pushes abgebrochen, bevor Gradle bzw. Unit-Tests liefen. Für eine belastbare Aussage ist ein neuer vollständiger Run auf dem konsolidierten Branch-Stand erforderlich.


## 34. Übergabe für neuen Chat – Container-Prototyp und CI abgeschlossen – 14.12.2026

### Verbindlicher Stand
- Repository: `music4ever2026-collab/Nebula2026`
- Arbeitsbranch: `development`
- Branch-HEAD zum Zeitpunkt dieser Übergabe: `c4285d9b871125ce37f77ab04fcf08e3c3dd5f65`
- Bestehende NEBULA-Funktionen wurden für den Vault-Prototyp nicht umgebaut.
- Der erste Vault-Container-Baustein und die dazugehörigen JVM-Tests sind angelegt.
- Der frühere komplexe Architekturentwurf bleibt als Historie erhalten; für den ersten Meilenstein gilt der vereinfachte Prototyp-Ansatz aus Abschnitt 33.

### Neue Vault-Dateien
1. `app/src/main/java/de/firetvstick2k2/nebulastream/vault/NebulaVaultContainer.kt`
   - Erstellt einen einzelnen `.nfault`-Container aus ausgewählten Dateien.
   - Verschlüsselt den vollständigen ZIP-Datenstrom einschließlich Dateinamen mit AES-256-GCM.
   - Schlüsselableitung über PBKDF2-HMAC-SHA-256 (310.000 Iterationen), zufälligen 16-Byte-Salt und 12-Byte-Nonce.
   - Authentifiziert den Header als AAD.
   - Prüft den kompletten GCM-Datenstrom vor Beginn der Extraktion.
   - Lehnt falsche Passwörter, manipulierte Daten, unsichere Pfade und Überschreibversuche ab.
   - Legt keine unverschlüsselte ZIP-Zwischendatei an.
2. `app/src/test/java/de/firetvstick2k2/nebulastream/vault/NebulaVaultContainerTest.kt`
   - Round-trip und Bytevergleich.
   - Falsches Passwort.
   - Manipulierte Nutzdaten.
   - Kein Überschreiben vorhandener Container oder Zieldateien.

### CI – jetzt tatsächlich erfolgreich
- Run #929, ID `49187424502`.
- Commit: `c4285d9b871125ce37f77ab04fcf08e3c3dd5f65`.
- Ergebnis: **SUCCESS**.
- Job „Build and test“ vollständig erfolgreich; keine fehlgeschlagenen Schritte.
- Link: https://github.com/music4ever2026-collab/Nebula2026/actions/runs/49187424502
- Die vorherigen Zwischenläufe #926, #927 und #928 wurden abgebrochen, bevor die vollständigen Tests abgeschlossen waren. Maßgeblich ist Run #929.

### Unverändert / ausdrücklich geschützt
- PrivateSpaceActivity / Private Space
- Explorer
- Player
- bestehende Browser-Funktionen
- Lizenzsysteme und vorhandene Aktivierungslogik
- Manifest und Application ID

### Nächster Arbeitsschritt
1. Neue Vault-Klasse und Tests gezielt reviewen, insbesondere Fehlerpfade und Verhalten bei unvollständigen Dateien.
2. Danach einen echten Gerätetest auf dem Samsung SM-S908B / Android 16 mit ausschließlich entbehrlichen Testdateien durchführen:
   - Container erstellen.
   - Container schließen.
   - App schließen und neu starten.
   - Container mit Passwort öffnen.
   - Datei wiederherstellen und Bytevergleich durchführen.
3. Erst nach erfolgreichem Gerätetest eine kleine, getrennte Vault-Oberfläche beginnen.
4. Neue UI-Texte ab dem ersten Schritt in allen zehn vorhandenen App-Sprachen pflegen.

### Grenzen des aktuellen Stands
- Es existiert noch keine Vault-Bedienoberfläche und keine Navigationseinbindung.
- Der aktuelle Prototyp ist noch kein endgültig freigegebenes, langfristig stabiles Containerformat und kein unabhängiges Sicherheitsaudit.
- Ordnerstruktur, komfortables Hinzufügen/Entfernen im geöffneten Container und große Container-Optimierungen sind spätere Schritte.
- Der erfolgreiche CI-Run bestätigt den Workflow auf GitHub, ersetzt aber nicht den realen Gerätetest.

### Arbeitsregel für den neuen Chat
Zuerst den aktuellen Branch-HEAD und betroffene Datei-SHAs erneut abrufen. Ausschließlich auf `development` arbeiten. Bestehende Funktionen nicht umbauen. Keine weiteren Änderungen behaupten, bevor sie tatsächlich committed und geprüft wurden.


## 36. Container-Prototyp auf development wiederhergestellt – 14.12.2026

### Historienklärung
- Die Container-Klasse und ihre Tests waren in den Commits `647e943` und `dd55d68` tatsächlich vorhanden.
- Commit `d69f42f` entfernte beide Dateien wieder. Der spätere erfolgreiche Run #929 bezog sich deshalb nur auf den danach aktuellen Dokumentationsstand und hat den Container-Code nicht kompiliert oder getestet.
- Die Dateien wurden jetzt als ein gemeinsamer, isolierter Commit auf `development` wiederhergestellt und an den dokumentierten einfachen Prototyp-v1-Umfang angepasst.

### Wiederhergestellte Dateien
- `app/src/main/java/de/firetvstick2k2/nebulastream/vault/NebulaVaultContainer.kt`
- `app/src/test/java/de/firetvstick2k2/nebulastream/vault/NebulaVaultContainerTest.kt`

### Inhalt und zusätzliche Schutzprüfungen
- ZIP-Datenstrom inklusive Dateinamen mit AES-256-GCM verschlüsselt.
- PBKDF2-HMAC-SHA-256 mit 310.000 Iterationen, zufälligem 16-Byte-Salt und 12-Byte-Nonce; Header als AAD.
- Dateien werden gestreamt; es entsteht keine unverschlüsselte ZIP-Zwischendatei.
- Container-Erstellung nutzt exklusives Anlegen statt eines vorherigen Existenzchecks mit anschließendem Überschreiben.
- Vor der Extraktion werden GCM-Authentizität und ZIP-Einträge geprüft; unsichere Pfade, doppelte Namen und bestehende Zieldateien werden abgelehnt.
- Bei einem Extraktionsfehler werden die in diesem Lauf neu angelegten Ausgabedateien wieder entfernt.
- Sechs JVM-Tests decken Roundtrip/Bytevergleich, falsches Passwort, Manipulation, Überschreiben, doppelte Dateinamen und ungültige KDF-Headerwerte ab.

### Grenzen / nächster Schritt
- Noch kein UI, keine Navigationseinbindung und keine SAF-/DocumentProvider-Integration. Die Klasse arbeitet in diesem Schritt mit lokalen `File`-Objekten.
- Noch keine unabhängige Sicherheitsprüfung und keine Freigabe als endgültiges Containerformat.
- Der vollständige GitHub-Actions-Lauf auf dem neuen Commit muss abgewartet werden; bis dahin ist der Code nicht als grün bestätigt.
- Nach erfolgreichem CI folgt der reale Geräte-Rundlauf mit entbehrlichen Testdateien auf dem Samsung SM-S908B: erstellen, App schließen/neustarten, öffnen, wiederherstellen und Bytevergleich.


## 37. Gewünschter Einstieg in den Private-Bereich festgelegt – 14.12.2026

### Position in der Oberfläche
- Der Zugang zum Private-Bereich wird in der Explorer-Kopfzeile oben rechts in der freien Ecke platziert (siehe vom Benutzer bereitgestellten Screenshot; rot markierter Bereich).
- Der Einstieg ist bewusst unauffällig und wird durch genau sechs gezielte Tipps auf diese freie Ecke ausgelöst.
- Es wird kein zusätzlicher dauerhaft sichtbarer Navigationspunkt in der unteren Hauptnavigation ergänzt.

### Zugangsschutz
- Nach sechs Tipps erscheint die Zugangssperre mit PIN- oder Passwortabfrage.
- Die Länge ist benutzerdefiniert und wird nicht auf eine feste Mindest- oder Höchstlänge wie 4 oder 6 Zeichen festgelegt. Der Benutzer möchte ausdrücklich auch sehr kurze oder lange Eingaben (Beispiele: 1, 2, 4 oder 100 Zeichen).
- Zusätzlich soll nach Einrichtung die biometrische Anmeldung per Fingerabdruck angeboten werden.
- Die konkrete technische Verfügbarkeit der Biometrie richtet sich nach Android BiometricPrompt und der Geräte-/Benutzereinrichtung; PIN/Passwort bleibt der alternative Zugang.

### Private-Bereich und Container
- Nach erfolgreicher Bereichs-Authentifizierung wird der Private-Bereich geöffnet.
- Jeder .nfault-Container erhält beim Öffnen zusätzlich eine eigene, separate Passwortabfrage. Die Bereichs-Anmeldung ersetzt oder überspringt das Container-Passwort ausdrücklich nicht.
- Damit bestehen zwei getrennte Ebenen: Zugang zum Private-Bereich und Entschlüsselung des jeweiligen Containers.

### Umsetzungsgrenzen und nächste Schritte
- Die sechs Tipp-Ereignisse sind nur der unauffällige Einstieg, nicht selbst die Sicherheitsmaßnahme. Der Schutz muss durch die PIN-/Passwortprüfung bzw. Biometrie erfolgen.
- Keine zusätzliche Warnmeldung für kurze Passwörter anzeigen; der Private-Bereich ist ausschließlich für den Benutzer selbst vorgesehen. Die frei wählbare Passwortlänge bleibt ohne künstliche feste Längenbegrenzung.
- Noch nicht implementiert: Explorer-Hitbox/Sechs-Tipp-Erkennung, PIN-/Passwort-Einrichtung und -Prüfung, BiometricPrompt-Anbindung, Private-Bereich-UI sowie Container-Auswahl/Öffnen mit separater Passwortabfrage.
- Bei der Umsetzung Explorer und bestehende Funktionen möglichst unangetastet lassen; die Einstiegserkennung und Private-Bereich-Funktionen eng isolieren.
- Alle neuen sichtbaren Texte ab dem ersten UI-Schritt in allen zehn App-Sprachen ergänzen.
- Vor der Implementierung erneut Branch-HEAD und betroffene Datei-SHAs auf development prüfen. main bleibt unangetastet.


## 38. Container-Übersicht und Speicherort festgelegt – 14.12.2026

### Inhalt des Private-Bereichs
- Die Startansicht des Private-Bereichs ist ausschließlich eine Übersicht der eigenen `.nfault`-Container.
- Es werden keine normalen Dateien oder allgemeinen Ordner angezeigt.
- Jeder vorhandene Container wird als eigener Eintrag untereinander angezeigt: ein Container = ein Eintrag, zehn Container = zehn Einträge.
- Alle Container müssen im Android-Ordner `Download` liegen. Es darf keinen stillen Ausweich-Speicherort geben.
- Die Umsetzung muss den Android-konformen Zugriff auf den Download-Ordner berücksichtigen (z. B. passende SAF-/DocumentProvider-Freigabe, soweit erforderlich) und Fehler beim Zugriff klar behandeln.

### Leerer Zustand und Erstellung
- Wenn noch kein Container vorhanden ist, zeigt die Übersicht ein Plus-Symbol (+) zum Erstellen des ersten Containers.
- Beim Erstellen soll der Benutzer die gewünschte Containergröße festlegen können.
- Die genaue Bedeutung der Größenwahl (fest reservierte Kapazität oder maximale Nutzgröße ohne Vorabreservierung) ist noch zu klären, bevor das Containerformat und die Speicherlogik dafür angepasst werden.

### Status
- Dies ist eine verbindliche UI-/Produktanforderung, noch nicht implementiert.
- Die vorhandene Container-Prototypklasse arbeitet derzeit mit lokalen `File`-Objekten und bildet die Download-Ordner-/SAF-Verwaltung sowie eine konfigurierbare Containergröße noch nicht ab.
- Bestehende Explorer-Funktionen bleiben möglichst unangetastet; Private-Bereich und Containerübersicht werden isoliert ergänzt.
- Die Vault-Oberfläche ist ausschließlich deutschsprachig. Die bestehende NEBULA-Mehrsprachigkeit bleibt davon unberührt.


## 39. Inhalt und Bedienung eines geöffneten Containers festgelegt – 14.12.2026

### Startansicht im geöffneten Tresor
- Nach erfolgreicher Eingabe des separaten Container-Passworts erscheint eine einfache, kachelartige Übersicht, optisch angelehnt an den vom Benutzer gezeigten Tresor-Screenshot.
- Die Übersicht enthält genau diese drei Bereiche: **Bilder**, **Videos** und **Dateien**.
- Unter „Dateien“ können beliebige Dateitypen abgelegt werden, die nicht in die beiden Medienbereiche einsortiert werden sollen.
- Keine zusätzlichen Funktionen oder Kategorien aus der Referenz-App übernehmen, die der Benutzer nicht ausdrücklich angefordert hat.

### Dateien in den Container übernehmen
- In der Übersicht gibt es ein Plus-Symbol (+) zum Hinzufügen.
- Der Benutzer kann mehrere Dateien auf einmal auswählen, zum Beispiel drei Bilder.
- Anschließend fragt die App nach dem Zielbereich (Bilder, Videos oder Dateien).
- Die ausgewählten Dateien werden in den gewählten Bereich des geöffneten Containers übernommen.
- Der gleiche Ablauf gilt für andere Dateitypen und Mehrfachauswahl.

### Integrierte Medienwiedergabe
- Bilder werden direkt im integrierten Bildbetrachter angezeigt.
- Videos werden ausschließlich standardmäßig und ohne Ton abgespielt.
- Ton bleibt gesperrt, bis der Benutzer ausdrücklich Ton anfordert und mehrere aufeinanderfolgende Sicherheits-/Bestätigungsabfragen (vom Benutzer gewünschte Größenordnung: zwei bis drei) bestätigt hat.
- Ohne vollständige ausdrückliche Bestätigung bleibt die Wiedergabe stumm. Kein automatisches Einschalten des Tons und keine Übernahme einer früheren Tonfreigabe als dauerhafte Standardeinstellung.

### Bewusste Begrenzung
- Der geöffnete Container ist eine einfache Inhaltsübersicht mit den drei Bereichen und den beschriebenen Funktionen zum Hinzufügen und Betrachten/Abspielen.
- Keine allgemeine Dateimanager-Oberfläche und keine ungefragten Zusatzfunktionen.
- Diese Anforderungen beschreiben das gewünschte Verhalten; sie sind noch nicht implementiert.
- Neue sichtbare Texte für alle drei Bereiche, Auswahl-/Importdialoge, Bildbetrachter, Videoplayer und Tonbestätigungen werden ausschließlich auf Deutsch umgesetzt.


## 40. Sicherheitsmodus beim Verlassen/Minimieren – 14.12.2026

### Verbindliches Verhalten
- Sobald NEBULA in den Hintergrund geht bzw. vom Benutzer minimiert wird, muss der geöffnete Private-Bereich sofort vollständig geschlossen werden.
- Alle geöffneten Ansichten und Inhalte des Tresors werden beendet: Bildbetrachter, Videoplayer, Dateiansicht und sonstige Unteransichten.
- Die laufende Wiedergabe wird gestoppt; geöffnete Medien und temporäre Klartext-/Vorschaudaten werden soweit technisch möglich freigegeben bzw. bereinigt.
- Der aktive Container wird geschlossen und die Sitzungsschlüssel/entschlüsselten Schlüsselmaterialien werden aus den verwalteten Speicherbereichen entfernt bzw. überschrieben, soweit die Plattform und Laufzeit dies zuverlässig erlauben.
- Bei der Rückkehr landet der Benutzer auf der normalen NEBULA-Oberfläche, nicht in der vorherigen Private-Ansicht. Es darf kein automatisches Wiederherstellen der zuletzt geöffneten Bilder, Videos, Dateien oder Containeransicht geben.
- Für den erneuten Zugang ist der normale versteckte Einstieg mit sechs Tipps und die Bereichs-Authentifizierung erneut erforderlich. Ein Container benötigt danach weiterhin sein eigenes Passwort.

### Zusätzliche Schutzmaßnahmen
- Keine sensiblen Inhalte in der Android-Recent-Apps-Vorschau anzeigen; passende Fenster-/Task-Schutzmaßnahmen (z. B. `FLAG_SECURE` und sichere Vorschau) für Private-Bereich und Medienansichten prüfen und einsetzen.
- Back-Stack und gespeicherter Activity-/Fragment-Zustand dürfen keine Private-Ansicht beim Zurückkehren rekonstruieren.
- Lifecycle-Ereignisse robust behandeln, insbesondere `onStop`/Hintergrundwechsel, Bildschirm sperren und Prozess-Neuerstellung. Bei unklarer Situation fail closed: Private-Sitzung schließen.
- Es ist kein bloßes Verbergen der Oberfläche: Wiedergabe, Containerzugriff und Sitzung müssen beendet werden.

### Technische Präzisierung
- Betriebssysteme können Lifecycle-Callbacks verzögern oder Prozesse abrupt beenden. Deshalb zusätzlich sicherstellen, dass ein neu gestarteter Prozess niemals alte Private-Ansichten oder entschlüsselte Sitzungszustände wiederherstellt.
- Vollständiges sicheres Löschen sämtlicher Kopien aus JVM-/Android-Speicher kann nicht garantiert werden; sensible Daten möglichst kurzlebig halten und keine unnötigen Klartextkopien oder persistenten Vorschaudateien erzeugen.
- Anforderung ist verbindlich, aber noch nicht implementiert oder getestet.


## 41. Editionsbeschränkung bestätigt – 14.12.2026

- Der NEBULA Vault / Private-Bereich ist ausschließlich für die **Personal-Edition** vorgesehen.
- Die Funktion wird in der Personal-Edition zu einem späteren Ausbauschritt integriert; sie gehört nicht in die Share-Edition.
- Bis zur ausdrücklichen Umsetzung bleibt sie reine Planung. Keine Vault-Einstiegspunkte, UI oder Funktionalität in der Share-Edition ergänzen.
- Die Vault-Oberfläche bleibt ausschließlich deutsch. Die zehn Sprachen der übrigen NEBULA-App bleiben unverändert und werden nicht für den privaten Vault erweitert.
- Bestehende `PrivateSpaceActivity` (privater Browser) und andere bestehende Bereiche bleiben unangetastet.


## 42. Dateimanager und echtes Verschieben in beide Richtungen festgelegt – 14.12.2026

### Dateimanager beim Hinzufügen
- Im geöffneten und entsperrten Container öffnet das Plus-Symbol (+) einen integrierten NEBULA-Dateimanager.
- Der Dateimanager soll dieselben Speicherzugriffsrechte und erreichbaren Speicherorte wie der bestehende NEBULA-Explorer nutzen, einschließlich des internen gemeinsamen Speichers unter `/storage/emulated/0` und erreichbarer Unterordner. Es gelten die tatsächlich vorhandenen Android-Berechtigungen bzw. SAF-Freigaben; keine Berechtigungsumgehung.
- Gegenüber dem normalen Explorer bietet diese Ansicht zusätzlich Bildvorschauen/Thumbnails. Liegen beispielsweise acht Bilder in einem Ordner, sollen diese dort als Vorschau sichtbar sein.
- Mehrfachauswahl ist erforderlich: einzelne Dateien, „Alle markieren“ und Auswahl aufheben. Gemischte Dateitypen dürfen gemeinsam ausgewählt werden.
- Nach der Auswahl wird der Zielbereich im Container gewählt: **Bilder**, **Videos** oder **Dateien**.

### Verschieben vom Gerät in den Container
- Die Aktion ist ausdrücklich **Verschieben**, nicht Kopieren.
- Die ausgewählten Dateien werden zuerst vollständig und überprüfbar in den verschlüsselten Container übernommen.
- Erst nach erfolgreichem Abschluss und Integritätsprüfung werden die ursprünglichen Quelldateien am Gerät entfernt.
- Schlägt das Übernehmen, Schreiben oder Prüfen fehl, bleiben die Quelldateien unverändert erhalten. Keine Teil-Löschung und kein stiller Datenverlust.

### Verschieben aus dem Container zurück auf das Gerät
- Im Container können einzelne oder mehrere Einträge ausgewählt und über eine Verschieben-Aktion exportiert werden.
- Der Benutzer wählt den Zielordner auf dem Gerät frei über eine geeignete Android-Ordner-/SAF-Auswahl.
- Die entschlüsselten Zieldateien werden vollständig geschrieben und überprüft. Erst danach werden die entsprechenden Einträge aus dem Container entfernt.
- Bei Fehlern bleiben die Einträge im Container erhalten. Namenskonflikte müssen vor dem Überschreiben ausdrücklich behandelt werden; niemals still überschreiben.

### Abgrenzung
- Die Anforderungen ergänzen Abschnitt 39. Wo dort allgemein vom „Übernehmen“ ausgewählter Dateien die Rede ist, gilt ab jetzt verbindlich die hier präzisierte Verschiebe-Semantik.
- Der Dateimanager ist eine Auswahl-/Verschiebeansicht für den Vault; die bestehende Explorer-Funktionalität wird nicht umgebaut.
- Bildvorschauen dürfen keine unverschlüsselten, dauerhaft gespeicherten Vorschaudateien außerhalb des Containers hinterlassen. Temporäre Daten sind so kurzlebig wie möglich zu halten und beim Schließen der Private-Sitzung zu bereinigen.
- Diese Funktionen sind geplant und noch nicht implementiert.

## 43. Gradle-Cache-Konfiguration und CI-Status – 14.12.2026

- Workflow-Datei: `.github/workflows/android.yml`.
- Commit `8530ca23a1d497b7164f82888aebf8aaade6306e` ergänzt bei `gradle/actions/setup-gradle@v4` explizit `cache-read-only: false` sowie die zu persistierenden Gradle-Home-Bereiche `caches`, `notifications` und `wrapper/dists`.
- Run #938 (ID `49192222903`) auf diesem Commit: **SUCCESS**. Unit-Tests, Android-API-26- und API-36-Kompatibilität sowie die übrigen Workflow-Schritte liefen erfolgreich.
- Damit ist die Workflow-Konfiguration grün. Ob der Cache beim nächsten Lauf tatsächlich wiederhergestellt wird, ist noch offen und wird anhand des nächsten Runs geprüft.
- Kein zusätzlicher Run manuell gestartet.


## 44. Review des vereinfachten Container-Prototyps – 14.12.2026

### Geprüfte Dateien
- `NebulaVaultContainer.kt` – Blob SHA `d351d47c71b8b5e0062a1fcd90486451fc9ae160`.
- `NebulaVaultContainerTest.kt` – Blob SHA `1c7c262ba32117331a2be6a778de286f941dbafb`.
- Die separaten AAD- und Key-Envelope-Spikes wurden als Test-/Forschungsmaterial betrachtet, nicht als Produktionsformat.

### Positiv
- Container wird exklusiv angelegt; vorhandene Container werden nicht überschrieben.
- Dateinamen und ZIP-Nutzdaten liegen gemeinsam innerhalb des AES-256-GCM-verschlüsselten Datenstroms.
- Header wird als AAD authentifiziert; KDF-Parameter werden vor der Ableitung begrenzt.
- Vor dem Extrahieren erfolgt ein vollständiger Authentifizierungsdurchlauf.
- Flache Dateinamen werden geprüft; Pfad-Traversal und doppelte Namen werden abgewiesen.
- Vorhandene Zieldateien werden nicht überschrieben; bei Fehlern werden neu angelegte Ausgabedateien bestmöglich zurückgerollt.
- Der Prototyp erzeugt kein unverschlüsseltes ZIP-Zwischenarchiv.

### Offene Punkte vor einer Freigabe
1. **Zwei-Pass-TOCTOU:** Zwischen Authentifizierungs-/Validierungslauf und eigentlichem Extraktionslauf wird der Container erneut über den Pfad geöffnet. Eine gleichzeitige Änderung/Ersetzung der Datei zwischen den Läufen ist nicht ausgeschlossen. Für eine robuste Umsetzung sollte die zweite Phase in einen app-privaten Staging-Bereich schreiben und erst nach vollständiger erneuter Authentifizierung die fertigen Dateien in das gewählte Ziel übernehmen. Fehler müssen Staging-Inhalte entfernen.
2. **Rollback und atomare Zielübernahme:** Die aktuelle Implementierung schreibt direkt in den Zielordner und löscht neu angelegte Dateien bei Fehlern. Das ist für den lokalen Spike brauchbar, aber kein atomarer Mehrdatei-Commit. Für die spätere SAF-/DocumentProvider-Variante ist ein explizites Staging-/Commit-Verfahren oder ein klarer fail-closed-Abbruch erforderlich.
3. **Ressourcenlimits:** Es gibt ein Limit für die Anzahl der ZIP-Einträge, aber noch keine belastbare Policy für Gesamtgröße, Einzeldateigröße, expandierte Datenmenge oder Laufzeit. Grenzen müssen zur später vom Benutzer festgelegten Containergröße passen; keine willkürlichen kleinen Limits einführen.
4. **Dateiquelle während Erstellung:** Quelldateien können theoretisch während des Lesens verändert werden. Für spätere Verschiebeoperationen muss vor dem Löschen der Quelle sichergestellt werden, dass genau der vollständige gelesene Inhalt im Container authentifiziert gespeichert wurde.
5. **Format-/KDF-Status:** PBKDF2-HMAC-SHA-256 mit 310.000 Iterationen ist nur die aktuelle Prototyp-Konfiguration. Die Argon2id- und Key-Envelope-Spikes sind noch nicht in dieses Containerformat integriert. Keine Produktionsfreigabe und keine dauerhafte Formatkompatibilitätszusage.
6. **Fehler- und Gerätegrenzen:** JVM-Tests bestätigen die derzeitigen lokalen File-Rundläufe, nicht SAF-/DocumentProvider-Verhalten, Prozessabbruch, Stromausfall-Dauerhaftigkeit oder sichere Speicherbereinigung in Android/JVM.

### Testabdeckung aktuell
- Sechs Container-JVM-Tests: Roundtrip/Bytevergleich, falsches Passwort, Überschreiben verhindern, manipulierte Nutzdaten, doppelte Quelldateinamen und ungültige KDF-Iterationswerte.
- Die Tests decken noch keine großen Dateien, leere Dateien/Container-Randfälle, parallele Containeränderung, Teilfehler beim Schreiben, Rollback nach mehreren Dateien oder Ressourcenerschöpfung ab.

### Nächste Schritte
1. Zuerst gezielte Regressionstests für Fehler-/Rollback-Verhalten und Containeränderung zwischen den beiden Lesephasen entwerfen.
2. Danach die Extraktion so umbauen, dass Klartext zunächst ausschließlich in einem app-privaten Staging-Bereich entsteht und erst nach erfolgreichem Abschluss in den Zielordner übernommen wird.
3. Für spätere echte Verschiebeoperationen eine transaktionale Reihenfolge festlegen: Ziel vollständig schreiben und prüfen → Quelle erst danach entfernen; bei jedem unklaren Ergebnis Quelle erhalten.
4. Anschließend Größen-/Ressourcenpolicy passend zur noch offenen Containergrößen-Entscheidung festlegen.
5. Erst danach Android-/SAF-Storage-Integration und Gerätetest planen.

### Arbeitsentscheidung
- In diesem Schritt wurden keine Produktionsklassen geändert.
- Keine Änderung an Explorer, Player, PrivateSpaceActivity, Manifest, Package/Application ID, Lizenzsystemen oder Runtime-Kryptobibliotheken.
- Der aktuelle Prototyp bleibt Forschungs-/Teststand und ist nicht als produktionsreif freigegeben.


## 45. Erste Vault-Oberflächenvorschau – 14.12.2026

- Neue, ausschließlich im Debug-Source-Set enthaltene Vorschau-Activity: VaultOverviewPreviewActivity.kt.
- Aufruf über einen zusätzlichen Button im bestehenden Debug-Speichertest. Die vorhandene SAF-Testfunktion bleibt unverändert.
- Gestaltung: dunkle NEBULA-Oberfläche mit blauem Akzent, Kopfbereich NEBULA VAULT, Kennzeichnung „Privater Bereich“, Tresorübersicht und leerem Zustand mit Plus-/Erstellen-Aktion.
- Die Vorschau zeigt bewusst null echte Container und behauptet keine vorhandene Speicheranbindung.
- Die Erstellen-Aktion erklärt sichtbar, dass dies noch eine reine UI-Vorschau ist. Es wird keine Datei angelegt, kein Speicherzugriff ausgeführt und keine Verschlüsselung gestartet.
- Die Activity ist nicht im Main-Manifest registriert und nicht Teil des Release-Source-Sets. Es gibt keinen Vault-Einstieg in Explorer, MainActivity oder Share-Edition.
- Keine Änderung an Explorer, Player, PrivateSpaceActivity, Lizenz-/Aktivierungssystem, Package/Application ID oder bestehender Container-Kryptografie.
- Vault-Texte bleiben ausschließlich deutsch.
- Nächster Schritt nach Sichtprüfung: Containerzeilen für echte .nfault-Dateien und anschließend den Erstellungsdialog/SAF-Download-Zugriff isoliert anbinden. Vorher kein echter Tresor-Create-Flow.



## 46. In-App Vault-Zugang – erster Integrationsschritt – 14.12.2026

- Sechs-Tipp-Einstieg in der Explorer-Kopfzeile für Personal-Edition ergänzt; separate unauffällige Trefferfläche rechts neben den Explorer-Kopfaktionen.
- Share-Edition zeigt die Trefferfläche nicht; zusätzlicher Laufzeitschutz über `BuildConfig.PERSONAL_EDITION`.
- Neue `VaultAccessActivity` liegt ausschließlich unter `app/src/personal/java`; Registrierung ausschließlich im Personal-Manifest.
- Beim ersten Aufruf wird ein frei langes Bereichspasswort eingerichtet; weitere Aufrufe prüfen es mit PBKDF2-HMAC-SHA-256 (310.000 Iterationen), zufälligem Salt und konstantzeitlichem Hashvergleich.
- Authentifizierte Ansicht verwendet die zuvor geprüfte NEBULA-VAULT-Übersicht. Die Erstellen-Aktion ist noch nicht mit Download-Speicher oder Containererstellung verbunden.
- `FLAG_SECURE` schützt die private Activity vor Screenshots/Recent-Apps-Vorschau. Beim Verlassen des Vordergrunds wird die Activity geschlossen.
- Diagnosemodul `VAULT` protokolliert Einstieg und Authentifizierungsereignisse ohne Zugangsdaten.
- Noch offen: BiometricPrompt, SAF-/Download-Anbindung, echte Containerliste und Erstellungsdialog. Nicht auf Gerät getestet; keine Produktionsfreigabe.

## 47. Rückmeldung aus Gerätetest – Korrektur Einstieg & Screenshot – 14.12.2026

- Sechs-Tipp-Hitbox aus der Explorer-Unterkopfzeile neben iAdb entfernt.
- Einstieg liegt nun in der globalen NEBULA-Kopfzeile oben rechts und wird nur angezeigt/aktiviert, wenn Personal-Edition und Explorer ausgewählt sind.
- Sechs Taps innerhalb von 2,2 Sekunden öffnen die Vault-Authentifizierung.
- `FLAG_SECURE` aus der Vault-Activity entfernt: Screenshots sind im Vault wieder möglich, damit Fehlerbilder zur Diagnose geteilt werden können. Beim Verlassen des Vordergrunds wird die Activity weiterhin geschlossen.
- Änderungen auf `development`; Gerätetest und CI stehen noch aus.


## 48. Debug-Test-App aus dem Auslieferungsweg entfernt – 14.12.2026

- Die separate Debug-Launcher-App (Vault-Speichertest/Oberflächenvorschau) und ihre Debug-Activities wurden aus `app/src/debug` entfernt. Sie wird nicht mehr als zusätzliche installierbare App gebaut oder veröffentlicht.
- Den Debug-Application-ID-Suffix `.vaultbench` entfernt. Die Debug-Varianten verwenden wieder dieselbe Application-ID wie NEBULA; sie sind keine separate Produkt-App.
- Den Workflow-Schritt zum Bauen und Hochladen des zusätzlichen Personal-Debug-Benchmark-APK entfernt.
- Der normale Workflow baut weiterhin die beiden signierten Release-Varianten `NEBULA-Share.apk` und `NEBULA-Personal.apk` und veröffentlicht genau diese APK-Dateien einzeln. Es wird kein ZIP-Paket erstellt.
- Debug-Unit-Tests und die beiden Android-Kompatibilitätstests bleiben Bestandteil des Workflows.
- Der Vault-Einstieg liegt in der globalen NEBULA-Kopfzeile oben rechts, nur wenn Personal-Edition und Explorer ausgewählt sind. Sechs Taps innerhalb von 2,2 Sekunden.
- Screenshots im Vault sind wieder möglich; `FLAG_SECURE` ist entfernt, damit Fehlerbilder zur Diagnose geteilt werden können.
- Containererstellung ist weiterhin noch nicht angebunden. Nächster Funktionsschritt bleibt echter SAF-/Download-Create-Flow nach Sicherheitsreview.


## 49. Eigenständiger Vault-Explorer – erster isolierter Baustein – 14.12.2026

### Neu angelegt
- Neue Personal-only Quelldatei: `app/src/personal/java/de/firetvstick2k2/nebulastream/vault/VaultFilePicker.kt`.
- Eigenständige Compose-Dateiauswahl mit dunkler NEBULA-Optik, großen Kacheln, Ordnernavigation, Bildvorschauen über Coil und Anzeige von Dateityp/Größe.
- Unterstützt direkten Start unter `/storage/emulated/0/`, sofern Android den direkten Speicherzugriff bereits erlaubt.
- Wenn dieser Zugriff nicht verfügbar ist, kann der Benutzer einen Ordner über SAF freigeben. Es werden ausschließlich die tatsächlich freigegebenen Ordner und deren Unterordner angezeigt.
- Mehrfachauswahl, „Alle markieren“ und „Auswahl aufheben“ sind enthalten. Ausgewählte Dateien bleiben beim Navigieren zwischen Unterordnern in der Auswahl.
- Der Picker ist read-only: keine Kopier-, Verschiebe-, Umbenenn- oder Löschfunktion. Er löscht insbesondere niemals Quelldateien.
- Keine iADB-/ADB-Funktionen. `NebulaExplorerScreen.kt` wurde nicht geändert.
- Callback liefert ausgewählte Quell-URIs, Namen, MIME-Typen und Größen an den späteren Vault-Importablauf.

### Bewusste Grenzen dieses Schritts
- Der Picker ist zunächst ein eigenständiger UI-/Navigationsbaustein und noch nicht in den Tresorablauf eingebunden.
- Er führt noch keine Containererstellung, Entschlüsselung, Verschlüsselung oder Verschiebeoperation aus.
- Die Auswahl wird nicht als Klartext zwischengespeichert; Bildvorschauen werden direkt aus der Quell-URI geladen. Ein vollständiger Preview-Lifecycle-/Cache-Cleanup-Test steht noch aus.
- Keine Aussage über erfolgreiche Kompilierung oder CI, solange kein entsprechender Lauf tatsächlich abgeschlossen und geprüft wurde.

### Nächste Schritte
1. Picker in den Ablauf „geöffneter Container → + → Vault-Explorer“ integrieren.
2. Zielbereich Bilder/Videos/Dateien nach der Auswahl abfragen.
3. Containerformat und SAF-Storage-Transaktionen vor dem echten Verschieben fertigstellen; Originale nur nach vollständigem Schreiben und Integritätsprüfung entfernen.
4. UI-/SAF-Verhalten auf dem Samsung SM-S908B testen.

### Schutzregeln
- Personal-Edition only; Share-Edition bleibt frei von Vault-Funktionalität.
- Bestehenden NEBULA-Explorer, PrivateSpaceActivity, Lizenz-/Aktivierungssysteme, Package/Application ID und Runtime-Kryptobibliotheken nicht verändern.
- Kein iADB im Vault-Explorer.

## 28. SAF-Ciphertext-Brücke und Verify-only – 14.12.2026

### Implementierter Zwischenstand (noch nicht in development committed)
- `NebulaVaultContainer.verify(container, password)` authentifiziert einen vorhandenen Container vollständig, ohne ZIP-Einträge zu extrahieren oder Klartextdateien anzulegen.
- JVM-Regressionstests ergänzen korrekte Passwortprüfung, Ablehnung falscher Passwörter und Erkennung manipulierter verschlüsselter Nutzdaten.
- Neue Klasse `VaultSafContainerStore` erstellt einen leeren verschlüsselten Container zunächst ausschließlich als Ciphertext-Datei im privaten Cache, schreibt diesen in eine vom Benutzer bereits ausgewählte SAF-Document-URI, liest das Dokument zurück, vergleicht Länge und SHA-256 und authentifiziert anschließend den zurückgelesenen Container.
- Der Adapter begrenzt die gelesene Containergröße auf 10 GiB und löscht temporäre Ciphertext-Dateien im finally-Block. Es wird in diesem Ablauf kein Klartext-Staging erzeugt.
- Bei Fehlern wird versucht, das neu angelegte SAF-Dokument über `DocumentsContract.deleteDocument` zu entfernen. Einige Provider unterstützen Löschen möglicherweise nicht; in diesem Fall kann ein unvollständiges Dokument zurückbleiben und muss als ungültig behandelt werden.

### Noch nicht umgesetzt / Einschränkungen
- Noch keine UI-Anbindung und kein `ACTION_CREATE_DOCUMENT`-Dialog. Der Adapter erwartet eine bereits vom Benutzer gewählte `content://`-URI.
- Noch keine echte Geräteprüfung des konkreten Download-Providers, keine Abbruch-/Stromausfallprüfung und keine Garantie atomarer Veröffentlichung.
- Der Adapter ist nur für neu angelegte, leere Container gedacht. Keine Testdaten-/Import-/Move-Operation und keine Löschung von Quelldateien.
- `VaultSafContainerStore` muss auf einem IO-Dispatcher aufgerufen werden; UI-Integration muss Fehler und fehlgeschlagene Provider-Bereinigung sichtbar behandeln.
- Das Containerformat bleibt Prototyp v1, nicht unabhängig auditiert und nicht als endgültiges Langzeitformat freigegeben.

### Nächster Schritt
1. UI-Flow mit `ACTION_CREATE_DOCUMENT` (Dateityp `.nfault`) und Name/Containerpasswort/Bestätigung ergänzen.
2. Adapter aus dem UI auf IO-Dispatcher aufrufen und Status/Fehler anzeigen.
3. SAF-Dokument nach Erfolg erneut öffnen und erst nach vollständiger Verify-Prüfung in der Tresorübersicht anzeigen.
4. Unit-Tests und GitHub Actions prüfen; anschließend erst auf dem S22 Ultra mit einem leeren Testcontainer beginnen.

## 29. Tresor-Erstellungsdialog und SAF-Anbindung – 14.12.2026

### Implementiert
- Die leere Vault-Übersicht besitzt jetzt einen Erstellungsdialog mit Tresorname, eigenem Tresorpasswort und Bestätigung. Mindestlänge für das Containerpasswort in der UI: 8 Zeichen.
- Die Dateiauswahl wird über Android `ACTION_CREATE_DOCUMENT` (`CreateDocument`) mit der festen `.nfault`-Endung geöffnet. Der Benutzer wählt den Speicherort selbst; der Dialog weist auf den Download-Ordner hin.
- Die Vault-Activity bleibt während des externen Dokument-Pickers aktiv und wird nicht durch ihren regulären `onStop`-Schutz vorzeitig geschlossen.
- Nach Rückkehr wird der Container über `VaultSafContainerStore` auf `Dispatchers.IO` leer und verschlüsselt erstellt, zurückgelesen, per SHA-256 verglichen und kryptografisch authentifiziert.
- Erst nach erfolgreicher Prüfung wird der URI samt Tresornamen in den App-Einstellungen registriert und in der Übersicht als erstellter Tresor angezeigt.
- Passwort-Char-Array wird nach dem Erstellungsversuch bestmöglich überschrieben. Diagnosemeldungen enthalten keine Zugangsdaten.
- Ein Fehler im Speicheradapter wurde vor dem Commit korrigiert: Der Container-Prototyp verlangt einen noch nicht existierenden Zielpfad; die zuvor per `createTempFile` angelegte leere Stage-Datei wird daher vor der exklusiven Containererstellung entfernt.

### Grenzen / nächster Test
- Die Übersicht listet derzeit nur über diesen Erstellungsablauf registrierte Container. Bereits vorhandene `.nfault`-Dateien im Download-Ordner werden noch nicht automatisch entdeckt.
- Container öffnen/entsperren, Anzeigen der drei Kategorien und Dateiimport sind noch nicht angebunden. Der Erstellungsdialog erzeugt zunächst ausschließlich einen leeren Container.
- Der gewählte SAF-Provider muss Rücklesen und persistente URI-Berechtigungen unterstützen. Der reale Download-Provider auf dem S22 Ultra muss geprüft werden; bei Fehlern darf kein Container als erfolgreich registriert werden.
- `ACTION_CREATE_DOCUMENT` kann bei Namenskonflikten automatisch einen abgewandelten Namen erzeugen. Die UI speichert aktuell den angefragten Anzeigenamen; Abgleich mit dem tatsächlichen Provider-Dateinamen bleibt ein kleiner Folgepunkt.
- Die Sicherheits- und Formatvorbehalte des Prototyp-v1-Containers bleiben bestehen. Keine Aussage über atomare Veröffentlichung, Stromausfallfestigkeit oder unabhängiges Sicherheitsaudit.
- Noch keine manuelle Geräteprüfung dieses Dialogs. CI-Ergebnis für den Commit separat prüfen.

### Nächste Schritte
1. CI abwarten und eventuelle Compile-/Testfehler beheben.
2. Auf dem S22 Ultra zuerst einen leeren Testcontainer im Download-Ordner anlegen.
3. Prüfen, ob die Datei existiert, nach App-Neustart in der registrierten Liste bleibt und die URI-Berechtigung erhalten ist.
4. Anschließend Öffnen/Passwortprüfung und echte Discovery vorhandener `.nfault`-Dateien planen; erst danach Testdatei-Import.

## 30. SAF-Fehlerdiagnose und fester Speicherort Download/Nebula – 14.12.2026

### Anlass
- Gerätetest auf Samsung SM-S908B zeigte nach dem Erstellungsversuch: „Container size is invalid“.
- Die Tresorübersicht blieb korrekt leer; ein nicht verifizierter Container wurde nicht registriert.
- Der gewünschte feste Ablageort ist **Download/Nebula/**, nicht ein beliebiger vom Benutzer ausgewählter Speicherort.

### Änderungen vorbereitet
- Der Dialog startet jetzt die Android-Ordnerauswahl (`ACTION_OPEN_DOCUMENT_TREE`) statt einer freien Dateiauswahl.
- Es wird ausdrücklich der Ordner **Download** validiert. Bei Auswahl eines anderen Ordners wird abgebrochen und eine klare Meldung angezeigt.
- Innerhalb von Download wird der Unterordner **Nebula** verwendet beziehungsweise angelegt.
- Die `.nfault`-Datei wird innerhalb dieses Ordners per `DocumentsContract.createDocument` erstellt.
- Die tatsächlich vom Provider zurückgemeldete Datei-Bezeichnung wird nach erfolgreicher Prüfung für die Übersicht verwendet.
- SAF-Zugriff wird auf dem ausgewählten Download-Baum persistent gesichert.
- Der SAF-Adapter nutzt den expliziten Truncate-Modus `wt`, prüft zunächst die lokal erzeugte Containergröße, vergleicht danach die exakte Rücklesegröße und anschließend SHA-256, bevor AES-GCM authentifiziert wird.
- Größenfehler enthalten jetzt die erwartete und tatsächlich gelesene Bytezahl; die generische Verify-Fehlermeldung enthält ebenfalls die konkrete Dateigröße.
- Temporäre Dateien bleiben auf den privaten App-Cache beschränkt und werden bestmöglich entfernt.

### Noch zu verifizieren
- Die konkrete Samsung-DocumentsProvider-Unterstützung für Ordnerauswahl, Erstellen des Unterordners und `wt`-Schreibmodus ist noch nicht auf Gerät bestätigt.
- Der Fehler wird nicht durch Absenken der Sicherheitsgrenze kaschiert. Die Mindestgröße des verschlüsselten Formats bleibt unverändert.
- Vor Commit muss der neue Activity-/SAF-Code auf Compilefehler geprüft werden. Danach CI abwarten und erst dann erneut auf dem Gerät testen.
- Falls der Provider das Löschen eines fehlgeschlagen angelegten Dokuments nicht unterstützt, kann ein ungültiges Dokument verbleiben; es wird nicht in der App registriert.
- Noch keine Containeröffnung, Dateierkennung vorhandener Tresore, Dateiimport oder Move-Funktion.

### Nächster Schritt
1. Änderungen auf development committen und CI prüfen.
2. Auf dem S22 Ultra den Ordner Download auswählen.
3. Erwartetes Ergebnis: `Download/Nebula/<Name>.nfault`, erfolgreicher Read-back und kryptografische Prüfung.
4. Bei erneutem Fehler die jetzt angezeigten erwarteten/tatsächlichen Bytezahlen auswerten, bevor weitere Änderungen erfolgen.


## 31. Freie Tresor-Speicherorte – Fehlerbild und neue Anforderung – 14.12.2026

### Aktuelles Fehlerbild
- Der Benutzer kann im Android-SAF den Download-Ordner nicht als Ziel bestätigen; „Diesen Ordner auswählen“ ist deaktiviert.
- Der aktuelle Stand aus Abschnitt 30 erzwingt ausdrücklich den Ordner **Download** und validiert diesen fest. Das widerspricht inzwischen der gewünschten Bedienung.
- Der Fehler ist damit nicht durch weiteres Hin- und Her-Navigieren zu lösen: Die App darf den Download-Ordner nicht länger als Pflichtziel voraussetzen.
- Der aktuelle Branch-Head zu Beginn dieser Dokumentation: `e143d17a398cb792d9e8592e67a55a0566c747e9` auf `development`.

### Verbindliche Zielanforderung des Benutzers
- Jeder Tresor darf unabhängig an einem anderen, vom Benutzer ausgewählten Speicherort liegen.
- Beispiele: `/storage/emulated/0/Test/`, `/storage/emulated/0/Backup/`, Download oder ein anderer selbst gewählter Ordner.
- Mehrere Tresore dürfen gleichzeitig an unterschiedlichen Orten liegen; es gibt keinen globalen Pflichtordner und keine feste Nebula-Unterordnerpflicht.
- NEBULA soll den ausgewählten Speicherort für jeden einzelnen Tresor separat speichern und nach App-Neustart wiederverwenden.
- Die Erstellung darf erst als erfolgreich angezeigt/registriert werden, wenn Schreiben, Rücklesen und die vorhandene kryptografische Verifikation erfolgreich waren.
- Bestehende Tresordateien dürfen bei Fehlern nicht überschrieben oder versehentlich gelöscht werden.
- Ein späterer Gerätewechsel soll einen Import-/Einbinden-Ablauf ermöglichen: vorhandene `.nfault`-Datei auf dem neuen Gerät auswählen, Containerformat/Kennung prüfen, Passwort eingeben, kryptografisch authentifizieren und danach in NEBULA registrieren.
- Windows-Unterstützung ist ausdrücklich **keine Pflicht** und darf die Android-Implementierung nicht verzögern. Plattformübergreifende Kompatibilität kann später geprüft werden; jetzt kein großer Formatumbau nur für Windows.

### Technische Richtung für die Korrektur
1. Feste Download-Validierung und feste Download/Nebula-Pfadannahmen aus dem Erstellungsablauf entfernen.
2. Android Storage Access Framework mit `ACTION_OPEN_DOCUMENT_TREE` / `OpenDocumentTree` für die Auswahl eines vom Benutzer bestimmten Zielordners verwenden.
3. Die vom Benutzer bestätigte Tree-URI samt persistierbarer Les-/Schreibberechtigung pro Tresor sichern (`takePersistableUriPermission`, soweit vom Provider gewährt).
4. Innerhalb des ausgewählten Baums die neue `.nfault`-Datei mit `DocumentsContract.createDocument` erstellen; eindeutigen Namen verwenden und niemals bestehende Dateien überschreiben.
5. Die bereits vorhandene `VaultSafContainerStore.createEmptyAndVerify(...)`-Brücke weiterverwenden bzw. so anpassen, dass sie die neu erzeugte Dokument-URI nutzt. IO-Arbeit bleibt auf `Dispatchers.IO`.
6. Tatsächlichen Provider-Dateinamen und URI pro Tresor registrieren. Die Anzeige darf nicht nur den angefragten Namen voraussetzen.
7. Bei Fehlern keine Registrierung; angelegte unvollständige Datei nur gezielt und best-effort löschen. Wenn der Provider Löschen nicht unterstützt, klar melden und die Datei nicht als gültigen Tresor anzeigen.
8. Vorhandene Registrierungen und Tresordateien nicht migrieren oder löschen, ohne einen gesonderten sicheren Migrationsplan.

### Android-/SAF-Grenzen
- „Beliebiger Ort“ bedeutet jeden Ordner, den Android und der ausgewählte DocumentsProvider tatsächlich zur Auswahl und zum Schreiben freigeben. Android kann bestimmte System-/Speicherwurzeln oder geschützte Verzeichnisse weiterhin sperren; die App kann diese Betriebssystemgrenze nicht aufheben.
- Die UI muss einen nicht verfügbaren/geschützten Ordner verständlich ablehnen und dem Benutzer ermöglichen, einen anderen zugänglichen Ordner zu wählen.
- Nicht ungeprüft annehmen, dass jeder Provider persistente URI-Rechte, Lesen, Schreiben, Rücklesen oder Löschen unterstützt. Jede Operation prüfen; bei fehlgeschlagener Verifikation fail closed.
- Die konkrete Samsung-DocumentsProvider-/Android-16-Geräteprüfung ist nach Implementierung erforderlich.

### Aktueller Code-Stand und bekannte Referenzen
- Branch: `development`; HEAD bei letzter Prüfung: `e143d17a398cb792d9e8592e67a55a0566c747e9`.
- `VaultSafContainerStore.kt` Blob-SHA bei letzter Prüfung: `527bddf72d6ed7716a740759b9ae4a118c9765b7`. Adapter erwartet eine bereits erzeugte `content://`-Dokument-URI, schreibt Ciphertext, liest zurück, vergleicht Länge/SHA-256 und ruft anschließend `NebulaVaultContainer.verify` auf.
- `NebulaVaultContainer.kt` Blob-SHA bei letzter Prüfung: `59bf21e10e651ef0de1c67404ee89e9b8e7054ee`. Container-Prototyp v1; weiterhin nicht als endgültiges, unabhängig auditiertes Langzeitformat freigegeben.
- `PrivateSpaceActivity.kt` ist der relevante UI-/Picker-Integrationsbereich; vor jeder Änderung HEAD und aktuellen Datei-SHA erneut abrufen.
- `docs/PRIVATE_VAULT_HANDOFF.md` Blob-SHA vor diesem Dokumentations-Commit: `d0ec0ee3b9ce2b8e622adef92be6bf88cf57b8ba`.

### Status bei Übergabe
- [x] Fehlerbild und neue freie Speicherort-Anforderung dokumentiert.
- [x] Mehrere unabhängige Tresororte und späteres Android-Rebinding als Ziel festgehalten.
- [x] Windows als optionale Zukunftsidee, nicht als aktuelle Pflicht, festgelegt.
- [ ] Produktions-/UI-Code für freie Ordnerauswahl anpassen; noch keine Codeänderung in diesem Schritt.
- [ ] Aktuelle Datei-SHAs und Branch-Head unmittelbar vor Codeänderungen erneut abrufen.
- [ ] Tests für beliebige auswählbare Ordner, getrennte Speicherorte mehrerer Tresore, persistente URI-Rechte, Providerfehler und Namenskonflikte ergänzen.
- [ ] GitHub Actions/Build-Ergebnis nur nach tatsächlicher Ausführung prüfen; keine Builds unnötig starten.
- [ ] Auf Samsung SM-S908B / Android 16 mindestens zwei Tresore in unterschiedlichen Ordnern anlegen, App neu starten und beide Verknüpfungen prüfen.
- [ ] Import-/Einbinden vorhandener Tresore auf einem neuen Android-Gerät als separaten Folgeschritt planen.

### Schutzregeln
- Nur `development`; `main` bleibt unangetastet.
- Package/Application ID unverändert: `de.firetvstick2k2.nebulastream`.
- Lizenzsystem, TSL1, Licence Studio, Product Claim und Topf-Secret-Admin-Activation nicht verändern.
- Keine unnötigen Änderungen an Explorer, Player, iADB oder bestehenden privaten Bereichen.
- Keine Quelldateien löschen/verschieben; keine bestehende Tresordatei überschreiben.
- Kein Erfolg bei Build, Tests oder Geräteprüfung behaupten, bevor er tatsächlich nachgewiesen wurde.


## 32. Freie SAF-Speicherorte – Implementierung auf development – 14.12.2026

### Repository- und Datei-Stand nach Implementierung
- Branch: `development`.
- Code-Commit vor dieser Dokumentationsaktualisierung: `fdbae71e6ae8d98cce38b70b1c72a3a1c5a0055b`.
- `app/src/personal/java/de/firetvstick2k2/nebulastream/vault/VaultAccessActivity.kt` Blob-SHA: `95afe139b198ace23f22845345e1d2c21a4eed46`.
- `app/src/main/java/de/firetvstick2k2/nebulastream/vault/VaultSafContainerStore.kt` Blob-SHA: `527bddf72d6ed7716a740759b9ae4a118c9765b7` (unverändert).
- `app/src/main/java/de/firetvstick2k2/nebulastream/vault/NebulaVaultContainer.kt` Blob-SHA: `59bf21e10e651ef0de1c67404ee89e9b8e7054ee` (unverändert).
- Der tatsächliche Activity-Pfad ist `VaultAccessActivity.kt` im `personal`-Source-Set. Der zuvor angenommene Name `PrivateSpaceActivity.kt` war nicht korrekt.

### Umgesetzte Änderungen
- Die bisherige feste Download-Prüfung sowie die Pflicht zum Unterordner `Download/Nebula` wurden aus dem Erstellungsablauf entfernt.
- Die Android-Ordnerauswahl bleibt über `OpenDocumentTree`; der Benutzer kann jetzt einen vom System/Provider freigegebenen Ordner auswählen.
- Die Tresordatei wird unmittelbar im ausgewählten Ordner mit `DocumentsContract.createDocument` angelegt.
- Vor der Erstellung wird der ausgewählte Ordner abgefragt; ein bereits vorhandener gleichnamiger Eintrag wird (ohne Beachtung der Groß-/Kleinschreibung) abgelehnt. Die SAF-Erstellung erzeugt ein neues Dokument, bestehende Dokumente werden nicht zum Schreiben geöffnet.
- Die persistente Lese-/Schreibberechtigung wird für die ausgewählte Tree-URI angefordert und anschließend in `persistedUriPermissions` kontrolliert. Fehlt sie, wird abgebrochen.
- Die Registrierung speichert weiterhin die tatsächliche Dokument-URI und nun zusätzlich die zugehörige Tree-URI pro Tresor. Ältere zweigliedrige Preference-Einträge bleiben lesbar.
- Der vom Provider zurückgemeldete tatsächliche Dateiname wird nach erfolgreicher Verifikation gespeichert.
- UI-Texte nennen keinen festen Download-Speicherort mehr.
- Die vorhandene SAF-Brücke bleibt erhalten: Ciphertext schreiben, zurücklesen, exakte Größe und SHA-256 vergleichen und anschließend AES-GCM authentifizieren. Registrierung erfolgt erst nach erfolgreicher Rückleseprüfung.
- Package/Application ID und Lizenz-/Aktivierungssystem wurden nicht geändert.

### Noch offen / nicht als erledigt behaupten
- Es wurde in diesem Arbeitsschritt kein Build und kein Testlauf gestartet.
- Die neue Implementierung ist noch nicht auf dem Samsung SM-S908B mit Android 16 geprüft.
- Tests für zwei Tresore in verschiedenen Ordnern, App-Neustart, Provider ohne persistente Rechte, Schreib-/Lesefehler und Namenskonflikte stehen noch aus.
- Die SAF-Berechtigung wird vor dem Anlegen der Datei gesichert. Bei einem späteren Erstellungsfehler kann eine persistente Berechtigung für den gewählten Ordner verbleiben; es wird jedoch kein Tresor registriert.
- Die Import-/Einbinden-Funktion für vorhandene `.nfault`-Dateien und Gerätewechsel bleibt ein separater Folgeschritt.

### Nächste Schritte
1. Auf dem Samsung SM-S908B / Android 16 einen Tresor in einem frei gewählten Ordner erstellen.
2. Einen zweiten Tresor in einem anderen Ordner erstellen.
3. Beide Dateien auf Existenz, tatsächlichen Namen, URI-Rechte und erfolgreichen Rücklese-/Authentifizierungsablauf prüfen.
4. App vollständig schließen und neu öffnen; prüfen, ob beide Tresore weiterhin korrekt angezeigt werden.
5. Providerfehler und Namenskonflikte prüfen. Keine Datei darf bei einem Fehler als gültiger Tresor registriert werden.
6. Erst nach den tatsächlichen Geräte-/Build-Ergebnissen diesen Handoff-Status weiter abhaken.

### Schutzregeln weiterhin verbindlich
- Ausschließlich `development`; `main` bleibt unangetastet.
- Package/Application ID bleibt `de.firetvstick2k2.nebulastream`.
- Keine Änderungen an Lizenzsystem, TSL1, Licence Studio, Product Claim oder Topf-Secret-Admin-Activation.
- Keine unnötigen Builds oder GitHub Actions starten.
- Keine erfolgreiche Build-, Test- oder Geräteprüfung ohne tatsächlichen Nachweis behaupten.


## 33. Compile-Vorprüfung – Korrektur des Tresor-Ergebnis-Typs – 14.12.2026

- Bei der ersten Codeprüfung wurde eine Typinkonsistenz im SAF-Erstellungsablauf gefunden: Die lokale Ergebnisvariable war als `Pair<String, Uri>` deklariert, während `createContainerInSelectedFolder(...)` ein `Triple<String, Uri, Uri>` zurückgibt und anschließend auch `.third` verwendet wird.
- Korrektur auf `Triple<String, Uri, Uri>` in `app/src/personal/java/de/firetvstick2k2/nebulastream/vault/VaultAccessActivity.kt`.
- Code-Commit: `16bdc5488500a9a04396f46a5429c18f0460878c`.
- Neuer Activity-Blob-SHA: `1c94e647c9740827f78fc15085703610fc672b63`.
- Keine Build-, Test- oder GitHub-Actions-Ausführung gestartet.
- Nächster Schritt: restliche statische Prüfung abschließen; anschließend Build/Test nur nach ausdrücklicher Abstimmung und Geräteprüfung auf Samsung SM-S908B / Android 16.


## 34. Build-Fehler Run #968 korrigiert (14.12.2026)

- Ausgangsstand: `development` bei `2b0305516c3d5285f64e721c32a0fc279a30396e`.
- GitHub Actions Run #968 / ID `49360110102` schlug in ` :app:compilePersonalDebugKotlin` fehl; Ursache war ein ungültiges Kotlin-Escape in `VaultAccessActivity.kt`, Zeile 165: `password.fill('\\\\u0000')`.
- Korrektur: Das Passwort-Array wird dort nun mit dem gültigen Kotlin-Zeichenliteral `password.fill('\\u0000')` überschrieben (Null-Zeichen statt ungültiger Escape-Sequenz).
- Keine Funktionsänderung an Tresorformat, SAF-Speicherort, Verschlüsselung oder Registry.
- Korrektur und Handoff werden gemeinsam in einem Commit auf `development` gespeichert; `main` bleibt unverändert.
- Der neue CI-Lauf muss die Kotlin-Kompilierung, Unit-Tests, API-26/API-36-Kryptotests und den Release-Build noch bestätigen. Bis dahin kein grüner Build behaupten.


## 35. Vault-Dashboard, Vollbild und Live-TV/Radio-Trennung – 14.12.2026

### Vault-Oberfläche
- Nach dem Entsperren erscheint ein Dashboard mit drei großen Kacheln: Bilder, Videos und Dateien. Keine Kategorie öffnet sich automatisch.
- Jede Kachel zeigt Symbol, Kategorie und Anzahl. Erst Antippen öffnet die zugehörige Dateiliste; Zurück führt zum Dashboard.
- Unter den drei Kacheln liegt „Dateien hinzufügen“. Der sichere Import-/MOVE-Ablauf ist noch nicht angebunden; die Schaltfläche weist transparent darauf hin.
- Die Android-Navigationsleiste wird im Vault standardmäßig ausgeblendet und kann per Wischgeste vorübergehend eingeblendet werden. Systemleisten-Insets verhindern, dass Inhalte bei eingeblendeter Leiste verdeckt werden.
- Neue UI-Texte werden über Android-Ressourcen lokalisiert.

### NEBULA Live TV: TV und Radio trennen
- In NEBULA Live TV gibt es Filter „Alle“, „Fernsehen“ und „Radio“. Die separate Hauptmenü-Radiofunktion bleibt unverändert.
- Erkennung über M3U-Metadaten `tvg-type`, Sendername/Gruppenbezeichnung sowie eindeutige Audio-Endungen MP3, AAC, M4A, OGG/OGA, OPUS, FLAC, WAV, WMA und PLS. `.m3u8` allein ist kein Klassifizierungsmerkmal.
- `tvg-type` wird beim Parsen und im Cache gespeichert; bestehende Cache-Einträge ohne Feld bleiben lesbar.
- TV behält die bisherige Sprachgruppierung. Bei Radiosendern bleibt die ursprüngliche M3U-Gruppe erhalten.
- Deduplizierung berücksichtigt den Medientyp, damit gleichnamige TV- und Radiosender getrennt bleiben.

### Status und Grenzen
- Metadaten-/URL-Erkennung ist nicht unfehlbar; Streams ohne passende Angaben können falsch einsortiert sein. Keine echte Track-Erkennung ohne Streamstart vortäuschen.
- Echter Dateiimport/MOVE und Geräteprüfung auf Samsung SM-S908B / Android 16 bleiben offen.
- Run #969 (Commit `f766c2be3d9cddab40bc0a2669039b9aceac202c`) erfolgreich: Unit-Tests, API-26/API-36-Kryptotests, signierter Release-APK-Build und Veröffentlichung.
- Änderungen ausschließlich auf `development`; `main` bleibt unverändert.


## 36. Run #970 – Kotlin-Ressourcenimport korrigiert – 14.12.2026
- Run #970 (`096bff96e3604fd3c2ed0d40c5f1460dac6fe18e`) rot beim Schritt `compilePersonalDebugKotlin`.
- Ursache laut Compilerprotokoll: In `VaultAccessActivity.kt` wurde `R.string.*` aus dem Vault-Unterpaket nicht eindeutig als App-Ressourcenklasse aufgelöst; der Wildcard-Import von Material3 machte die Auflösung mehrdeutig.
- Korrektur: expliziter Import `de.firetvstick2k2.nebulastream.R`.
- Die Unit-Tests waren dadurch bereits beim Kompilieren abgebrochen; API-26/API-36-Kryptotests und Release-APK wurden nicht ausgeführt.
- Nächster Commit enthält nur den Import-Fix und dieses Handoff-Update. Keine manuelle Workflow-Auslösung; Push startet den regulären Workflow automatisch.
- `main` bleibt unverändert. Kein erfolgreicher Build behauptet, bis ein neuer Run vollständig grün ist.

## 43. Testdateien in geöffneten Tresor übernehmen – 14.12.2026

### Ziel des Praxisschritts
- Entbehrliche Testkopien werden im geöffneten Tresor über die vorhandene Mehrfachauswahl gewählt und übernommen.
- Praxistest: Tresor öffnen, Dateien auswählen, verschlüsselte Container-Version erzeugen, Tresor schließen, NEBULA vollständig beenden, neu starten, Tresor erneut öffnen und Vorhandensein/Lesbarkeit der Dateien prüfen.
- Nur die ausgewählten Testkopien dürfen nach erfolgreicher Verifikation entfernt werden. Andere Originaldateien bleiben unangetastet.

### Geplanter technischer Ablauf
1. Bestehende Tresordatei und bisherige Inhalte unverändert lassen.
2. Bisherige entschlüsselte Sitzung und ausgewählte Testdateien in einem temporären app-privaten Arbeitsordner zusammenführen.
3. Doppelte Dateinamen case-insensitiv ablehnen; keine stille Überschreibung.
4. Eine neue .nfault-Datei im selben SAF-Speicherordner anlegen.
5. Gesamten Inhalt neu verschlüsseln, neue Datei zurücklesen, Länge und SHA-256 vergleichen und AES-GCM authentifizieren.
6. Neue Datei erneut öffnen/entschlüsseln und erst danach die Registry auf die neue aktive Version umstellen.
7. Erst nach erfolgreicher Registrierung und erfolgreichem erneuten Öffnen die ausgewählten Testkopien löschen. Nicht löschbare Quellen bleiben erhalten und werden angezeigt.
8. Alte verschlüsselte Containerdatei als Sicherung im Speicherordner belassen; keine Überschreibung oder vorzeitige Löschung.

### Implementierungsstatus vor dem nächsten Commit
- Branch development, HEAD 2b000bafa781008ba471bd82fa40d24c2a516236.
- Run #972 auf genau diesem Commit vollständig erfolgreich: Unit-Tests, API 26, API 36, signierter Release-APK und Veröffentlichung.
- VaultAccessActivity.kt Blob-SHA vor dieser Änderung: 5a3cd676c3b88495aa93ff91246f0721447df97f.
- VaultSafContainerStore.kt Blob-SHA vor dieser Änderung: 909fb9ba64a548e85a01ed9ae8e6dfb1d3150e0a.
- Dieses Handoff Blob-SHA vor dieser Änderung: 7dcb3a47a7503291631f363b7083c09df7a64005.
- VaultFilePicker.kt ist eine eigenständige read-only Auswahlansicht; die Auswahl verändert Quelldateien nicht.
- Der Store kann leere Container schreiben/verifizieren sowie bestehende Container öffnen und in eine private Sitzung extrahieren.
- Der Container-Prototyp kann mehrere lokale Dateien als eine vollständig verschlüsselte Nutzlast speichern; inkrementelle Änderungen am bestehenden Dokument sind nicht vorgesehen.

### Schutz- und Testgrenzen
- Quellen nur nach vollständigem Schreiben, Rücklesen, Hashvergleich, AES-GCM-Prüfung, erfolgreicher Registrierung und erfolgreichem erneuten Öffnen löschen.
- Bei jedem Fehler vor diesem Punkt bleiben die Quellen erhalten.
- Vorhandene .nfault-Datei wird nicht überschrieben; die vorherige verschlüsselte Version bleibt als Sicherung liegen.
- Kategorien werden in diesem ersten Test anhand Dateiendung/MIME erkannt. Frei wählbare Kategoriezuordnung und persistente Metadatenstruktur sind nicht Bestandteil dieses ersten Durchlaufs.
- Ordnerhierarchien und doppelte Dateinamen werden im aktuellen flachen Containerformat nicht unterstützt.
- Nach dem Commit den automatisch gestarteten CI-Lauf vollständig abwarten. Danach auf Samsung SM-S908B / Android 16 den vollständigen Neustart-Test durchführen.
- Keine erfolgreiche Geräteprüfung behaupten, bevor der Benutzer sie durchgeführt und bestätigt hat.


## 44. SAF-Dateiauswahl-Lifecycle und Import-Aufräumen – 14.12.2026

- Run #973 für Commit `6e46286afa015486801ae2e80bbff22520292f40` vollständig erfolgreich: Unit-Tests, API-26/API-36-Kryptotests, signierter Release-APK-Build und Veröffentlichung.
- Die Dateiauswahl kann bei fehlendem direktem Speicherzugriff einen externen Android-SAF-Ordnerdialog öffnen. Die Vault-Activity darf währenddessen nicht durch `onStop()` beendet werden.
- `VaultFilePickerScreen` meldet vor dem Start des externen Ordnerdialogs `onExternalPickerLaunched` und bei jeder Rückkehr (auch Abbruch) `onExternalPickerReturned`. `VaultAccessActivity.launchingDocumentPicker` schützt dadurch die geöffnete Tresorsitzung während des Systemdialogs.
- Bei einem Importfehler wird ein neu angelegtes, noch nicht registriertes Dokument best-effort gelöscht. Ist die Registry bereits erfolgreich auf den neuen Container umgestellt, wird dieser nicht gelöscht.
- Quellen bleiben bei Fehlern erhalten; Quelldateien werden weiterhin erst nach erfolgreicher Container-Verifikation, erneutem Öffnen und Registry-Update entfernt.
- Keine Änderung an Package/Application ID, Lizenzsystem oder `main`.
- Nach diesem Commit den automatisch gestarteten CI-Lauf vollständig prüfen; der reale Import-/Neustart-Test auf Samsung SM-S908B / Android 16 bleibt anschließend erforderlich.


## 45. Tresor-Passwort an geöffnete Sitzung binden – 14.12.2026

### Korrektur
- Das Passwort wird nach erfolgreicher Entschlüsselung als `CharArray` ausschließlich im Arbeitsspeicher der `VaultAccessActivity` gehalten.
- Der Dateiimport verwendet für jeden Import eine kurzlebige Kopie dieses Sitzungs-Passworts. Die Kopie wird nach dem Import überschrieben; die Sitzungskopie bleibt bis „Tresor schließen“ verfügbar.
- Die erneute Passwortabfrage vor „Dateien hinzufügen“ wurde entfernt.
- Im Tresor-Dashboard gibt es nun eine explizite Schaltfläche „Tresor schließen“. Beim Schließen werden Passwort und entschlüsselte Sitzung gelöscht.
- Beim Zerstören/Beenden der Activity werden Passwort und ausgelesene Sitzung ebenfalls bereinigt. Das Passwort wird nicht persistent gespeichert.
- Branch: `development`. `main` bleibt unangetastet.

### Teststatus
- Änderung vorbereitet; CI muss nach Commit/Push den Personal-Kotlin-Compile, Unit-Tests, API-26/API-36-Kryptotests sowie signierten Release-Build bestätigen.
- Geräteprüfung auf Samsung SM-S908B / Android 16 bleibt offen: einmal entsperren, Dateien hinzufügen, weitere Dateiaktion ohne Passwortabfrage, „Tresor schließen“ und erneut öffnen.


## 46. Kategoriezuordnung und Sitzungsimport – 14.12.2026

### Umsetzung
- Die drei Vault-Kategorien verwenden stabile interne Werte: `images`, `videos`, `files`.
- Jede Kategorieansicht erhält dieselbe Schaltfläche „Dateien hinzufügen“. Die Auswahl wird direkt in die gerade geöffnete Kategorie übernommen; es gibt keine nachträgliche Kategorieauswahl.
- MIME/Dateityp bleibt ausschließlich für Vorschau und Dateisymbol zuständig. Dateiname und Erweiterung bleiben unverändert.
- Kategoriezuordnungen werden als Manifest `.nebula-vault-categories-v1` innerhalb der verschlüsselten ZIP-Nutzlast gespeichert. Das Manifest wird nach dem Entschlüsseln ausgewertet und vor der Anzeige aus dem Inhaltsordner entfernt.
- Bestehende Tresore ohne Manifest bleiben kompatibel; ihre Kategorien werden beim Öffnen anhand des MIME-Typs vorbelegt. Bei einem neuen Import werden bestehende Zuordnungen übernommen und ausgewählte Dateien erhalten die Zielkategorie.
- Das Passwort für den Import wird erst beim Bestätigen der Auswahl aus der aktiven Sitzung kopiert. Ein separater, zwischen Bildschirmwechseln verwalteter Passwort-Puffer entfällt. Abbruch lässt die Sitzung unverändert; jede Importkopie wird nach Abschluss überschrieben.
- Die Schaltfläche „Auswahl übernehmen“ wird unmittelbar nach dem ersten Antippen deaktiviert; während der Verarbeitung erscheint eine Fortschrittsanzeige. So werden parallele Importtransaktionen durch Mehrfachbetätigung verhindert.
- Die Sitzung bleibt bis „Tresor schließen“ aktiv. App-/Prozessende sperrt und bereinigt weiterhin Passwort und Klartext-Sitzung.

### Schutz- und Prüfstatus
- Ausschließlich `development`; `main` bleibt unverändert.
- Package/Application ID und Lizenz-/Aktivierungssystem bleiben unverändert.
- Vorhandene Containerdateien werden nicht überschrieben; der bestehende sichere Neucontainer-/Verifikationsablauf bleibt bestehen.
- CI/Run startet erst nach Abschluss sämtlicher Code- und Handoff-Änderungen durch Commit/Push. Frühere Runs sind nicht als Ergebnis dieses Stands zu werten.
- Geräteprüfung (wiederholtes Hinzufügen, Abbruch, Auswahl übernehmen, mehrere Importe ohne erneute Passwortabfrage und App-Minimierung) bleibt nach dem CI-Ergebnis erforderlich.

## 47. Vault-Import/Öffnen: redundante vollständige Entschlüsselungsläufe entfernt – 15.12.2026

### Umsetzung auf development
- `NebulaVaultContainer.extract()` benötigt jetzt zwei vollständige Entschlüsselungsläufe statt zuvor drei: einen zwingenden vollständigen AES-GCM-Authentifizierungslauf und danach einen Extraktionslauf in private Staging-Dateien.
- Der separate ZIP-Eintragsvalidierungslauf wurde entfernt und in die Extraktion integriert. Maximal 100.000 Einträge, sichere flache Dateinamen, keine doppelten Namen, keine Überschreibung vorhandener Dateien und die 10-GiB-Grenze bleiben erhalten.
- Der separate Authentifizierungslauf bleibt bewusst bestehen: Ein ZIP-Reader kann beim zentralen ZIP-Verzeichnis stoppen, bevor `CipherInputStream` das Ende des AES-GCM-Chiffretexts und dessen Authentifizierungstag erreicht. Erst nach vollständiger Authentifizierung und erfolgreicher Extraktion aus dem privaten Arbeitsverzeichnis werden Dateien veröffentlicht. Bei Fehlern wird die private Arbeitskopie verworfen.
- `VaultSafContainerStore.openAndExtract()` ruft keine separate Vollprüfung mehr zusätzlich vor `extract()` auf; die zwingende vollständige Authentifizierung ist bereits Bestandteil von `extract()`.
- `createFromFilesAndVerify()` hat einen standardmäßig sicheren Parameter `authenticateAfterWrite=true`. Bei normalen/leeren Containererstellungen bleibt die eigenständige Authentifizierung aktiv. Der Importpfad setzt ihn auf `false`, weil er unmittelbar danach den neu geschriebenen Container erneut öffnet und dabei die vollständige Authentifizierung vor der Extraktion ausführt. Länge und SHA-256-Rücklesevergleich des SAF-Dokuments bleiben bestehen.
- Bestehendes NFAULT01-Format, AES-256-GCM, PBKDF2-Parameter und Passwortkompatibilität wurden nicht geändert. Dies ist eine risikoarme Performance-Optimierung, noch nicht das geplante inkrementelle Containerformat.

### Geänderte Dateien
- `app/src/main/java/de/firetvstick2k2/nebulastream/vault/NebulaVaultContainer.kt`
- `app/src/main/java/de/firetvstick2k2/nebulastream/vault/VaultSafContainerStore.kt`
- `app/src/personal/java/de/firetvstick2k2/nebulastream/vault/VaultAccessActivity.kt`

### Prüfstatus / nächste Schritte
- [ ] Automatisch gestarteten CI-Lauf für den aktuellen Commit vollständig prüfen.
- [ ] Gerätepraxisprüfung: 9-KB-Datei, mehrere Bilder und anschließend eine größere Videodatei importieren; Dauer und Verhalten dokumentieren.
- [ ] Bei weiterhin auffälliger Dauer einzelne SAF-Lese-/Schreibphasen instrumentieren, da Provider-I/O weiterhin ein möglicher Engpass ist.
- [ ] Danach separates, versioniertes Containerformat mit unabhängig verschlüsselten Dateieinträgen entwerfen. Bestehende NFAULT01-Dateien müssen lesbar bleiben; Migration nur über verifizierte Neuanlage, niemals In-place-Überschreiben.
- [ ] Erst nach stabiler Import-/Öffnungsleistung die Bild- und Videobetrachter angehen (Video standardmäßig stumm).

### Unverändert
- Ausschließlich `development`; `main` unangetastet.
- Package/Application ID, Lizenzsystem, TSL1, Licence Studio, Product Claim und Topf-Secret-Admin-Activation unverändert.
- Keine manuelle Workflow-Auslösung; Push/Commits starten den regulären CI-Prozess automatisch.
- Noch keine Geräteprüfung und kein grüner CI-Status für diese Änderung behauptet.


## 48. Neustart-Entscheidung: neue Tresor-Architektur mit Passwort und optionaler Biometrie – 15.12.2026

- Benutzerentscheidung bestätigt: Bei der ersten Einrichtung wird zuerst ein Passwort festgelegt. Direkt danach fragt NEBULA optional, ob Fingerabdruck/Biometrie aktiviert werden soll.
- Das Passwort bleibt immer als alternative Anmeldemethode erhalten. Die Biometrie kann später in den Tresor-Einstellungen per Schalter deaktiviert oder aktiviert werden.
- Der bisherige externe .nfault-Containeransatz wird für die neue Tresorversion nicht weitergeführt. Laut Benutzer sind die darin befindlichen Daten ausschließlich Kopien; ein Datenumzug ist nicht erforderlich.
- Neue Grundlage: app-interner privater Speicher, keine Galerie-/MediaStore-Veröffentlichung, keine App-Backups für Tresordaten, Screenshot-Schutz, Sitzungsbereinigung beim Verlassen/Minimieren.
- Medienansichten folgen nach stabiler Authentifizierung, Speicherung und Import; Videos starten stumm.
- Technische Details, Grenzen der Android-Biometrie-API, Abnahmekriterien und Implementierungsreihenfolge stehen in docs/PRIVATE_VAULT_RESTART_SPEC.md.
- Ausgangsbranch: development; Ausgangs-HEAD: ce487f289b55bafb9e44b6a6bd343d537a38d4fe. main bleibt unangetastet.
- In diesem Dokumentationsschritt wurden noch keine App-Quelldateien geändert. Kein Build und kein Test gestartet.
- Nächster Schritt: neue Vault-Activity/Authentifizierungslogik implementieren und alte SAF-/Containerkopplung kontrolliert ersetzen.


## 49. Erste Implementierung: neue Tresor-Anmeldung und Biometrie-Grundlage – 15.12.2026

- Die bisherige SAF-/NFAULT01-Activity wurde durch eine neue schlanke Authentifizierungsoberfläche ersetzt.
- Ersteinrichtung: Passwort und Bestätigung; anschließend ausdrückliche Frage, ob starke Gerätebiometrie eingerichtet werden soll.
- Passwort wird mit zufälligem Salt und PBKDF2-HMAC-SHA256 (310.000 Iterationen, 256 Bit) als Hash gespeichert; das Klartextpasswort wird nicht gespeichert.
- Biometrie wird über AndroidX BiometricPrompt mit BIOMETRIC_STRONG angefragt. Das Passwort bleibt als Alternative verfügbar.
- Tresor-Einstieg bleibt beim bestehenden Sechs-Tap-Auslöser im Explorer. Screenshot-/Bildschirmaufnahme-Schutz über FLAG_SECURE.
- Erste private Datenablage wird unter noBackupFilesDir/private_vault vorbereitet; diese Ablage ist nicht Bestandteil der Android-App-Backups.
- Neue Anmeldetexte wurden in Deutsch und Englisch ergänzt. Weitere Sprachressourcen müssen vor Abschluss der Lokalisierung vervollständigt werden.
- Import, Inhaltsverschlüsselung, Dateiansichten und Medienwiedergabe sind noch nicht implementiert.
- Wichtige Einschränkung: Diese Biometrie-Etappe ist noch keine hardwaregebundene Freigabe eines Tresor-Datenschlüssels. Vor dem Speichern sensibler Dateien muss Biometrie an einen Android-Keystore-Schlüssel gebunden und Tresordatenverschlüsselung umgesetzt werden.
- Ausschließlich development. Keine Änderung an Package/Application ID oder Lizenz-/Aktivierungsmodulen. Kein Build/Test gestartet; keine manuelle Action gestartet.


## 50. Anmelde-Fehlerpfade abgesichert – 15.12.2026

- Abbruch/Fehler während der optionalen Biometrie-Ersteinrichtung führt jetzt ohne aktivierte Biometrie in den Tresor weiter; das zuvor gespeicherte Passwort bleibt nutzbar.
- Ein falsches Passwort wird in der Anmeldeoberfläche sichtbar als Fehler angezeigt.
- Korrekturcommit: 834d25fb10301bc845322c7d954d952e930bbd81 auf development.
- Kein Build/Test gestartet. Biometrie ist weiterhin noch nicht an einen hardwaregebundenen Android-Keystore-Datenschlüssel gekoppelt; vor Speicherung sensibler Dateien ist diese Sicherheitsstufe zwingend umzusetzen.


## 51. Verschlüsselungs-Kern hinzugefügt – 15.12.2026

- Neue Datei `VaultCryptoStore.kt` auf development.
- Erzeugt einen zufälligen 256-Bit-Datenschlüssel und verpackt ihn mit einem aus dem Tresorpasswort abgeleiteten PBKDF2-HMAC-SHA256-Schlüssel (310.000 Iterationen, zufälliges 128-Bit-Salt).
- Einzeldatei-Verschlüsselung mit AES-256-GCM, zufälliger 96-Bit-Nonce und 128-Bit-Authentifizierungstag.
- Dateiname wird als zusätzliche authentifizierte Information (AAD) gebunden.
- Verschlüsselung und Entschlüsselung arbeiten gepuffert mit 64-KiB-Blöcken. Entschlüsselte Ausgabe wird zunächst als temporäre Datei geschrieben und erst nach erfolgreicher GCM-Tag-Prüfung veröffentlicht.
- Sitzungs-Datenschlüssel bietet explizites Schließen/Nullsetzen.
- Noch NICHT erledigt: Die neue Crypto-Komponente ist noch nicht in den UI-Anmeldeablauf und Dateiimport integriert. Die bisherige Activity verwendet aktuell noch die separate Passwortprüfung. Vor Nutzung muss diese Verbindung umgesetzt werden.
- Noch NICHT erledigt: Biometrie ist noch nicht mit einem Android-Keystore-Schlüssel verbunden, der den Datenschlüssel freigibt. Die aktuelle Biometrie-Einstellung ist noch kein Schutz der Dateischlüssel.
- Noch NICHT erledigt: Tests für Rundlauf, falsches Passwort, manipulierte Daten, abgeschnittene Dateien, große Dateien und Fehler während des Schreibens.
- Kein Build/Test gestartet; keine manuelle GitHub Action gestartet.
- Nächster Schritt: Activity so umbauen, dass Passwort-Setup den Datenschlüssel erzeugt und sicher verpackt, Passwort-Unlock ihn authentifiziert entpackt und der Sitzungsschlüssel beim Sperren zuverlässig geschlossen wird. Danach hardwaregebundene Biometrie-Freigabe ergänzen.


## 52. Passwortanmeldung an den Tresor-Datenschlüssel gebunden – 15.12.2026

- Die bisherige separate Passwort-Hashprüfung wurde aus der Vault-Activity entfernt.
- Bei der Ersteinrichtung erzeugt VaultCryptoStore.create() einen zufälligen 256-Bit-Datenschlüssel und verpackt ihn mit dem Passwort; Salt und verschlüsselter Schlüssel werden in den privaten App-Einstellungen gespeichert.
- Beim Passwort-Unlock wird der Datenschlüssel ausschließlich nach erfolgreicher AES-GCM-Authentifizierung freigegeben. Ein falsches Passwort oder beschädigte Schlüsseldaten öffnen die Sitzung nicht.
- Der entschlüsselte Sitzungsschlüssel bleibt nur im Arbeitsspeicher der Activity und wird bei onStop() sowie onDestroy() geschlossen/überschrieben.
- Wichtige Grenze: Der Dateiimport nutzt diesen Schlüssel noch nicht. Vorhandene Platzhalter-/Dateizählung ist daher noch kein Nachweis verschlüsselter gespeicherter Inhalte.
- Die Biometrie ist in diesem Schritt weiterhin nur der bisherige Prompt-Status und noch NICHT kryptografisch an den Datenschlüssel gebunden. Sensible Dateiimporte bleiben gesperrt, bis der Android-Keystore-Baustein die Schlüssel-Freigabe übernimmt.
- Keine Builds oder Tests gestartet; keine manuelle GitHub-Action ausgelöst. Ausschließlich development; main bleibt unverändert.


## 53. Biometrie an Android Keystore gebunden – 15.12.2026

- Neue Komponente VaultBiometricKeyStore.kt: nicht exportierbarer AES-256-Schlüssel im Android Keystore, AES/GCM/NoPadding.
- Der Keystore-Schlüssel verlangt für jede Nutzung starke Gerätebiometrie; die Freigabe erfolgt ausschließlich über BiometricPrompt.CryptoObject. Der zufällige Tresor-Datenschlüssel wird separat mit diesem Keystore-Schlüssel verpackt.
- Ersteinrichtung: Nach Passwort und optionaler Biometriefrage wird der Datenschlüssel mit dem authentifizierten Keystore-Cipher verschlüsselt; Nonce und Chiffretext werden gespeichert. Es wird kein biometrisches Merkmal gespeichert.
- Biometrischer Unlock: Keystore-Cipher wird mit gespeicherter Nonce vorbereitet, BiometricPrompt authentifiziert den Vorgang, danach wird der Datenschlüssel entschlüsselt und als Sitzungsschlüssel geladen.
- Passwort-Wrapping bleibt unabhängig erhalten und ist der Fallback. Deaktivieren entfernt nur den Biometrie-Keystore-Alias und die biometrische Schlüsselkopie, nicht den passwortgeschützten Datenschlüssel.
- Biometrie-Schlüssel wird bei Neuregistrierung biometrischer Merkmale invalidiert. In diesem Fall bleibt der Passwortzugang maßgeblich; die Biometrie muss neu eingerichtet werden.
- Noch offen: Geräte-/API-Prüfung und Tests auf tatsächlicher Hardware; Android-Keystore-Verhalten ist nicht durch einen Build allein nachgewiesen. Noch kein Dateiimport mit diesem Datenschlüssel.
- Keine Builds/Tests manuell gestartet; keine manuelle Action. Ausschließlich development; main und geschützte Lizenzmodule unverändert.


### 53a. Biometrie-Schalter bereinigt
- Das Ausschalten der Biometrie entfernt jetzt konsequent den Android-Keystore-Alias und die gespeicherte biometrische Schlüsselkopie.
- Das Passwort-Wrapping des Tresorschlüssels bleibt dabei unangetastet.
- Der Schalter zeigt weiterhin den gespeicherten Zustand; ein Abbruch/Lockout beim biometrischen Entsperren löscht nicht automatisch die Passwortalternative.


## 54. AndroidX-Biometric-Abhängigkeit korrigiert – 15.12.2026

- Ursache von Run #991 (ID 49424663288, Commit `63cae40de55d0ab596fa1d474700acf58c8aecec`) dokumentiert: Gradle konnte `androidx.biometric:biometric:1.2.0` nicht auflösen. Der Workflow scheiterte bereits bei `:app:compileShareDebugAidl`; Unit-Tests und nachfolgende API-/APK-Schritte wurden übersprungen.
- Prüfung der offiziellen AndroidX-Biometric-Releaseübersicht ergab: `1.2.0` wurde nicht als stabile Version veröffentlicht; unter 1.2.0 existiert nur `1.2.0-alpha05`. Die stabile Version `1.4.0` wurde am 02.12.2026 veröffentlicht.
- `app/build.gradle.kts` verwendet jetzt `implementation("androidx.biometric:biometric:1.4.0")`.
- Die verwendeten klassischen APIs `BiometricPrompt` und `CryptoObject` bleiben der vorgesehene Integrationspfad; die Versionskorrektur ändert keine Tresorlogik.
- Commit: `9d8cdc2c5f8cce3c43f30d0108aad577b28ac87e` auf `development`.
- Der Handoff wird separat aktualisiert. Durch den Push kann GitHub Actions automatisch einen neuen Lauf starten; keine manuelle Action und kein manueller Build wurden ausgelöst.
- Ergebnis des neuen CI-Laufs und tatsächliche Geräte-/Keystore-Prüfung stehen noch aus. Kein grüner Build und keine bestandenen Tests behauptet.
- `main`, Package/Application ID und geschützte Lizenz-/Aktivierungsmodule bleiben unverändert.


## 55. Biometric SDK baseline and CI trigger correction (2026-12-15)

- Run #992 was cancelled because the documentation-only handoff commit triggered a second push workflow run. The workflow used the same concurrency group with `cancel-in-progress: true`, so the newer run cancelled #992 before checkout completed.
- Run #993 reached Gradle and exposed the actual dependency compatibility issue: `androidx.biometric:biometric:1.4.0` requires compile SDK 36.1 or later; the app was still compiled against API 36.
- Updated `app/build.gradle.kts` to Android 16 QPR2 compile SDK 36.1 using the Android Gradle Plugin `release(36) { minorApiLevel = 1 }` DSL. The runtime target SDK remains 36 and min SDK remains 26; package/application ID unchanged.
- Updated the Android workflow to install `platforms;android-36.1` and `build-tools;36.1.0`.
- Added `paths-ignore: docs/**` for pushes to development so documentation-only handoff updates no longer consume build minutes or cancel a code build. Pull request and manual workflow triggers remain available.
- Current verification run: #994, Android Build, for commit `c3bc2295867fcb05fcc0148ddec5c13e90bac874`. It was observed in progress; result and tests are not yet verified.
- No manual build was started. Main remains untouched.



## 56. Verschlüsselte Tresor-Registry als erste neue Speicherkomponente – 15.12.2026

### Umsetzung
- Neue Personal-Komponente: `app/src/personal/java/de/firetvstick2k2/nebulastream/vault/VaultFileRegistry.kt`.
- Die Registry speichert Dateimetadaten ausschließlich in einem AES-GCM-verschlüsselten Index. Dateiname, MIME-Typ, Größe und Zeitstempel stehen nicht im Klartext auf dem Datenträger.
- Jedes Element erhält eine zufällige UUID und einen separaten zufälligen, undurchsichtigen Speichernamen mit der Endung `.nvf`. Die Registry selbst importiert oder löscht noch keine Nutzdateien.
- Indexänderungen werden als neue, unveränderliche verschlüsselte Generation geschrieben, vollständig entschlüsselt und geprüft und erst danach über einen atomar ersetzten Pointer veröffentlicht.
- Der Pointer enthält ausschließlich eine zufällige Generations-UUID. Alte verschlüsselte Generationen bleiben vorerst erhalten; automatische Bereinigung ist bewusst noch nicht implementiert.
- Wenn atomare Pointer-Veröffentlichung nicht unterstützt wird, schlägt die Änderung fehl, statt einen unsicheren Fallback zu verwenden.
- Neue JVM-Testklasse liegt im Personal-Test-Source-Set: `app/src/testPersonal/java/de/firetvstick2k2/nebulastream/vault/VaultFileRegistryTest.kt`. Sie deckt Metadaten-Rundlauf, verschlüsselte Ablage, undurchsichtige Namen, Register/Remove und Eingabevalidierung ab.

### Altarchitektur / SAF
- Die alten NFAULT01-/SAF-Klassen wurden in diesem Schritt noch nicht gelöscht. Die aktuelle neue Personal-Vault-Activity bindet sie nicht ein; die alten Klassen liegen getrennt im Main-Source-Set.
- Vor einer Entfernung erfolgt eine Referenzprüfung über das gesamte Repository. Nur eindeutig ungenutzte, nicht mehr benötigte Altbausteine werden in einem separaten, kontrollierten Schritt entfernt. Bestehende Explorer-/Dateimanager-SAF-Funktionen bleiben unangetastet.

### Prüfstatus und Grenzen
- Code und Testdatei wurden vorbereitet; GitHub Actions muss nach dem Code-Commit automatisch laufen.
- Kein manueller Build, keine manuelle Action und keine Geräteprüfung gestartet.
- Die Registry ist noch nicht mit dem Dateiimport verbunden. Es existiert noch keine produktive Import-/MOVE-Transaktion und noch keine Dateiansicht.
- Der Index-Pointer wird bewusst fail-closed atomar ersetzt. Alte verschlüsselte Indexgenerationen werden aktuell nicht automatisch gelöscht.
- Ausschließlich `development`; `main`, Package/Application ID und geschützte Lizenz-/Aktivierungsbereiche bleiben unverändert.

### Nächste Schritte
1. Personal-Kotlin-Compile und Unit-Tests im automatischen CI-Lauf prüfen.
2. Registry mit einem transaktionalen verschlüsselten Dateiobjekt-Store verbinden.
3. Import mit Größen-/Namensprüfung, Staging, vollständiger Verifikation und sicherem MOVE-Verhalten implementieren.
4. Danach Lifecycle-/Fehlerpfade und Geräteprüfung durchführen.


## 57. Neue Tresor-Registry: CI vollständig grün und nächste Implementierungsschritte – 15.12.2026

### Verifizierter Branch- und Prüfstand
- Ausschließlich Branch `development`; vor diesem Dokumentationsupdate wurde geprüft, dass `development` exakt auf Commit `99ffef391c778708e45808eb5dccbfe896439418` stand.
- `main` bleibt unangetastet.
- Commit `99ffef391c778708e45808eb5dccbfe896439418`: `feat(vault): add encrypted metadata registry foundation`.
- GitHub Actions Run **#998**, ID `49460295149`, für genau diesen Commit: **completed / success**.
- Run-Link: https://github.com/music4ever2026-collab/Nebula2026/actions/runs/49460295149
- Job „Build and test“ vollständig erfolgreich. Erfolgreiche Schritte umfassen Unit-Tests, Android-API-26-Krypto-Kompatibilitätstest, Android-API-36-Krypto-Kompatibilitätstest, signierten Release-APK-Build, Vorbereitung der Edition-APKs und Veröffentlichung des NEBULA-Releases.
- Es wurde keine manuelle Action und kein manueller Build gestartet. Der Lauf wurde regulär durch den Code-Push ausgelöst.
- Ein grüner CI-Lauf ist kein Ersatz für die noch ausstehende Prüfung auf realer Hardware.

### In diesem Stand implementiert
1. **Verschlüsselter Metadatenindex**
   - Datei: `app/src/personal/java/de/firetvstick2k2/nebulastream/vault/VaultFileRegistry.kt`.
   - Blob-SHA: `987d9c0ce9b46fc1b6819ae89b32baa7d44463ad`.
   - Dateiname, MIME-Typ, Größe und Zeitstempel werden im AES-GCM-verschlüsselten Index gespeichert, nicht als Klartext-Metadaten.
   - Einträge erhalten zufällige UUIDs sowie zufällige, undurchsichtige Speichernamen mit Endung `.nvf`.
   - Indexänderungen werden als neue verschlüsselte Generation angelegt, anschließend entschlüsselt und validiert. Erst danach wird der Pointer `index.current` atomar ersetzt.
   - Der Pointer enthält nur die zufällige Generations-UUID. Wenn atomare Veröffentlichung nicht unterstützt wird, schlägt der Vorgang fail-closed fehl.
   - Alte verschlüsselte Indexgenerationen bleiben vorerst erhalten; automatische Bereinigung ist noch nicht implementiert.
   - Die Registry verwaltet ausschließlich Metadaten. Sie importiert, verschlüsselt oder löscht noch keine Nutzdateien.

2. **Registry-Tests**
   - Datei: `app/src/testPersonal/java/de/firetvstick2k2/nebulastream/vault/VaultFileRegistryTest.kt`.
   - Blob-SHA: `7eb216a7013a2f3ea05aec55414c713d3af336ec`.
   - Tests für verschlüsselten Metadaten-Rundlauf und Wiederöffnung, undurchsichtige Speichernamen, keine Klartextnamen/MIME-Typen in den verschlüsselten Indexdateien, Register-/Remove-Generationen und Eingabevalidierung.
   - Diese Tests liefen im erfolgreichen Run #998 mit.

3. **Vorhandene Kryptografie-Grundlage**
   - `VaultCryptoStore.kt`: zufälliger 256-Bit-Datenschlüssel, Passwort-Wrapping mit PBKDF2-HMAC-SHA256 (310.000 Iterationen), AES-256-GCM für einzelne Dateien, zufällige 96-Bit-Nonce, 128-Bit-Tag, 64-KiB-Streamingpuffer und Dateiname als AAD.
   - Entschlüsselte Dateien werden zunächst in eine temporäre Datei geschrieben und erst nach erfolgreicher GCM-Authentifizierung veröffentlicht.
   - Sitzungsschlüssel kann explizit geschlossen und im Speicher überschrieben werden.
   - Datei-SHA zum Zeitpunkt der letzten Prüfung: `b581097fbadbe6b4aafcda66544dfc4d86c9c64f`.

4. **Anmeldung und Biometrie**
   - `VaultAccessActivity` verwendet `FragmentActivity`, AndroidX BiometricPrompt und `BIOMETRIC_STRONG`.
   - Passwort bleibt immer der Fallback. Biometrie kann optional eingerichtet und später deaktiviert/aktiviert werden.
   - Biometrischer Schlüssel liegt nicht exportierbar im Android Keystore; Freigabe über BiometricPrompt/CryptoObject.
   - `FLAG_SECURE` ist gesetzt. Sitzungsschlüssel wird beim Verlassen/Lifecycle-Ende geschlossen.
   - Die Tresordatenablage ist unter `noBackupFilesDir/private_vault` vorgesehen.
   - Die neue Activity zeigt aktuell noch eine einfache Tresor-Start-/Einstellungsoberfläche und zählt Dateien im Verzeichnis; sie ist noch nicht mit Registry und Dateiobjektspeicher verbunden.
   - Hardware-/Geräteverhalten, insbesondere BiometricPrompt-Lifecycle und Keystore-Verhalten, muss weiterhin auf dem Gerät geprüft werden.

### Nächster Umsetzungsschritt – verbindliche Reihenfolge
1. **Verschlüsselten Dateiobjekt-Speicher implementieren**
   - Eine Nutzdatei wird unter ihrem zufälligen Registry-Speichernamen im app-internen Tresor abgelegt.
   - Keine Klartextdateien dauerhaft im Tresorverzeichnis.
   - Staging-Dateien und Fehlerbereinigung so gestalten, dass abgebrochene Importe keine Registry-Einträge oder scheinbar gültigen Dateien hinterlassen.

2. **Transaktionalen Import bauen**
   - Picker-Auswahl in einen privaten Staging-Bereich übernehmen.
   - Größe, Dateiname und MIME-Typ validieren; Größen-/Speichergrenzen und Fehlerfälle behandeln.
   - Nutzdatei verschlüsseln, vollständig verifizieren und erst danach den Registry-Eintrag atomar veröffentlichen.
   - Bei Fehlern Staging-/Teilobjekte bereinigen; niemals einen unvollständigen Eintrag als gültigen Tresorinhalt anzeigen.

3. **MOVE-Verhalten sicher umsetzen**
   - Benutzerwunsch bleibt ausdrücklich MOVE statt COPY.
   - Das Original darf erst gelöscht werden, nachdem die verschlüsselte Übernahme vollständig abgeschlossen, die Datei verifiziert und der Registry-Eintrag erfolgreich gespeichert wurde.
   - Löschen nur über die konkret ausgewählte Quelle/URI und nur mit tatsächlich gewährter Android-/SAF-Berechtigung.
   - Wenn der Provider die Löschung verweigert oder nicht unterstützt, Original behalten und klar melden, dass die Datei sicher übernommen wurde, die Quelle aber nicht entfernt werden konnte.
   - Niemals bei unvollständiger oder fehlgeschlagener Übernahme die Quelle löschen.

4. **Tresor-Oberfläche anschließen**
   - Registry-Einträge statt bloßer Verzeichniszählung anzeigen.
   - Import aus dem vorhandenen read-only Picker starten.
   - Danach kontrollierte Export-/Entfernen-Funktionen ergänzen.
   - Bild-/Videobetrachter erst nach stabiler Speicherung und Import implementieren; Videos standardmäßig stumm.

5. **Sicherheits- und Fehlerprüfungen ergänzen**
   - Rundlauf, falsches Passwort, manipulierte/abgeschnittene Chiffretexte, große Dateien, Speicherknappheit, Abbruch während jeder Transaktionsphase und beschädigter Index.
   - Prüfen, dass ein fehlgeschlagener Import weder Quelle löscht noch einen gültigen Registry-Eintrag vortäuscht.
   - Danach reale Geräteprüfung auf dem Android-16-Gerät: kleine Datei, mehrere Bilder, größere Videodatei, Abbruch, erneutes Öffnen, Minimieren/Sperren und MOVE-Löschberechtigung.

### Altarchitektur / Aufräumen
- Alte NFAULT01-/SAF-Containerklassen wurden noch nicht entfernt.
- Vor einer Entfernung vollständige Repository-Referenzprüfung durchführen. Nur nachweislich ungenutzte Tresor-Altkomponenten kontrolliert entfernen.
- Explorer-/Dateimanager-SAF-Funktionen dürfen nicht beeinträchtigt werden.
- Bestehende alte Container müssen nicht migriert werden: Benutzerentscheidung war, die alte externe Containerarchitektur für den neuen Tresor nicht fortzuführen; die bisherigen Inhalte waren Kopien und ein Datenumzug ist nicht erforderlich.

### Verbindliche Projektregeln
- Nur `development`; niemals `main` ändern, außer der Benutzer sagt ausdrücklich „Please overwrite Main“.
- Vor jeder Codeänderung aktuellen Branch-HEAD und SHA jeder betroffenen Datei erneut abrufen.
- Package/Application ID `de.firetvstick2k2.nebulastream` unverändert lassen.
- Lizenzsystem, TSL1, Licence Studio, Product Claim und Topf-Secret-Admin-Activation nicht ändern.
- Ephemeriden-Engine nicht anfassen.
- Keine manuellen GitHub Actions oder Builds starten; Pushes lösen den regulären Workflow aus.
- Niemals grüne Builds, bestandene Tests oder Geräteprüfungen behaupten, ohne sie tatsächlich verifiziert zu haben.
- Vault bleibt bewusst deutschsprachig; die übrige App-Lokalisierung bleibt unberührt.
- `docs/PRIVATE_VAULT_HANDOFF.md` nach jedem wesentlichen Umsetzungsschritt aktuell halten.

### Startanweisung für den nächsten Chat
Bitte zuerst diese Übergabe vollständig lesen und den aktuellen Stand von `development` samt HEAD-SHA prüfen. Danach die nächste Implementierung – den transaktionalen verschlüsselten Dateiobjekt-Speicher – vorbereiten. Noch keine Quelle löschen und keine Altarchitektur entfernen, bevor der neue Importpfad vollständig verifiziert ist.
