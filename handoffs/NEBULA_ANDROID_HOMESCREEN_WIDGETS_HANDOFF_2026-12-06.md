# NEBULA ANDROID HOMESCREEN PLAYER WIDGETS HANDOFF

Stand: 06.12.2026
Branch: development

## Ziel

Zwei eigenständige Android-Startbildschirm-Widgets außerhalb der NEBULA-App:
1. NEBULA MP3
2. NEBULA Internetradio

Die bestehende erste App-Seite (TV) und die Bottom-Navigation bleiben unverändert. Es wird keine zusätzliche oder leere App-Startseite erstellt. Die Widgets werden über den Android-Launcher hinzugefügt.

## Gemeinsames Design

- NEBULA-Stil: sehr dunkler Hintergrund, Neonblau #087BFF, gut lesbare helle Schrift, dezente blaue Kontur.
- Kompakte horizontale Player-Karte nach der vom Nutzer gelieferten Referenz.
- Cover/Senderlogo links.
- Wiedergabesteuerung und Titelinformationen mittig.
- Aktionssymbol oben rechts.
- MP3: Fortschrittsbalken sowie aktuelle Zeit und Gesamtdauer.
- Radio: Live-Wiedergabeanzeige statt künstlicher Titel-Zeitleiste.
- Beide Widgets unabhängig voneinander platzierbar und voneinander getrennt.

## Widget-Aktionen

### MP3
- Cover, Titel, Interpret, Play/Pause, vorheriger/nächster Titel.
- Fortschritt und Zeitangaben.
- Pfeil oben rechts öffnet die Playlist-Auswahl.
- Auswahl einer Playlist startet deren Wiedergabe.

### Internetradio
- Senderlogo, Sendername und aktuell verfügbarer Titel/Metadaten.
- Play/Pause und Senderwechsel, soweit durch die Radio-Wiedergabelogik unterstützt.
- Pfeil oben rechts öffnet die gespeicherten Radiofavoriten.
- Auswahl eines Favoriten startet den Sender.

## Hintergrundbetrieb

Widgets müssen bei geschlossener App-Oberfläche weiter funktionieren. Die Wiedergabe muss daher in Android-Diensten mit MediaSession liegen; die Compose-Oberfläche darf nicht Eigentümer der Player-Instanz sein. Android kann Wiedergabe nach erzwungenem App-Stopp oder durch aggressive Hersteller-Energiesparmaßnahmen dennoch beenden.

## Technische Bestandsaufnahme (development, Stand 06.12.2026)

### MP3
- NebulaMusicService.kt existiert bereits als Media3 MediaSessionService.
- AndroidManifest.xml registriert den Service als Foreground Service vom Typ mediaPlayback.
- NebulaMusicController.kt verbindet Compose mit der MediaSession.
- Musik-Playlists liegen in SharedPreferences nebula_music_library, Schlüssel playlists als JSON.
- Track-Favoriten liegen in nebula_music_favorites.
- EQ, Bass Lab, Preamp, Limiter und Booster liegen in bestehenden separaten Audio-Komponenten und müssen unangetastet bleiben.
- Das Widget soll den vorhandenen MediaSession-Service steuern und keine zweite MP3-Player-Instanz erzeugen.

### Internetradio
- RadioScreen.kt erzeugt derzeit einen ExoPlayer direkt in der Compose-Oberfläche.
- Der Player wird beim Verlassen der Oberfläche freigegeben. Damit ist Radio-Wiedergabe bei geschlossener App-Oberfläche derzeit nicht dauerhaft gewährleistet.
- Favoriten liegen in SharedPreferences nebula_radio, Schlüssel favorites als JSON mit id, name, url, country, language, tags, bitrate, favicon und source.
- Vor dem Radio-Widget muss die Radio-Wiedergabe in einen eigenen Media3 MediaSessionService ausgelagert werden.
- Radio-Cockpit, Visualizer, Sleep-Stop-Verhalten, Favoritenverwaltung, Sendersuche und eigene Streams müssen erhalten bleiben.
- Der Radio-Service muss Metadaten einschließlich Sendername und favicon für Widget/MediaSession bereitstellen.

## Umsetzungsschritte

1. Gemeinsame Android-AppWidget-Grundlage und zwei getrennte Widget-Provider samt NEBULA-RemoteViews-Layouts.
2. MP3-Widget an die vorhandene NebulaMusicService-MediaSession anbinden; Playlist-Picker als eigene kleine Auswahloberfläche.
3. Radio-Playback aus RadioScreen in einen eigenständigen Radio-MediaSessionService verschieben, ohne bestehende Radio-Funktionen zu verlieren.
4. Radio-Widget anbinden; Favoriten-Picker als eigene Auswahloberfläche.
5. Aktualisierung, Neustartverhalten, Widget-Klicks und Hintergrundbetrieb prüfen.
6. GitHub Actions Build prüfen und anschließend Gerätetest auf Android.

## Schutzregeln
- Ausschließlich Branch development; main niemals ändern.
- Android applicationId/namespace unverändert lassen: de.firetvstick2k2.nebulastream.
- TV/M3U, EPG, Discovery, Browser, Lizenzsystem und bestehende App-Navigation nicht verändern.
- Termux-Proxy, Vavoo, Kool, TSL1 und andere Projekte nicht anfassen.
- MP3-Audioverarbeitung (EQ/Bass/Preamp/Limiter/Booster) nicht verändern.
- Radio-Funktionen und Radio-Cockpit erhalten.
- CI-Grün ist kein Ersatz für den Gerätetest.