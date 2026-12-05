# NEBULA VIKING – Linke Holz-Steuerleiste
## Chat-Übergabe – 2026-12-05

### Repository und verbindliche Arbeitsregeln
- Repository: `music4ever2026-collab/Nebula2026` (privat)
- Arbeitsbranch: ausschließlich `development`
- `main` nicht verändern.
- Package/Application-ID unverändert lassen: `de.firetvstick2k2.nebulastream`
- Zentraler Projekt-Handoff: `handoffs/NEBULA_STREAM_HANDOFF_2026-12-02.md`
- Bei jeder relevanten Anforderungs- oder Codeänderung den zentralen Handoff aktualisieren.
- Builds über GitHub Actions ausführen und Ergebnis mit Run-Link dokumentieren. CI-Erfolg ist noch kein Ersatz für den echten Gerätetest.

### Aktueller bestätigter Stand
- Nutzer bestätigt: Der zuletzt erneut gestartete GitHub Actions Run war erfolgreich.
- Erfolgreicher Build bezog sich auf Run #2 im neuen Repository:
  https://github.com/music4ever2026-collab/Nebula2026/actions/runs/47475958892
- Die NEBULA-VIKING-Video-Skin-Integration ist bereits im Code vorhanden:
  - Asset: `app/src/main/assets/skins/NEBULA_VIKING_SKIN_LOOP_43s.mp4`
  - `RadioVisualizerSkin.NEBULA_VIKING` ist ergänzt.
  - Im Radio-Cockpit als eigener Skin auswählbar.
  - Separater Media3-ExoPlayer, Asset-URI `asset:///skins/NEBULA_VIKING_SKIN_LOOP_43s.mp4`, stumm, Endlosschleife, keine Player-Controls, Zoom-Fit.
  - Radio-Stream-Player und bestehende Audio-Visualisierung bleiben getrennt.
  - Compile-Korrektur in `RadioVisualizerSkins.kt`: `this.player = player`.
- Die Video-Skin-Funktion wurde noch nicht als am echten Gerät erfolgreich getestet bestätigt. Prüfen: Start, Stummschaltung, Loop, Freigabe beim Skinwechsel und beim Schließen des Cockpits.
- Aktuell gelesene Dateien auf `development`:
  - `app/src/main/java/de/firetvstick2k2/nebulastream/RadioScreen.kt`
  - `app/src/main/java/de/firetvstick2k2/nebulastream/RadioVisualizerSkins.kt`
- Die normale Radio-Screen-Oberfläche und der Landscape-Cockpit-Dialog sind vorhanden. Das Cockpit übergibt derzeit Play/Pause, Stop und Close an `NebulaRadioLandscapeCockpit`.

### Nächster vereinbarter Arbeitsschritt: linke NEBULA-VIKING-Steuerleiste
Der Nutzer hat ausdrücklich zugestimmt, als nächsten Schritt die bisherige Bedienung für NEBULA VIKING als linkes, ein-/ausblendbares Holzpanel umzusetzen.

#### Gestaltung
- Schmale, vertikale Steuerleiste links im Cockpit.
- Dunkles Eichenholz / dunkles Holz, nordische dezente Ornamente.
- Eingelassene Metalltasten, gut erkennbare Symbole.
- Dezente goldene Zierlinien und blaue Akzente in NEBULA-Blau `#087BFF`.
- Video bleibt der visuelle Hauptinhalt und läuft während Bedienung und Menüwechsel ununterbrochen weiter.

#### Tasten – exakt diese Reihenfolge von oben nach unten
1. Play
2. Stop
3. Skins
4. Timer
5. Wecker

#### Ein-/Ausblendverhalten
- Berührung des Bildschirms blendet das Panel ein; es fährt von links herein.
- Nach 3 Sekunden ohne weitere Eingabe fährt das Panel wieder nach links aus.
- Ein schmaler, dezenter blauer Rune-Griff bleibt am linken Bildschirmrand sichtbar und öffnet das Panel erneut.
- Solange ein Untermenü (z. B. Skins, Timer oder Wecker) geöffnet ist, pausiert der 3-Sekunden-Auto-Hide-Timer. Erst nach Schließen des Untermenüs darf das Panel wieder automatisch ausblenden.
- Das Video darf durch Panel-Animation, Touch-Erkennung oder Menüs nicht angehalten oder neu gestartet werden.

### Umsetzungshinweise / zuerst prüfen
1. Vor Änderungen den aktuellen Stand von `RadioScreen.kt` und `RadioVisualizerSkins.kt` auf `development` neu lesen; nicht von älteren Chat-Snippets ausgehen.
2. Im Cockpit-Aufbau die aktuelle Composable `NebulaRadioLandscapeCockpit` und ihre Parameter/Callbacks prüfen.
3. Bestehende Bedienlogik für Play/Pause und Stop wiederverwenden, nicht duplizieren.
4. Vorhandene Skin-Auswahl, Timer- und Wecker-Dialoge/Flows suchen und nach Möglichkeit aufrufen statt parallele neue Implementierungen anzulegen. Falls Timer/Wecker in diesem Cockpit noch nicht existieren, zuerst feststellen, welche vorhandenen App-Komponenten dafür vorgesehen sind.
5. Panel-Auto-Hide mit Compose-Zustand und Coroutine/LaunchedEffect lösen; keine blockierenden Sleeps oder Handler-Timer. Timer bei Touch/Interaktion zurücksetzen und bei offenem Untermenü aussetzen.
6. Touch-Erkennung so integrieren, dass die fünf Tasten und der Rune-Griff zuverlässig bedienbar bleiben; das Overlay darf keine Klicks auf die Bedienelemente verschlucken.
7. Panel zunächst nur für NEBULA VIKING aktivieren, sofern die bestehende Cockpit-Architektur dies sauber ermöglicht. Andere Skins und DAB SPACE / NEBULA PULSE nicht unbeabsichtigt verändern.
8. Nach Implementierung den zentralen Handoff ergänzen, dann CI-Build auslösen. Gerätetest bleibt eigener Abnahmeschritt.

### Abnahmekriterien für den nächsten Build
- [ ] Panel fährt links herein und wieder heraus.
- [ ] Reihenfolge Play, Stop, Skins, Timer, Wecker ist korrekt.
- [ ] Rune-Griff bleibt am linken Rand sichtbar und öffnet das Panel.
- [ ] 3-Sekunden-Timeout wird bei jeder Interaktion zurückgesetzt.
- [ ] Bei offenem Untermenü blendet das Panel nicht aus.
- [ ] Video läuft durchgehend weiter, bleibt stumm und looped.
- [ ] Play/Pause und Stop funktionieren weiterhin.
- [ ] Skin-Auswahl funktioniert und schließt/freigibt Video-Player korrekt.
- [ ] Andere Skins und Radio-Stream-Wiedergabe bleiben unverändert.
- [ ] GitHub Actions Build erfolgreich; anschließend echter Gerätetest.

### Noch nicht erledigt
- Die linke Holz-Steuerleiste ist bislang nur abgestimmt/beschrieben, noch nicht implementiert.
- Der echte Gerätetest der NEBULA-VIKING-Video-Skin-Integration ist noch offen.
- Timer- und Wecker-Anbindung an das neue Panel muss anhand des tatsächlichen vorhandenen Codes geprüft werden; keine neuen Funktionen erfinden, bevor der Bestand geprüft ist.

### Startanweisung für den neuen Chat
Bitte zuerst die oben genannten Dateien und den zentralen Handoff direkt aus dem privaten Repository auf Branch `development` lesen. Danach die linke NEBULA-VIKING-Steuerleiste gemäß dieser Übergabe implementieren. Keine Änderungen an `main`; nach Codeänderung den zentralen Handoff aktualisieren und einen CI-Build starten.


## Umsetzung linkes Viking-Control-Panel – 2026-12-05
- Nutzer hat bestätigt: NEBULA-VIKING-Video-Skin wurde auf dem echten Android-Gerät getestet und funktioniert. Dieser Gerätetest gilt für die Video-Skin-Integration, nicht automatisch für das neue Panel.
- Umsetzung auf `development`, Commit `880251c70a6fb6fbb4a6782ea78217fd869600a7`.
- Datei: `app/src/main/java/de/firetvstick2k2/nebulastream/RadioScreen.kt`.
- Neue linke, ein-/ausfahrende Holzoptik-Leiste mit goldfarbenem Rand, NEBULA-blauem Runengriff und Tasten in der vereinbarten Reihenfolge: Play, Stop, Skins, Timer, Wecker.
- Play/Pause und Stop verwenden die bestehenden Callbacks; kein zweiter Radio-Player wurde angelegt. Skin-Auswahl verwendet die vorhandenen Cockpit-Seiten.
- Panel ist auf NEBULA VIKING sowie die Timer-/Wecker-Seiten begrenzt. Die bisherige untere Steuerleiste bleibt für die übrigen Skins erhalten.
- Panel-Auto-Hide: 3 Sekunden über Compose-LaunchedEffect; Bedienaktionen setzen die Inaktivitätszeit zurück. Offenes Skin-Dropdown hält das Panel sichtbar.
- Timer- und Wecker-Seiten waren im bestehenden Cockpit nur Platzhalter. Die Leiste öffnet diese bestehenden Seiten; echte Timer-/Wecker-Funktionen sind ausdrücklich noch nicht implementiert.
- Der Rune-Griff öffnet/schließt die Leiste. Ein globales Öffnen durch beliebige Bildschirmberührung ist in dieser ersten Fassung noch nicht umgesetzt.
- GitHub Actions Android Build Run #6: https://github.com/music4ever2026-collab/Nebula2026/actions/runs/47478337678 (Status beim letzten Abruf: pending; Build-Ergebnis noch nicht bestätigt).
- Nächste Schritte: CI-Ergebnis abwarten, gegebenenfalls Kotlin-Compile-Fehler anhand des Logs korrigieren; danach Panel auf echtem Android-Gerät testen (Animation, 3-Sekunden-Timeout, Runengriff, Play/Stop, Skinwechsel und ununterbrochene Video-Wiedergabe).
- `main` wurde nicht verändert.


## Abnahme – linkes Viking-Control-Panel abgeschlossen (2026-12-05)
- Nutzer bestätigt ausdrücklich: „Sieht mega aus und klappt super.“ Das linke NEBULA-VIKING-Control-Panel gilt damit als erfolgreich auf dem Gerät abgenommen und erledigt.
- Keine weitere Feinarbeit am Panel eingeplant, solange kein neuer Änderungswunsch kommt.
- Nächster vereinbarter Funktionsschritt: Timer und Wecker aus den bisherigen Platzhalterseiten zu echten, nutzbaren Funktionen ausbauen.
- Vor der Umsetzung zuerst vorhandene Timer-/Alarm-Komponenten, App-Berechtigungen, Lifecycle und Benachrichtigungs-/Alarm-Architektur prüfen und nach Möglichkeit bestehende App-Funktionen anbinden statt doppelte Systeme zu bauen.
- Die Touch-Erkennung zum Öffnen des Panels bei beliebiger Bildschirmberührung war in der ersten Fassung nicht umgesetzt. Sie ist nicht Teil der bestätigten Abnahme und bleibt nur bei erneutem Wunsch ein separates optionales Thema.
- Weiterhin ausschließlich Repository `music4ever2026-collab/Nebula2026`, Branch `development`; `main` unverändert lassen.


## Funktionsausbau Timer & Wecker – erweiterter Scope (2026-12-05)
- Nutzer bestätigt den geplanten Ausbau der Timer- und Wecker-Platzhalter zu echten Funktionen.
- Neue verbindliche Anforderung: Timer und Wecker müssen nicht nur über die linke NEBULA-VIKING-Steuerleiste erreichbar und bedienbar sein, sondern auch über den allgemeinen Bereich **Einstellungen** konfiguriert werden können.
- Ziel ist eine gemeinsame zentrale Implementierung und ein gemeinsamer Einstellungs-/Zustandsbestand; Viking-Leiste und Einstellungen sind zwei Zugangswege zu denselben Timer-/Wecker-Funktionen, keine getrennten Implementierungen.
- Timer-Umfang: Dauer einstellen, starten, pausieren, fortsetzen und abbrechen.
- Wecker-Umfang: Uhrzeit einstellen, aktivieren/deaktivieren, Wiederholung konfigurieren und Alarmton auswählen/einstellen.
- Zuverlässigkeit: Alarm-/Timer-Auslösung soll – soweit Android-Betriebssystem und Berechtigungen es zulassen – auch funktionieren, wenn NEBULA nicht im Vordergrund ist. Exakte Alarm- und Benachrichtigungs-APIs, Berechtigungen und Verhalten bei App-Neustart anhand der bestehenden Projektarchitektur und Android-Zielversion prüfen.
- Vor der Implementierung vorhandene Timer-/Alarm-Komponenten, Settings-Navigation, Persistenz, Audio-/Alarmton-Verwaltung und Android-Manifest/Berechtigungen untersuchen. Bestehende Komponenten wiederverwenden und keine parallelen Systeme anlegen.
- Arbeitsregeln: ausschließlich Repository `music4ever2026-collab/Nebula2026`, Branch `development`; `main` unverändert lassen.


## Verbindliche Erweiterung – Timer/Wecker in allen Skins (2026-12-05)
- Nutzer präzisiert: Die entsprechenden Bedienknöpfe sind in jedem Skin vorhanden. Timer und Wecker müssen deshalb in **allen Skins** vollständig mit den zentralen Funktionen verbunden werden – nicht nur im NEBULA-VIKING-Skin.
- Jeder Skin-Button für Timer bzw. Wecker muss dieselbe zentrale Timer-/Wecker-Funktion öffnen und bedienen. Keine Skin-spezifischen Einzelimplementierungen und keine getrennten Zustände.
- Zusammen mit dem Bereich **Einstellungen** ergeben sich damit drei gleichwertige Zugangswege: Bedienelemente in jedem Skin, NEBULA-VIKING-Holzpanel und allgemeine Einstellungen. Alle greifen auf dieselben gespeicherten Einstellungen und denselben Laufzeitstatus zu.
- Bei der Umsetzung sämtliche Skin-Seiten und deren Button-Callbacks systematisch erfassen und prüfen, dass kein Timer-/Wecker-Knopf ein altes Platzhalterziel oder eine nicht verbundene Aktion behält.


## NEBULA-Wecker – erster Implementierungsstand und CI-Korrektur (2026-12-05)
- Zentrale Wecker-Implementierung liegt in `NebulaAlarm.kt`; die Alarm-Seite des Cockpits und der allgemeine Menü-Einstieg verwenden `NebulaAlarmSettingsPanel`.
- Enthalten: Zeitwahl, einmalig oder Wochentage, Android-Klingeltonauswahl, Aktivierung/Deaktivierung, `AlarmManager`, Boot-/Zeitänderungs-Neuplanung, Vordergrunddienst mit stoppbarer Alarm-Benachrichtigung.
- Manifest ergänzt um exakte Alarm-/Boot-/Benachrichtigungs-/Foreground-Service-/Wake-Lock-Berechtigungen und Receiver/Service-Deklarationen. Android-spezifische Freigaben müssen auf dem Gerät weiterhin vom Nutzer bestätigt werden.
- Der erste CI-Lauf `47481221941` scheiterte beim Kotlin-Compile in `NebulaAlarm.kt` Zeile 268: generischer Rückgabetyp des `getParcelableExtra` beim Klingelton-Picker war nicht inferierbar. In Commit `8fd1e95398540062b6325ec9a8ee0fd431361256` wurde das API-33-typisierte `Uri`-Overload plus kompatibler Legacy-Zweig ergänzt.
- Der korrigierte Stand benötigt einen frischen CI-Build; bis ein erfolgreicher Lauf und ein realer Gerätetest vorliegen, gilt der Wecker als Implementierung in Prüfung, nicht als fertig abgenommen.


## NEBULA Sleep Timer – zentraler Radio-Timer (2026-12-05)
- Nutzer bestätigt den Funktionsumfang als Internetradio-Sleeptimer; dieselbe zentrale Timerfunktion soll später im Video- und MP3-/Audio-Player verwendet werden.
- Neue zentrale Implementierung: `NebulaSleepTimer.kt`. Ein gemeinsamer persistenter Timer mit Dauerwahl, Start, Pause, Fortsetzen und Abbrechen.
- Timer-Seite des Cockpits ersetzt den Platzhalter; alle Skin-Timer-Tasten führen über dieselbe Cockpit-Seite zur gemeinsamen Funktion. Viking-Panel-Design bleibt unverändert.
- Timer zusätzlich in den allgemeinen Einstellungen als „Radio-Sleeptimer einstellen“ erreichbar.
- Toggle „NEBULA nach Timer beenden“: optionales Schließen/Entfernen der App-Aufgabe nach Ablauf, zusätzlich zum Stoppen der Radiowiedergabe.
- Aktuell ist die Radio-Wiedergabe angebunden; Video- und Audio-Player sind für spätere Integration vorgesehen und noch nicht angebunden.
- Timer-/Wecker-Geräteteststatus separat dokumentieren; CI-Erfolg ist kein Gerätetest.


## NEBULA – zwei getrennte App-Builds für persönliche Nutzung und Weitergabe (Nutzerentscheidung 2026-12-05)
- **Verbindliches Ziel:** Am Ende sollen zwei eigenständige NEBULA-APK-Builds bereitstehen:
  1. **Personal-Version (privat):** enthält alle persönlichen Inhalte/Skins, insbesondere **NEBULA VIKING** und **DJANE**; diese bleiben nur in der persönlichen Version auswählbar.
  2. **Public-/Weitergabe-Version:** enthält weder NEBULA VIKING noch DJANE. Diese Skins, ihre Video-/Bild-/Audio-Assets und zugehörigen Auswahloptionen dürfen in diesem Build nicht enthalten bzw. nicht erreichbar sein.
- **Wichtige Klarstellung zur Skin-Auswahl:** Die Public-Version behält die normale Skin-Auswahl vollständig bei. Nutzer können weiterhin zwischen allen öffentlichen/standardmäßig vorgesehenen Skins wechseln. Ausschließlich **NEBULA VIKING** und **DJANE** werden aus der Liste und aus dem Build entfernt. Die Skin-Auswahl als Funktion darf in Public weder ausgeblendet noch deaktiviert werden.
- Bevorzugte technische Umsetzung: Gradle Product Flavors bzw. getrennte Build-Varianten (z. B. `personal` und `public`) mit gemeinsam genutztem App-Kern. Persönliche Skins/Assets werden beim Build der Public-Variante ausgeschlossen, nicht nur per UI versteckt.
- Die beiden Varianten sollen reproduzierbar über GitHub Actions gebaut und als getrennte APK-Artefakte/Downloads bereitgestellt werden. Build- und Testschritte für beide Varianten getrennt ausweisen.
- Alle allgemeinen NEBULA-Funktionen, Einstellungen, Timer, Wecker, Radio-/TV-Funktionen und sonstigen gemeinsam vorgesehenen Features bleiben in beiden Varianten identisch, soweit keine ausdrückliche abweichende Entscheidung folgt.
- **Noch offene Architekturentscheidung – Application ID:** Die bestehende persönliche App-ID `de.firetvstick2k2.nebulastream` bleibt unverändert. Für die Public-Version muss später entschieden werden, ob sie dieselbe Application ID nutzt (Installation ersetzt die andere Version) oder eine eigene ID erhält (beide Versionen parallel installierbar). Nicht eigenmächtig ändern; vor der Flavor-Implementierung mit dem Nutzer abstimmen.
- Release-Signierung und Update-Fähigkeit beider Varianten vor Umsetzung prüfen. Idealerweise konsistente, geschützte Release-Signierung; niemals private Signierschlüssel ins Repository oder in APK-Ressourcen schreiben.
- **Status:** Anforderung verbindlich vorgemerkt, noch nicht implementiert. Die aktuelle Arbeit an der TV-Zeitung wird dadurch nicht unterbrochen; die zwei Build-Varianten werden als späterer eigener Arbeitsschritt eingeplant.
- Arbeitsregeln bleiben bestehen: ausschließlich `music4ever2026-collab/Nebula2026`, Branch `development`; `main` unverändert lassen.


## Präzisierung: Public-Skin-Auswahl bleibt erhalten (2026-12-05)
- Nutzer stellt klar: In der Public-Version soll die Skin-Auswahl als Funktion bestehen bleiben.
- Die Public-Skin-Liste enthält alle regulären/freigegebenen Skins wie bisher, jedoch ohne **NEBULA VIKING** und ohne **DJANE**.
- Die Skin-Auswahl darf im Public-Build weder entfernt noch versteckt noch deaktiviert werden.
- Nur die beiden persönlichen Skins einschließlich ihrer spezifischen Medien-Assets und Registrierung/Einträge werden aus der Public-Variante ausgeschlossen. Alle anderen Skins bleiben auswählbar und funktionieren wie vorgesehen.
- Die Personal-Version behält die vollständige Skin-Auswahl inklusive NEBULA VIKING und DJANE.
