# NEBULA Private Vault – aktuelle Übergabe

Stand: 15.12.2026
Repository: music4ever2026-collab/Nebula2026
Arbeitsbranch: development
Branch-HEAD vor dieser Übergabe: ab89d84a735d79f750c212758b1e3adafdc3acf7

## 1. Verbindliche Produktentscheidung

Der Tresor ist **eine einzelne, eigenständige und portable verschlüsselte Datei**.

- Er wird im vorhandenen NEBULA-Explorer erstellt, normalerweise unter Storage/Emulated/0 oder in einem anderen vom Benutzer gewählten Ordner.
- Der genaue Ordner ist nicht festgelegt. Die Datei darf nach dem vollständigen Schließen des Tresors mit dem normalen Android-Datei-Explorer verschoben werden.
- Nach dem Verschieben wird genau diese Datei in NEBULA am neuen Ort erneut ausgewählt und eingebunden.
- Die Datei darf nicht an ihren ursprünglichen Pfad, eine alte SAF-URI oder dauerhafte Daten im privaten App-Speicher gebunden sein.
- Die fünf Explorer-Speicherplätze sind nur Verknüpfungen/zuletzt verwendete Tresore. Sie speichern nicht den Tresorinhalt.
- Passwortschutz und angemessene authentifizierte Verschlüsselung sind Pflicht. Namen und Inhalte innerhalb des Containers sind verschlüsselt; außerhalb darf keine normale Inhaltsliste oder Medienvorschau sichtbar sein.
- Ziel ist alltagstauglicher Privatsphärenschutz, keine unnötig komplizierte Hochsicherheitslösung.
- Maximale Größe eines Containers: 10 GiB.

## 2. Gewünschter Ablauf

1. **Erstellen:** Im Explorer einen Zielordner auswählen und eine neue Tresordatei anlegen. Niemals eine vorhandene Datei still überschreiben.
2. **Einbinden:** Eine vorhandene Tresordatei aus einem beliebigen Ordner auswählen und mit dem Passwort öffnen.
3. **Arbeiten:** Dateien im geöffneten Tresor verwalten. Dauerhaft gespeichert wird ausschließlich verschlüsselter Inhalt im Container.
4. **Dismount:** Tresor vollständig schließen; Medienansichten und Dateihandles schließen, Sitzungsschlüssel aus dem Speicher entfernen und temporäre entschlüsselte Sitzungsdaten bestmöglich bereinigen.
5. **Verschieben:** Erst nach erfolgreichem Dismount die einzelne Tresordatei im normalen Datei-Explorer verschieben.
6. **Wieder einbinden:** Datei am neuen Ort auswählen und erneut mit dem Passwort öffnen.

## 3. Import und Export

- Import bietet ausdrücklich zwei getrennte Aktionen: **Kopieren** und **Verschieben**.
- Bei beiden Aktionen wird zunächst eine vollständige neue Container-Version aus dem bisherigen Tresorinhalt und den ausgewählten Dateien erstellt, lokal authentifiziert und in ein separates SAF-Dokument geschrieben. Das Ziel wird bytegenau zurückgelesen und mit dem authentifizierten Kandidaten verglichen.
- Bei **Kopieren** bleiben alle Quelldateien unverändert.
- Bei **Verschieben** darf die Quelldatei erst nach erfolgreicher Veröffentlichung und Read-back-Prüfung gelöscht werden. Wenn Android/SAF das Löschen nicht unterstützt oder verweigert, bleibt die Quelle erhalten und NEBULA meldet die tatsächlich gelöschte Anzahl.
- Die vorhandene Containerdatei wird nicht in-place überschrieben. Nach dem Import muss die neu erzeugte Datei erneut eingebunden werden.
- Export stellt ausgewählte Dateien in einen vom Benutzer gewählten normalen Ordner wieder her.
- Ein fehlgeschlagenes Container-Update darf den bisherigen gültigen Tresor nicht zerstören. Wenn ein SAF-Provider keine sichere Aktualisierung unterstützt, muss NEBULA eine neue Containerdatei anlegen und verifizieren, bevor der Benutzer die alte Datei ersetzt.
- Providerfähigkeiten wie Seek, Truncate, Rewrite oder atomare Ersetzung niemals ungeprüft voraussetzen.

## 4. Technischer Ist-Stand

### Vorhandene Bausteine
- `NebulaVaultContainer.kt` im Main-Source-Set: Prototyp eines einzelnen NFAULT01-Containers. Der komplette ZIP-Inhalt einschließlich Dateinamen wird als AES-256-GCM-Payload verschlüsselt. Passwort-KDF ist aktuell PBKDF2-HMAC-SHA256 mit 310.000 Iterationen. Der Prototyp verwendet lokale `File`-Pfade und ist noch keine vollständige SAF-/Personal-Edition-Integration.
- `VaultSafContainerStore.kt` im Main-Source-Set: SAF-Brücke zum Erstellen, Zurücklesen/Prüfen und Öffnen eines Containers. Sie nutzt private temporäre Arbeitsverzeichnisse und extrahiert nach erfolgreicher Authentifizierung in eine Sitzung. Providerverhalten und Fehlerpfade müssen für die gewünschte portable Nutzung überprüft werden.
- `VaultAccessActivity.kt` im Personal-Source-Set: portabler SAF-Einstieg zum Erstellen/Öffnen, Passwort-Setup/-Unlock, Dateiliste, Dismount-/Lifecycle-Bereinigung, geprüfte Versionsspeicherung sowie getrennte Importaktionen Kopieren/Verschieben. Export und Löschen vorhandener Tresor-Dateien fehlen weiterhin.
- `VaultFileRegistry.kt` und `VaultCryptoStore.kt`: neuere app-interne Registry-/Einzeldatei-Verschlüsselungsgrundlage. Diese Architektur ist **nicht** der gewünschte dauerhafte Speicher des portablen Tresors. Nicht ungeprüft weiterverwenden oder ausbauen. Vor Änderungen Referenzen und Datenfluss prüfen.

### Noch nicht umgesetzt bzw. nicht verifiziert
- Kopieren und Verschieben sind in der Personal-Vault-Activity integriert, aber noch nicht kompiliert oder auf Gerät/SAF-Providern getestet.
- Der Import fragt nach Rückkehr aus dem Android-Dateidialog das Tresor-Passwort erneut ab. Die entschlüsselte Sitzung wird weiterhin in `onStop()` geschlossen.
- Die neue Version wird als separates SAF-Dokument angelegt. Der Benutzer muss diese neue Datei anschließend selbst erneut einbinden.
- Die tatsächliche Löschfreigabe hängt vom SAF-Provider ab. Nicht löschbare Quellen bleiben erhalten.
- Export vorhandener Dateien fehlt weiterhin. Mehrfachauswahl und Löschen innerhalb der geöffneten Sitzung sind ergänzt.
- Die Explorer-Speicherplätze sind noch nicht als reine Container-Verknüpfungen integriert.
- Die gesamte Strecke Erstellen → Öffnen → Dismount → Verschieben → erneutes Einbinden ist noch nicht als zusammenhängende Funktion nachgewiesen.
- Run #1030 wurde vom Benutzer als grün bestätigt. Die nachfolgenden Änderungen zur Original-Authentifizierung und Versionsintegration wurden noch nicht gebaut oder auf Gerät/SAF-Providern getestet.

## 5. Nächste Arbeitsschritte

1. Aktuellen Branch-HEAD und alle betroffenen Datei-SHAs frisch abrufen.
2. Referenzen und Datenfluss von `NebulaVaultContainer`, `VaultSafContainerStore`, `VaultAccessActivity`, `VaultFileRegistry` und `VaultCryptoStore` prüfen.
3. Portable Container-API in der Personal-Vault-Activity integrieren: Erstellen, vorhandene Datei auswählen, Passwortprüfung, Öffnen, Dismount und sichere Erstellung einer neuen Version.
4. Sicherstellen, dass ein Container nach Dismount außerhalb der App verschoben und an einem anderen Ort erneut eingebunden werden kann.
5. Kopier-/MOVE-Import auf Gerät testen; danach Export integrieren. Alte Quelldateien niemals vor vollständiger Verifikation löschen.
6. Fehlerfälle, Abbruch, falsches Passwort, beschädigten Container, Größenlimit, Providerwechsel und Dismount-Lifecycle prüfen.
7. Erst wenn die portable Basis funktioniert, alte nicht mehr benötigte Tresorbausteine nach vollständiger Referenzprüfung bereinigen. Keine Explorer-/Dateimanager-Funktion beschädigen.

## 6. Projektregeln

- Ausschließlich auf `development` arbeiten.
- `main` niemals ändern, außer der Benutzer sagt ausdrücklich: „Please overwrite Main“.
- Vor jeder Dateiänderung aktuellen Branch-HEAD und SHA jeder betroffenen Datei abrufen.
- Package/Application ID bleibt `de.firetvstick2k2.nebulastream`.
- Lizenzsystem, TSL1, Licence Studio, Product Claim und Topf-Secret-Admin-Activation nicht ändern.
- Ephemeriden-Engine nicht anfassen.
- Öffentliche Repositories: Builds und GitHub Actions dürfen bei Bedarf gestartet werden. Private Repositories: wegen des begrenzten Kontingents keine unnötigen Builds oder Actions starten; nur nach ausdrücklichem Bedarf.
- Niemals Builds, Tests oder Geräteprüfungen als erfolgreich bezeichnen, ohne das konkrete Ergebnis geprüft zu haben.
- Bestehende Testdateien und Benutzerdateien nicht automatisch löschen oder überschreiben.
- `docs/PRIVATE_VAULT_HANDOFF.md` nach wesentlichen abgeschlossenen Änderungen knapp und aktuell halten.

## 7. Maßgebliche aktuelle Dokumentation

- Neustart-Spezifikation: `docs/PRIVATE_VAULT_RESTART_SPEC.md`
- Diese Übergabe ist die kurze operative Übersicht. Ältere historische Übergabeabschnitte wurden bewusst nicht übernommen, damit widersprüchliche, überholte Architekturentscheidungen nicht weiter als Arbeitsanweisung dienen.

## Start im nächsten Chat

Zuerst den aktuellen Stand von `development` samt HEAD-SHA prüfen und diese Übergabe sowie `docs/PRIVATE_VAULT_RESTART_SPEC.md` lesen. Danach die portable Containerintegration in der Personal-Vault-Activity umsetzen. Vorhandene gültige Container und Quelldateien unangetastet lassen, bis die neue Funktion vollständig verifiziert ist.


## 8. Implementierungsstand – erster Integrationsschritt

- Die Personal-Activity wurde von der alten app-internen Passwort-/Biometrie- und Registry-Startseite auf den portablen Containerablauf umgestellt.
- Die versteckte Explorer-Einstiegs-Geste (sechs Taps) in MainActivity bleibt erhalten und öffnet weiterhin VaultAccessActivity.
- Die Activity bietet jetzt "Neuen Tresor erstellen" über SAF CreateDocument sowie "Vorhandenen Tresor einbinden" über SAF OpenDocument.
- Beim Erstellen wird ein leerer NFAULT01-Container mit dem gewählten Passwort über VaultSafContainerStore erstellt, zurückgelesen und geprüft; danach wird er für die Sitzung geöffnet.
- Beim Einbinden wird die ausgewählte Dokumentdatei in eine temporäre private Sitzung kopiert, authentifiziert und extrahiert.
- Dismount und onStop/onDestroy entfernen die Sitzung und ihre temporären entschlüsselten Inhalte bestmöglich. Ein zusätzlicher Lifecycle-Guard verwirft ein Mount-Ergebnis, falls die Activity während des Öffnens bereits gestoppt wurde.
- Neue UI-Texte für diesen Einstieg sind nur in Deutsch in values/strings.xml ergänzt. Die zusätzlichen Übersetzungen für diese neuen Strings wurden auf Wunsch des Benutzers wieder entfernt. Bestehende App-Übersetzungen bleiben unberührt.
- Die bestehende Explorer-Einstiegsgeste in MainActivity wurde geprüft und nicht verändert.

### Noch ausdrücklich nicht fertig
- Im geöffneten Tresor werden aktuell nur Dateinamen/Kategorien/Größen angezeigt. Import, MOVE, Export, Datei löschen, Bild-/Videobetrachter und echte Inhaltsbearbeitung sind noch nicht integriert.
- Ein nicht-destruktiver Versionsablauf ist jetzt in die Activity eingebunden. Der Benutzer öffnet den Tresor, wählt „Neue Tresor-Version speichern“ und bestätigt erneut das aktuelle Passwort.
- prepareNewVersionStage(...) erstellt zunächst eine vollständige private Momentaufnahme des Originals und authentifiziert sie mit AES-GCM. Anschließend wird aus sämtlichen aktuellen Sitzungsdateien samt Kategorie-Metadaten eine neue verschlüsselte Kandidatendatei erstellt und ebenfalls authentifiziert.
- Erst nach erfolgreicher Vorbereitung wird die entschlüsselte Sitzung geschlossen und der Android-CreateDocument-Dialog geöffnet. Während der Dateiauswahl bleibt nur die verschlüsselte Kandidatendatei im privaten Cache; das Passwort wird gelöscht. Damit führt das Verlassen/Minimieren während des Dateidialogs nicht zu einer offen gehaltenen entschlüsselten Sitzung.
- writePreparedVersionAndVerify(...) schreibt den Kandidaten ausschließlich in ein separates SAF-Dokument. Die Originaldatei wird nur lesend geprüft. Das Ziel wird vollständig zurückgelesen und per Länge/SHA-256 bytegenau mit dem zuvor authentifizierten Kandidaten verglichen. Da der Kandidat vor dem Picker bereits AES-GCM-authentifiziert wurde und das Read-back byteidentisch sein muss, wird dieselbe authentifizierte Datei veröffentlicht.
- Original und neue Version werden niemals automatisch gelöscht oder ersetzt. Nach Erfolg informiert NEBULA, dass beide Dateien erhalten bleiben und der Benutzer selbst entscheidet. Abbruch oder Fehler bereinigt nur den temporären Kandidaten bzw. das neue Zieldokument, soweit der Provider dessen Löschung unterstützt.
- Der ältere Helfer createNewVersionAndVerify(...) bleibt vorhanden, wird vom neuen Activity-Ablauf aber nicht verwendet.
- Der Ablauf ist noch nicht auf realen SAF-Providern/Geräten getestet. Import/MOVE bleibt gesperrt.
- SAF-Provider-Kompatibilität, Erstellen im gewünschten Startordner, Geräteverhalten und tatsächliches Verschieben/erneutes Einbinden wurden noch nicht auf Gerät geprüft.
- Kein Build/Test wurde manuell gestartet; es gibt daher keine neue Build- oder Testaussage.

### Nächster konkreter Schritt
Die integrierte Versionsfunktion auf dem Gerät testen: richtiger/falscher Passwortfall, leeres und gefülltes Vault, Dateinamen/Kategorien, Abbruch des Dateidialogs, Fehler/Verweigerung durch SAF-Provider, Ziel mit gleichem Namen, Rücklesen und erneutes Einbinden der neuen Datei. Prüfen, dass beim Öffnen des Systemdialogs keine entschlüsselten Sitzungsdateien mehr vorhanden sind. Erst nach erfolgreicher Geräte-/Providerprüfung transaktionalen Import/MOVE entwickeln und freigeben.


## 9. Medienansichten – Implementierungsschritt

- Die bestehende Tresor-Dateiliste öffnet erkannte Bild- und Videodateien per Antippen in einer Vollbildansicht.
- Bilder werden mit Coil angezeigt und lassen sich per horizontalem Wischen durchblättern. Die Vollbildansicht zeigt Dateiname und Bildposition.
- Videos werden über die bereits vorhandene Media3-Abhängigkeit abgespielt. Der Player startet mit Lautstärke 0 und spielt standardmäßig lautlos.
- Eine Tonfreigabe erfordert drei aufeinanderfolgende ausdrückliche Bestätigungen. Bei Abbruch bleibt die Wiedergabe stumm.
- Beim Verlassen der Videoansicht wird die Wiedergabe gestoppt und der ExoPlayer freigegeben. Beim Wechsel in den Hintergrund wird die Vault-Sitzung geschlossen und die Medienansicht beendet.
- FLAG_SECURE bleibt aktiv; zusätzlich werden Systemleisten in den Medienansichten ausgeblendet.
- Noch nicht auf Gerät/SAF-Providern getestet. Zu prüfen sind Bildformate, sehr große Bilder, Videoformate/Codecs, Vollbildverhalten, Audio-Bestätigungsdialoge und sofortiges Stoppen bei App-Minimierung.
- Import/MOVE, Löschen, Export und dauerhafte Aktualisierung des Containers sind weiterhin nicht umgesetzt. Die Dateiliste ist derzeit noch keine vollständige Dateiverwaltung.


## 10. Medienansichten – Orientierung und Vollbildverhalten

- In Hochformat bleiben Bild- und Videobetrachter in der normalen App-Ansicht mit sichtbaren Android-Systemleisten.
- Beim Drehen ins Querformat wechseln beide Ansichten automatisch in den immersiven Vollbildmodus; beim Zurückdrehen ins Hochformat erscheinen Systemleisten und normale Ansicht wieder.
- Die Vault-Activity verarbeitet Orientierungs-/Größenänderungen ohne Activity-Neustart, damit eine geöffnete entschlüsselte Sitzung beim Drehen nicht durch einen Lifecycle-Neustart verloren geht.
- Noch nicht auf dem Gerät geprüft; insbesondere Rotation während laufender Videowiedergabe und die sofortige Rückkehr aus Quer- in Hochformat testen.


## 11. Medien-Zoom per Zwei-Finger-Geste

- Bildbetrachter: Pinch-to-Zoom bis 5x sowie Verschieben des vergrößerten Bildes mit zwei Fingern; Doppeltippen setzt Zoom und Position zurück. Wischen zwischen Bildern bleibt als Pager-Geste vorgesehen.
- Videobetrachter: Pinch-to-Zoom bis 4x sowie Verschieben des vergrößerten Bildes; Doppeltippen setzt Zoom und Position zurück. Die Skalierung liegt auf der PlayerView, der Player selbst bleibt unverändert.
- Noch nicht auf Gerät getestet. Zu prüfen sind Gestenkonflikte zwischen Bild-Pager und Zoom, Touch-Steuerung des Videoplayers, Zoomgrenzen und Rücksetzen beim Wechsel der Datei.


## 12. Run #1041 – Compile-Fehler behoben

- Die UI-Funktion `VaultAccessScreen` erhielt `imageIndex` und `videoFile` nicht als Parameter, obwohl sie diese Werte für die Medienansichten verwendet. Beide Zustände werden nun explizit von der Activity übergeben.
- Im Videobetrachter wurde die lokale ExoPlayer-Variable in `exoPlayer` umbenannt und die Zuweisung an `PlayerView.player` explizit über `this.player` vorgenommen. Damit wird die Kotlin-Mehrdeutigkeit „val cannot be reassigned“ beseitigt.
- Run #1041 schlug bei `compilePersonalDebugKotlin` mit genau diesen drei Compilerfehlern fehl; die Fehlerursachen wurden anhand des Job-Logs korrigiert.
- Die Korrektur ist noch nicht durch einen nachfolgenden Workflow bestätigt. Kein manueller Build oder Actions-Start wurde ausgelöst.


## 13. Explorer-Kopfzeile und Tresor-Einstieg – Korrektur

- Der unsichtbare 48-dp-Tapbereich am rechten Rand der globalen Kopfzeile wurde entfernt. Die Sechs-Tap-Geste liegt jetzt direkt auf dem sichtbaren Abschnittstitel „Explorer“; sie wird nur in der Personal-Edition und nur bei geöffnetem Explorer gezählt. Der vorhandene 2,2-Sekunden-Zeitablauf bleibt bestehen.
- Die Explorer-Kopfzeile wird im Hochformat zweizeilig aufgebaut: Titel/Sortiermenü oben, Speicher-/iAdb-/Kachelaktionen darunter. Die Dateiverwaltungs-Überschrift muss dadurch nicht mehr mit den Schaltflächen um dieselbe Zeilenbreite konkurrieren.
- Im Querformat bleibt die bisherige einzeilige Anordnung erhalten.
- Geräteprüfung steht noch aus. Zu prüfen sind Layout bei normaler und großer Android-Schrift, Kacheln/Liste, Sortiermenü, Speicher/iAdb und der neue Sechs-Tap-Einstieg.


## 14. Run #1043 – fehlende Compose-Imports korrigiert

- Run #1043 schlug beim Kotlin-Compile beider Varianten fehl, weil `NebulaExplorerScreen.kt` die neuen Modifier-/Scroll-State-Aufrufe `horizontalScroll` und `rememberScrollState` verwendete, die Imports jedoch fehlten.
- Beide Imports wurden ergänzt. Der Run war zuvor bis zur Kotlin-Kompilierung gekommen; APK-Erstellung und Release-Schritte wurden übersprungen.
- Korrektur committed; neuer Workflow muss die Kompilierung bestätigen.


## 15. Private-Vault-Geste – Position nach Nutzerkorrektur

- Die Sechs-Tap-Geste sitzt ausdrücklich im leeren Bereich oben rechts in der globalen NEBULA-Kopfzeile, und zwar nur wenn der Explorer geöffnet ist (Personal Edition).
- Der sichtbare Titel „Explorer“ ist wieder ohne Sonderfunktion.
- Der leere Touchbereich ist 56 dp groß und öffnet ausschließlich nach sechs Taps innerhalb des bestehenden 2,2-Sekunden-Fensters den Private Vault.
- Kein Navigations-/Minimieren-Befehl ist an diesen Bereich gebunden.
- Geräteprüfung steht aus.


## 16. Vault-Startabsturz – Ursache und Korrektur

- Diagnose aus Nutzerprotokoll vom 15.12.2026: Die Sechs-Tap-Geste wurde korrekt erkannt und `VaultAccessActivity` gestartet. Der Prozess stürzte beim Instanziieren ab.
- Ursache: `deviceOrientation` las `resources.configuration.orientation` bereits im Activity-Property-Initializer (VaultAccessActivity.kt, zuvor Zeile 37), bevor Android den Activity-Context angehängt hatte. Das führte zu einer NullPointerException in `ContextWrapper.getResources()`.
- Korrektur: Property startet mit `Configuration.ORIENTATION_UNDEFINED`; der tatsächliche Orientierungswert wird unmittelbar nach `super.onCreate(savedInstanceState)` ausgelesen.
- Damit sollte der Tresor-Start nicht mehr an dieser Initialisierungs-NPE scheitern. Ein erfolgreicher Workflow und Gerätetest stehen noch aus.


## 17. Temporärer Screenshotmodus für die UI-Diagnose

- Der Activity-weite `FLAG_SECURE`-Schutz wurde vorübergehend aus `VaultAccessActivity` entfernt, damit der Nutzer Screenshots der Vault-Oberfläche, Dialoge und Darstellungsfehler zur Diagnose teilen kann.
- Die Änderung betrifft ausschließlich die Private-Vault-Activity; der globale NEBULA-Screenshotschutz wird nicht verändert.
- Diese Freigabe ist ausdrücklich temporär. Nach Abschluss der visuellen Prüfung `FLAG_SECURE` in `VaultAccessActivity.onCreate()` wieder aktivieren und den Geräteschutz erneut prüfen.
- Bis zur Wiederherstellung des Schutzes können Inhalte des geöffneten Tresors über Android-Screenshot-/Aufnahmefunktionen erfasst werden. Daher nur für die vereinbarte Diagnosephase verwenden.

## 18. Importaktionen – Kopieren und Verschieben

- In der geöffneten Tresoransicht gibt es jetzt zwei getrennte Aktionen: „Kopieren“ und „Verschieben“. Beide öffnen die Android-Dateiauswahl für mehrere Dateien.
- Nach Rückkehr aus der externen Dateiauswahl wird das aktuelle Tresor-Passwort erneut abgefragt. Hintergrund: Die Activity dismountet den entschlüsselten Sitzungsspeicher weiterhin konsequent in `onStop()`; während des Systemdialogs bleibt keine Klartext-Sitzung geöffnet.
- Die ausgewählten Quellen werden zunächst in einen privaten temporären Importordner gestreamt. Dateinamen werden geprüft; doppelte Namen gegenüber dem vorhandenen Tresor oder innerhalb der Auswahl werden abgelehnt, statt Dateien zu überschreiben. Kategorien werden anhand des MIME-Typs als Bilder, Videos oder Dateien zugeordnet.
- Anschließend wird eine vollständige neue Container-Version aus dem bisherigen Tresorinhalt und den ausgewählten Importdateien erstellt und lokal authentifiziert. Die entschlüsselte Sitzung und der temporäre Importordner werden vor dem Ziel-Dateidialog entfernt.
- Die neue Version wird ausschließlich in ein separates SAF-Dokument geschrieben und anschließend bytegenau zurückgelesen und mit dem authentifizierten Kandidaten verglichen. Der bisherige Tresor bleibt unverändert. Nach dem Speichern muss der Benutzer die neu angelegte Datei „NEBULA-Privat-neu.nfault“ zum Prüfen erneut einbinden.
- Bei „Kopieren“ bleiben die Quelldateien unverändert.
- Bei „Verschieben“ wird die Quelle erst nach erfolgreichem Schreiben und Read-back-Vergleich gelöscht. Vor dem Löschversuch wird geprüft, ob der SAF-Dokumentanbieter `FLAG_SUPPORTS_DELETE` meldet. Nicht löschbare oder fehlgeschlagene Quellen bleiben erhalten; die Erfolgsmeldung nennt die Zahl der tatsächlich gelöschten Quelldateien.
- Abbruch der Zielauswahl oder ein Fehler vor erfolgreicher Veröffentlichung löscht keine Quelldateien. Es wird nur der temporäre Kandidat bereinigt, soweit möglich.
- Noch nicht auf Gerät/SAF-Providern getestet. Insbesondere müssen Kopier-Test mit Dismount/App-Neustart/Remount und danach ein separater MOVE-Test mit Prüfung des Quellordners durchgeführt werden.
- Es wurde kein Build, Testlauf und keine GitHub Action manuell gestartet. Kompilierung und Geräteverhalten sind daher ausdrücklich unbestätigt.

## 19. Dateien im geöffneten Tresor löschen

- In der geöffneten Tresoransicht gibt es „Auswählen“. Dateien lassen sich einzeln über Kontrollkästchen oder durch Antippen ihrer Zeile markieren; mehrere Dateien können gemeinsam ausgewählt werden.
- „Ausgewählte löschen“ zeigt vor dem Entfernen eine Sicherheitsabfrage mit der Anzahl der markierten Dateien.
- Bestätigtes Löschen entfernt die Dateien aus dem entschlüsselten Sitzungsspeicher und aktualisiert die angezeigte Dateiliste. Fehler beim lokalen Löschen werden gemeldet.
- Wichtig: Die Änderung ist zunächst nur in der geöffneten Sitzung. Zum dauerhaften Übernehmen muss anschließend „Neue Tresor-Version speichern“ verwendet und die neue separate Tresordatei gespeichert werden. Die bisherige Tresordatei bleibt unverändert und enthält bis zu einer späteren bewussten Bereinigung weiterhin ihre ursprünglichen Dateien.
- Nach Dismount ohne Speichern ist die Sitzung verworfen; beim erneuten Einbinden der bisherigen Containerdatei erscheinen die zuvor gelöschten Dateien wieder. Das ist beabsichtigter Schutz vor versehentlichem Verlust.
- Noch nicht kompiliert oder auf Gerät getestet. Zu prüfen: Einzeldaten löschen, Mehrfachauswahl, Abbruch der Sicherheitsabfrage, Speichern der neuen Version, Dismount/App-Neustart/Remount und Kontrolle, dass die gelöschten Dateien in der neuen Version fehlen.


## 20. Compose-Syntaxfehler nach Run #1058 korrigiert

- Run #1058 meldete in `VaultAccessActivity.kt` bei Zeile 816 einen Kotlin-Parserfehler: `Expecting '}'`.
- Ursache war eine nicht geschlossene Compose-`Column` innerhalb der Dateizeile. Dadurch war `HorizontalDivider()` noch innerhalb der Column verschachtelt und die umgebenden Row-/LazyColumn-Blöcke waren strukturell unausgeglichen.
- Die fehlende schließende Klammer wurde unmittelbar vor `HorizontalDivider()` ergänzt. Die Trennlinie ist damit wieder Geschwisterelement der Dateizeile innerhalb des LazyColumn-Eintrags.
- Korrektur committed auf `development`; ein neuer öffentlicher Repository-Workflow darf den Commit automatisch prüfen. Der neue Run muss die Kompilierung erst noch bestätigen.
- Die Änderungen an Kopieren/Verschieben und Mehrfach-Löschen bleiben ansonsten unverändert. Geräte-/SAF-Tests stehen weiterhin aus.

## 21. Aktueller Übergabestand – 15.12.2026

### Repository
- Repository: `music4ever2026-collab/Nebula2026`
- Ausschließlich Branch `development`; `main` bleibt unangetastet.
- Vor diesem Dokumentationsupdate: HEAD `293ce3a2e50c1da436e4441ea7dacdb8c84cf41d`.
- Letzter Code-Commit: `50b4e78e60662f352db4057e0624e39ab8426092`.
- Letzter Code-Datei-Blob: `139673a5f50042967dcfcd7a2ec15677036d765f`.

### Behobener Fehler
- Run #1058 schlug mit `VaultAccessActivity.kt:816:2 Syntax error: Expecting '}'` fehl.
- Ursache: Die innere Compose-`Column` für den Dateitext war vor `HorizontalDivider()` nicht geschlossen.
- Fehlende Klammer wurde ergänzt. `HorizontalDivider()` steht wieder außerhalb der Dateitext-Column, aber innerhalb des LazyColumn-Eintrags.
- Änderung: Commit `50b4e78e60662f352db4057e0624e39ab8426092`.
- Es wurde nur die betroffene Kotlin-Datei geändert; die Import- und Mehrfach-Löschlogik blieb unverändert.

### Laufender Workflow
- Run #1059 – Android Build:
  https://github.com/music4ever2026-collab/Nebula2026/actions/runs/49654098920
- Run-ID: `49654098920`
- Getesteter Commit: `50b4e78e60662f352db4057e0624e39ab8426092`
- Zuletzt abgefragter Status: `in_progress`; Ergebnis: `noch nicht abgeschlossen`.
- Sobald der Run abgeschlossen ist, Ergebnis und Job-Logs kontrollieren. Insbesondere prüfen, ob Kotlin-Compile und Unit-Tests erfolgreich sind. Ein grüner Build ist bis zur bestätigten Abschlussmeldung nicht behauptet.

### Nächste Schritte
1. Run #1059 bis zum Abschluss beobachten und Ergebnis/Logs prüfen.
2. Falls erneut rot: konkreten ersten Compiler-/Testfehler aus den Logs beheben. Vor jeder Änderung HEAD und Datei-SHA frisch abrufen.
3. Bei erfolgreicher Kompilierung die Vault-Funktionen auf dem Gerät testen:
   - Tresor öffnen und Dateiliste prüfen.
   - Mehrfachauswahl und Löschen testen.
   - Neue Tresor-Version speichern, dismounten und neu einbinden.
   - Kopieren testen: Quelldateien müssen erhalten bleiben.
   - Verschieben separat testen: Quellen dürfen erst nach erfolgreichem Read-back-Vergleich gelöscht sein.
   - App-Neustart, Abbruch des Dateidialogs und SAF-Provider-Verhalten prüfen.
4. Geräte-/SAF-Tests sind noch nicht durchgeführt und dürfen nicht als bestanden bezeichnet werden.

### Arbeitsregeln / Build-Policy
- Öffentliche Repositories: Builds und GitHub Actions dürfen bei Bedarf gestartet werden.
- Private Repositories: wegen begrenztem Kontingent keine unnötigen Builds oder Actions starten; nur bei ausdrücklichem Bedarf.
- Keine Änderungen an `main`.
- Package/Application ID bleibt `de.firetvstick2k2.nebulastream`.
- Lizenzsystem, TSL1, Licence Studio, Product Claim, Topf-Secret-Admin-Activation und Ephemeriden-Engine nicht verändern.
- Vor jedem Datei-Edit aktuellen Branch-HEAD und SHA der betroffenen Datei abrufen.
- Benutzerdateien und bestehende Tresorcontainer niemals ungeprüft überschreiben oder löschen.
- Keine Build-, Test- oder Geräteerfolge behaupten, ohne die konkreten Ergebnisse geprüft zu haben.

