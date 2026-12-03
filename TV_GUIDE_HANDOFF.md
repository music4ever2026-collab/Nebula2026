# NEBULA TV-Zeitung – technische Festlegung

Stand: 2026-12-03  
Branch: `development`

## Produktgrenzen

Die TV-Zeitung ist ein eigenständiger Programmführer. Sie darf weder den NEBULA-Live-TV-Senderbestand noch den Videoplayer als Datenquelle oder Navigationsziel voraussetzen. Ein Programm-Eintrag startet niemals automatisch einen Stream und löst keinen Senderwechsel aus.

## UX und Layout

- Hochformat: kompakte, gut lesbare Programmzeitschrift mit klaren Senderzeilen und Programm-Karten.
- Querformat: eigener EPG-Grid-Modus. Senderlogos/-namen bleiben links in einer festen Spalte; Zeitachse und Sendungsblöcke liegen rechts.
- Obere Zeitraumsteuerung: Jetzt, Als Nächstes, Heute Abend, Tagesansicht und Datumsauswahl für kommende Tage.
- Laufende Sendungen erhalten eine dezente Fortschrittsanzeige.
- Antippen einer Sendung öffnet eine eigene Detailansicht mit Titel, Sender, Start/Ende, Genre und Beschreibung; zusätzliche Metadaten nur, wenn die Quelle sie liefert.
- Detailansicht besitzt einen sichtbaren Zurück-Pfeil. Zurück führt exakt in die vorherige EPG-Ansicht zurück und erhält Zeitraum, Datum, Filter und Scrollposition.
- Android-System-Zurück folgt demselben internen Navigationsverlauf. Erst am Wurzelpunkt der TV-Zeitung wird zum NEBULA-Hauptmenü zurückgekehrt.
- Keine EPG-Aktion öffnet den Videoplayer oder NEBULA Live TV.

## Senderauswahl

- Nutzer wählt unabhängig vom Live-TV und von importierten M3U-Playlists die gewünschten EPG-Sender aus.
- Auswahl, Reihenfolge und Favoriten werden lokal gespeichert.
- EPG-Kanäle werden über stabile XMLTV-IDs zugeordnet; Namen sind nur ein kontrollierter Fallback, niemals ein unsicheres automatisches Matching.
- Nicht zugeordnete Sender werden sichtbar als „keine Programmdaten“ markiert, nicht mit fremden Programmen befüllt.

## Daten und Offline-Verhalten

- XMLTV ist das bevorzugte Austauschformat.
- Unterstützt werden XMLTV-Plaintext und gzip-komprimierte XMLTV-Dateien.
- Download erfolgt im Hintergrund; Parsing/Validierung läuft außerhalb des UI-Threads.
- Neue Daten ersetzen den Cache nur, wenn XMLTV syntaktisch gültig ist und eine sinnvolle Anzahl Programme enthält.
- Bei Offline- oder Quellenfehlern bleibt der letzte gültige lokale Datenbestand verfügbar.
- Anzeige des letzten erfolgreichen Aktualisierungszeitpunkts.
- Regelmäßige Aktualisierung über Android WorkManager, sobald Quelle und Nutzungsbedingungen bestätigt sind.
- Keine wiederkehrende manuelle Datei- oder URL-Eingabe als Voraussetzung für den normalen Betrieb.

## Quellenprüfung – Stand 2026-12-03

### Broadcast Atlas
- Entwicklerseite beschreibt einen kostenlosen XMLTV-Guide, tägliche Aktualisierung und gzip-Download.
- Die Seite nennt i.mjh.nz und TVmaze als Listing-Quellen.
- Die Website erklärt ihre eigenen Daten/Dateien als CC0; das ist nicht automatisch ein Nachweis, dass sämtliche zugrunde liegenden Programmdaten oder Bilder frei von Dritt-Rechten sind.
- Kandidat für einen technischen Prototyp, aber vor produktiver Standardaktivierung sind die konkreten Terms sowie die Rechtekette der Programmdaten zu prüfen.

### FreeEPG
- Website beschreibt selbst gehostete XMLTV-/Rytec-Feeds und einen deutschen Länder-Feed.
- Die Website weist ausdrücklich darauf hin, dass Vollständigkeit nicht garantiert ist.
- Verfügbarkeit des Feeds allein klärt keine Rechte an zugrunde liegenden Programmdaten. Vor produktiver Nutzung Terms/Quellenhinweise prüfen.

### Kaimandura epg-de
- Öffentliche Projektbeschreibung nennt DE-MASTER sowie separate DE-MAGENTA-Datei und beschreibt Quellen wie MagentaTV, Sky, epgshare01 und Plex.
- Das Projekt erklärt ausdrücklich, dass Verfügbarkeit, Vollständigkeit und Nutzungsbedingungen von den jeweiligen Daten- und Programmanbietern abhängen und keine zusätzlichen Rechte an fremden Programmdaten eingeräumt werden.
- Deshalb nicht ungeprüft als Standardquelle übernehmen. Sky/Magenta-Abdeckung ist ein technischer Hinweis, keine Lizenzzusage.

## Implementierungsreihenfolge

1. Unabhängiges EPG-Datenmodell mit XMLTV-Channel-Metadaten und Programm-IDs.
2. Quellenadapter mit HTTP-Download, gzip-Erkennung, Größen-/Zeitlimits und Validierung.
3. Lokaler Cache und persistierte Senderauswahl.
4. Hochformat-Liste und Querformat-Grid mit gemeinsamem Filter-/Zeitraummodell.
5. Sendungsdetailansicht und interner Zurück-Verlauf.
6. WorkManager-Aktualisierung und sichtbarer Cache-/Quellenstatus.
7. Quellenfreigabe und Abdeckungsprüfung einschließlich Sky/MagentaTV, bevor zusätzliche Feeds aktiviert werden.

## Sicherheits- und Qualitätsregeln

- Nur HTTP(S)-Quellen; keine Umgehung von Login, DRM, Geoblocking oder Bezahlschranken.
- Begrenzte Downloadgröße und Timeouts; XMLTV darf die App nicht durch riesige oder fehlerhafte Dateien blockieren.
- Keine ungeprüfte Übernahme von Stream-URLs aus EPG-Feeds.
- Bestehende Playlist-, Live-TV- und Player-Funktionen nicht verändern.
- CI grün bedeutet nicht, dass die Darstellung auf einem realen Android-Gerät getestet wurde.
