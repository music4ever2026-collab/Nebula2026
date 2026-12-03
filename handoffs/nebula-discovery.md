# Nebula Discovery – Dokumentationen zuerst

## Produktziel
NEBULA Discovery wird eine große, deutschsprachige Mediathek-Such- und Katalogschicht für lange Dokumentationen, Reportagen, Wissenschaft, Mystery, UFO/UAP, Geister, Area 51, Geschichte, Natur, Technik sowie perspektivisch Filme und Serien. Die Mindestdauer von 20 Minuten bleibt ausdrücklich bestehen; kurze Clips sind nicht das Ziel. Kategorien und freie Suche stehen im Vordergrund, keine Sortierung nach Sendern. Inhalte werden nicht gehostet; Discovery vermittelt nur legale Fundstellen und Streams. DRM-/Login-/Geo-/Bezahlschranken werden nicht umgangen.

## Bereits integriert (erste Ausbaustufe)
- Eigener Compose-Bildschirm NebulaDiscoveryScreen.
- Einstieg aus dem Nebula-Startbildschirm.
- MediathekViewWeb-Suche über POST https://mediathekviewweb.de/api/query.
- Suche in Titel, Thema, Beschreibung und Sender; Sortierung nach neuesten Treffern.
- Mindestdauer 20 Minuten (bewusste Produktentscheidung des Nutzers; kurze Clips ausschließen).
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

## Aktueller Stand (3. Dezember 2026)
- DOKsite-Suche wurde in `DiscoveryScreen.kt` ergänzt: Metadaten + Originalseite, keine direkte Wiedergabe ohne Stream-URL. In-Memory-Cache und 60-Sekunden-Abfragegrenze sind eingebaut. Das konkrete Live-JSON-Mapping muss noch gegen echte Antworten verifiziert werden.
- Kategorien wurden erweitert: Alle Themen, Wissenschaft, Weltraum, UFO & Aliens, Mystery, Geheime Orte, Geschichte, Natur & Ozeane, Technik, Reportagen und True Crime.
- Letzter Commit `50b15724d8aeb4f80daa82e059e4fc9c4170dc06` (Discovery-Themen erweitert); Android Build erfolgreich.

## Weitere Quellen – Recherche, noch nicht integriert
- MediathekViewWeb bleibt der primäre, breit aggregierende Suchindex. Er deckt laut öffentlich zugänglicher Datenbankbeschreibung ARD, ZDF, ARTE, 3sat, PHOENIX, KiKA, SWR, BR, MDR, NDR, WDR, HR, RBB, SR, ORF und SRF ab. Deutschsprachige Treffer priorisieren; ORF/SRF nur wenn deutsche Tonspur/Untertitel vorhanden.
- DOKsite ist bereits als Katalogquelle angebunden. Die offizielle API dokumentiert außerdem Provider-Auswahl (u. a. ARD, ZDF, arte, 3sat sowie YouTube/NDR Doku), 100 Treffer je Seite, Mediainfo-Endpunkt, Quellenpflicht und höchstens eine Abfrage pro Minute mit Cache. Vor weiterer Integration das tatsächliche Antwortschema live verifizieren.
- ZDF Developer Portal dokumentiert eine ZDF-Mediathek-API. Vor Nutzung klären: Registrierung/Zugang, Nutzungsbedingungen, stabile Endpunkte und ob direkter Streamzugriff überhaupt erlaubt ist. Keine undokumentierten privaten Endpunkte als dauerhafte Basis.
- ARD Developer Portal beschreibt Core API v2, während die öffentlich auffindbaren Portalhinweise Core API v1 als intern kennzeichnen. Nicht als öffentliche Schnittstelle einbauen, solange keine klare Freigabe und Nutzungsbedingungen vorliegen.
- Ergänzende legale Fundstellen zum Prüfen: Deutsche Welle/DW Doku, Bundeszentrale für politische Bildung, Bundesarchiv, Haus des Dokumentarfilms und öffentlich-rechtliche YouTube-Kanäle (z. B. NDR Doku), jeweils nur bei klarer Originalquelle und erlaubter Einbettung/Verlinkung.

## Quellenprüfung – Ergebnis der nächsten Runde (3. Dezember 2026)
- ZDF Developer Portal: Zugriff auf die Mediathek-API ist aktuell ausdrücklich auf autorisierte Partner und ZDF-Entwickler beschränkt. Keine Integration ohne offizielle Freischaltung.
- Deutsche Welle: Es existieren deutschsprachige RSS-/Syndication-Ausgaben. Die gefundenen Feeds liefern überwiegend Nachrichten/Teaser und teils kurze News-Videos; das ist keine belastbare eigenständige Quelle für die gewünschte 20-Minuten-Doku-Bibliothek. Außerdem sind DW-Contentfeeds/Player für Partner an Nutzungsbedingungen gebunden. Vor einer App-Integration Rechte/Einbettungsbedingungen klären; nicht einfach MP4-URLs aus Newsletter-Vorschauen übernehmen.
- bpb-Mediathek: Die aktuelle offizielle Mediathekseite ist erreichbar und listet klar gekennzeichnete Langformate (z. B. Dokumentarfilme mit 70, 90, 94, 95, 114 und 115 Minuten sowie Podcasts/Podien mit über 30 Minuten). Die Seite ist damit inhaltlich ein sehr guter Kandidat für Discovery. Die aktuelle offizielle RSS-Übersicht der bpb listet redaktionelle/Institutionelle Feeds, aber keinen Mediathek-Video-Suchfeed. Eine alte bpb-Anleitung erwähnt `mediathek2.bpb.de/export/rss2.jsp`; dieser historische Hinweis belegt weder heutige Erreichbarkeit noch Freigabe zur automatisierten Nutzung. Direkter Abruf des alten HTTPS-Endpunkts konnte nicht verifiziert werden. Die bpb-Nutzungsrechte sagen ausdrücklich, dass Video-/Audiodateien individuelle Rechtevermerke haben und die Rechte-/Nutzungslage je Medium geprüft werden muss. Deshalb zunächst nur Metadaten/Originalseiten verlinken; keine extrahierten MP4-URLs abspielen oder weiterreichen, bis die Nutzung für NEBULA geklärt ist.
- Konsequenz: bpb ist derzeit der aussichtsreichste zusätzliche Katalogkandidat. Technisch gibt es noch keinen verifizierten öffentlichen Mediathek-Suchfeed. Als nächster Schritt sollte eine schlanke Metadaten-/Originalseiten-Integration nur dann gebaut werden, wenn die bpb die automatisierte Nutzung der öffentlich zugänglichen Mediathekseiten bzw. einen aktuellen Feed ausdrücklich zulässt. ZDF-API bleibt gesperrt; DW bleibt zunächst nur Recherche-/Linkquelle, bis eine geeignete Partnerfreigabe bzw. erlaubte Schnittstelle feststeht.

## Nächste Schritte
1. DOKsite Live-Antwortschema anhand offizieller API-Dokumentation und einer echten Antwort verifizieren; Parser nicht auf Vermutungen stützen.
2. Deutsch-Erkennung und Genre-/Format-Erkennung verbessern; Dokumentation, Reportage, Film, Serie und Mystery als getrennte Inhaltstypen führen.
3. Quellenabdeckung erweitern: zuerst ZDF-API-Zugangsbedingungen und DW/bpb/NDR-Doku-Quellen prüfen; nur stabile, legale Schnittstellen integrieren.
4. Mindestdauer 20 Minuten konsequent bei allen Quellen anwenden, sofern die Laufzeit bekannt ist; unbekannte Laufzeit als solche markieren statt ungeprüft zu verwerfen.
5. Metadaten/Ergebnisse lokal mit Room speichern; Dubletten anhand normalisierter Titel + Quelle/URL erkennen.
6. Kategorien/Filter weiter verfeinern, ohne Sender-Sortierung.
7. Paging und Suchhistorie; keine aggressiven oder dauernden Quellabfragen.
8. Media3-Probe für HLS/MP4 mit Codec-/Audio-/Untertitel-Erkennung.
9. Defekte Links mit Zeitstempel und Fehlergrund markieren; nicht automatisch endgültig löschen.
10. Export ausgewählter Fundstücke als separate M3U-Playlist.

## Testhinweise
- Build und Unit-Tests über .github/workflows/android.yml prüfen.
- Live-API-Tests nicht als deterministische Unit-Tests ausführen; Parser und Mapping mit gespeicherten anonymisierten JSON-Fixtures testen.