# NEBULA TV-Zeitung – technische Festlegung

Stand: 2026-12-05  
Branch: `development`

## Produktgrenzen

Die TV-Zeitung ist ein eigenständiger Programmführer. Sie darf weder den NEBULA-Live-TV-Senderbestand noch den Videoplayer als Datenquelle oder Navigationsziel voraussetzen. Ein Programm-Eintrag startet niemals automatisch einen Stream und löst keinen Senderwechsel aus.

## Verbindlicher Bedienablauf – FreeEPG

- Quelle ist FreeEPG Deutschland: `https://free-epg.de/api/epg/de.xml.gz`.
- Beim Öffnen der Senderauswahl wird die verfügbare deutsche XMLTV-Kanalliste geladen und als auswählbare Liste angezeigt.
- Jeder Sender erhält eine eigene Checkbox/anklickbare Auswahl; Mehrfachauswahl ist ausdrücklich vorgesehen.
- Aktionen: „Alle auswählen“/„Auswahl aufheben“ als Komfortfunktionen, „Speichern“ und danach „Suchen“.
- „Speichern“ persistiert die ausgewählten XMLTV-Channel-IDs lokal (nicht nur Sendernamen), damit die Auswahl App-Neustarts übersteht.
- „Suchen“ lädt die FreeEPG-Programmdaten und übernimmt ausschließlich Programme der gespeicherten Channel-IDs in den lokalen EPG-Cache.
- Bei erneutem Öffnen bleiben die gespeicherten Häkchen erhalten; Sender können jederzeit ergänzt oder abgewählt und erneut gespeichert werden.
- Während Laden/Suchen klare Fortschrittsanzeige; bei Fehlern Auswahl und letzter gültiger Programm-Cache bleiben erhalten.
- Die Auswahl ist eigenständig und verwendet keine M3U-/Live-TV-Senderliste.

## UX und Layout

- Hochformat: kompakte, gut lesbare Programmzeitschrift mit klaren Senderzeilen und Programm-Karten. Senderauswahl als gut bedienbare scrollbare Liste mit Checkboxen.
- Querformat: bevorzugter EPG-Grid-Modus. Senderlogos/-namen bleiben links in einer festen Spalte; Zeitachse und Sendungsblöcke liegen rechts. Senderauswahl muss auch im Querformat vollständig bedienbar bleiben.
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

### FreeEPG – ausgewählte Quelle
- Verbindliche EPG-Quelle für den ersten NEBULA-TV-Zeitungsausbau.
- Deutscher XMLTV-Gzip-Feed: `https://free-epg.de/api/epg/de.xml.gz`.
- FreeEPG dokumentiert XMLTV-Channel-IDs und `display-name`; Zuordnung erfolgt über die exakte Channel-ID.
- Die Website weist ausdrücklich darauf hin, dass Vollständigkeit nicht garantiert ist.
- Vor produktiver Verteilung Nutzungsbedingungen/Quellenhinweise weiter beachten; keine Vollständigkeit oder Rechte an Dritt-Daten versprechen.

### Kaimandura epg-de
- Öffentliche Projektbeschreibung nennt DE-MASTER sowie separate DE-MAGENTA-Datei und beschreibt Quellen wie MagentaTV, Sky, epgshare01 und Plex.
- Das Projekt erklärt ausdrücklich, dass Verfügbarkeit, Vollständigkeit und Nutzungsbedingungen von den jeweiligen Daten- und Programmanbietern abhängen und keine zusätzlichen Rechte an fremden Programmdaten eingeräumt werden.
- Deshalb nicht ungeprüft als Standardquelle übernehmen. Sky/Magenta-Abdeckung ist ein technischer Hinweis, keine Lizenzzusage.

## Implementierungsreihenfolge

1. FreeEPG-Adapter: deutschen gzip-XMLTV-Feed abrufen und XMLTV-Channel-Katalog (ID + display-name) getrennt von Programmen erfassen.
2. Unabhängiges EPG-Datenmodell mit XMLTV-Channel-Metadaten und Programm-IDs.
3. Quellenadapter mit HTTP-Download, gzip-Erkennung, Größen-/Zeitlimits und Validierung.
4. Lokaler Cache und persistierte Senderauswahl.
5. Hochformat-Liste und Querformat-Grid mit gemeinsamem Filter-/Zeitraummodell.
6. Sendungsdetailansicht und interner Zurück-Verlauf.
7. WorkManager-Aktualisierung und sichtbarer Cache-/Quellenstatus.
8. Quellenfreigabe und Abdeckungsprüfung; keine zusätzlichen Feeds ohne separate Entscheidung.

## Sicherheits- und Qualitätsregeln

- Nur HTTP(S)-Quellen; keine Umgehung von Login, DRM, Geoblocking oder Bezahlschranken.
- Begrenzte Downloadgröße und Timeouts; XMLTV darf die App nicht durch riesige oder fehlerhafte Dateien blockieren.
- Keine ungeprüfte Übernahme von Stream-URLs aus EPG-Feeds.
- Bestehende Playlist-, Live-TV- und Player-Funktionen nicht verändern.
- CI grün bedeutet nicht, dass die Darstellung auf einem realen Android-Gerät getestet wurde.

## TV-Zeitung – ergänzende EPG-Quellen

Nur für die TV-Zeitung gilt die Ausnahme zur unveränderten Android-Referenz. FreeEPG DE bleibt vorrangig. Bei Lücken im Sechs-Stunden-Fenster werden die von den Anbietern für Player angebotenen XMLTV-Feeds https://free-epg.de/api/epg/at.xml.gz (PULS 24, 575368 → PULS24.at) und https://broadcastatlas.com/guide.xml.gz verwendet. Zuordnung nur nach ID inkl. definierter Qualitätsvarianten. Keine Senderliste oder Auswahl an Dritte übertragen. Keine Übernahme überlappender Sendungen. Zuletzt gültige Daten bleiben Reserve.

Quellenhinweise: https://free-epg.de/ und https://broadcastatlas.com/about#sources, inkl. Wanwei EPG und © TVmaze (https://www.tvmaze.com, https://creativecommons.org/licenses/by-sa/4.0/). Der Client ruft die Daten direkt ab. Quellenprüfung und Aktualisierung beim Öffnen, danach stündlich, Suche stößt ein erneutes Laden der Hauptquelle an. XML und gzip erkannt. Fehlende Sendungen werden nicht erfunden. Tests in EpgFallbackTest.kt.
