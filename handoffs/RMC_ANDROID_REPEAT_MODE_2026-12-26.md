# Android – Musikplayer: Wiederholungsmodus (26.12.2026)

- [x] Fehleranalyse: Die Player-Listener wurden vor der Wiederherstellung registriert. Timeline- und Positionsereignisse konnten gespeicherte Repeat-/Shuffle-Einstellungen beim Laden der Warteschlange überschreiben. Eine leere Warteschlange löschte zusätzlich sämtliche Einstellungen.
- [x] Wiederholungsmodus (Aus / Alle / Ein Titel) und Zufallsmodus werden in vorhandenen Preference-Schlüsseln unabhängig von der Queue gespeichert und vor den Listenern wiederhergestellt.
- [x] Bei leerer Queue werden nur Queue, Index und Position entfernt. Kein erzwungener Modus, keine automatische Wiedergabe beim Neustart, keine Änderung an Musikdateien, Bibliothek, App-ID, Signatur oder Windows.
- [x] Statische Prüfung des Git-Quellstands und gezielter Service-Änderung.
- [ ] Automatischer GitHub-Build Share/Personal prüfen.
- [ ] Gerätetest: Musik starten, Repeat „Ein Titel“ wählen, App/Service vollständig beenden, neu öffnen. Modus muss erhalten bleiben; alte Queue pausiert. Jeweils „Alle“, „Aus“ und Zufall wiederholen. Auch bei leerer Queue erneut starten und neue Playlist auswählen. 

Nur Development; Main bleibt unverändert. Ausgangscommit 6e7bf168aefb117c93fc06343f3c1cce02d27d99.
