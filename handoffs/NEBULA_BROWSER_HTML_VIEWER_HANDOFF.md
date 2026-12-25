# NEBULA Browser – HTML Viewer / Seiteninhalte untersuchen

Stand: 21.12.2026  
Repository: https://github.com/music4ever2026-collab/Nebula2026  
Arbeitsbranch: `development` ausschließlich.

## Ziel und Nutzerwunsch

- [x] Nutzerwunsch aufgenommen: Im **Nebula Browser** (nicht im Explorer) soll eine HTML-Viewer-/Seiteninspektor-Funktion integriert werden.
- [x] Ziel: Webseiteninhalte und das vom Browser geladene HTML möglichst weitgehend untersuchen und zugänglich machen, auch wenn einfache clientseitige Sperren das Markieren, Kopieren oder den Rechtsklick verhindern.
- [x] Konkreter Anwendungsfall ergänzt: Die Funktion soll später auch helfen, zusätzliche Videoanbieter für die **Video-Suche (VS) im privaten Bereich** technisch zu prüfen und – sofern regulär zugänglich und integrierbar – einzubinden.
- [ ] Funktionsumfang und UI nach Abschluss der vorrangigen Explorer-/Commander- und ACDSee-Arbeiten konkretisieren.

## Geplanter Funktionsumfang

- [ ] Aktuell geladene DOM-/HTML-Struktur der geöffneten Seite anzeigen.
- [ ] Quelltext und DOM getrennt bzw. sinnvoll umschaltbar darstellen: ursprüngliche Antwortquelle soweit verfügbar sowie den durch JavaScript veränderten Live-DOM.
- [ ] Text und Elemente aus der aktuell geladenen Seite suchen und auswählen.
- [ ] HTML-/DOM-Inhalte lesbar formatieren (Pretty Print), soweit möglich.
- [ ] Text/HTML-Auszüge kopieren und bei zulässigen Inhalten lokal exportieren.
- [ ] Einfache clientseitige Bedienblockaden wie deaktivierte Textauswahl, unterdrückter Kontextmenü-Aufruf oder Copy-Handler nicht als technische Zugriffsschranke behandeln; eine ausdrücklich aktivierte Nutzeraktion zum Untersuchen/Kopieren anbieten.
- [ ] Optional Anzeige von Seitentitel, URL, MIME-Typ, Zeichensatz und Ladeinformationen.
- [ ] Große Seiten speicherschonend und ohne Blockieren der Browseroberfläche untersuchen.
- [ ] Klare Fehlermeldungen, wenn Inhalte nicht verfügbar sind (z. B. Cross-Origin-/Frame-Grenzen, geschützte Browser-Kontexte oder nicht geladene Ressourcen).

### Ergänzung: Lokaler TXT-Export – 21.12.2026

Nutzerpräzisierung: Die bisher oft verwendeten externen Online-Tools zum Anzeigen bzw. Auslesen von HTML-Code sollen durch eine direkt in Nebula integrierte Funktion ersetzt werden. Der untersuchte Inhalt soll lokal als TXT-Datei exportierbar sein.

- [x] TXT-Export als ausdrücklichen Bestandteil des HTML Viewers aufgenommen.
- [ ] Vollständigen verfügbaren HTML-Quelltext als `.txt` exportieren können.
- [ ] Optional den dynamischen Live-DOM separat als `.txt` exportieren können, damit ursprüngliche Quelle und nachträglich veränderte Seite nicht vermischt werden.
- [ ] Vor dem Export klar anzeigen, welche Ansicht exportiert wird (Quelltext oder Live-DOM) und ob der Inhalt vollständig verfügbar ist.
- [ ] UTF-8 als Standardkodierung verwenden.
- [ ] Aussagekräftigen Dateinamen aus Seitentitel und Datum/Uhrzeit erzeugen; ungültige Dateinamenszeichen bereinigen.
- [ ] Export über den Android-Dateiauswahldialog an einen vom Nutzer gewählten Speicherort ermöglichen; keine automatische Cloud- oder Serverübertragung.
- [ ] Optional zusätzlich „Teilen“ über die Android-Teilen-Funktion anbieten.
- [ ] Bei sehr großen Seiten Export speicherschonend umsetzen und Fehler bzw. unvollständige Inhalte kenntlich machen.
- [ ] Export bleibt auf Inhalte beschränkt, die im Nebula Browser regulär zugänglich sind; keine Umgehung serverseitiger Zugangskontrollen.

## Neuer Anwendungsfall: zusätzliche Anbieter für Video-Suche (VS)

Nutzerklärung vom 21.12.2026: Es gab bereits den Wunsch, weitere Anbieter in die Video-Suche im privaten Bereich einzubinden. Bei einigen Anbietern war der für die Integration benötigte Seiten-/Player-Quellcode nicht ohne Weiteres verfügbar bzw. wurde der Zugriff darauf verweigert. Der HTML Viewer soll künftig bei der technischen Vorprüfung helfen.

- [x] Zusammenhang zwischen HTML Viewer und späterer Erweiterung der privaten Video-Suche dokumentiert.
- [ ] Vorhandene VS-Implementierung, bisherige Anbieter und frühere Integrationsversuche im Repository recherchieren, bevor neue Anbieter ausgewählt werden.
- [ ] Für jeden möglichen Anbieter prüfen, welche Informationen Nebula beim regulären Laden tatsächlich erhält: Seiten-HTML, Live-DOM, Player-Einbettung und öffentlich zugängliche Metadaten.
- [ ] Prüfen, ob ein Anbieter eine dokumentierte oder ausdrücklich erlaubte Einbettungs-/Integrationsmöglichkeit bereitstellt.
- [ ] Technische Machbarkeit getrennt bewerten: Such-/Ergebnisanzeige, Öffnen der Anbieterseite und Wiedergabe im Player sind unterschiedliche Integrationsstufen.
- [ ] Pro Anbieter dokumentieren: Status, verfügbare Daten, technische Grenzen, Nutzungsbedingungen und nächster Schritt.
- [ ] Nur regulär zugängliche und zur Integration freigegebene Inhalte/Schnittstellen verwenden; keine Umgehung von Login, Bezahlschranken, CAPTCHA, DRM, Token-/Autorisierungsschutz oder sonstigen serverseitigen Zugriffskontrollen.
- [ ] Wenn Quellcode oder Player-Daten nicht bereitgestellt werden, als „nicht verfügbar/nicht integrierbar“ dokumentieren statt Schutzmechanismen zu umgehen.

**Wichtig:** Der HTML Viewer kann sichtbar machen und sichern, was Nebula regulär empfängt bzw. im Browser zugänglich ist. Er kann keinen serverseitig verweigerten Quellcode erzwingen und garantiert nicht, dass sich ein Anbieter in die VS integrieren lässt. Ein sichtbarer Player oder eine abspielbare Seite bedeutet nicht automatisch, dass die zugrunde liegende Stream-Adresse oder ein Wiederverwendungsrecht verfügbar ist.

## Technische Leitplanken

- [ ] Bestehende Nebula-Browser-Architektur und WebView-/Engine-Konfiguration vor Implementierung prüfen; keine parallele Browser-Engine ohne Grund einführen.
- [ ] Für die eigene aktuell angezeigte Seite die von Android WebView bereitgestellten, unterstützten Wege zur DOM-/Quelltextinspektion prüfen.
- [ ] Zwischen ursprünglichem HTTP-Antwortinhalt und dynamischem Live-DOM unterscheiden; beides ist nicht immer identisch und nicht in jedem Fall vollständig verfügbar.
- [ ] Nur Inhalte untersuchen, auf die der Nutzer im Browser regulär Zugriff hat.
- [ ] Keine Umgehung von Login, Bezahlschranken, CAPTCHA, DRM, serverseitiger Autorisierung, Zugriffskontrollen oder fremden App-/Browser-Sicherheitsgrenzen.
- [ ] Keine pauschale TLS-/Zertifikats- oder Same-Origin-Sicherheitsabsenkung als Teil dieser Funktion einführen.
- [ ] Bei Frames und eingebetteten Inhalten Same-Origin- und Browser-Sicherheitsregeln respektieren; nicht zugängliche Bereiche als solche kennzeichnen.
- [ ] Keine Daten ohne ausdrückliche Nutzeraktion an externe Dienste übertragen.

## Abgrenzung

Der HTML Viewer ist ein Inspektions- und Lesewerkzeug für Inhalte, die im Nebula Browser bereits regulär geladen und zugänglich sind. Er darf einfache, rein clientseitige UI-Sperren für eine vom Nutzer ausdrücklich angeforderte lokale Ansicht neutralisieren, ist aber kein Werkzeug zum Umgehen echter serverseitiger Zugriffsschutzmaßnahmen.

## Priorität

- [x] Nutzer hat klargestellt, dass die Funktion im **Browser**, nicht im Explorer, vorgesehen ist.
- [x] Nutzer hat den Bezug zur späteren Erweiterung der **Video-Suche im privaten Bereich** bestätigt.
- [ ] Umsetzung erst nach Abschluss des Commander-/Explorer-Projekts und des anschließenden ACDSee-/Galerie-Arbeitspakets beginnen.
- [ ] Vor Codeänderungen Browser-Bestand und VS-Implementierung/Handoffs prüfen.
- [ ] Alle Arbeitsschritte, Entscheidungen, Tests und offenen Punkte in dieser Markdown-Datei dokumentieren.

## Android – Umsetzung 25.12.2026
- [x] #1484 private Videovorschauen grün: Personal-Tests und beide signierten Android-APKs, reale Geräteabnahme noch offen.
- [x] Android-Browser-Menü bietet Seitenquellcode für die regulär geladene HTTP(S)-Top-Level-Webseite. Nur ausdrücklich betätigte WebView evaluateJavascript-Leseaktion; iterativer begrenzter Aufbau aus tatsächlichen DOM-Knoten, Attributen, Text/Kommentaren und geladenen Template-Inhalten, keine Frame-Dokumente, kein Netzabruf, keine Veränderung der Webseiten oder Sicherheitsoptionen. 512 Ki UTF-16-Zeichen, höchstens 50.000 DOM-Knoten/512 Ebenen, 12s UI-Abbruch, veraltete Navigation/Reload/Zürück/Schließen verwirft Snapshot; Ergebnisdekodierung außerhalb UI. Es ist eine serialisierte aktuelle DOM-Ansicht (nicht ursprüngliches Server-HTML). Android WebView liefert die ursprüngliche Antwort hier nicht; bewusst keine separate Netzwerkabfrage oder Zugriffsumgehung.
- [x] Separate native Ansicht mit 32 Ki Zeichen je Abschnitt, Auswahl, Suche/Abschnittwechsel, Kopieren Abschnitt/Alles (Clipboard nur bewusst betätigt) und TXT UTF-8 über CreateDocument am selbst gewählten Ort, Dateiname bereinigter Seitentitel + Datum, Ausschnitt gekennzeichnet. Bei zu großen Seiten nur begrenzten Ausschnitt exportieren, sichtbarer Datenschutzhinweis. Das deaktivierte Kontextmenü/Copy-Handler der Webseite wird nicht benötigt. Keine fremden Frames, Login-/CAPTCHA-/DRM-/serverseitigen Zugriffskontrollumgehungen oder Providerintegration als Teil dieses Arbeitspakets. 15 neue Texte in allen zehn Sprachkatalogen, 6 synthetische Policy-/Format-/Grenzprüfungen. Signaturen, Paket-ID, Main und Lizenzsystem unverändert.
- [ ] Folge-CI, echter Browser-/DOM-/Such-/TXT-/Navigations- und Rechte-/Speichertest am Android-Gerät. Ursprüngliches HTTP-HTML auf Android ausdrücklich als nicht verfügbar gekennzeichnet; keine Behauptung vollständiger Server-Quellcode-Ansicht.
