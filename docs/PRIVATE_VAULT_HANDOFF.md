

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
1. Run für den Test-Commit vollständig abwarten und alle Unit-Tests prüfen.
2. Bei grünem Lauf Ergebnisse dokumentieren.
3. Danach erst einen separaten Android-/SAF-Fehlertest entwerfen, ohne echte Container zu verwenden.
4. Keine Produktionsimplementierung, bevor Format- und Storage-Sicherheitsreview abgeschlossen sind.
