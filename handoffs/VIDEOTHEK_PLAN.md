# NEBULA Android – Videothek

Stand: 24.12.2026 | Status: geplant, nicht implementiert

## Vereinbarter Umfang
- [x] Konzept abgestimmt: lokale Videothek nach Vorbild des integrierten eBook-Regals.
- [ ] Neuer Knopf „Videothek“ unter DivX; separates Vollbildfenster mit Filmregalen.
- [ ] Einzelne Filme, Mehrfachauswahl und ganze Ordner hinzufügen.
- [ ] Vorhandene Cover erkennen; manuelle Coverzuweisung und bearbeitbare Filmtitel.
- [ ] Cover antippen: integrierten Videoplayer öffnen; Wiedergabeposition speichern.
- [ ] Sortierung nach Titel, Hinzufügedatum und zuletzt angesehen.
- [ ] Eigene Regale erstellen, umbenennen und löschen; Filme verschieben und mehreren Regalen zuordnen.
- [ ] Automatische Regale „Alle Filme“ und „Weiterschauen“.
- [ ] Einträge entfernen, ohne Originaldateien zu löschen. Keine Duplikation der Videos; lokale Metadaten und Cover verwalten. Offlinebetrieb ohne Cloud-Zwang.

## Umsetzung und Stabilität
- [ ] Nach Abschluss der aktuellen Explorer-Stabilitätstests vorhandenen eBook-Reader, DivX-Player und Speicherzugriffe prüfen und geeignete Komponenten wiederverwenden.
- [ ] Persistente Dateireferenzen, fehlende/verschobene Dateien, Cover-Speicher und Berechtigungen berücksichtigen.
- [ ] Statische Prüfung, anschließend Build und Gerätetest durch den Nutzer.

## Dokumentation
- [x] Neue Idee als separates Planungspaket auf development dokumentiert; main bleibt unverändert.
- Keine Programmänderung, kein manuell gestarteter Build oder Hardwaretest. Ein Push kann automatisch CI auslösen.

## Android – Umsetzung 25.12.2026
- [x] Windows-Videothek #122 grün (476 öffentliche +91 Personal-Prüfungen, vier Windows-Builds). Android bleibt separate Implementierung.
- [x] Lokaler Android-Metadatenkern NebulaMovieLibrary: explizite content-URI-Referenzen mit Name/Größe/Änderungszeit, keine Videodateien kopieren; maximal 5000 Filme, 128 Regale, 32 Zuordnungen je Film, 8 MiB Index und 8 MiB manuell gewähltes Cover; eindeutige Titel/Suche/Sortierung, eigene Regale, „Weiterschauen“, sichere Neuverknüpfung setzt Position zurück, tatsächlicher Player wird später angebunden. Atomare JSON-Speicherung, defekter Index wird nicht überschrieben; Originaldateien werden nie geöffnet oder gelöscht vom Metadatenkern. Neun synthetische Unit-Tests (keine echten Nutzerdateien).
- [ ] Folge-CI, dann DivX-Knopf und Holz-Filmregal mit Cover, explizite Einzel-/Mehrfach-/Ordnerwahl (vorhandene MediaStore-Referenzen bzw. Dokumentberechtigung), geprüfte Identität/fehlende Dateien, dieselbe Media3-/LibVLC-Wiedergabe und tatsächlicher Resume-Checkpoint; reale Android-Geräteprüfung offen.
- [x] Release-Text an öffentlichen GitHub-Status angepasst (Share und Personal sind auf Wunsch Andre öffentlich). Kein Signatur-, Paket-ID-, Lizenz- oder Main-Wechsel.

- [x] #1477 verifiziert: Share- und Personal-Unit-Tests erfolgreich, beide signierten APKs gebaut und im öffentlichen Release veröffentlicht (neun neue Metadatenkern-Tests). Keine reale Geräteprüfung.
- [x] Android-Filmregal: eigener Vollbild-Inhaltsbereich unter DivX mit Zurück, Holzoptik, adaptive Karten (24 pro Seite), Filter Alle/Weiterschauen/eigene Regale, Suche und drei Sortierungen. Explizite Mehrfach-Dokumentauswahl mit persistenter Leseberechtigung, Auswahl aus vorhandener MediaStore-Videoliste, ganze indizierte Ordner samt Unterordner; keine Originalkopien. Film-/Regalnamen und Mehrfachzuordnung, Entfernen und Neuverknüpfen nach Bestätigung. Fehlender/veränderter Inhalt wird markiert und vor Wiedergabe erneut identifiziert. Manuelle Cover und exakt titelgleiche lokale MediaStore-Sidecars aus demselben Verzeichnis, sofern Android den Zugriff bereits erlaubt; 8 MiB / 4096 Pixel / 16 MP begrenzt, einzeln sequenziell dekodiert, kein Vorschaubild-Cache. Ohne Fotoberechtigung manuelle Coverwahl nutzbar. Kleine Seitenzahl, kein Abfragen aller Cover. Derselbe DivX-Player (Media3/LibVLC), tatsächliche Positionsdaten ausschließlich bei bekannter Dauer/realem Wiedergabestatus, 15s Snapshot und Kern-30s-Schreibschwelle, Abschluss/Verlassen mit begrenzter serialisierter Hintergrundwarteschlange; keine Live-Verläufe in privaten Bereichen verändert. 26 neue Schlüssel in allen zehn Sprachkatalogen. Unveränderte Paket-ID, Signatur, Lizenzsystem und Main.
- [ ] Folge-CI, tatsächlicher Test auf S22 (Import/Dokumentberechtigungen, Filmregal/Cover, verschiedene Codecs, Media3/LibVLC Resume, Quer-/Hochformat). Keine automatische Geräteprüfung.
