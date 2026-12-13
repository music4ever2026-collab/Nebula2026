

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
