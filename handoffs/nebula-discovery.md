# Nebula Discovery – Dokumentationen zuerst

## Produktziel
Nebula Discovery baut zuerst eine große, deutschsprachige Dokumentationsbibliothek auf. Live-TV, Filme und Serien bleiben nachrangige Erweiterungen. Discovery ist eine Such- und Katalogschicht; Inhalte werden nicht gehostet und DRM-/Bezahlschranken werden nicht umgangen.

## Bereits integriert (erste Ausbaustufe)
- Eigener Compose-Bildschirm NebulaDiscoveryScreen.
- Einstieg aus dem Nebula-Startbildschirm.
- MediathekViewWeb-Suche über POST https://mediathekviewweb.de/api/query.
- Suche in Titel, Thema, Beschreibung und Sender; Sortierung nach neuesten Treffern.
- Mindestdauer 20 Minuten als grober Dokumentationsfilter.
- Titel, Thema, Beschreibung, Sender und Videostream-Link werden angezeigt.
- Pro Treffer ein schneller HTTP-/HLS-Erreichbarkeitstest.
- Direkte Wiedergabe im bestehenden Media3-Player.
- Treffer können in die aktive Playlist übernommen werden; bei leerer Bibliothek wird eine Discovery-Playlist angelegt.

## Quellen- und Datenregeln
- MediathekViewWeb: öffentliche Such-API; Suchresultate enthalten direkte Video-URLs, sofern der Sender sie bereitstellt. HLS-Links können vorkommen.
- DOKsite: als nächste Katalogquelle integrieren. Die offene API bietet eine Mediathekenumschau-Suche und Mediainfo-Endpunkte. DOKsite verlangt Quellenangabe/Verlinkung und maximal eine Abfrage pro Minute; Antworten daher cachen.
- Sender-/Mediathekseiten bleiben Rechteinhaber der Videos. Nebula speichert Metadaten und Links, nicht fremde Videodateien.
- Keine DRM-Umgehung, keine Umgehung von Login-/Geo-/Bezahlschranken. Geo-Blockaden oder abgelaufene URLs als nicht verfügbar kennzeichnen.
- Stream-Schnelltest ist nur eine Vorprüfung. Ein HTTP-Erfolg oder lesbare HLS-Masterplaylist beweist nicht, dass die komplette Sendung abspielbar ist. Später Media3-Kurztest mit begrenzter Testdauer ergänzen.

## Nächste Schritte
1. DOKsite Mediathekenumschau anbinden und Quelle/Originalseite sichtbar machen.
2. Sprach- und Genreerkennung verbessern; deutschsprachige Inhalte priorisieren und Unsicherheiten kenntlich machen.
3. Metadaten/Ergebnisse lokal mit Room speichern; Dubletten anhand normalisierter Titel + Quelle/URL erkennen.
4. Kategorien und Filter (Natur, Geschichte, Zeitgeschichte, Weltraum, Technik, Medizin, Gesellschaft, Ozeane, True Crime).
5. Paging und Suchhistorie; keine aggressiven oder dauernden Quellabfragen.
6. Media3-Probe für HLS/MP4 mit Codec-/Audio-/Untertitel-Erkennung.
7. Defekte Links mit Zeitstempel und Fehlergrund markieren; nicht automatisch endgültig löschen.
8. Export ausgewählter Fundstücke als separate M3U-Playlist.

## Testhinweise
- Build und Unit-Tests über .github/workflows/android.yml prüfen.
- Live-API-Tests nicht als deterministische Unit-Tests ausführen; Parser und Mapping mit gespeicherten anonymisierten JSON-Fixtures testen.