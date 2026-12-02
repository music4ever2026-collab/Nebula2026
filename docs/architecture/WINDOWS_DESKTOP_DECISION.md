# NEBULA Windows Desktop – Architekturentscheidung

**Datum:** 02.12.2026  
**Branch:** `development`  
**Status:** Architekturleitlinie; noch keine Windows-Laufzeit oder UI festgelegt.

## Ziel

NEBULA soll neben Android langfristig auch auf schwächeren Windows-Tablets (insbesondere Lenovo-Geräten) zuverlässig laufen. Die Windows-Ausgabe soll als eigenständige installierbare bzw. portable Windows-Anwendung bereitgestellt werden. Eine Android-APK wird nicht in eine EXE umgewandelt.

## Verbindliche Leitlinien

- Das bestehende Android-Modul `:app` bleibt erhalten und wird nicht durch eine Desktop-Implementierung ersetzt.
- Android- und Windows-Oberfläche bleiben plattformspezifisch. Keine erzwungene gemeinsame UI.
- Windows wird von Anfang an bei neuen Datenmodellen, Playlist-Formaten, Zustandslogik und Schnittstellen mitgedacht.
- Plattformunabhängige Regeln sollen möglichst isoliert, testbar und ohne Android- oder Windows-UI-Abhängigkeiten entwickelt werden.
- Gemeinsame Datenverträge und Testfälle haben Vorrang vor einer voreiligen Framework-Migration.
- Keine zusätzliche Plattformabhängigkeit in den Android-Build aufnehmen, solange sie nicht benötigt und separat verifiziert ist.
- TSL1, Stream und integrierter Browser behalten die bereits vereinbarte Produktpriorität. Die Windows-Vorbereitung darf diese Arbeiten nicht blockieren.

## Technische Richtung – bewusst noch nicht endgültig festgelegt

Als erste Windows-Kandidaten werden kleine native .NET-Lösungen geprüft (z. B. WinForms/WPF gegenüber WinUI 3). Framework-Auswahl erfolgt nicht nach Trend, sondern anhand eines lauffähigen Minimalprototyps und Messungen auf echter schwacher Tablet-Hardware.

Kotlin Multiplatform wird nur dann weiterverfolgt, wenn ein konkreter Prototyp zeigt, dass es die benötigten gemeinsamen Kernfunktionen tatsächlich vereinfacht und keine unnötigen Laufzeit-, Build- oder Wartungskosten verursacht. Compose Multiplatform wird nicht automatisch als Windows-UI übernommen.

## Performance-Ziele für den Windows-Prototyp

- Schneller Kaltstart und geringe Leerlauf-CPU-Last.
- Niedriger RAM-Verbrauch im Leerlauf und während einfacher Navigation.
- Keine unnötigen Hintergrunddienste, Telemetrie oder Animationen.
- Schlanke Verteilung; Runtime-Abhängigkeiten und Installergröße transparent dokumentieren.
- UI bleibt auf kleinen Touchscreens bedienbar und reagiert ohne aufwendige Effekte.
- Streaming-/Browser-Ressourcen werden nur bei Bedarf geladen und sauber freigegeben.
- Messwerte statt Werbeversprechen: Startzeit, RAM im Leerlauf, CPU im Leerlauf und Verhalten bei Stream-Wiedergabe dokumentieren.

## Geplanter Ablauf

1. Bestehende Android-Funktionen und Datenverträge identifizieren, ohne den Android-Build zu destabilisieren.
2. Playlist-/Sender-/EPG-Datenmodelle und plattformneutrale Regeln klar von Android UI, Android Storage und Media3 trennen, sobald diese Funktionen implementiert werden.
3. Einen minimalen Windows-Prototyp mit Startfenster, einfacher Navigation und einem kleinen plattformneutralen Anwendungsfall erstellen.
4. Kandidaten auf einem schwachen Lenovo-Windows-Tablet vergleichen; das genaue Gerätemodell, CPU, RAM und Windows-Architektur (x64/ARM64) vor der finalen Zielentscheidung feststellen.
5. Erst nach erfolgreichem Prototyp die Windows-App-Struktur und einen eigenen Windows-GitHub-Actions-Build ergänzen.
6. Gemeinsame Logik nur dort extrahieren, wo sie real geteilt wird; keine künstliche Abstraktionsschicht nur für theoretische Wiederverwendung.

## Sicherheit und Projektgrenzen

- Ausschließlich Branch `development`; `main` bleibt unangetastet, solange der Nutzer nicht ausdrücklich **„Please overwrite main“** sagt.
- TSL1-Vertrag und vorhandene Lizenzinfrastruktur nicht eigenmächtig ändern.
- Keine privaten Schlüssel, echten Lizenz-Tokens oder Zugangsdaten in Quellcode, Handoff, Logs oder Build-Artefakte aufnehmen.
- Windows-Aktivierung muss später denselben abgestimmten TSL1-Vertrag respektieren; keine abweichende Produktkennung oder eigene Lizenzlogik ohne Freigabe.
- Android-Identität, Signierung und bestehende Build-Pipeline bleiben unverändert.

## Offene Hardware-Information

Vor dem finalen Performance-Ziel wird das konkrete Lenovo-Modell benötigt: Prozessor, RAM und ob Windows x64 oder ARM64 läuft. Bis dahin wird kein Mindestgerät oder garantierter Ressourcenverbrauch behauptet.
