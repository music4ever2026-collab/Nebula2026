# NEBULA Stream – Entwicklungs-Handoff (09.12.2026)

## Verbindliche Projektregeln

- Repository: `music4ever2026-collab/Nebula2026`
- Ausschließlich auf Branch `development arbeiten.
- `main` bleibt unangetastet.
- Android Application ID bleibt unverändert: `de.firetvstick2k2.nebulastream`.
- Geschützte Bereiche nicht ohne ausdrückliche Zustimmung ändern:
  - Lizenzsystem, TSL1, Licence Studio, Product Claim und Topf-Secret-Admin-Activation
  - Ephemeriden-Engine
- Vor jeder Dateiänderung den aktuellen Stand und Blob-SHA abrufen; Updates mit genau diesem SHA ausführen.
- Änderungen bündeln und unnötig viele CI-Läufe vermeiden.
- Nach JEDEM Commit ausschließlich den GitHub-Actions-Run-Link mitteilen (keine Commit-Links). Wenn noch kein Run ausgelöst wurde, ausdrücklich sagen. Run-Nummer und Status nur nennen, wenn tatsächlich geprüft.
- Keine Build-/Test-Erfolge behaupten, ohne sie verifiziert zu haben.
- Keine Release-1.0-Freigabe ohne ausdrückliche Zustimmung.

## Aktueller Repository-Stand

- Letzter bekannter Branch-Head auf `development`: `c92fb2f6fa7b551f9a2e18dd3e1033d559bc60dc`
- Letzter Commit: `Fix tablet navigation and MP3 scrolling`
- Letzter bekannter Actions-Lauf: Run #593, Status beim letzten Abruf `queued`.
- Actions-Übersicht: https://github.com/music4ever2026-collab/Nebula2026/actions
- Direkter Run-Link #593: https://github.com/music4ever2026-collab/Nebula2026/actions/runs/48196184017

## Zuletzt umgesetzt / bereits getestet

### Explorer und Speicherzugriff
- Direkter Zugriff auf `/storage/emulated/0` wird versucht.
- SAF-Fallback bleibt verfügbar; manuelle Auswahl des Speicherorts ist möglich.
- Nutzer hat auf seinem Huawei-Tablet bestätigt: Ordner werden angezeigt, Unterordner lassen sich öffnen und Inhalte werden korrekt dargestellt.
- Dieses funktionierende Verhalten erhalten und nicht ohne Grund umbauen.

### Erststart-Berechtigungen
- Runtime-Berechtigungen werden beim ersten Start angefordert.
- Nutzer hat auf seinem Samsung-Gerät bestätigt, dass direkt nach dem Start die zwei relevanten Berechtigungen (Mikrofon und Speicher) angefordert wurden.
- Keine unnötigen Berechtigungen hinzufügen.

### Radio Browser
- Server-/Mirror-Ermittlung wurde dynamisiert; neben den bekannten Endpunkten werden weitere Radio-Browser-Mirrors aufgelöst und ausprobiert.
- Ein Sender (1LIVE) ließ sich zwischenzeitlich abspielen; das Problem betraf vor allem die Suche/Server-Erreichbarkeit.
- Die dynamische Fallback-Änderung ist eingebaut, aber die dauerhafte Funktion muss im Alltag weiter beobachtet werden.

## Aktuell zu testen

### Navigation und MP3-Player im Querformat
- Nutzer meldete, dass im Querformat auf der Seite „Aktuell“ die untere Navigation fehlte.
- Im MP3-Player war der untere Bereich abgeschnitten und nicht erreichbar.
- Die Probleme traten sowohl auf dem Tablet als auch auf dem Smartphone im Querformat auf; es handelt sich also nicht nur um einen Tablet-Sonderfall.
- Letzter Commit hat die Landscape-Ausblendung der Bottom-Navigation entfernt und vertikales Scrollen im MP3-Player ergänzt.
- **Noch kein Nutzer-Testresultat für diesen neuesten Build dokumentiert.** Auf Smartphone und Tablet im Querformat testen lassen, bevor weitere Änderungen erfolgen.

## Offene NEBULA-Aufgaben / nächste Entwicklungsschritte

1. **MP3-Übersetzung vervollständigen**
   - Nutzer hatte bestätigt, dass der Sprachwechsel inzwischen funktioniert.
   - Im MP3-Bereich waren aber noch deutsche Texte sichtbar, konkret „Noch kein Titel ausgewählt“.
   - Alle MP3-Player-Texte auf String-Ressourcen/Übersetzungsabdeckung prüfen und in den unterstützten Sprachen vervollständigen.
   - Sprachwechsel in MP3-Player, Internet-Radio und den relevanten Ansichten testen.

2. **Querformat-Fixes verifizieren**
   - Bottom-Navigation auf „Aktuell“ prüfen.
   - MP3-Player bis zum unteren Bereich scrollen können.
   - Smartphone und Huawei-Tablet getrennt testen; Hochformat darf nicht regressieren.

3. **Radio-Browser-Suche stabilisieren**
   - Wiederholte Suchanfragen testen, nicht nur den ersten erfolgreichen Aufruf.
   - Bei Serverfehlern nachvollziehbare Fehlermeldung und robuste Mirror-Fallbacks beibehalten.
   - Stream-Wiedergabe darf durch Suchfehler nicht beeinträchtigt werden.

4. **Tablet-Oberfläche behutsam nacharbeiten**
   - Kleinere Layout-/Abstandsverbesserungen für große Displays erst nach den aktuellen Querformat-Tests.
   - Bestehende Video- und IP-Stream-Wiedergabe auf dem Huawei AGS3K-W09 (EMUI 10.1.0 / Android 10) unbedingt erhalten; Nutzer bestätigte, dass diese dort gut funktioniert.

5. **Share- und Personal-Edition weiter absichern**
   - Zwei APK-Ausgaben: Share Edition und Personal Edition.
   - Viking- und DJane-Skins gehören nur in die Personal Edition, nicht in die Share Edition.
   - Asset-Inhalte und Build-Artefakte beider Varianten prüfen.
   - Alte Build-Artefakte/Assets so verwalten, dass GitHub-Speicher nicht unnötig vollläuft.

6. **MP3-/Internet-Radio-Skin und Visualisierung**
   - Bass-reaktive Nebula-Skin-Grafik für MP3 und Internet-Streams weiterführen.
   - Vollbilddarstellung ohne störende Linien; Text und Uhr müssen lesbar bleiben und dürfen nicht überdeckt werden.
   - Vorhandene Viking-/DJane-Skins und Share-Edition-Ausschluss beachten.

7. **About-/Lizenzanzeige und Release-Vorbereitung**
   - About-Menü und Lizenzanzeige prüfen.
   - Release 1.00 erst nach Abschluss und Nutzerfreigabe der offenen Tests/Fixes.

## Nicht Teil der NEBULA-Codearbeit

- Die aktuelle Untersuchung mit PCAPdroid betrifft das Verhalten der externen Addis Media Network (AMN)-App, wenn eine Paketaufzeichnung gestartet wird.
- Beobachtung des Nutzers: Ohne aktive PCAPdroid-Aufzeichnung startet Addis Media Network und der Stream läuft; sobald die Aufzeichnung beginnt, bricht die Verbindung ab bzw. Addis meldet ein Internetproblem.
- AVG VPN ist laut Nutzer ausgeschaltet. Dieses externe App-/Capture-Verhalten ist kein bestätigter Fehler in NEBULA und soll nicht als NEBULA-Aufgabe verbucht werden.
- Die Addis-Media-Network-App/deren Stream ist ein separates Thema und nicht mit NEBULA-Streaming gleichzusetzen.

## Arbeitsweise für die nächsten Schritte

- Zuerst offenen CI-Lauf #593 prüfen und anschließend den neuesten Querformat-Build vom Nutzer testen lassen.
- Danach die MP3-Übersetzung gezielt vervollständigen und verwandte Sprachressourcen in einem gebündelten Commit korrigieren.
- Nach jedem Commit direkt den Actions-Link posten; keine Commit-Links.
- Keine Änderungen an geschützten Komponenten und keine Änderungen an `main`.
