# NEBULA VS – Übergabe (development)

Stand: 2026-12-19  
Repository: https://github.com/music4ever2026-collab/Nebula2026  
Arbeitsbranch: `development` (ausschließlich)

## Verbindliche Arbeitsregeln
- Ausschließlich auf `development` arbeiten. `main` niemals verändern.
- GitHub-Konto: **music4ever2026-collab** (Link-ID im Chat: `link_6b137bf7cf1881918eaa611ff009f18e`). Das gesperrte Konto `13HN2709` nicht verwenden.
- Vor jeder Dateiänderung den aktuellen Dateiinhalt und Blob-SHA abrufen.
- Package Name / Application ID, Lizenzsystem, VaultGate, Explorer, Player- und bestehende Sicherheitslogik nicht verändern.
- Keine Workflows oder Builds manuell starten. Commits lösen GitHub Actions automatisch aus; der Nutzer startet eigene Builds selbst, um Build-Minuten zu sparen.
- Niemals einen grünen Build oder erfolgreiche Tests behaupten, ohne den konkreten Actions-Lauf und dessen Jobs geprüft zu haben.
- Bei jeder NEBULA-Übergabe die Actions- und Releases-Links angeben.

## Projektziel: VS – Video Search
VS ist als eigener Suchbereich in der privaten NEBULA-Sektion eingebunden. Der Player soll Streams intern über Media3 abspielen, nicht in einem externen Browser.

### Gewünschte Bedienung und Optik (vom Nutzer bestätigt)
Für **alle Quellen identisch**:
1. Oben ein Dropdown zur Auswahl genau einer Suchseite/Quelle.
2. Darunter ein Suchfeld.
3. Große Vorschaubilder, eine Karte pro Zeile, mit Titel direkt unter dem Bild.
4. Genau 35 Treffer pro Ergebnisseite.
5. Unten eine Seitennavigation, z. B. `‹ 1 2 3 4 5 … ›`.
6. Seitenwechsel müssen echte weitere Ergebnisse der ausgewählten Website laden, nicht nur bereits geladene Treffer anders anzeigen.
7. Keine Quellnamen oder unnötigen Beschreibungen in den Trefferkarten. Die Quelle darf im Player angezeigt werden.
8. Einheitliches NEBULA-Layout unabhängig davon, welche Website ausgewählt ist.

Der Nutzer hat ausdrücklich bestätigt: „Dieser Stil darf bei allen Seiten gleich sein.“

### Aktuelle Quellen im Code
- XNXX
- Pornhub
- YouPorn
- RedTube
- SpankBang

Die Provider verwenden unterschiedliche Such-URLs, HTML-Strukturen und Paginierungsmechanismen. Eine allgemeine `?page=`-Annahme ist nicht automatisch für alle Quellen korrekt. Jede Quelle muss separat auf ihre tatsächliche Seitennavigation geprüft werden.

## Aktueller Codezustand
Hauptdatei:
`app/src/personal/java/de/firetvstick2k2/nebulastream/vault/VsVideoSearchDialog.kt`

Die aktuelle Datei wird direkt vom `development`-Branch abgerufen; den gültigen Blob-SHA liefert der jeweilige Commit.

Beim aktuellen Stand:
- Einheitliches UI: Quellen-Dropdown oben, Suchfeld darunter, einspaltige 16:9-Karten mit Titel darunter.
- Trefferliste wird auf maximal 35 Einträge pro abgerufener Quellseite begrenzt.
- Seitennavigation verwendet ausschließlich echte Links aus der HTML-Paginierung (`nav`/`pager`, `data-page-number`, `aria-label`, `rel=next/prev`).
- Nicht bestätigte Seitenzahlen werden nicht künstlich angeboten; Vorwärtsnavigation ist nur aktiv, wenn die Quelle einen Folgelink liefert.
- YouPorn-HTML vom 17.12.2026 bestätigt `?page=2`, `?page=3` usw. in der echten Pagination.

**Einschränkung:** Provider können weniger als 35 Treffer liefern. Die App zeigt dann die tatsächlich gelieferten Treffer; sie erfindet keine zusätzlichen Ergebnisse. Für XNXX, Pornhub, RedTube und SpankBang müssen die aktuellen Live-Markups und die reale Erreichbarkeit weiterhin auf dem Gerät bestätigt werden.

## YouPorn – bisherige Diagnose
Der Nutzer hat HTML-Quelltexte der YouPorn-Suchergebnisseite und einer Videoseite hochgeladen.

Aus dem Suchseiten-HTML:
- Trefferkarten: `article[data-testid="video-box"]`
- Videolink: `/watch/<id>/`
- Thumbnail bevorzugt aus `data-src`, danach `data-poster`; `src` kann ein Base64-Platzhalter sein.
- Titel befindet sich in einem separaten `.video-title-text`-Anker.
- `data-mediabook` kann eine Vorschau-URL enthalten; nicht als verlässlichen Hauptstream behandeln.

Aus dem Videoseiten-HTML:
- Playerdaten befinden sich in `page_params.video_player_setup.playervars` bzw. in `generalVideoConfig.mainRoll.mediaDefinition`.
- Es gibt Media-Definitionen für HLS und MP4 mit zeitlich begrenzten signierten URLs.
- Qualitätseinträge können u. a. 720/480/240/1080 enthalten; tatsächliche Verfügbarkeit kann variieren.
- Signierte URLs und Token niemals in Logs oder Chat-Ausgaben ausgeben.

Bisherige Fehlerberichte:
- Erst: „YouPorn-Playerdaten (mediaDefinitions) wurden nicht gefunden.“
- Danach: „YouPorn hat keine verwendbare HLS- oder MP4-Quelle geliefert.“
- Nutzer meldete außerdem, dass nur ein Thumbnail sichtbar war und die übrigen Treffer ohne Bild blieben.

Implementiert wurden:
- spezieller YouPorn-Suchergebnis-Parser für Article-Karten
- Auslesen von `data-src`, `data-poster`, Titel und Watch-Link
- Korrekturen an Regex-Escaping und Normalisierung maskierter Anführungszeichen/Schrägstriche für die Playerdaten

Letzte bekannte relevante Commits:
- `a1bf802af05548d8ba4ce9c35a47b0a7677303f6` – YouPorn-Card-Parser/Regex-Korrektur
- `b09f67422fcd64b48a730c42ac5f0002d2afdc82` – Normalisierung maskierter YouPorn-Player-Konfiguration

Der Nutzer hat noch keine erfolgreiche Wiedergabe bestätigt. YouPorn ist daher **nicht als funktionierend** einzustufen.

## Weitere bekannte Testergebnisse
- YouPorn: Thumbnails wurden teilweise angezeigt; Stream-Auflösung schlug mit obigen Meldungen fehl.
- Pornhub: gelegentlich Stream-Adresse erkannt, Player meldete HTTP-Fehler 2004.
- XNXX: Suchseitenparser wurde anhand eines Nutzer-HTML-Uploads angepasst; Videoseiten-HTML zeigte `html5player.setVideoUrlLow/High/HLS`.
- SpankBang: früher HTTP 403.
- Eporner: Vorschauen funktionierten, Stream nicht.
- XHamster und DrTuber: keine Vorschau/kein Stream in früheren Tests.
- Der Nutzer möchte zunächst klassische Videoportale; keine JAV-/Hentai-Kategorien.

## Nächste sinnvolle Arbeitsschritte
1. Zuerst aktuellen Branch-Stand und aktuellen Actions-Lauf prüfen.
2. `VsVideoSearchDialog.kt` erneut vollständig abrufen und den aktuellen Stand nicht aus älteren Chat-Snippets rekonstruieren.
3. Gemeinsames UI beibehalten: Dropdown oben, Suchfeld, große einspaltige 16:9-Karten mit Titel, 35 pro Seite, Seitennavigation unten.
4. Paginierung je Quelle korrekt implementieren:
   - echte URL-/Query-Parameter bzw. Pfadsegmente ermitteln
   - Seitenwechsel muss die Quelle erneut abfragen
   - erkennen, ob eine Folgeseite existiert; keine endlosen erfundenen Seiten anbieten
5. YouPorn zuerst stabilisieren:
   - Nutzer-HTML als Referenz für Card-Struktur und Player-Konfiguration nutzen
   - prüfen, ob der Player-Konfigurationsblock im tatsächlich abgerufenen HTML escaped, mehrfach escaped oder anders eingebettet ist
   - JSON strukturiert auslesen, wenn möglich, statt fragile Regex-Ketten zu erweitern
   - HLS bevorzugen, MP4 als Fallback
   - keine zeitlich begrenzten Token loggen
6. Danach XNXX und die übrigen Quellen nacheinander mit jeweils eigenem Parser/Resolver und realer Paginierung testen.
7. Keine neue Quelle als „funktionierend“ deklarieren, bevor der Nutzer sie auf dem Gerät erfolgreich getestet hat.

## Browser / Player / spätere Aufgaben
- CB-Player: Nutzer möchte später echtes Pinch-to-Zoom mit zwei Fingern, Verschieben/Panning und Zurücksetzen; vorhandener Zoom-Knopf muss bleiben.
- Diese Zoom-Arbeit ausdrücklich **erst nach Abschluss von VS** beginnen.

## GitHub
- Actions: https://github.com/music4ever2026-collab/Nebula2026/actions
- Releases: https://github.com/music4ever2026-collab/Nebula2026/releases

## Test- und Build-Regel
Keine manuelle Workflow-Auslösung. Der Commit `f61b83e009d245d4cc562e15fe5951be3a46781c` hat bereits automatisch Actions-Lauf #1254 ausgelöst; dieser war bei der Bestandsaufnahme noch `in_progress`. Weitere Änderungen werden gesammelt und in einem gemeinsamen Abschluss-Commit gespeichert. Danach den automatisch ausgelösten Lauf über dessen Commit-SHA prüfen. Status, Jobs und veröffentlichte APK/Release-Artefakte einzeln prüfen. Wenn kein Lauf sichtbar ist, ausdrücklich „noch nicht sichtbar / nicht verifiziert“ schreiben.
