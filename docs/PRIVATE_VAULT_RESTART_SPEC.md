# NEBULA Private Vault – Neustart-Spezifikation

Stand: 15.12.2026
Zielbranch: development
Ausgangsstand: ce487f289b55bafb9e44b6a6bd343d537a38d4fe

## Verbindliche Produktentscheidung

- Bei der ersten Einrichtung legt der Benutzer ein persönliches Tresor-Passwort fest und bestätigt es.
- Direkt danach fragt NEBULA, ob zusätzlich Fingerabdruck/Biometrie zum Entsperren verwendet werden soll.
- Die Biometrie ist optional. Ablehnen darf die Einrichtung und Nutzung des Tresors nicht blockieren.
- Das Passwort bleibt jederzeit als alternative Anmeldemethode erhalten.
- In den Tresor-Einstellungen gibt es einen dauerhaft gespeicherten Ein/Aus-Schalter für Biometrie.
- Das Deaktivieren der Biometrie darf das Passwort oder die Tresordaten nicht verändern.
- Der versteckte Einstieg bleibt bei sechs Berührungen oben rechts im Explorer.
- Nach dem Einstieg wird abhängig von der Einstellung Passwort oder Biometrie angeboten. Ein Passwort-Fallback bleibt erreichbar.
- Android BiometricPrompt mit starker Biometrie verwenden. Android stellt Apps keine verlässliche API bereit, um auf jedem Gerät ausschließlich den Fingerabdruck statt anderer starker Biometrie zu erzwingen; die konkrete Systemauswahl hängt vom Gerät ab.

## Neue Speicherarchitektur – portable Einzeldatei

- Der dauerhafte Tresor ist genau eine eigenständige, verschlüsselte Containerdatei an einem vom Benutzer gewählten Ort im gemeinsam zugänglichen Speicher.
- Standardmäßig kann der Benutzer im vorhandenen Explorer unter /storage/emulated/0 arbeiten; der tatsächliche Ordner ist nicht fest verdrahtet.
- Die Datei muss nach vollständigem Dismount mit dem normalen Datei-Explorer verschoben werden können. Danach wird sie am neuen Ort in Nebula erneut ausgewählt und eingebunden.
- Der Container darf weder vom ursprünglichen Pfad noch von app-internen dauerhaften Daten oder einer gespeicherten SAF-URI abhängen.
- Die fünf Explorer-Speicherplätze sind nur Verknüpfungen/zuletzt verwendete Container, nicht der eigentliche Speicher.
- Containerinhalt, Dateinamen und Metadaten werden verschlüsselt. Außerhalb des Containers erscheinen keine Klartextinhalte oder Galerie-Vorschauen.
- Passwortschutz und authentifizierte Verschlüsselung sind verpflichtend. Ziel ist alltagstauglicher Privatsphärenschutz, keine überdimensionierte Hochsicherheitsarchitektur.
- Maximalgröße pro Container: 10 GiB.
- Android SAF dient zum Erstellen und Auswählen der Containerdatei. Providerfähigkeiten wie Truncate, Seek, Rewrite oder atomare Ersetzung dürfen nicht vorausgesetzt werden.
- Ein fehlgeschlagenes Update darf den bisherigen gültigen Container nicht zerstören. Wenn ein Provider keine sichere Aktualisierung erlaubt, muss ein neuer Container unter neuem Namen erstellt und verifiziert werden, bevor der Benutzer die alte Datei manuell ersetzt.
- noBackupFilesDir/private_vault ist nicht länger der dauerhafte Tresorspeicher. App-interne Ablage ist nur für kurzlebige Sitzungs-/Arbeitsdaten zulässig.

## Mount-/Dismount-Lebenszyklus

1. Erstellen: Zielordner auswählen und eine neue Containerdatei exklusiv anlegen; niemals still überschreiben.
2. Einbinden: vorhandene Containerdatei aus beliebigem Ordner auswählen und Passwort prüfen.
3. Geöffnet: temporäre entschlüsselte Arbeitsdaten nur in einer privaten Sitzung halten; keine dauerhafte Klartextablage.
4. Dismount: Medienansichten und Handles schließen, Sitzungsschlüssel entfernen und temporäre entschlüsselte Daten bestmöglich löschen.
5. Verschieben: erst nach erfolgreichem Dismount mit dem normalen Datei-Explorer.
6. Wieder einbinden: dieselbe Datei am neuen Ort neu auswählen; keine Abhängigkeit von alter URI oder altem Pfad.

## Sitzungs- und Medienregeln

- Beim Verlassen/Minimieren wird die private Sitzung gesperrt und sensible Ansichten werden geschlossen.
- Temporäre Klartextdateien und temporäre Schlüssel-/Passwortkopien werden nach Möglichkeit überschrieben und entfernt.
- Bilder und Videos erhalten eigene Ansichten.
- Videos starten standardmäßig stumm.
- Quelldateien außerhalb des Tresors werden erst nach erfolgreichem Import und Verifikation gelöscht, wenn die Aktion ausdrücklich als Verschieben ausgeführt wird. Bei jedem Fehler bleiben Quellen erhalten.

## Implementierungsreihenfolge

1. Vorhandene NFAULT01-Container- und SAF-Klassen vollständig auditieren; Datenfluss, Referenzen, Limits und Fehlerpfade dokumentieren.
2. Portable Containerdatei in der Personal-Vault-Activity integrieren: Erstellen, vorhandene Datei auswählen, Passwortauthentifizierung und Dismount.
3. Dismount-Lifecycle absichern: Schlüssel schließen, offene Medien/Dateihandles schließen und temporäre entschlüsselte Sitzung bereinigen.
4. Sichere Containeraktualisierung implementieren. Bestehende gültige Containerdatei bei Providerfehlern niemals truncieren oder verlieren; notfalls neue Datei erstellen und verifizieren.
5. Import/MOVE: Quelle erst nach vollständigem Schreiben, Read-back, kryptografischer Verifikation und bestätigtem Container-Update löschen.
6. Export und kontrolliertes Entfernen ergänzen.
7. Explorer-Dateiansichten und Medienwiedergabe integrieren; Videos starten stumm.
8. Fehler-/Abbruchpfade, große Dateien, 10-GiB-Grenze, falsches Passwort, beschädigte Container, Providerwechsel, Dismount, Verschieben und erneutes Einbinden prüfen.
9. Neue UI-Texte der Private-Vault-Oberfläche ausschließlich auf Deutsch ergänzen. Bestehende Übersetzungen der übrigen NEBULA-App bleiben unverändert.

## Abnahmekriterien

- Erste Einrichtung fragt immer zuerst nach einem Passwort.
- Danach erscheint genau einmal die optionale Biometrie-Frage.
- Biometrie kann abgelehnt, später aktiviert und später deaktiviert werden.
- Passwortzugang funktioniert unabhängig von der Biometrie-Einstellung.
- Nach App-Neustart ist die Einstellung korrekt erhalten.
- Der portable Container ist eine einzelne verschlüsselte Datei an frei wählbarem Ort und enthält keine außerhalb sichtbaren Klartextnamen oder Vorschauen.
- Nach Dismount kann die Datei außerhalb der App verschoben und am neuen Ort erneut eingebunden werden.
- Dauerhafte Tresordaten liegen nicht in app-internem Speicher.
- Minimieren/Verlassen sperrt den Tresor und schließt private Medienansichten.
- Kein Original wird vor erfolgreicher Importverifikation gelöscht.
- Keine Änderung an Package/Application ID oder Lizenz-/Aktivierungssystem.

## Schutzregeln

- Ausschließlich development; main bleibt unangetastet.
- Package/Application ID bleibt de.firetvstick2k2.nebulastream.
- Lizenzsystem, TSL1, Licence Studio, Product Claim und Topf-Secret-Admin-Activation bleiben unangetastet.
- Vor jeder Dateiänderung Branch-HEAD und Blob-SHA neu abrufen.
- Keine manuellen GitHub-Actions-/Build-Starts.
- Build-, Test- und Geräteergebnisse nur nach tatsächlicher Prüfung melden.


## Sprache der Vault-Oberfläche

Die eigenständige Private-Vault-Oberfläche ist ausschließlich deutsch. Dafür werden keine neuen Vault-Übersetzungen in den übrigen Sprachressourcen gepflegt. Die übrige NEBULA-App behält ihre vorhandenen Übersetzungen unverändert.
