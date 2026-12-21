# NEBULA Browser – HTML Viewer / Seiteninhalte untersuchen

Stand: 21.12.2026  
Repository: https://github.com/music4ever2026-collab/Nebula2026  
Arbeitsbranch: `development` ausschließlich.

## Ziel und Nutzerwunsch

- [x] Nutzerwunsch aufgenommen: Im **Nebula Browser** (nicht im Explorer) soll eine HTML-Viewer-/Seiteninspektor-Funktion integriert werden.
- [x] Ziel: Webseiteninhalte und das vom Browser geladene HTML möglichst weitgehend untersuchen und zugänglich machen, auch wenn einfache clientseitige Sperren das Markieren, Kopieren oder den Rechtsklick verhindern.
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

**Produktziel:** HTML-Seiten direkt in Nebula untersuchen und den verfügbaren Code lokal als TXT sichern – ohne dafür eine externe Online-HTML-Viewer-Seite aufrufen zu müssen.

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
- [ ] Umsetzung erst nach Abschluss des Commander-/Explorer-Projekts und des anschließenden ACDSee-/Galerie-Arbeitspakets beginnen.
- [ ] Vor Codeänderungen Browser-Bestand, WebView-Konfiguration und bestehende Browser-Handoffs prüfen.
- [ ] Alle Arbeitsschritte, Entscheidungen, Tests und offenen Punkte in dieser Markdown-Datei dokumentieren.
