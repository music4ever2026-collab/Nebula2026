# NEBULA Vault – Containerformat und Sicherheitsarchitektur


> **Status-Hinweis vom 14.12.2026:** Die nachfolgenden Abschnitte dokumentieren den früheren, deutlich komplexeren Architekturentwurf und die damaligen Prüfungen. Für den ersten funktionsfähigen Prototyp ist dieser Entwurf ausdrücklich zurückgestellt. Maßgeblich ist jetzt der einfache, isolierte Container-Meilenstein in Abschnitt „Prototyp v1“ am Dokumentende. Bestehende Explorer-, Player- und Private-Space-Funktionen bleiben unangetastet.

**Dokumentstatus:** Technischer Architekturentwurf – vor Implementierung zu validieren  
**Stand:** 12.12.2026  
**Repository:** `music4ever2026-collab/Nebula2026`  
**Zielbranch:** `development`  
**Ausgangs-Head:** `b6bcac97968cda32e3d8b39eb7e5d5a0922b1bbd`  
**Standard-Containername:** `nebula.nfault`  
**Implementierungsstatus:** Nicht implementiert. Dieses Dokument legt Architekturentscheidungen und notwendige technische Prüfungen fest.

---

## 1. Ziel und nicht verhandelbare Eigenschaften

NEBULA Vault ist ein portabler, verschlüsselter Dateicontainer in genau einer Datei. Die Datei muss kopiert und außerhalb der App gesichert werden können. Nach einer NEBULA-Neuinstallation oder auf einem anderen kompatiblen Android-Gerät muss der Container ausschließlich mit dem Benutzerkennwort wiederherstellbar sein.

Verbindliche Eigenschaften:

- Keine Abhängigkeit von einem ausschließlich lokal vorhandenen Android-Keystore-Schlüssel.
- Benutzerdefinierter Containerdateiname; Standard `nebula.nfault`, Dateiendung `.nfault` bleibt fest. Ein späteres Umbenennen der Containerdatei darf keine Neuverschlüsselung auslösen.
- Keine unverschlüsselten Dateiinhalte, Namen, Vorschaubilder oder Medien-Caches außerhalb des Vault.
- Authentizität und Integrität jeder verschlüsselten Dateneinheit.
- Absturzsichere, nachvollziehbare Metadaten-Commits; vorhandene Container niemals stillschweigend neu initialisieren.
- Große Dateien müssen gestreamt werden können; keine vollständige Datei und kein kompletter Container im RAM.
- Neue UI-Texte ab dem ersten Implementierungsschritt in allen zehn vorhandenen Sprachen.
- Bestehende Explorer-, Player-, Backup- und geschützte Lizenzbereiche nicht unnötig verändern.

## 2. Befund aus dem bestehenden Repository

Prüfstand: Branch `development`, Head `b6bcac97968cda32e3d8b39eb7e5d5a0922b1bbd`.

| Datei / Bereich | Befund |
|---|---|
| `NebulaExplorerScreen.kt` | Compose-Explorer; unterstützt direkten Dateizugriff und SAF-Baum-URIs. |
| Explorer-Speicherzugriff | Persistente SAF-URI-Berechtigungen werden bereits verwendet. Direkter Zugriff hängt von Android-Version und All-Files-Zugriff ab. |
| `NebulaPlayerScreen.kt` | Bestehender Media3-/ExoPlayer-Pfad für normale Wiedergabe. |
| `MainActivity.kt` | Explorer wird als Bereich der Hauptoberfläche eingebunden; Lifecycle-Callbacks sind vorhanden. |
| `AndroidManifest.xml` | minSdk 26, targetSdk 36; vorhandene Storage-Berechtigungen; `PrivateSpaceActivity` läuft in einem separaten Prozess. |
| `app/build.gradle.kts` | Media3 ist vorhanden; keine erkennbare Tink-, Argon2- oder Biometric-Abhängigkeit in diesem Prüfstand. |

Relevante geprüfte Datei-SHAs:

- `NebulaExplorerScreen.kt`: `50e7b0887201ca2fb668ebb981f205c3df7f4c98`
- `NebulaPlayerScreen.kt`: `9b095e1ca196c7d8ae8d19b9bdae99e90a1a2f68`
- `MainActivity.kt`: `2017ab3f90f041910f739c85620ae62b72845f3b`
- `AndroidManifest.xml`: `5064381ea30d830a6e17fc3db19b81c6959410f0`
- `app/build.gradle.kts`: `ab4e2d002a8633b8f030d32a4397d9293b9fff3f`

Die bestehende Explorer-Implementierung ist kein Grund, den Vault in den Explorer-Dateioperationen zu verankern. Der Vault soll eine eigene Storage-Abstraktion und eigene Dateiverwaltung erhalten. Der Explorer dient zunächst nur als versteckter Einstiegspunkt.

## 3. Vorgeschlagene Containerarchitektur

### 3.1 Grundmodell: append-only Container mit verschlüsselten Objekten

Vorgeschlagen wird ein versioniertes Containerformat mit:

1. einem kleinen öffentlichen Header,
2. zwei abwechselnd verwendeten, authentifizierten Commit-Slots,
3. einem append-only Datenbereich mit verschlüsselten Dateiobjekten,
4. verschlüsselten Manifest-Versionen, die den aktuellen Verzeichnisbaum und die Objektpositionen enthalten.

Die Containerdatei wächst dynamisch. Die gewählte Kapazität ist eine logische Obergrenze; sie wird nicht beim Erstellen vollständig auf dem Datenträger reserviert.

Dateien werden beim Import als neue verschlüsselte Objekte angehängt. Eine Änderung an einer Datei erzeugt zunächst ein neues Objekt. Erst nach erfolgreichem Schreiben und Prüfen wird ein neues Manifest veröffentlicht. Löschen und Umbenennen ändern zunächst nur das verschlüsselte Manifest. Alte, nicht mehr referenzierte Daten bleiben bis zu einer späteren sicheren Komprimierung/Neuaufbau-Operation im Container und werden nicht voreilig überschrieben.

### 3.2 Logischer Aufbau

| Bereich | Inhalt | Vertraulichkeit |
|---|---|---|
| Header | Magic, Formatversion, KDF-Kennung und Parameter, Salt, zufällige Vault-ID, logische Kapazität, Schlüsselumschlag | Einige technische Parameter sichtbar; keine Namen oder Dateipfade |
| Commit-Slot A/B | Generation, Manifest-Offset und -Länge, Authentifizierungsdaten | Keine Dateinamen; kryptografisch authentifiziert |
| Objektbereich | Verschlüsselte Dateiobjekte und verschlüsselte Manifest-Blobs | Inhalt und Metadaten verschlüsselt |
| Manifest | Ordnerbaum, Dateinamen, MIME-/Typinformationen, Größen, Zeitstempel, Objekt-IDs und Schlüsselreferenzen | Vollständig verschlüsselt |

Die endgültigen Byte-Offsets, Feldbreiten, Endianness, Alignment-Regeln und die Format-Magic werden erst nach einem Parser-/Writer-Prototyp festgeschrieben. Das Format erhält eine explizite Versionsnummer und Regeln für zukünftige Migrationen.

### 3.3 Commit- und Wiederherstellungsprinzip

Vorgesehener Schreibablauf:

1. Neue verschlüsselte Objektdaten vollständig anhängen.
2. Datenbereich synchronisieren und Schreibfehler prüfen.
3. Neue verschlüsselte Manifest-Version anhängen.
4. Manifest synchronisieren und kryptografisch prüfen.
5. Den jeweils inaktiven Commit-Slot mit höherer Generation aktualisieren.
6. Slot zurücklesen und authentifizieren.
7. Erst dann den Vorgang in der UI als abgeschlossen melden.

Beim Öffnen werden beide Slots unabhängig geprüft. Der höchste gültige Commit, dessen Manifest vollständig authentifiziert und lesbar ist, ist maßgeblich. Ein beschädigter neuer Slot darf den vorherigen gültigen Commit nicht zerstören.

**Wichtig:** Das ist ein Protokollentwurf, keine Garantie für jeden Android-Dokumentanbieter. Ob ein Provider Positionsschreibzugriffe, Synchronisierung und verlässliches Zurücklesen unterstützt, muss zur Laufzeit geprüft werden. Ohne geeignete Schreibsemantik darf der Vault keine Änderungen als sicher abgeschlossen melden.

## 4. Kryptografie und Schlüsselhierarchie

### 4.1 Benutzerkennwort und Master-Key

Empfohlener Ansatz:

- Bei der Erstellung wird ein kryptografisch zufälliger Vault-Master-Key (VMK) erzeugt.
- Ein individuelles Salt wird im Header gespeichert.
- Das Benutzerkennwort wird mit Argon2id und versionierten Parametern in einen Schlüsselableitungsschlüssel (KEK) umgewandelt.
- Der KEK verschlüsselt/authentifiziert den VMK in einem Schlüsselumschlag.
- Aus dem VMK werden mit HKDF-SHA-256 getrennte Schlüssel für Manifest-Authentifizierung, Commit-Slots und weitere klar getrennte Zwecke abgeleitet.
- Kennwortänderungen können den VMK neu umschlagen, ohne alle Dateiobjekte neu zu verschlüsseln.

Das Kennwort wird weder gespeichert noch protokolliert. Temporäre Kennwort- und Schlüssel-Arrays werden nach Möglichkeit überschrieben; JVM-/Android-Speicherkopien und Garbage Collection verhindern jedoch eine absolute Garantie des Löschens aus RAM.

### 4.2 KDF-Parameter

Argon2id ist der bevorzugte Kandidat. Eine gepflegte Java-/Android-Implementierung, ihre genaue Version, Lizenz, API-26-Kompatibilität und ihr Verhalten auf schwächeren Geräten müssen vor Aufnahme in Gradle geprüft werden.

Parameter werden im Container versioniert gespeichert und bei der Entsperrung gegen sichere Mindest- und Höchstwerte validiert. Das verhindert, dass manipulierte Header beliebig hohe Speicher- oder Rechenanforderungen erzwingen.

Die endgültigen Parameter werden auf realen Zielgeräten gemessen und festgelegt. Kein stiller Wechsel auf eine schwächere KDF bei Fehlern. Falls Argon2id nicht zuverlässig verfügbar ist, wird die Alternative ausdrücklich dokumentiert und vor Implementierung entschieden.

### 4.3 Datenverschlüsselung

Google Tink ist der bevorzugte Bibliothekskandidat für AEAD und Streaming AEAD. Für große Dateiobjekte wird insbesondere `AES256_GCM_HKDF_1MB` als Kandidat geprüft.

Vorteile des Streaming-AEAD-Ansatzes:

- Daten werden in authentifizierten Segmenten verarbeitet.
- Große Videos müssen nicht vollständig in den Speicher geladen werden.
- Segmente sind an ihre Position gebunden; Manipulation und Umordnung werden erkannt.
- Für jedes Dateiobjekt kann ein eigener zufälliger Tink-Keyset erzeugt werden; das Keyset wird nur verschlüsselt im Manifest abgelegt.

Tink-Dokumentation weist darauf hin, dass Streaming-AEAD für Änderungen an einem verschlüsselten Stream eine vollständige Neuverschlüsselung dieses Streams erfordert. Deshalb werden importierte Dateien als unveränderliche Objekte behandelt; Änderungen erzeugen ein neues Objekt. Das passt zum append-only Container.

Vor Freigabe müssen konkrete Tink-Version, Android-API-26-Unterstützung, AES-256-Template, Seekable-Decrypt-Unterstützung und Lizenz geprüft werden. Es wird keine eigene AES-/GCM-/Nonce-Implementierung geschrieben.

### 4.4 Nonces und Schlüsseltrennung

Nonce-Erzeugung und -Verwaltung wird vollständig der geprüften Kryptobibliothek überlassen, soweit deren API das vorsieht. Ein Schlüssel darf nicht für unabhängige Protokollzwecke wiederverwendet werden. Jeder Dateiobjekt-Keyset wird nur für ein Objekt verwendet. Schlüsselzwecke werden durch getrennte HKDF-Labels getrennt.

### 4.5 Sichtbare Metadaten und Größenlecks

Dateinamen, Verzeichnisstruktur, MIME-Typen, Zeitstempel und exakte logische Dateigrößen gehören ausschließlich ins verschlüsselte Manifest.

Ein dynamisch wachsender Container verrät von außen zumindest seine aktuelle physische Dateigröße und damit eine ungefähre belegte Datenmenge. Vollständiges Verbergen dieses Seitenkanals würde Padding oder feste Containergrößen erfordern und Speicherbedarf/Performance verändern. Vorgeschlagen wird zunächst Padding auf Segmentgrenzen; der verbleibende Größen-Seitenkanal wird dokumentiert.

## 5. Android-Speicherzugriff und SAF

### 5.1 Bevorzugte Ablage

Bevorzugter Ort bleibt `Download/nebula.nfault`. Es darf jedoch nicht angenommen werden, dass jeder Android-Dokumentanbieter denselben Funktionsumfang bietet.

- `ACTION_CREATE_DOCUMENT` zur erstmaligen Dateierstellung.
- `ACTION_OPEN_DOCUMENT` zur Wiederherstellung/Auswahl einer vorhandenen Datei.
- Persistierbare URI-Berechtigungen mit `takePersistableUriPermission`, soweit vom Picker erteilt.
- URI und Berechtigungsstatus lokal als Komfortinformation speichern, niemals als einzige Wiederherstellungsgrundlage.

### 5.2 Kritische SAF-Grenze: vorhandene Dateien überschreiben

Android dokumentiert, dass `ACTION_CREATE_DOCUMENT` keine vorhandene Datei überschreibt, sondern bei Namenskonflikten einen nummerierten Namen anlegt. Daher ist dieser Intent allein kein Update-/Commit-Verfahren.

Vor jeder Erstellung muss NEBULA prüfen, ob bereits ein Container ausgewählt oder bekannt ist. Ein existierender Container darf nicht durch einen neuen Container ersetzt werden. Bei unklarer Provider-Semantik muss NEBULA abbrechen und den Benutzer informieren, statt eine zweite Datei oder einen Datenverlust zu riskieren.

### 5.3 Storage-Backend mit Fähigkeitenprüfung

Vorgesehen ist eine Schnittstelle wie `NebulaVaultStorage` mit getrennten Implementierungen für:

- lokale Datei mit nachgewiesenen seek-/positionierten Schreibzugriffen und Synchronisierung,
- SAF-URI nur dann, wenn der konkrete Provider die benötigten Operationen zuverlässig unterstützt,
- optionaler sicherer Import-/Exportpfad für Provider, die nur sequenzielle Streams anbieten.

Beim Öffnen werden Lese-/Schreibmodus, Seek-Fähigkeit, Dateilänge, Provider-Flags, Synchronisierung und Fehlerverhalten geprüft. Ein reiner sequenzieller Stream reicht für das vorgeschlagene Commit-Verfahren nicht aus.

**Fallback:** Wenn ein Provider keine sicheren Updates unterstützt, kann NEBULA den Container lesend öffnen oder einen separaten Export/Backup anbieten. Es darf nicht heimlich eine unverschlüsselte Kopie anlegen und darf keine vermeintlich sichere Schreiboperation vortäuschen.

### 5.4 Dateiname und Umbenennen des Containers

Bei der Ersteinrichtung ist `nebula` als Standardname vorgeschlagen. Der Benutzer darf einen eigenen Basisnamen wählen; die Endung `.nfault` wird von NEBULA fest angefügt und bleibt erhalten. Der Standard-Speicherort ist `Download/`, ein anderer Speicherort kann über SAF gewählt werden.

Das spätere Umbenennen der äußeren Containerdatei ändert keine verschlüsselten Nutzdaten und erfordert daher keine Neuverschlüsselung. Zuerst wird die native Rename-Funktion des konkreten Providers geprüft. Unterstützt der Provider sie nicht zuverlässig, ist nur ein sicherer Fallback zulässig: vollständige Kopie in eine neue Zieldatei, Größen-/Inhaltsprüfung und erfolgreiche Wiederöffnung des Zielcontainers; erst danach darf die Quelldatei nach ausdrücklicher Bestätigung gelöscht werden. Niemals eine vorhandene Zieldatei stillschweigend überschreiben. Bei Unsicherheit bleibt die Quelldatei unverändert erhalten.

Dieses äußere Umbenennen ist von internen Datei-/Ordnernamen im verschlüsselten Manifest zu unterscheiden; letztere werden nur durch einen neuen authentifizierten Manifest-Commit geändert.

### 5.4 Wiederherstellung nach Neuinstallation

Der portable Schlüsselumschlag im Container ist maßgeblich. Ein zuvor persistiertes SAF-URI kann nach Deinstallation oder Berechtigungsänderungen ungültig sein. Deshalb muss die manuelle Dateiauswahl immer möglich sein. Nach Auswahl wird der Container-Header geprüft und erst danach eine Kennwortabfrage angezeigt.

Ein verlorener Android-Keystore-Schlüssel darf die Kennwort-Wiederherstellung nicht verhindern.

## 6. PIN, Fingerabdruck und lokaler Komfortzugang

Das Containerkennwort bleibt immer der portable Wiederherstellungsweg.

Eine kurze numerische PIN ist als alleiniger Schutz eines kopierten Containers nicht ausreichend, da sie offline erraten werden könnte. Deshalb gilt:

- Ein starkes Kennwort schützt den portablen VMK-Umschlag.
- Biometrie darf nur einen zusätzlichen lokalen, gerätegebundenen Komfortweg freigeben.
- Ein Keystore-geschützter lokaler Umschlag darf verloren gehen, ohne den Container unbrauchbar zu machen.
- Eine lokale PIN darf nur als zusätzliche App-Sperre mit sicherer Begrenzung von Versuchen und geeigneter Gerätebindung dienen; sie ersetzt nicht das Kennwort.
- Bei Gerätewechsel, Neuinstallation oder Keystore-Verlust wird das Kennwort verwendet.

Die konkrete BiometricPrompt-/Keystore-Implementierung wird separat auf API 26 bis aktuelle Android-Versionen geprüft. Biometrie darf nicht als alleiniger Wiederherstellungsfaktor eingesetzt werden.

## 7. Vault-Dateiverwaltung und Medien

Der Vault erhält eine eigene Dateiverwaltung. Importierte Dateien werden direkt in verschlüsselte Streams geschrieben. Es wird kein unverschlüsseltes Zwischenfile erzeugt.

Für Media3 wird ein eigener DataSource-Adapter geprüft, der aus dem Containerobjekt streamt bzw. seekable entschlüsselt. Der bestehende normale Player bleibt unverändert.

- Alle Vault-Videos starten stumm.
- Eine explizite Bestätigung ist erforderlich, bevor Audio aktiviert wird.
- Jedes folgende Video startet wieder stumm.
- Export in externe Apps erfolgt ausschließlich nach ausdrücklicher Benutzeraktion.

Thumbnails und Vorschauen müssen entweder aus entschlüsselten Daten nur im RAM entstehen und beim Sperren verworfen werden oder in einem eigenen verschlüsselten Cache liegen. Coil-/MediaStore-/System-Caches dürfen keine Klartextkopien erhalten.

## 8. Sperrung, Lifecycle und Anzeige

- Vault beim Verlassen der geschützten Ansicht sperren.
- Bei App-Wechsel und konfigurierbarer Inaktivität sperren.
- Beim Sperren Wiedergabe beenden, offene Streams/Channels schließen, Schlüsselreferenzen verwerfen und temporäre RAM-Puffer überschreiben, soweit möglich.
- `FLAG_SECURE` für geschützte Vault-Fenster setzen, um Screenshots und unsichere Displays zu blockieren.
- Keine sensiblen Inhalte in App-Vorschauen/Recent-Screens anzeigen.
- Prozessabbruch muss denselben Sicherheitszustand wie ein gesperrter Vault hinterlassen: Schlüssel nicht persistent im Klartext speichern.

`FLAG_SECURE` ist eine Schutzmaßnahme, keine Garantie gegen Root, kompromittierte Geräte, externe Kameras oder alle Arten von Bildschirmaufzeichnung.

## 9. Geplante Modulgrenzen

Die Namen sind Vorschläge; die endgültigen Klassen folgen der vorhandenen NEBULA-Konvention.

- `NebulaVaultManager`: Zustandsmaschine, Öffnen, Sperren, Lebenszyklus.
- `NebulaVaultContainer`: Header, Commit-Slots, Manifest-Versionen, Formatversion.
- `NebulaVaultCrypto`: KDF-Orchestrierung, Schlüsselumschlag, Tink-Adapter.
- `NebulaVaultStorage`: File-/SAF-Backends und Fähigkeitenprüfung.
- `NebulaVaultAuthentication`: Kennwort und optionale lokale Biometrie.
- `NebulaVaultFileManager`: Verzeichnisbaum, Import, Export, Umbenennen, Löschen.
- `NebulaVaultMediaPlayer`: Media3-Integration und standardmäßig stumme Wiedergabe.

Kein bestehender geschützter Lizenzbereich wird für den Vault wiederverwendet oder verändert.

## 10. Offene technische Spikes vor Formatfreigabe

Diese Punkte müssen mit kleinem isoliertem Prototyp beantwortet werden, bevor das Dateiformat als stabil gilt:

1. Tink-Version und `AES256_GCM_HKDF_1MB` auf minSdk 26 und aktuellen Geräten.
2. Tink-Keyset-Erzeugung, sichere Serialisierung und verschlüsseltes Ablegen pro Dateiobjekt.
3. Argon2id-Bibliothek: gepflegte Version, API-26-Kompatibilität, Paketgröße, Lizenz, Benchmark und Parametergrenzen.
4. Positioniertes Lesen/Schreiben und Synchronisierung für lokale Datei sowie verbreitete SAF-Provider.
5. Verhalten bei Prozessabbruch/Stromausfall zwischen jedem Commit-Schritt.
6. Große Container (1/5/10/20 GB), Speicherplatzmangel und sehr große Einzeldateien.
7. Seekable Media3-Wiedergabe ohne Klartextdatei und ohne Klartext-Cache.
8. Neuinstallation, Gerätewechsel, erneute Dateiauswahl und Kennwort-Wiederherstellung.
9. Manipulierter Header/KDF-Parameter, beschädigte Segmente, falsches Kennwort und Rollback auf ältere gültige Containerstände.

Erst nach diesen Ergebnissen werden Magic, Byte-Layout, KDF-Parameter, Segmentgrößen, Commit-Slot-Größe und Formatversion endgültig eingefroren.

## 11. Risiken und Grenzen

| Risiko | Gegenmaßnahme / ehrliche Grenze |
|---|---|
| SAF-Provider unterstützt keine sicheren Random-Access-Updates | Provider-Fähigkeit prüfen; Updates verweigern oder sicheren Export anbieten. |
| Stromausfall während eines Commits | Append-only Daten, zwei authentifizierte Commit-Slots, Synchronisierung und Crash-Tests; Provider kann trotzdem Garantien begrenzen. |
| Kennwort vergessen | Keine Hintertür; ohne Kennwort ist der Container nicht wiederherstellbar. |
| Android-Keystore verloren | Kennwort bleibt unabhängig nutzbar. |
| Dynamische Datei verrät belegte Größe | Segment-Padding; vollständige Größenverschleierung ist ein eigener Modus mit Speicher-Nachteil. |
| Android beendet Prozess oder App | Schlüssel nur im Arbeitsspeicher; Lifecycle-Sperre und erneutes Kennwort nach Neustart. |
| Geräte-Root/Malware | Verschlüsselung schützt ruhende Kopien, nicht zuverlässig ein bereits entsperrtes/kompromittiertes Gerät. |
| Medienbibliotheken legen Caches an | Eigener DataSource-/Cachepfad; Tests auf Dateisystem und MediaStore. |

## 12. Test- und Freigabekriterien

Vor einer Produktfreigabe mindestens:

- Round-trip-Tests für leeren Container, Ordner, kleine Dateien und große Dateien.
- Falsches Kennwort und manipulierte Header müssen sauber scheitern.
- Jede Segmentmanipulation, Vertauschung, Kürzung und falsche Position muss erkannt werden.
- Crash-Injection vor/nach Objekt-, Manifest- und Commit-Slot-Schreibvorgängen.
- Vorheriger gültiger Commit muss nach unterbrochenem neuen Commit weiterhin lesbar sein.
- Bestehender Container wird niemals ohne ausdrückliche Bestätigung initialisiert oder ersetzt.
- 1/5/10/20-GB-Kapazitätsgrenzen und Speicherplatzmangel testen.
- Export erzeugt nur nach Benutzeraktion Klartext.
- Neuinstallation und Wiederherstellung auf zweitem Gerät ohne alten Keystore testen.
- App-Wechsel, Recent-Screens, Screenshots, Cache-Verzeichnisse und Prozessbeendigung testen.
- Alle neuen Strings in zehn Sprachen; RTL-Prüfung Arabisch/Persisch.
- GitHub Actions für den tatsächlich letzten Commit prüfen.

## 13. Nächste Schritte

- [x] Bestehende Vault-Handoff-Dokumentation gelesen.
- [x] Branch-Head und relevante Datei-SHAs geprüft.
- [x] Explorer-, Player-, Manifest- und Gradle-Architektur untersucht.
- [x] Android-SAF- und Streaming-AEAD-Risiken recherchiert.
- [ ] Kryptobibliotheken und exakte Versionen prüfen.
- [ ] Isolierten Storage-/Crash-Prototyp planen.
- [ ] Container-Byteformat nach Prototyp-Ergebnissen finalisieren.
- [ ] Sicherheitsreview und Wiederherstellungsmodell freigeben.
- [ ] Erst danach Vault-Code implementieren.

---

## 14. Quellen und technische Referenzen

- Android Storage Access Framework – Dokumente und Dateien: https://developer.android.com/training/data-storage/shared/documents-files
- Android `ACTION_OPEN_DOCUMENT`: https://developer.android.com/reference/android/content/Intent#ACTION_OPEN_DOCUMENT
- Android `ACTION_CREATE_DOCUMENT`: https://developer.android.com/reference/android/content/Intent#ACTION_CREATE_DOCUMENT
- Android Secure Activities / `FLAG_SECURE`: https://developer.android.com/security/fraud-prevention/activities
- Google Tink – Streaming AEAD für große Dateien: https://developers.google.com/tink/encrypt-large-files-or-data-streams
- Google Tink – AEAD: https://developers.google.com/tink/aead
- Google Tink – unterstützte Schlüsseltypen: https://developers.google.com/tink/supported-key-types
- Google Tink – bekannte Probleme: https://developers.google.com/tink/known-issues
- Bouncy Castle Java – Download und Dokumentation: https://www.bouncycastle.org/download/bouncy-castle-java/

**Wichtige Einordnung:** Dieses Dokument ist eine technische Entwurfs- und Prüfgrundlage. Es behauptet weder, dass ein fertiges Containerformat implementiert wurde, noch dass die vorgeschlagenen Bibliotheken bereits in NEBULA eingebunden oder auf allen Zielgeräten getestet sind.


## 15. Bibliothekensichtung – 12.12.2026

Erste aktuelle Versionsprüfung. Die Kandidaten sind inzwischen ausschließlich für isolierte Unit-Test-Spikes als `testImplementation` eingebunden; sie sind weiterhin nicht für die App-Laufzeit freigegeben:

| Zweck | Kandidat | Bewertung |
|---|---|---|
| Streaming-AEAD / AEAD | Google Tink Android `1.24.0` | Kandidat für `AES256_GCM_HKDF_1MB` und AEAD. Tink Android wird offiziell ab API 24 vollständig unterstützt; NEBULA minSdk 26 liegt darüber. |
| Argon2id KDF | Bouncy Castle `bcprov-jdk18on:1.87` | Kandidat für Argon2id über die Java-API. Aktuelle Maven-Central-Angabe; genaue API, APK-Größe, Laufzeit und Security-Advisories müssen vor Einbindung nochmals geprüft werden. |

**Vorläufige Richtung:** Tink `1.24.0` plus Bouncy Castle `1.87` ist ein plausibler Prototyp-Stack. Das ist noch keine endgültige Produktionsfreigabe. Insbesondere müssen Tink-Keyset-Verpackung, Streaming-/Seekable-APIs und Argon2id-Parameter auf Android API 26 und realen Geräten getestet werden. Die derzeitigen Testabhängigkeiten werden nicht in die App-APK gepackt. Eine Laufzeit-Einbindung erfolgt erst nach diesen Tests und einem Lizenz-/Security-Check.

Referenzen:
- Tink Android Setup / API-Level: https://developers.google.com/tink/setup/java
- Tink Streaming AEAD: https://developers.google.com/tink/encrypt-large-files-or-data-streams
- Tink Schlüsseltypen: https://developers.google.com/tink/supported-key-types
- Bouncy Castle Maven Central: https://central.sonatype.com/artifact/org.bouncycastle/bcprov-jdk18on


## 16. Technischer Spike-Status – 12.12.2026

- Die Abhängigkeiten `com.google.crypto.tink:tink-android:1.24.0` und `org.bouncycastle:bcprov-jdk18on:1.87` sind derzeit ausschließlich als `testImplementation` eingebunden. Sie werden nicht in die App-APK gepackt und sind noch keine Freigabe für die Produktionsarchitektur.
- `VaultCryptoSpikeTest` bestätigt im CI einen Streaming-AEAD-Roundtrip über mehr als ein 1-MB-Segment, die Ablehnung veränderter Ciphertextdaten und einen Argon2id-Salt-Sanity-Check.
- Zusätzliche Negativtests prüfen abweichende Associated Data und abgeschnittene Ciphertext-Streams. Diese Tests sind API-/Bibliotheks-Smoke-Tests, keine vollständige Sicherheitsprüfung.
- Run #868 (Commit `1c7c77c6755ac0b7a7d59d7a652324db8eae6598`) war SUCCESS; alle Workflow-Schritte einschließlich Unit-Tests und Release-APK waren erfolgreich.
- Produktionsparameter für Argon2id sind ausdrücklich noch nicht festgelegt. Die derzeitigen Smoke-Test-Parameter sind nicht für reale Vault-Passwörter geeignet.
- Weiterhin offen: Seekable-/Random-Access-Verhalten, Keyset-Serialisierung und -Persistenz, API-26-Gerätetest, SAF-Provider-Schreib-/Sync-/Rename-Tests, Crash-Injection und Wiederherstellung.


## 17. Keyset-Persistenz-Spike – 12.12.2026

- Ein zusätzlicher Unit-Test prüft Tinks verschlüsselte Keyset-Serialisierung: Ein Streaming-AEAD-Keyset wird mit einem separaten Tink-AEAD-Wrapping-Key verschlüsselt serialisiert, wieder eingelesen und anschließend für einen Streaming-Roundtrip verwendet.
- Der Test prüft außerdem, dass ein anderes Wrapping-Keyset das gespeicherte Keyset nicht öffnen kann.
- GitHub Actions Run #876 (Commit `5b5a315`) ist SUCCESS. Run #875 schlug wegen fehlender `AeadConfig.register()`-Initialisierung im Test fehl; die Registrierung wurde ergänzt und der Test danach erfolgreich ausgeführt.
- Der Keyset-Test allein ist ein API-/Mechanismus-Spike. Der Wrapping-Key lag dort nur im Arbeitsspeicher; die weiterführende Passwort-/KEK-/VMK-Hierarchie ist in Abschnitt 18 beschrieben.
- Kein Klartext-Keyset darf in der späteren Produktionspersistenz abgelegt werden. Die vorgeschlagene Hierarchie bleibt bis zu Geräte-, KDF-, AAD- und Sicherheitsprüfungen ein Entwurf.



## 18. Schlüsselhierarchie-Spike – 12.12.2026

### 18.1 Vorgeschlagene Hierarchie (Format v1, noch nicht freigegeben)

1. Das Benutzerkennwort wird nach einer fest versionierten Eingabenormalisierung (vorgesehen: Unicode NFC, anschließend UTF-8) verarbeitet.
2. Argon2id v1.3 mit individuellem 16-Byte-Salt und versionierten Parametern leitet einen 32-Byte-KEK ab.
3. Der KEK schützt ausschließlich den zufällig erzeugten VMK-Keyset. Vorgesehener Umschlag: AES-256-GCM über den Android/JVM-JCA-Provider, 96-Bit-Nonce und 128-Bit-Authentifizierungstag. Nonce und Ciphertext werden gemeinsam gespeichert.
4. Der VMK ist ein von Tink erzeugter AES256_GCM-Keyset. Er wird nur als Schlüsselumschlag für weitere Schlüsselbünde verwendet, nicht direkt für beliebig viele Dateidaten.
5. Der VMK schützt separate Tink-Keysets für Dateiobjekte und weitere Protokollzwecke. Dateiobjekte erhalten jeweils einen eigenen AES256_GCM_HKDF_1MB-Streaming-AEAD-Keyset.
6. Schlüsselumschläge werden mit kontextgebundenen Associated Data an Formatversion, Vault-ID, Schlüsselzweck und – bei Dateiobjekten – Objekt-ID gebunden.

**Passwortwechsel:** alten KEK aus dem bisherigen Passwort ableiten, VMK-Keyset authentifiziert öffnen, neue Salt-/KDF-Parameter und neuen KEK erzeugen und nur den VMK-Keyset-Umschlag neu schreiben. Dateiobjekte und ihre Daten-Keysets müssen dabei nicht neu verschlüsselt werden.

**Portable Wiederherstellung:** Salt, KDF-ID/-Version, KDF-Parameter, Formatversion, Vault-ID und verschlüsselter VMK-Umschlag liegen im Container. Der Android-Keystore ist keine Voraussetzung. Ein optionaler biometrischer Komfortzugang darf nur eine zusätzliche lokale, gerätegebundene Hülle bereitstellen.

### 18.2 Kryptografische Rollen und Grenzen

- Argon2id erzeugt den Passwort-KEK; seine Produktionsparameter werden erst nach Benchmarks auf schwächeren und aktuellen Zielgeräten festgelegt.
- AES-GCM für den VMK-Umschlag wird über Cipher.getInstance("AES/GCM/NoPadding") bereitgestellt. Der Testadapter implementiert keine AES-/GCM-Primitive, sondern bindet die JCA-Operation an Tinks Aead-Schnittstelle.
- Tink übernimmt Erzeugung und Verwaltung der VMK- und Datei-Keysets sowie Streaming AEAD.
- Tink-Keysets werden nur über KeysetHandle.write(..., Aead) verschlüsselt serialisiert und mit KeysetHandle.read(..., Aead) wiederhergestellt. Kein Klartext-Keyset darf auf Datenträger oder in Logs gelangen.
- Kontextdaten werden eindeutig längenpräfixiert, nicht durch mehrdeutige String-Verkettung. Die tatsächliche binäre AAD-Kodierung wird vor Formatfreigabe festgeschrieben.
- 96-Bit-GCM-Nonces müssen pro Schlüssel eindeutig sein. Nonce-Erzeugung, Schlüssel-Nutzungsgrenzen, Fehlerbehandlung und Android-Provider-Verhalten sind explizit zu testen.
- Ein falsches Passwort, falsche Vault-ID, falscher Schlüsselzweck oder falsche Objekt-ID muss zur Authentifizierungsfehlermeldung führen, ohne Klartext-Metadaten preiszugeben.

### 18.3 Test-Spike

Der neue isolierte Test passwordDerivedKekWrapsVmkAndVmkWrapsObjectKeyset prüft:

- Argon2id-Test-KEK kann einen zufälligen Tink-VMK-Keyset über den JCA-AES-GCM-Adapter verschlüsselt speichern und wiederherstellen.
- Falsches Passwort kann den VMK nicht öffnen.
- Der VMK kann ein separates Streaming-AEAD-Datei-Keyset verschlüsselt speichern und wiederherstellen.
- Der wiederhergestellte Datei-Keyset entschlüsselt einen Teststream erfolgreich.
- Ein abweichender Objektkontext kann den Datei-Keyset nicht öffnen.

Die Argon2id-Parameter dieses Unit-Tests bleiben absichtlich schwache Smoke-Test-Werte (1 Iteration, 8 MiB). Sie sind ausdrücklich **keine** Produktionsparameter. Der Testadapter und die gesamte Schlüsselhierarchie sind ein API-/Architektur-Spike, noch keine produktive Vault-Implementierung oder Sicherheitsfreigabe.

### 18.4 Offene Freigabepunkte

1. CI-Ergebnis des neuen Hierarchie-Tests prüfen.
2. JCA AES-GCM und Tink-Keyset-APIs auf Android API 26 und aktuellen Geräten praktisch validieren.
3. Argon2id-Produktionsparameter benchmarken; KDF-Headerwerte vor jeder Speicherallokation strikt begrenzen.
4. Unicode-Passwortnormalisierung und Formatversionierung festlegen und mit geräteübergreifenden Testvektoren prüfen.
5. Binäre AAD-Kodierung, GCM-Nonce-Regeln und Schlüssel-Nutzungsgrenzen final spezifizieren.
6. Passwortwechsel, falsches Passwort, manipulierten Header, falsche Vault-ID und beschädigten Umschlag testen.
7. Erst nach Review dieser Punkte den Container-Byteaufbau einfrieren. Keine Produktions-Vault-Klassen vor Abschluss der offenen Prüfungen.


## 19. Android-Kompatibilitätstest – 12.12.2026

- Run #883 scheiterte vor Ausführung der Android-Kryptotests, weil der API-26-Emulator nicht als ADB-Gerät startete (Runner meldete „Timeout waiting for emulator to boot“). Die Unit-Tests waren erfolgreich; dies war ein CI-Emulator-Setup-Problem, kein nachgewiesener Kryptofehler.
- Workflow-Korrektur Commit `f4200d6`: KVM-Berechtigungen werden vor Emulatorstart gesetzt; Emulator-Boot-Timeout 600 Sekunden; Gesamtjob-Timeout 35 Minuten.
- Run #884 auf Commit `f4200d6` SUCCESS: Unit-Tests, Android API 26 und API 36 Krypto-Kompatibilität, signierter Release-Build und Release-Publish alle erfolgreich.
- Ergebnis: Der isolierte Tink-/JCA-/Argon2id-Testpfad läuft auf den beiden Emulator-API-Ständen. Dies ersetzt weder reale Gerätetests noch die noch ausstehenden Format-, Recovery- und Sicherheitsprüfungen und ist keine Produktionsfreigabe.


## 20. Key-Umschlag-Regressionstests – 13.12.2026

- Run #886 für den vorherigen Stand eb809016 SUCCESS: Unit-Tests, Android-API-26- und API-36-Kompatibilität, signierter Release-Build sowie Veröffentlichung erfolgreich.
- Neue isolierte Testdatei VaultKeyEnvelopeSpikeTest.kt (Commit a7184f4) ergänzt; keine Produktionsklassen und keine App-Runtime-Abhängigkeiten.
- Passwortwechsel-Spike: Der bestehende VMK-Keyset wird mit neuem Salt/KEK neu umschlagen. Der alte Passwort-KEK muss scheitern; der neue muss den gleichen VMK wiederherstellen. Ein zuvor verschlüsseltes Dateiobjekt muss danach ohne Neuverschlüsselung weiterhin lesbar sein.
- Vault-ID-Bindung: Ein VMK-Umschlag darf nicht mit abweichender Vault-ID geöffnet werden.
- Integrität: Manipulationen am verschlüsselten Umschlag-Payload und am GCM-Authentifizierungstag müssen abgewiesen werden.
- KDF-Header-Manipulation: Geänderte Argon2id-Iterationsparameter müssen einen anderen KEK ergeben und das Öffnen des bestehenden Umschlags verhindern.
- Die KDF-Werte bleiben absichtlich schwache Testwerte (1 Iteration/8 MiB bzw. 2 Iterationen/8 MiB). Sie sind ausdrücklich keine Produktionsparameter.
- Der Test simuliert Headerparameter und Schlüsselumschläge im isolierten API-Spike; es existiert weiterhin kein produktiver Containerheader und kein freigegebenes Byteformat.

### Nächste Schritte

1. GitHub Actions für Commit a7184f4 vollständig prüfen; Unit-Tests sowie API 26/36 müssen erfolgreich sein.
2. Falls ein Test fehlschlägt, Ursache isolieren und korrigieren, bevor weitere Spikes ergänzt werden.
3. Danach Argon2id-Parameter auf echten Zielgeräten benchmarken und Eingabenormalisierung/Parametergrenzen festlegen.
4. Anschließend SAF-Random-Access, Flush/Sync, Wiederöffnen und Crash-Recovery prototypisch prüfen.

Unverändert: Branch development; main unangetastet; Package/Application ID und geschützte Bereiche unverändert; Tink/Bouncy Castle nur im Test-Classpath.


## 21. Opt-in Argon2id-Gerätebenchmark – 13.12.2026

- Neue Instrumentationstestdatei `VaultArgon2BenchmarkTest.kt` (Commit `80d3392`). Sie ist standardmäßig deaktiviert und überspringt sich in normalen GitHub-Actions-Läufen. Aktivierung nur durch explizites Instrumentation-Argument `vaultArgon2Benchmark=true`.
- Kandidatenmatrix: 16 MiB/2 Iterationen, 32 MiB/2 Iterationen, 64 MiB/2 Iterationen sowie 32 MiB/3 Iterationen; Parallelität 1, zufälliger 16-Byte-Salt, 32-Byte-Ausgabe.
- Pro Kandidat ein Warm-up und drei Messungen; protokolliert werden Geräte-/API-Metadaten sowie Median, Minimum und Maximum. Passwort und abgeleitete Testschlüssel werden nach Gebrauch im bestmöglichen Rahmen überschrieben; keine Geheimnisse werden geloggt.
- Harte Grenzen im Benchmark: 16–64 MiB und 1–3 Iterationen. Der Test läuft nur auf ausdrückliche Anforderung und führt keine parallelen KDF-Aufgaben aus.
- Dies ist ein Messwerkzeug, keine Empfehlung für Produktionsparameter. Emulatorzeiten sind kein Ersatz für reale Geräte. Für die spätere Auswahl sind mindestens ein schwaches Zielgerät und ein aktuelles Gerät sowie Kalt-/Warmmessungen, Temperatur-/Drosselungseffekte und verfügbare RAM-Reserve zu berücksichtigen.
- Keine Änderung am App-Runtime-Classpath, keine produktive Vault-Implementierung und keine Änderung am Containerformat.

Manueller Aufruf nach Installation der Share-Debug-Testvariante (Paketnamen bei abweichendem Variantensetup prüfen):
```bash
adb shell am instrument -w -e vaultArgon2Benchmark true de.firetvstick2k2.nebulastream.test/androidx.test.runner.AndroidJUnitRunner
```
Ergebnisse erscheinen im Logcat unter `NebulaVaultKdfBench`.

### Nächste Schritte

1. CI für den neuen Testcommit prüfen; der Benchmark muss im normalen CI übersprungen werden, die übrigen Instrumentationstests müssen weiterhin laufen.
2. Benchmark später auf echten Android-Geräten mit unterschiedlichen Leistungsklassen ausführen und Messwerte dokumentieren.
3. Erst anhand dieser Daten, der Bedrohungsannahmen und eines RAM-Budgets KDF-Parameter vorschlagen; keine automatische Übernahme eines Kandidaten.


## 22. Reales Gerätebenchmark-Ergebnis – Samsung Galaxy S22 Ultra – 13.12.2026

### Gerät und Messdaten
Der opt-in Benchmark wurde direkt auf einem Samsung SM-S908B (Galaxy S22 Ultra), Android 16 / API 36, 8 Prozessoren, ausgeführt. ABIs: arm64-v8a, armeabi-v7a, armeabi.

Zwei Durchläufe mit jeweils einem Warm-up und drei Samples je Kandidat:

| Argon2id-Kandidat (Parallelität 1) | Chrome (3 Seiten), Explorer und ChatGPT geöffnet | Apps vorher beendet |
|---|---:|---:|
| 16 MiB / 2 Iterationen | Median 246 ms; Min 227; Max 292 | Median 179 ms; Min 178; Max 189 |
| 32 MiB / 2 Iterationen | Median 387 ms; Min 375; Max 426 | Median 426 ms; Min 414; Max 431 |
| 64 MiB / 2 Iterationen | Median 880 ms; Min 834; Max 885 | Median 869 ms; Min 851; Max 884 |
| 32 MiB / 3 Iterationen | Median 613 ms; Min 605; Max 620 | Median 616 ms; Min 606; Max 620 |

### Einordnung und vorläufige Kandidaten
- Auf diesem S22 Ultra lagen 64 MiB/2 bei ungefähr 0,87–0,88 Sekunden und 32 MiB/3 bei ungefähr 0,61–0,62 Sekunden.
- Das Beenden der Hintergrund-Apps führte nicht zu einer gleichmäßigen Beschleunigung. CPU-Takt, Temperatur, Scheduling, Speicherverwaltung und Messrauschen können die Werte beeinflussen.
- Zwei Durchläufe mit je drei Samples sind erste reale Gerätedaten, keine statistisch abschließende Leistungscharakterisierung.
- Vorläufiger Favorit zur weiteren Prüfung: Argon2id 64 MiB / 2 Iterationen / Parallelität 1. Vorläufige Alternative: 32 MiB / 3 Iterationen / Parallelität 1.
- Keine Produktionsparameter sind hiermit festgelegt oder freigegeben.

### Noch offene Sicherheitsentscheidungen
1. Festes RAM-Budget und sichere Grenzen für KDF-Headerwerte bestimmen, bevor Speicher allokiert wird.
2. Schwächere Android-Geräte und Geräte mit knappem freien RAM berücksichtigen.
3. Offline-Passwortangriffsszenario, Benutzerkennwortqualität und gewünschte Entsperrzeit gemeinsam bewerten.
4. Keine stille automatische KDF-Absenkung bei Speichermangel oder langsamen Geräten. Fehler klar melden; alternative Profile nur ausdrücklich versioniert und vorab festgelegt zulassen.
5. Keine endgültige KDF-Freigabe ohne Review der konkreten Argon2id-Implementierung, Parametergrenzen und Containerheader-Spezifikation.

### CI-Bestätigung
GitHub Actions Run #898 (ID 49045628873, Commit 9ccd7ccd806bd7e845359e7c8812e262424e958f) SUCCESS. Unit-Tests, API-26-/API-36-Kryptotests, separater Phone-only-Benchmark-APK-Build und Artifact-Upload sowie signierter Release-Build und Release-Publish waren erfolgreich.

Das Benchmark-Ergebnis validiert nur die Mess-App und Kandidatenlaufzeiten auf diesem konkreten Gerät. Es ist keine Produktionsfreigabe für Argon2id-Parameter oder Vault-Kryptografie.


## 23. Fünfter Argon2id-Gerätekandidat – RFC-9106-Profil – 13.12.2026

Realer Lauf auf Samsung SM-S908B (Galaxy S22 Ultra), Android 16 / API 36, 8 Prozessoren; ABIs arm64-v8a, armeabi-v7a, armeabi. Je Kandidat ein Warm-up und drei Messungen.

| Argon2id-Profil (Speicher / Iterationen / Parallelität) | Median | Minimum | Maximum |
|---|---:|---:|---:|
| 16 MiB / 2 / 1 | 279 ms | 266 ms | 312 ms |
| 32 MiB / 2 / 1 | 443 ms | 417 ms | 455 ms |
| 64 MiB / 2 / 1 | 912 ms | 909 ms | 929 ms |
| 32 MiB / 3 / 1 | 651 ms | 640 ms | 701 ms |
| 64 MiB / 3 / 4 | 1.393 ms | 1.343 ms | 1.456 ms |

Der fünfte Kandidat 64 MiB / 3 / 4 ist das RFC-9106-Speicherprofil und benötigte auf diesem Gerät im Median rund 1,4 Sekunden. Die drei Messwerte liegen relativ eng beieinander. Das belegt eine brauchbare erste Laufzeit auf dem konkreten Gerät, aber weder eine vollständige Performance-Charakterisierung noch die Sicherheit einer späteren Implementierung.

### Bewertungsrahmen

- Der Vault ist nach ausdrücklicher Nutzerentscheidung ausschließlich für den persönlichen Gebrauch bestimmt. Primäre Referenz ist das Galaxy S22 Ultra; ein Galaxy S26 Ultra ist als mögliches zukünftiges Gerät vorgesehen.
- Eine Optimierung für eine breite Geräteflotte ist deshalb nicht das Hauptziel. Vorrang haben angemessene Schutzwirkung, robuste Wiederherstellung und angenehme Entsperrzeit auf den persönlichen Geräten.
- 64 MiB / 3 / 4 bleibt ein ernsthafter Produktionskandidat, ist aber noch nicht freigegeben. Vor einer Entscheidung sind Peak-RAM, Speicherbudget, Argon2id-Implementierung, Parametergrenzen und Verhalten bei Ressourcenmangel zu prüfen.
- Headerparameter müssen vor Speicherallokation strikt validiert werden. Keine stille automatische KDF-Absenkung.

### CI-Nachweis

GitHub Actions Run #902 (ID 49047257172, Commit f9b0128ecb5301c41d35d6b51c5cb7c2c70b7381) war vollständig SUCCESS: Unit-Tests, Android-Krypto-Kompatibilität API 26 und API 36, Benchmark-Debug-APK samt Artifact-Upload, signierter Release-Build, Edition-APKs, Metadaten und Release-Publish. Artifact `nebula-vault-benchmark-902` läuft am 20.12.2026 ab.

### Weiteres Vorgehen

1. Speicherbudget und Peak-RAM-Verhalten des 64-MiB-/3-/4-Profils bewerten.
2. SAF-Provider-Fähigkeiten für Random Access, positioniertes Schreiben, Flush/Sync und Reopen prototypisch prüfen.
3. Crash-Recovery/Commit-Slots mit gezielter Unterbrechung testen.
4. Erst danach Format und Produktionsparameter finalisieren; bis dahin keine Vault-Kryptografie in den App-Runtime-Classpath aufnehmen.


## 24. SAF-Storage-Prüfung und Random-Access-Anforderungen – 13.12.2026

### Bestandscode-Review

Geprüfte Dateien auf `development`:

- `app/src/main/java/de/firetvstick2k2/nebulastream/NebulaExplorerScreen.kt` – SHA `50e7b0887201ca2fb668ebb981f205c3df7f4c98`.
- `app/src/main/java/de/firetvstick2k2/nebulastream/NebulaExplorerArchive.kt` – SHA `c1e8117332d0b351afdb0eb2a514412a0cb42e7a`.
- `app/src/main/AndroidManifest.xml` – SHA `5064381ea30d830a6e17fc3db19b81c6959410f0`.

Der Explorer verwendet `OpenDocumentTree`, persistierbare Tree-URI-Berechtigungen, `ContentResolver`-Streams und `DocumentsContract` für Erstellen, Umbenennen und Löschen. Daraus folgt keine allgemeine Garantie für positioniertes Lesen/Schreiben, Seek, Flush/fsync oder atomare Aktualisierung eines Dokuments durch beliebige SAF-Provider.

Die Archivimplementierung verwendet für Formate mit Random-Access-Anforderung temporäre Dateien im App-Cache. Dieses Vorgehen darf für Vault-Klartext ausdrücklich nicht übernommen werden. Vault-Daten und Medien dürfen nicht unverschlüsselt in Cache-/Staging-Dateien geschrieben werden.

### Architekturfolgen

- Eigenständiger Vault-Storage-Adapter statt Umbau des bestehenden Explorers.
- SAF-Provider-Fähigkeiten werden pro ausgewähltem Dokument/Provider geprüft; Stream-Öffnung allein ist kein ausreichender Nachweis.
- Schreiben nur, wenn die für das Containerformat notwendigen Operationen und deren Fehlerverhalten nachweisbar funktionieren. Sonst fail closed.
- Keine Annahme, dass ein SAF-Create-/Rename-Vorgang atomar ist oder ein bestehendes Dokument sicher überschreibt.
- Vorhandene Container werden bei Capability-Tests niemals verändert. Nur neu angelegte Wegwerf-Testdateien verwenden.

### Geplanter SAF-Spike

Auf einer vom Benutzer über SAF ausgewählten Testdatei prüfen:

1. benötigten Read/Write-Modus öffnen und tatsächliche Deskriptor-/Stream-Eigenschaften erkennen;
2. definierte Bytebereiche schreiben und Positionierung/Seek prüfen;
3. Flush sowie fsync/synchronisierte Persistenz soweit Provider und Android-Deskriptor dies unterstützen untersuchen;
4. schließen, erneut öffnen und Inhalt vollständig vergleichen;
5. Verhalten bei verweigertem Modus, nicht seekbarem Deskriptor, Providerfehler und unterbrochenem Schreibvorgang dokumentieren.

Ein erfolgreicher Test auf einem Provider ist keine pauschale Garantie für andere Provider. Der konkrete Speicherort des Benutzers muss daher beim Anlegen des Vaults geprüft werden.

### Status

Bestandsanalyse abgeschlossen; der eigentliche SAF-Prototyp ist noch nicht implementiert. Keine Änderung an Explorer, Player, Manifest, Berechtigungen, Package/Application ID oder Lizenzbereichen. Keine produktiven Vault-Klassen und keine unverschlüsselten Vault-Staging-Dateien.


## 25. Reale SAF-Crash-Recovery-Prüfung – Samsung Galaxy S22 Ultra – 13.12.2026

### Ergebnis auf dem Gerät
- Die Debug-only SAF-Recovery-Probe wurde auf dem Samsung SM-S908B mit einer neu über SAF angelegten Wegwerfdatei `nebula-vault-recovery-test.nfault-test` ausgeführt.
- Vorprüfung des konkreten ausgewählten Providers: `rwt` (Lesen/Schreiben/Trunkieren), `force(true)`, Schließen und erneutes Öffnen erfolgreich.
- Alle sieben kontrollierten Recovery-Szenarien bestanden:
  1. Objektanhang ohne Commit: Generation 1 erwartet/erkannt.
  2. Manifestanhang ohne Commit: Generation 1 erwartet/erkannt.
  3. Partieller inaktiver Slot: Generation 1 erwartet/erkannt.
  4. Vollständiger Slot vor Rückleseprüfung: Generation 2 erwartet/erkannt.
  5. Beschädigter neuester Slot: Generation 1 erwartet/erkannt.
  6. Beschädigtes neuestes Manifest: Generation 1 erwartet/erkannt.
  7. Kein gültiger Slot: Generation 0, fail closed.
- Anschließend wurde ausschließlich die ausgewählte Wegwerf-Testdatei über „Ausgewählte Testdatei löschen“ gelöscht. Die UI bestätigte, dass andere Testdateien unverändert blieben.

### Aussagekraft und Grenzen
- Dies bestätigt das beobachtete Verhalten des konkret ausgewählten SAF-Providers auf diesem Gerät für die kontrollierten Operationen.
- Die Probe führt kontrollierte Fault-Injection aus und schließt anschließend die Deskriptoren; sie simuliert keinen echten Stromausfall und keinen abrupten Prozessabbruch mitten in einer Provider-/Kerneloperation.
- `force(true)` wurde akzeptiert, beweist aber weder atomare Slot-Updates noch physische Dauerhaftigkeit bei Stromausfall.
- Die Prüfsummen dienen ausschließlich der Test-Korruptionserkennung. Die Probe enthält keine AEAD-Authentifizierung und keine Verschlüsselung.
- Die Ergebnisse sind keine allgemeine Garantie für andere SAF-Provider und keine Produktionsfreigabe der Zwei-Slot-Architektur.

### Nächste technische Entscheidung
- Der konkrete Provider ist ein positiver Kandidat für einen weiterführenden Storage-Prototyp.
- Vor einer Produktionsentscheidung müssen insbesondere Fehler-/Abbruchverhalten, Persistenzgarantien und sichere Update-Semantik weiter bewertet werden. Falls die benötigten Garantien nicht nachweisbar sind, muss das produktive Backend Änderungen ablehnen oder einen sicheren alternativen Speicherpfad anbieten.


## 26. Kennwort-Encoding und Argon2id-Header-Grenzen – Test-Spike – 13.12.2026

### Implementierter Testumfang
- Der isolierte JVM-Test `VaultKeyEnvelopeSpikeTest` prüft NFC-Normalisierung anhand eines zusammengesetzten und eines zerlegten Unicode-Beispiels. Beide Eingaben müssen dieselben UTF-8-Bytes ergeben.
- Die UTF-8-Konvertierung verwendet einen Encoder mit `CodingErrorAction.REPORT`; ungültige UTF-16-Eingaben (z. B. ungepaarte Surrogate) dürfen nicht stillschweigend durch Ersatzzeichen verändert werden.
- Ein separater, speicherallokationsfreier Header-Validator prüft Argon2-Version 0x13, Speicher 8–128 MiB, Iterationen 1–10, Parallelität 1–4 und Salt-Länge 16–64 Byte sowie die Argon2-Mindestbedingung `memoryKiB >= 8 * parallelism`.
- Grenzwerte und ungültige Werte werden mit JVM-Regressionstests abgedeckt. Die Prüfung erfolgt vor jeder KDF-Ausführung; aus manipulierten Headerwerten wird in diesen Tests keine Speicherallokation ausgelöst.

### Sicherheitsgrenzen und offene Punkte
- Die Grenzwerte sind defensive Test-/Review-Kandidaten, keine freigegebenen Produktionsparameter und noch keine verbindliche Formatfestlegung.
- NFC-Normalisierung über die Java-API erzeugt intern einen unveränderlichen String. Der Spike behauptet daher keine vollständige Geheimnislöschung und ist keine produktive Kennwortverarbeitung.
- Die Tests decken noch keine vollständige Unicode-Normalisierungstest-Suite, keine Passwortlängen-/DoS-Policy und keine gemessenen Peak-RAM-Grenzen auf dem S22 Ultra ab.
- Die vorhandenen Argon2id-Smoke-Tests behalten absichtlich schwache Parameter. Sie dienen nicht als Produktions-KDF-Profil.
- Noch offen: produktive Passwortrepräsentation und Normalisierung, endgültige KDF-Parameter nach RAM-/Bedrohungsmodellreview sowie Verifikation, dass der spätere Containerparser den Validator zwingend vor jeder speicherintensiven Ableitung aufruft.


## 27. AAD-Binärkodierung – isolierter Test-Spike – 14.12.2026

### Ziel und Status

Ein erster kanonischer AAD-Encoder/Decoder wurde ausschließlich als JVM-Test-Spike ergänzt. Er untersucht eindeutige Byte-Repräsentation und Parser-Grenzen für zwei Schlüsselumschlag-Kontexte. **Dieses Layout ist ausdrücklich kein freigegebenes Containerformat und darf nicht als Produktionsformat übernommen werden.**

### Test-Wire-Layout

Alle Integer sind vorzeichenlos zu interpretierende Big-Endian-Felder:

| Feld | Breite | Bedeutung |
|---|---:|---|
| Magic | 4 Byte | ASCII-Kennung `NVAD` |
| Version | 2 Byte | aktuell im Spike: 1 |
| Purpose | 2 Byte | 1 = VMK-Keyset, 2 = Object-Keyset |
| Feldanzahl | 2 Byte | Anzahl der folgenden Felder |
| Feld-ID | 2 Byte | registrierte Feldkennung |
| Wertlänge | 4 Byte | Länge des unmittelbar folgenden Werts |
| Wert | variabel | Feldinhalt |

Die VMK-Keyset-AAD verlangt genau Feld 1 (Vault-ID, 16 Byte). Die Object-Keyset-AAD verlangt genau Feld 1 (Vault-ID, 16 Byte) und Feld 2 (Object-ID, 16 Byte). Felder müssen in aufsteigender, hier fest registrierter Reihenfolge vorkommen. Fehlende, doppelte, unbekannte oder umsortierte Felder werden abgewiesen.

### Grenzen und Fehlerverhalten im Spike

- Maximal zwei Felder, maximal 1.024 Byte je Feld und maximal 8.192 Byte kodierte AAD.
- Unbekannte Versionen und Zwecke, falsche Magic, ungültige Feldanzahl, abgeschnittene Header/Werte, übergroße Längen und nachgestellte Bytes werden abgewiesen.
- Der Decoder validiert die Feldstruktur und verlangt, dass eine erneute Kodierung bytegenau dieselbe Eingabe ergibt.
- Zwei feste Hex-Testvektoren decken VMK-Keyset- und Object-Keyset-Kontexte ab; Roundtrip- und Negativtests prüfen die Parsergrenzen.

### Sicherheits- und Formatvorbehalte

- Feldregister, Zweckkennungen, Magic, Version, Längenlimits und Einbindung in konkrete AEAD-Aufrufe sind nur Spike-Vorschläge.
- Noch nicht festgelegt sind die vollständigen AAD-Felder für Header, Manifest, Commit-Slots und Dateiobjekte sowie deren Bindung an Generation, Offset, Länge, Segmentnummer und Formatversion.
- Es gibt noch keinen produktiven Containerparser und keine produktive AAD-Nutzung. Die bisherigen String-Kontexte im Key-Envelope-Test bleiben davon getrennt.
- Die Testvektoren belegen die deterministische Kodierung dieses Spikes, nicht die kryptografische Sicherheit oder endgültige Eignung des Formats.


## Prototyp v1 – einfacher verschlüsselter Container – 14.12.2026

### Ziel
Ein eigenständiger, tatsächlich nutzbarer erster Container-Baustein. Der Benutzer kann eine oder mehrere Dateien in eine einzelne Datei mit der Endung `.nfault` packen, diese mit einem Passwort verschlüsseln und später wieder öffnen bzw. die Dateien wiederherstellen.

### Bewusst vereinfachter Aufbau
- Die ZIP-Nutzlast einschließlich Dateinamen wird als Ganzes mit AES-256-GCM verschlüsselt. Damit bleiben auch Dateinamen außerhalb des Containers verborgen.
- Schlüsselableitung: PBKDF2-HMAC-SHA-256 mit 310.000 Iterationen und zufälligem 16-Byte-Salt.
- Zufälliger 12-Byte-GCM-Nonce; 128-Bit-Authentifizierungstag.
- Ein kleiner öffentlicher Header enthält nur Formatkennung, Version, KDF-Iterationszahl, Salt und Nonce. Der Header wird als AAD authentifiziert.
- Vor dem Entpacken wird der vollständige verschlüsselte Inhalt in einem ersten Durchlauf authentifiziert. Erst nach erfolgreicher Tag-Prüfung beginnt ein zweiter Durchlauf mit der Extraktion.
- Es werden keine vorhandenen Container oder Zieldateien stillschweigend überschrieben. Unsichere ZIP-Pfade und doppelte Dateinamen werden abgelehnt.
- Es wird keine unverschlüsselte ZIP-Zwischendatei auf dem Datenträger angelegt.

### Implementierung
- Produktionsnaher, aber noch isolierter Baustein: `app/src/main/java/de/firetvstick2k2/nebulastream/vault/NebulaVaultContainer.kt`.
- JVM-Tests: `app/src/test/java/de/firetvstick2k2/nebulastream/vault/NebulaVaultContainerTest.kt`.
- Keine Änderung an PrivateSpaceActivity, Explorer, Player, Manifest, Application ID oder bestehenden Funktionen.
- Noch keine UI-Integration und noch keine Freigabe als endgültiges, langfristig stabiles Containerformat.

### Grenzen und nächste Schritte
- Dies ist ein erster, einfacher Prototyp und kein unabhängiges Sicherheitsaudit.
- PBKDF2 ist hier bewusst der einfache, plattformnative Einstieg; Argon2id-/KDF-Entscheidung bleibt separat dokumentiert und kann nach Messung und Review angepasst werden.
- Der aktuelle Prototyp nimmt Dateien mit eindeutigen Basisnamen auf; Ordnerstruktur, Löschen/Ersetzen innerhalb eines geöffneten Containers, inkrementelles Hinzufügen und große Container-Optimierungen folgen später.
- Vor einer UI-Freigabe müssen Unit-Tests, Android-API-26-/API-36-Kompatibilität und ein realer Geräte-Rundlauf geprüft werden.
- Ein falsches Passwort oder veränderte Containerdaten müssen vor jeder Extraktion abgelehnt werden.
