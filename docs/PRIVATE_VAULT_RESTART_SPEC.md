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

## Neue Speicherarchitektur

- Keine externen .nfault-Container und keine SAF-Containerverwaltung als Grundlage der neuen Version.
- Dateien werden in einem dedizierten, app-internen privaten Tresorverzeichnis abgelegt.
- Arbeits-/Vorschaudateien bleiben ebenfalls im privaten App-Speicher und werden beim Sperren bzw. Beenden der Sitzung bereinigt.
- Keine automatische Veröffentlichung in Android MediaStore/Galerie.
- Keine Sicherung der eigentlichen Tresordateien über Android-App-Backups.
- Screenshots und Bildschirmaufnahmen im Tresor durch FLAG_SECURE verhindern.
- Wichtig für die Produktkommunikation: App-interner Speicher nutzt Androids App-Sandbox und Geräteschutz. Das ist nicht dasselbe wie eine zusätzliche dateiweise AES-Verschlüsselung. Keine stärkere Verschlüsselung behaupten, solange sie nicht implementiert ist.

## Sitzungs- und Medienregeln

- Beim Verlassen/Minimieren wird die private Sitzung gesperrt und sensible Ansichten werden geschlossen.
- Temporäre Klartextdateien und temporäre Schlüssel-/Passwortkopien werden nach Möglichkeit überschrieben und entfernt.
- Bilder und Videos erhalten eigene Ansichten.
- Videos starten standardmäßig stumm.
- Quelldateien außerhalb des Tresors werden erst nach erfolgreichem Import und Verifikation gelöscht, wenn die Aktion ausdrücklich als Verschieben ausgeführt wird. Bei jedem Fehler bleiben Quellen erhalten.

## Implementierungsreihenfolge

1. Alt-Activity und alte Containerkopplung kontrolliert ablösen; neue Authentifizierungszustände und Passwort-Setup einführen.
2. Optionale Biometrie-Einrichtung direkt nach dem Passwort-Setup sowie Einstellungs-Schalter implementieren.
3. Privates, nicht in Backups aufgenommenes Tresorverzeichnis und robuste Dateiregistrierung einführen.
4. Dateiimport mit Größen-/Namensprüfung, atomarer Veröffentlichung und sicherem MOVE-Verhalten implementieren.
5. Bildansicht, Videowiedergabe (stumm beim Start) und Dateiansicht ergänzen.
6. Sitzungssperre, Lifecycle, Screenshot-Schutz und Fehler-/Abbruchpfade testen.
7. Alle UI-Texte in sämtlichen unterstützten Sprachen ergänzen.

## Abnahmekriterien

- Erste Einrichtung fragt immer zuerst nach einem Passwort.
- Danach erscheint genau einmal die optionale Biometrie-Frage.
- Biometrie kann abgelehnt, später aktiviert und später deaktiviert werden.
- Passwortzugang funktioniert unabhängig von der Biometrie-Einstellung.
- Nach App-Neustart ist die Einstellung korrekt erhalten.
- Tresordateien sind nicht über Galerie/MediaStore sichtbar und nicht Teil von App-Backups.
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
