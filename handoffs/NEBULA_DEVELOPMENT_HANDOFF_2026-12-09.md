# NEBULA2026 – AKTUELLER HANDOFF / ÜBERGABE

**Zuletzt aktualisiert:** 12.12.2026  
**Repository:** `music4ever2026-collab/Nebula2026`  
**Aktiver Branch:** `development` (niemals `main`)  
**Quellstand vor diesem Dokumentationsupdate:** `07922cac4a563de63c913cd6971cf455db2b13dc`

> **Aktueller Schwerpunkt:** NEBULA Vault – zuerst Containerformat, Kryptografie, Storage- und Wiederherstellungsmodell prüfen. Die Lokalisierungsrunde ist für den aktuellen Praxistest ausreichend; neue Vault-Texte müssen weiterhin von Beginn an in allen zehn Sprachen angelegt werden.

- Letzter geprüfter Quellstand: `b6bcac97968cda32e3d8b39eb7e5d5a0922b1bbd`, Android Build Run #860 SUCCESS.
- Architekturentwurf erstellt: `docs/PRIVATE_VAULT_FORMAT_SPEC.md`.
- Vault ist weiterhin **nicht implementiert**. Keine Kotlin-, Manifest- oder Gradle-Änderungen für Vault vorgenommen.
- Vor diesem Dokumentationsupdate war `development` auf `07922cac4a563de63c913cd6971cf455db2b13dc`; der folgende Commit aktualisiert nur Dokumentation. Der hier angegebene SHA ist daher der Quellbaseline-Stand vor dem Doku-Commit.

## Neuester Arbeitsblock – Private-Browser-Fehlermeldungen (12.12.2026)

- Vier weitere Browser-Fehlertexte wurden aus `PrivateSpaceActivity.kt` in String-Ressourcen überführt: nicht unterstützter Linktyp, Seitenladefehler, HTTP-Serverantwort und ungültiges SSL-Zertifikat.
- Die technischen Fehlercodes und HTTP-Antwortinformationen bleiben sichtbar; der App-eigene Erklärungstext ist lokalisiert.
- Zusätzlich wurde eine zweite fest codierte HTTP/HTTPS-Prüfmeldung im Navigationspfad auf dieselbe Ressource umgestellt.
- Vier neue Schlüssel wurden in allen zehn Locale-Dateien ergänzt. Bestand: **629 Schlüssel je Locale**.
- Strukturprüfung: identische Schlüsselsets, keine fehlenden/zusätzlichen Schlüssel, keine Duplikate und übereinstimmende Format-Platzhalter.
- Chechenisch bleibt Best-Effort und muss muttersprachlich geprüft werden; Arabisch/Persisch benötigen weiterhin RTL-/Layoutprüfung.
- CI-Lauf #859 wurde durch den abschließenden Quellcode-/Dokumentations-Commit dieser Runde ersetzt; nur der nachfolgende finale Lauf ist als Nachweis für den vollständigen Stand zu verwenden.

## Schnellstart für den nächsten Chat

1. Diesen aktuellen Status und danach die ältere Übergabe lesen.
2. Branch-Head und betroffene Datei-SHAs erneut abrufen, bevor etwas geändert wird.
3. Ausschließlich auf `development` arbeiten; `main` bleibt unangetastet.
4. Vault-Spezifikation und offene technische Spikes prüfen; noch keine Verschlüsselungsimplementierung beginnen.
5. Tink-/Argon2id-Versionen, SAF-Random-Access und Crash-Commit-Verhalten mit isolierten Prototypen validieren.
6. Nach Sicherheitsreview das Containerformat einfrieren und erst dann in kleinen Schritten implementieren. Alle neuen UI-Texte in zehn Sprachen ergänzen.
7. Handoff nach jedem größeren Block aktualisieren. Build-Erfolge nur nach Prüfung des passenden Actions-Laufs melden.

---

## Fortschritt – Live-TV-Lokalisierungsrunde (12.12.2026)

- Den NEBULA-Live-TV-Bereich in `MainActivity.kt` weiter lokalisiert: Statusmeldungen, Aktualisierungsablauf, Zähler, Zeitstempel, Such-Leerzustand, Fehlerzustand, leere Playlist/Kategorie und Stream-Quellen verwenden jetzt Ressourcen statt hartcodierter deutscher UI-Texte.
- Fehlertexte aus technischen Exceptions werden nicht mehr direkt im UI angezeigt; die bisher gespeicherte Senderliste bleibt bei fehlgeschlagenem Update erhalten.
- 15 neue String-Ressourcen in allen zehn Locale-Dateien ergänzt. Erwarteter Stand: 598 Schlüssel je Sprache; CI muss dies noch durch Resource-Linking und Tests bestätigen.
- Tschetschenisch bleibt ein nicht zertifizierter Best-Effort-Entwurf; native Sprachprüfung ist weiterhin offen. RTL-/Layoutprüfung für Arabisch und Persisch ebenfalls offen.
- Implementierungs-Commit: `23560389f75616db699e6d73686e61737bae8d15` (Live-TV-Lokalisierung, 15 Schlüssel je Locale, Audit und Handoff).
- GitHub Actions Run #841 für diesen Commit: beim Handoff-Nachtrag `pending`; Ergebnis noch offen: https://github.com/music4ever2026-collab/Nebula2026/actions/runs/49017819692
- Ältere Runs #840 und davor nicht als Nachweis für diesen Commit verwenden. Keine Build-Freigabe vor grünem Ergebnis.

## Schnellstart für den nächsten Chat

1. Zuerst diesen aktuellen Abschnitt und danach die unten erhaltene ältere Übergabe lesen.
2. Aktuellen Branch-Head und die betroffenen Datei-SHAs erneut abrufen, bevor etwas geändert wird.
3. Ausschließlich auf `development` arbeiten. Package Name/Application ID und geschützte Systeme nicht verändern.
4. Den begonnenen Lokalisierungs-Audit fortsetzen. Änderungen bündeln; der Nutzer erlaubt ausdrücklich, dass ältere Actions-Runs durch neue Commits abgebrochen werden. Den finalen Run erst nach Abschluss des Arbeitsblocks laufen lassen.
5. Handoff nach jedem größeren Block aktualisieren. Build-Erfolge nur nach echter Prüfung melden.

## Projektregeln – verbindlich

- Repository: `music4ever2026-collab/Nebula2026`
- Branch: ausschließlich `development`; `main` bleibt unberührt.
- Application ID / Package Name: `de.firetvstick2k2.nebulastream` – nicht ändern.
- Geschützte Bereiche ohne ausdrückliche Zustimmung nicht verändern: Lizenzsystem, TSL1, Licence Studio, Product Claim, Topf-Secret-Admin-Aktivierung und Ephemeriden-Engine.
- Vor Dateiänderungen Branch-Head und Blob-SHA abrufen; Ref-Updates mit erwartetem SHA absichern.
- Zusammengehörige Änderungen in einem logischen Commit bündeln, unnötige CI-Läufe vermeiden.
- Keine grünen Builds behaupten, ohne den passenden GitHub-Actions-Lauf zu prüfen.

## Aktueller GitHub-/Actions-Stand

Die letzten Commits vor diesem Handoff-Update:

| SHA (Kurzform) | Änderung |
|---|---|
| `3e533fac5d4f` | Vier türkische XML-Apostrophe escaped; Resource-Compile-Fehler behoben |
| `6d90df6412b2` | Diagnose- und Private-Browser-Texte weiter lokalisiert; Diagnose-Fallbacks korrigiert |
| `4f9cff69799d` | Manifest-App-Label auf `@string/app_name` umgestellt; Ressource in allen zehn Sprachen ergänzt |
| `96ff1177912c` | Localization-Audit-Zahlen auf den aktuellen Bestand von 583 Schlüsseln korrigiert |

GitHub Actions zuletzt geprüft:
- **Run #839**, SHA `96ff1177912c`: beim letzten Abruf `in_progress`.
  https://github.com/music4ever2026-collab/Nebula2026/actions/runs/49016853393
- **Run #838** und **#837**: `cancelled`, weil neuere Commits folgten.
- **Run #836**: `success`; der Nutzer bestätigte zusätzlich, dass der Run grün ist.
  https://github.com/music4ever2026-collab/Nebula2026/actions/runs/49015502327
- **Run #835**: `failure`; Ursache waren nicht escapte Apostrophe in vier türkischen Strings. Im Commit `3e533fac5d4f` korrigiert.
- **Run #834**: `failure`; Ursache waren 17 fehlende Ressourcen, die bereits vom Kotlin-Code referenziert wurden. Diese wurden in allen zehn Sprachen ergänzt.

**Achtung:** Run #836 deckt den Resource-Repair ab, nicht zwingend alle späteren Quellcode-/Manifeständerungen. Für den aktuellen Branch ist ein neuer erfolgreicher Run erforderlich.

## Mehrsprachigkeit – aktueller Strukturstatus (12.12.2026)

Vorhandene Sprachen und Verzeichnisse:
- Deutsch `values`
- Englisch `values-en`
- Arabisch `values-ar`
- Französisch `values-fr`
- Türkisch `values-tr`
- Amharisch `values-am`
- Russisch `values-ru`
- Tschetschenisch `values-ce`
- Persisch `values-fa`
- Lettisch `values-lv`

Eine erneute direkte Prüfung aller zehn `strings.xml`-Dateien am Branch-Stand `96ff1177912c6aeb07497af7b2d1da40bccdc574` ergab:

| Prüfung | Ergebnis |
|---|---:|
| String-Schlüssel je Locale | 583 |
| Fehlende Schlüssel gegenüber Deutsch | 0 |
| Zusätzliche Schlüssel gegenüber Deutsch | 0 |
| Identische Schlüsselsets | Ja |
| Platzhalter-Signaturen abweichend | 0 |

`app_name` wurde in allen zehn Dateien ergänzt und im Manifest auf `@string/app_name` umgestellt. Der gemeinsame Wert `Nebula Stream` bleibt als Produktname absichtlich unverändert.

Diese Werte belegen nur strukturelle Parität und Platzhaltergleichheit. Sie beweisen **nicht**, dass jede Übersetzung sprachlich korrekt oder jede UI vollständig lokalisiert ist.

### Bereits umgesetzt – Lokalisierung

- [x] Große Übersetzungsrunde für Persisch und Lettisch: Menü, Radio, Discovery, Browser, Explorer, Musikbibliothek, Equalizer, TV, Playlists, Alarm, Berechtigungen, Player, Widgets und Timer.
- [x] MP3-Timer-/Status-/Werkzeugtexte in Arabisch, Französisch, Türkisch, Amharisch und Russisch bearbeitet.
- [x] Leere Playlist-Meldung in `NebulaMenu.kt` auf Ressource umgestellt.
- [x] Backup-/Restore-Dialoge, Statusmeldungen, Bestätigungen und Zusammenfassungen lokalisiert.
- [x] Diagnoseansicht, Export-/Löschmeldungen, Teilen-Dialog und Modulbezeichnungen lokalisiert.
- [x] Private-Space-PIN-Flows, Browserhinweise und Media-Detection-Texte lokalisiert.
- [x] TV-Guide, Senderverwaltung, Suche, Favoriten und leere Zustände lokalisiert.
- [x] DIVX-/Codec-Ansichten, LibVLC-Diagnose und Wiedergabe-Accessibility-Texte lokalisiert.
- [x] Musikbibliothek, Playlist-Aktionen, Equalizer/Bass Lab, Player-Steuerung und Radio-Accessibility-Texte in Ressourcen überführt.
- [x] Widget-Texte und Skull-Bass-Accessibility-Label lokalisiert.
- [x] Persische Sprachflagge als Lion-and-Sun-Vektordesign ergänzt; Locale-ID `fa` bleibt unverändert.
- [x] 17 fehlende Ressourcen in allen zehn Sprachen ergänzt: Sleep Timer, Private Space, Lizenzanzeige, Playlist-Trackcount und Discovery-Streamprüfung.
- [x] `player_volume_boost_help` in allen zehn Sprachen mit `formatted="false"` markiert, da Prozentbeispiele Literaltext sind.
- [x] Vier türkische XML-Apostrophe escaped; danach Run #836 grün bestätigt.
- [x] Diagnose-Löschaktion verwendet nun `menu_delete` statt hartcodiertem Deutsch.
- [x] Private-Browser-Kachel verwendet `private_space_title` statt hartcodiertem `PRIVATE`.
- [x] Diagnose-Log-Lesefallback verwendet die lokalisierte Ressource.
- [x] Diagnosemodul `INTERNET_RADIO` wird auf die lokalisierte Radio-Modulbezeichnung abgebildet.
- [x] Android-Manifest verwendet `@string/app_name` statt hartcodiertem App-Namen.

### Noch offen – Lokalisierung

- [ ] Vollständiger Sweep aller Kotlin-Unterpakete, Services, Dialoge, Benachrichtigungen, Accessibility-Texte, XML-Layouts, Widgets und Manifest-/Systemlabels.
- [ ] Harte UI-Texte in den verbleibenden Ansichten im Kontext prüfen; Marken, Genres, Einheiten, Formate, Protokolle und externe Medienmetadaten nicht blind übersetzen.
- [ ] Tschetschenische englische Reste prüfen und mit sprachlich belastbarer Übersetzung korrigieren. Bereits erkannte Kandidaten: `CLOSE`, `TIMER OFF`, englischer Sleep-Timer-Satz, Wiedergabe-Ende-Satz, `VOLUME`, `SLEEP`, `TRACKS`.
- [ ] Tschetschenische Ressourcen vollständig durch eine fließend sprechende Person prüfen lassen. Bis dahin nicht als fertig deklarieren.
- [ ] Arabisch und Persisch auf echten Geräten/Layouts mit RTL prüfen.
- [ ] Alle zehn Sprachen auf Smartphone, Tablet und Querformat auf Textlänge, Umbruch und abgeschnittene Inhalte prüfen.
- [ ] Nach Abschluss Android Resource Linking, Unit Tests und Release-Build in Actions erfolgreich verifizieren.

## Weitere bekannte Funktions-/Gerätehinweise

- **Explorer/Speicher:** Direkter Zugriff auf `/storage/emulated/0` plus SAF-Fallback ist vorhanden. Nutzer bestätigte, dass Ordner und Unterordner auf dem Huawei-Tablet korrekt angezeigt werden. Funktion nicht ohne Grund umbauen.
- **Erststart-Berechtigungen:** Mikrofon- und Speicherberechtigungen wurden auf dem Samsung-Gerät beim Start angefordert. Keine unnötigen Berechtigungen hinzufügen.
- **Radio Browser:** Dynamische Server-/Mirror-Ermittlung wurde eingebaut; 1LIVE ließ sich zeitweise abspielen. Wiederholte Suchanfragen und dauerhafte Fallbacks weiter testen.
- **Querformat/MP3:** Ein früherer Fix entfernte das Ausblenden der unteren Navigation und ergänzte Scrollen im MP3-Player. Für diesen Fix ist im aktuellen Handoff kein abschließender Nutzer-Test dokumentiert; Smartphone und Tablet im Querformat prüfen, Hochformat darf nicht regressieren.
- **Huawei AGS3K-W09 / EMUI 10.1 / Android 10:** Video- und IP-Stream-Wiedergabe funktionierte laut Nutzer gut. Erhalten.
- **Share-/Personal-Edition:** Viking- und DJane-Skins nur in Personal Edition, nicht in Share Edition. Build-Artefakte/Assets beider Varianten prüfen.
- **MP3-/Radio-Skin:** Bass-reaktive Visualisierung weiterführen, Vollbild/Text/Uhr lesbar halten und keine störenden Linien erzeugen.
- **Release:** Release 1.00 erst nach offenen Tests und ausdrücklicher Nutzerfreigabe.

## Zurückgestellte Features – ausdrücklich noch nicht anfangen

### Private Vault / verschlüsselter Container

Siehe `docs/PRIVATE_VAULT_HANDOFF.md`. Geplant, nicht implementiert. Versteckter Zugang durch sechsmaliges Tippen oben rechts im Explorer, PIN/Kennwort und optional Fingerabdruck, portable verschlüsselte Datei `nebula.nfault`, bevorzugt im gemeinsamen Downloads-Ordner, interne virtuelle Dateiverwaltung, Wiederherstellung nach Neuinstallation, keine unverschlüsselten Caches/Thumbnails. Containerformat und Kryptografie vor Implementierung sorgfältig prüfen; keine Eigenbau-Kryptografie.

### Stumm startender Videoplayer

Videos im integrierten NEBULA-Player sollen standardmäßig stumm starten. Ton nur nach ausdrücklicher Rückfrage („Möchtest du wirklich den Ton einschalten?“ mit Abbrechen/Ton einschalten); nächstes Video wieder stumm. Noch nicht implementiert.

**Startbedingung für beide Features:** Erst wenn die laufenden Übersetzungs-/Lokalisierungsarbeiten vollständig abgeschlossen und geprüft sind.

## Nächster konkreter Arbeitsblock

1. Run #839 bzw. den neuesten Actions-Lauf für den aktuellen Branch prüfen.
2. Den Quellcode-Audit im restlichen Paket und in Unterverzeichnissen fortsetzen, ohne geschützte Komponenten zu verändern.
3. XML-Layouts, Manifest, Benachrichtigungen und Widgets gezielt auf sichtbare hardcodierte UI-Texte prüfen.
4. Echte UI-Treffer in einem gebündelten Commit in Ressourcen überführen; alle zehn Sprachen ergänzen.
5. Chechisch als offenen Sprachqualitätsblock separat dokumentieren; keine geratenen Übersetzungen einchecken.
6. Erst nach Abschluss dieses Arbeitsblocks den finalen CI-Lauf auswerten und Handoff aktualisieren.

---

## Ältere Übergabe / historische Details

Der folgende Abschnitt stammt aus der vorherigen Übergabe vom 09.12.2026. Er bleibt zur Nachvollziehbarkeit erhalten; aktuelle Statusangaben stehen immer im oberen Teil dieses Dokuments.

---

# NEBULA Stream – Entwicklungs-Handoff (09.12.2026)

## Verbindliche Projektregeln

- Repository: `music4ever2026-collab/Nebula2026`
- Ausschließlich auf Branch `development arbeiten.
- `main` bleibt unangetastet.
- Android Application ID bleibt unverändert: `de.firetvstick2k2.nebulastream`.
- Geschützte Bereiche nicht ohne ausdrückliche Zustimmung ändern:
  - Lizenzsystem, TSL1, Licence Studio, Product Claim und Topf-Secret-Admin-Activation
  - Ephemeriden-Engine
- Vor jeder Dateiänderung den aktuellen Stand und Blob-SHA abrufen; Updates mit genau diesem SHA ausführen.
- Änderungen bündeln und unnötig viele CI-Läufe vermeiden.
- Nach JEDEM Commit ausschließlich den GitHub-Actions-Run-Link mitteilen (keine Commit-Links). Wenn noch kein Run ausgelöst wurde, ausdrücklich sagen. Run-Nummer und Status nur nennen, wenn tatsächlich geprüft.
- Keine Build-/Test-Erfolge behaupten, ohne sie verifiziert zu haben.
- Keine Release-1.0-Freigabe ohne ausdrückliche Zustimmung.

## Aktueller Repository-Stand

- Letzter bekannter Branch-Head auf `development`: `c92fb2f6fa7b551f9a2e18dd3e1033d559bc60dc`
- Letzter Commit: `Fix tablet navigation and MP3 scrolling`
- Letzter bekannter Actions-Lauf: Run #593, Status beim letzten Abruf `queued`.
- Actions-Übersicht: https://github.com/music4ever2026-collab/Nebula2026/actions
- Direkter Run-Link #593: https://github.com/music4ever2026-collab/Nebula2026/actions/runs/48196184017

## Zuletzt umgesetzt / bereits getestet

### Explorer und Speicherzugriff
- Direkter Zugriff auf `/storage/emulated/0` wird versucht.
- SAF-Fallback bleibt verfügbar; manuelle Auswahl des Speicherorts ist möglich.
- Nutzer hat auf seinem Huawei-Tablet bestätigt: Ordner werden angezeigt, Unterordner lassen sich öffnen und Inhalte werden korrekt dargestellt.
- Dieses funktionierende Verhalten erhalten und nicht ohne Grund umbauen.

### Erststart-Berechtigungen
- Runtime-Berechtigungen werden beim ersten Start angefordert.
- Nutzer hat auf seinem Samsung-Gerät bestätigt, dass direkt nach dem Start die zwei relevanten Berechtigungen (Mikrofon und Speicher) angefordert wurden.
- Keine unnötigen Berechtigungen hinzufügen.

### Radio Browser
- Server-/Mirror-Ermittlung wurde dynamisiert; neben den bekannten Endpunkten werden weitere Radio-Browser-Mirrors aufgelöst und ausprobiert.
- Ein Sender (1LIVE) ließ sich zwischenzeitlich abspielen; das Problem betraf vor allem die Suche/Server-Erreichbarkeit.
- Die dynamische Fallback-Änderung ist eingebaut, aber die dauerhafte Funktion muss im Alltag weiter beobachtet werden.

## Aktuell zu testen

### Navigation und MP3-Player im Querformat
- Nutzer meldete, dass im Querformat auf der Seite „Aktuell“ die untere Navigation fehlte.
- Im MP3-Player war der untere Bereich abgeschnitten und nicht erreichbar.
- Die Probleme traten sowohl auf dem Tablet als auch auf dem Smartphone im Querformat auf; es handelt sich also nicht nur um einen Tablet-Sonderfall.
- Letzter Commit hat die Landscape-Ausblendung der Bottom-Navigation entfernt und vertikales Scrollen im MP3-Player ergänzt.
- **Noch kein Nutzer-Testresultat für diesen neuesten Build dokumentiert.** Auf Smartphone und Tablet im Querformat testen lassen, bevor weitere Änderungen erfolgen.

## Offene NEBULA-Aufgaben / nächste Entwicklungsschritte

1. **MP3-Übersetzung vervollständigen**
   - Nutzer hatte bestätigt, dass der Sprachwechsel inzwischen funktioniert.
   - Im MP3-Bereich waren aber noch deutsche Texte sichtbar, konkret „Noch kein Titel ausgewählt“.
   - Alle MP3-Player-Texte auf String-Ressourcen/Übersetzungsabdeckung prüfen und in den unterstützten Sprachen vervollständigen.
   - Sprachwechsel in MP3-Player, Internet-Radio und den relevanten Ansichten testen.

2. **Querformat-Fixes verifizieren**
   - Bottom-Navigation auf „Aktuell“ prüfen.
   - MP3-Player bis zum unteren Bereich scrollen können.
   - Smartphone und Huawei-Tablet getrennt testen; Hochformat darf nicht regressieren.

3. **Radio-Browser-Suche stabilisieren**
   - Wiederholte Suchanfragen testen, nicht nur den ersten erfolgreichen Aufruf.
   - Bei Serverfehlern nachvollziehbare Fehlermeldung und robuste Mirror-Fallbacks beibehalten.
   - Stream-Wiedergabe darf durch Suchfehler nicht beeinträchtigt werden.

4. **Tablet-Oberfläche behutsam nacharbeiten**
   - Kleinere Layout-/Abstandsverbesserungen für große Displays erst nach den aktuellen Querformat-Tests.
   - Bestehende Video- und IP-Stream-Wiedergabe auf dem Huawei AGS3K-W09 (EMUI 10.1.0 / Android 10) unbedingt erhalten; Nutzer bestätigte, dass diese dort gut funktioniert.

5. **Share- und Personal-Edition weiter absichern**
   - Zwei APK-Ausgaben: Share Edition und Personal Edition.
   - Viking- und DJane-Skins gehören nur in die Personal Edition, nicht in die Share Edition.
   - Asset-Inhalte und Build-Artefakte beider Varianten prüfen.
   - Alte Build-Artefakte/Assets so verwalten, dass GitHub-Speicher nicht unnötig vollläuft.

6. **MP3-/Internet-Radio-Skin und Visualisierung**
   - Bass-reaktive Nebula-Skin-Grafik für MP3 und Internet-Streams weiterführen.
   - Vollbilddarstellung ohne störende Linien; Text und Uhr müssen lesbar bleiben und dürfen nicht überdeckt werden.
   - Vorhandene Viking-/DJane-Skins und Share-Edition-Ausschluss beachten.

7. **About-/Lizenzanzeige und Release-Vorbereitung**
   - About-Menü und Lizenzanzeige prüfen.
   - Release 1.00 erst nach Abschluss und Nutzerfreigabe der offenen Tests/Fixes.

## Nicht Teil der NEBULA-Codearbeit

- Die aktuelle Untersuchung mit PCAPdroid betrifft das Verhalten der externen Addis Media Network (AMN)-App, wenn eine Paketaufzeichnung gestartet wird.
- Beobachtung des Nutzers: Ohne aktive PCAPdroid-Aufzeichnung startet Addis Media Network und der Stream läuft; sobald die Aufzeichnung beginnt, bricht die Verbindung ab bzw. Addis meldet ein Internetproblem.
- AVG VPN ist laut Nutzer ausgeschaltet. Dieses externe App-/Capture-Verhalten ist kein bestätigter Fehler in NEBULA und soll nicht als NEBULA-Aufgabe verbucht werden.
- Die Addis-Media-Network-App/deren Stream ist ein separates Thema und nicht mit NEBULA-Streaming gleichzusetzen.

## Arbeitsweise für die nächsten Schritte

- Zuerst offenen CI-Lauf #593 prüfen und anschließend den neuesten Querformat-Build vom Nutzer testen lassen.
- Danach die MP3-Übersetzung gezielt vervollständigen und verwandte Sprachressourcen in einem gebündelten Commit korrigieren.
- Nach jedem Commit direkt den Actions-Link posten; keine Commit-Links.
- Keine Änderungen an geschützten Komponenten und keine Änderungen an `main`.


## CI-Nachtrag – 12.12.2026 (Run #842 / Kotlin-Fix)

- Run #842 wurde nicht nur abgebrochen, sondern ist tatsächlich fehlgeschlagen: Setup von JDK 17, Android SDK 36 und Gradle war erfolgreich; beide Varianten scheiterten beim Kotlin-Kompilieren von `MainActivity.kt`.
- Ursache: Beim lokalisierten Live-TV-Zeitstempel fehlte eine schließende Klammer im Aufruf `stringResource(R.string.tv_live_last_updated, ...)`. Dadurch meldete Kotlin zusätzlich einen fehlerhaften `if`-Ausdruck ohne korrekt erkannten `else`-Zweig und einen Folgefehler bei `stringResource`.
- Korrektur committed auf `development`: `7742cf3a3567202f415cc77bea604cb4bb5622d7` – nur die fehlende schließende Klammer ergänzt.
- Der neue Actions-Lauf für diesen Fix muss noch geprüft werden. Bis zu einem erfolgreichen Lauf sind Build und Tests ausdrücklich **nicht bestätigt**.
- Share-/Personal-Release-Schritte waren in Run #842 wegen des Kotlin-Fehlers übersprungen.
- Branch-Regel bleibt unverändert: ausschließlich `development`; `main` wurde nicht geändert.


## CI-Bestätigung und Explorer-Lokalisierungsrunde – 12.12.2026

- **Run #844 erfolgreich verifiziert** auf Branch `development`, Head `fa095cdfd460a897fe11a1f80f99706f0e5052ae`: Unit-Tests, Share-/Personal-Kompilierung, Signierung, Edition-APKs und Release-Publikation erfolgreich. Actions: https://github.com/music4ever2026-collab/Nebula2026/actions/runs/49018516709
- Explorer-Lokalisierungsrunde vorbereitet: 27 neue String-Ressourcen in allen zehn Locale-Dateien (de, en, ar, fr, tr, am, ru, ce, fa, lv). Sichtbare Aktionen, Speicherstatus, Fehler-/Erfolgsmeldungen, Editor-Hinweis und Dateikarten werden damit sprachabhängig.
- Explorer-Fehlermeldungen zeigen keine rohen System-Exceptions mehr, sondern stabile lokalisierte Meldungen. Das verhindert, dass englische oder geräteabhängige technische Fehlertexte in der Oberfläche erscheinen.
- Sortierlogik korrigiert: interne Schlüssel sind sprachneutral `Name/Date/Size/Type`; zuvor passten `Date/Size/Type` nicht zu den deutschen Vergleichswerten in der Sortierlogik.
- **Vault-Ziel:** Nach Abschluss des Lokalisierungs-Audits als nächstes größeres Feature beginnen. Anforderungen bleiben in `docs/PRIVATE_VAULT_HANDOFF.md`: versteckter Explorer-Einstieg nach sechsmaligem Tippen oben rechts, PIN/Kennwort und optional Biometrie, portabler verschlüsselter Container `nebula.nfault`, sichere Wiederherstellung und keine unverschlüsselten Caches/Thumbnails. Vor Implementierung Sicherheitsarchitektur und Containerformat prüfen; keine Eigenbau-Kryptografie.
- Qualitätsvorbehalt: Chechenisch ist Best-Effort und benötigt Sprachprüfung; Arabisch/Persisch benötigen RTL-/Layoutprüfung. Diese Punkte bleiben offen.


---

## Reader-Praxistest und Korrekturen – 20.12.2026

Aus dem Gerätetest des Nutzers wurden drei konkrete Punkte aufgenommen:

- [x] EPUB-Fehlerursache eingegrenzt: Androids XML-Parser unterstützt die fest angeforderte Xerces-Funktion `disallow-doctype-decl` nicht auf allen Geräten; die bisherige ungeschützte `setFeature`-Anforderung brach das Öffnen des EPUB bereits vor dem Parsen ab.
- [x] EPUB-XML-Verarbeitung angepasst: DOCTYPE-Deklarationen werden vor dem Parsen explizit abgewiesen; externe Entity-/DTD-Features und XInclude werden, soweit vom Parser unterstützt, deaktiviert. Nicht unterstützte optionale Parser-Flags blockieren gültige EPUB-Dateien nicht mehr.
- [x] Bücherregal: Buchkarten erhalten feste Abmessungen statt ihre Breite abhängig von der Anzahl der Bücher über `weight(1f)` aufzuteilen.
- [x] Untere Navigation: alle neun Einträge werden gleichmäßig über die verfügbare Breite verteilt; feste 54-dp-Spalten und horizontales Überlaufen entfallen.
- [ ] Nutzer-Test auf dem Gerät: EPUBs öffnen und Kapitel lesen, Darstellung bei 1/2/5 Büchern prüfen, untere Navigationsabstände und Erreichbarkeit aller neun Bereiche kontrollieren.
- [ ] Echte Cover-Vorderseiten aus EPUB-Metadaten ergänzen; PDF-Cover nur bei zuverlässig erkannter Vorderseite verwenden, sonst Titel-/Autor-Ersatzcover.
- [ ] Regalposition beim Öffnen/Schließen eines Buchs erhalten und Regal-/Kapitelverhalten weiter prüfen.

**Arbeitsregeln für diesen Block:** ausschließlich `development`; kein Build und keine GitHub Actions gestartet (Build-Minuten bleiben dem Nutzer vorbehalten). Package/Application ID, Lizenzsystem, TSL1, Licence Studio, Product Claim, Topf-Secret-Admin-Aktivierung und Ephemeriden-Engine bleiben unangetastet. Änderungen sind nicht als getestet oder gebaut zu deklarieren, bis der Nutzer den Build selbst ausführt.


---

## Navigationsleiste – Wiederherstellung des bisherigen Maßrasters (20.12.2026)

- [x] Nutzer bestätigte: Das Layout vor dem Hinzufügen des Reader-Menüpunkts war optisch und von den Abständen her bereits optimal.
- [x] Die zwischenzeitliche gleichmäßige `weight(1f)`-Verteilung wurde zurückgenommen.
- [x] Ursprüngliches Maßraster wiederhergestellt: feste Breite von 54 dp je Menüpunkt, bisherige Höhe (43 dp), bisherige Innenabstände und horizontales Scrollverhalten.
- [x] Reader bleibt als zusätzlicher letzter Menüpunkt hinter Explorer erhalten; die bestehenden Menüpunktgrößen werden nicht verkleinert.
- [ ] Nutzer prüft nach eigenem Build, dass die ursprünglichen Abstände/Größen wieder stimmen und Reader am Ende erreichbar ist.
- Keine Builds oder GitHub Actions gestartet.


---

## NEBULA kompakte Kopfzeile, Navigation und Reader-Landscape – 20.12.2026

Aus dem erneuten Gerätetest wurden folgende Anforderungen umgesetzt bzw. zur Prüfung aufgenommen:

- [x] Globale Kopfzeile kompakt und einzeilig: `NEBULA` und der jeweilige Menüname stehen nebeneinander; vertikale Höhe, Hamburger-Symbol und Abstände reduziert.
- [x] Versteckter Explorer-/Vault-Einstieg bleibt erhalten; die unsichtbare Trefferfläche wurde an die kompaktere Kopfzeile angepasst.
- [x] Untere Navigation: acht Plätze entsprechen exakt der verfügbaren Breite; die ursprünglichen Bereiche TV, Aktuell, Radio, Browser, Discovery, DivX, MP3 und Explorer passen gemeinsam in die erste Ansicht. Reader bleibt als neunter Eintrag dahinter und wird durch horizontales Wischen sichtbar. Keine Komprimierung auf eine feste 54-dp-Breite.
- [x] Reader-Bücherregal: dekorative Überschrift „NEBULA EBOOK / Bücherregal“ entfernt; Regal nutzt den frei gewordenen Platz. Außenabstände reduziert.
- [x] EPUB-WebView: bei Wechsel zwischen Hoch- und Querformat wird die WebView gezielt neu erzeugt; Viewport-/Wide-Viewport-/Overview-Einstellungen ergänzt und HTML für variable Breiten robuster gemacht.
- [ ] Gerätetest: alle Menüs auf einzeilige Kopfzeile und unveränderte Lesbarkeit prüfen.
- [ ] Gerätetest: Navigation im Hochformat – acht Einträge bis Explorer sichtbar, Reader durch Wischen erreichbar.
- [ ] Gerätetest: Bücherregal mit zusätzlicher Höhe/Regalreihen prüfen.
- [ ] Gerätetest: EPUB im Querformat öffnen, drehen und Kapitel wechseln; tatsächliche Textdarstellung bestätigen.
- Keine Builds oder GitHub Actions gestartet. Änderungen nur auf `development`; geschützte Lizenz-/Produkt-/Ephemeridenbereiche unberührt.


---

## Neue Reader-Idee: immersiver Doppelseitenmodus im Querformat – 20.12.2026

**Idee und Zielbild (vom Nutzer vorgeschlagen):** Wird das Gerät ins Querformat gedreht, soll der EPUB-Reader wie ein aufgeschlagenes Buch erscheinen. Die linke und rechte Bildschirmhälfte zeigen zwei aufeinanderfolgende Buchseiten. Der Inhalt wird abhängig von verfügbarem Platz, Schriftgröße, Zeilenabstand und Rändern automatisch paginiert.

**Darstellung und Bedienung:**
- [ ] Querformat: echter Doppelseitenmodus mit linker und rechter Seite.
- [ ] Textfluss über beide Seiten; keine zwei unabhängigen WebViews mit dupliziertem oder abgeschnittenem Inhalt.
- [ ] Seitenwechsel jeweils um einen Doppelseiten-Satz; Wischen und/oder Tippen zum Blättern.
- [ ] Immersiver Vollbildmodus: NEBULA-Kopfleiste, untere App-Navigation, Android-Statusleiste und System-Navigationsleiste ausblenden.
- [ ] Optionales Tippen blendet eine minimale Steuerung vorübergehend ein; erneutes Tippen blendet sie aus.
- [ ] Hochformat bleibt beim bestehenden einseitigen Lesemodus.
- [ ] Einstellungen wie Schriftgröße, Schriftfamilie, Zeilenabstand und Seitenränder müssen auch im Doppelseitenmodus berücksichtigt werden.
- [ ] EPUB-Lesefortschritt und Kapitelwechsel müssen über die neue Paginierung hinweg korrekt gespeichert/wiederhergestellt werden.

**Technischer Ansatz zur Prüfung:** EPUB-Inhalt in einer paginierten Layout-Engine darstellen (z.B. CSS columns mit exakt kontrollierter Spalten-/Seitenbreite und Scroll-/Offset-Steuerung oder eine geeignete EPUB-Rendering-Engine). Keine bloße nebeneinandergelegte WebView-Kopie. Seitenumbrüche, Bilder, Überschriften, Kapitelgrenzen und RTL-Inhalte prüfen. Android Immersive Sticky Mode für Status- und Navigationsleisten verwenden und Systemleisten bei Bedarf durch Nutzerinteraktion temporär einblenden.

**Status:** Als neue Produktidee dokumentiert, noch nicht implementiert. Vor Umsetzung Renderer, Seitenzählung/Navigation, Vollbildverhalten und EPUB-Kompatibilität gezielt untersuchen. PDF-Doppelseitenmodus separat bewerten.


### Präzisierung des Buchsatz-Ziels – Nutzerbestätigung (20.12.2026)

- [x] Nutzer hat klargestellt: Die Hochformat-Seitenaufteilung darf und soll im Querformat vollständig neu berechnet werden.
- [ ] Nicht die bisherige Hochformat-Seite links platzieren und rechts künstlich ergänzen.
- [ ] EPUB-Text responsiv neu umbrechen und fortlaufend über linke und rechte Buchseite setzen.
- [ ] Eine bisherige Hochformat-Seite darf je nach Inhalt, Schriftgröße und verfügbarem Platz auf zwei, vier oder mehr Querformat-Buchseiten verteilt werden.
- [ ] Entscheidend ist ein durchgängiger, gut lesbarer Buchsatz und ein dauerhaftes Doppelseiten-Erlebnis – nicht die Beibehaltung der alten Seitenumbrüche.
- [ ] Beide Seiten bilden stets eine zusammengehörige Doppelseite; Seitenzahlen/Fortschritt beziehen sich auf die neu berechnete Querformat-Paginierung.
- [ ] Beim Ändern der Schrift- oder Anzeigeeinstellungen muss die Doppelseiten-Paginierung neu berechnet werden, ohne den Lesefortschritt unnötig zu verlieren.

Diese Präzisierung ist verbindlicher Teil der noch nicht implementierten Reader-Spezifikation.
