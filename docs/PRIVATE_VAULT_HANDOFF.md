

## 26. SAF-Speichertest auf echtem Gerät – 13.12.2026

- Isolierter Debug-Speichertest auf dem Samsung SM-S908B durchgeführt. Der Test legt ausschließlich eine neue Wegwerfdatei über ACTION_CREATE_DOCUMENT an und prüft rw-Schreibzugriff, Positionsschreiben/Überschreiben, FileChannel.force(true), Schließen/erneutes Öffnen und Bytevergleich über 65.536 Bytes.
- Beide vom Benutzer angelegten Testdateien bestanden den Test. Android erzeugte für den zweiten Lauf automatisch den Namen nebula-vault-saf-test (1).bin.
- Benutzer löschte die zuletzt ausgewählte Datei (mit (1)); die erste Datei blieb erhalten. Dies bestätigt die gewünschte gezielte Löschsemantik: ausschließlich die aktuell ausgewählte Datei wird gelöscht, andere Dateien bleiben unangetastet.
- Verbindliche Vault-Anforderung: Löschvorgang nur für den konkret ausgewählten Container; vor Löschen eines echten Tresors Bestätigung mit Dateiname; keine Sammellöschung ohne ausdrückliche Auswahl und Bestätigung.
- Grenzen: force(true) wurde akzeptiert, beweist aber keine atomaren Commits oder physische Dauerhaftigkeit bei Stromausfall. Crash-Recovery ist separat zu prüfen. Der Test gilt nur für den konkret ausgewählten Provider.
- Debug-Tester-UI wurde präzisiert: Button „Ausgewählte Testdatei löschen“ und Hinweis, dass andere Testdateien unberührt bleiben. Die Activity verwaltet nur die zuletzt in der Sitzung ausgewählte URI; frühere Dateien können manuell im Dateimanager entfernt werden.
- Run #908 (ID 49053115516, Commit c128c729ed3cd308a5b10035c4ff3b972b661dbc) vollständig SUCCESS. Nach der UI-Klarstellung wurde Commit 048d70049f0bbe5a5226d857cb4c1e112dc10394 erstellt; Run #910 ist zum Zeitpunkt dieser Notiz noch in progress.

### Nächste Schritte
1. Run #910 vollständig prüfen.
2. Als nächsten isolierten Schritt Crash-Recovery/Commit-Slots spezifizieren und nur mit Wegwerfdateien testen.
3. Vor produktivem Storage-Backend klären, wie atomare Slot-Updates und sichere Recovery auf dem konkreten Provider erreicht oder fail-closed abgelehnt werden.
4. Keine Produktions-Vault-Klassen und keine Laufzeit-Kryptobibliotheken vor Sicherheitsreview.
