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
