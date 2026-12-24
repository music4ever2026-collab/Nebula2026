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
