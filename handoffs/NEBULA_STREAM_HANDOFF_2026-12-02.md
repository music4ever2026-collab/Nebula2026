# Handoff: Nebula Stream
**Stand:** 02.12.2026  
**Status:** Eigenständiges Repository `firetvstick2k2-afk/NEBULA`; Entwicklung ausschließlich auf `development`.  
**Zweck:** Maßgebliche Projektübergabe für Nebula Stream. Dieses Dokument gehört ausschließlich zum NEBULA-Projekt.

## Projektziel
Private Android-Media-Center-App mit installierbarer APK und langfristig stabiler Update-Strategie.

## Technische Richtung
- Native Android-Entwicklung mit Kotlin und Jetpack Compose.
- AndroidX Media3 für Medienwiedergabe, Room für lokale Datenhaltung.
- Android-only; keine iOS-Zielplattform.
- Modulare, wartbare Architektur.
- Application ID und Release-Signaturschlüssel dauerhaft sichern.
- `minSdk`, `compileSdk` und `targetSdk` bewusst und kompatibel festlegen.

## Verbindliche Priorität / Reihenfolge
1. Aktuellen roten Build auf `development` anhand des tatsächlichen Logs reparieren und einen vollständig grünen Build samt APK-Artefakt verifizieren.
2. **Sicherheits- und Lizenzsystem hat ausdrücklich Vorrang vor der weiteren EPG-/Medienfunktionalität.** TSL1-Kompatibilität implementieren und testen, bevor EPG weiter ausgebaut wird.
3. Danach EPG und weitere Medienfunktionen fortsetzen.

## Lizenzierung / gemeinsamer TSL1-Standard
- Ausdrücklicher Nutzerwunsch: Der vorhandene Licence-Studio-Prüfschlüssel und dieselbe Schlüsseltechnik wie in Topf Secret und ASTRALIUM sollen verwendet werden.
- Ein gemeinsamer Lizenzschlüssel soll appübergreifend für alle Apps gelten. Die Lizenzprüfung muss daher denselben gemeinsamen Produkt-/Claim-Vertrag wie die bestehenden Apps akzeptieren; keine NEBULA-exklusive Produktkennung einführen, die vorhandene Lizenzen aussperrt.
- Tokenformat: `TSL1.<base64url-payload>.<base64url-ECDSA-SHA256-signature>`.
- Signatur: ECDSA P-256 / `prime256v1`, SHA-256, DER-kodierte ECDSA-Signatur.
- Öffentlicher Schlüssel: X.509 SubjectPublicKeyInfo (SPKI), Base64URL-kodiert. Den vom Nutzer bereitgestellten öffentlichen Schlüssel als unveränderte Konstante in der Client-Prüfung verwenden; niemals einen privaten Schlüssel in die App aufnehmen.
- Payload-Vertrag entsprechend den vorhandenen Prüfern: Version, gemeinsamer Produkt-Claim, Lizenz-ID als UUID, Kundenname, Lizenztyp, `issuedAt`, und bei zeitlich begrenzten Lizenzen `expiresAt`, `durationValue`, `durationUnit`.
- Unterstützte Typen gemäß bestehendem Vertrag: `lifetime`, `monthly`, `quarterly`, `half_yearly`, `yearly`, `custom`.
- Vor Freischaltung Signatur, Payload-Struktur, Version, Claim, UUID, Pflichtfelder, Zeitstempel und Ablauf prüfen. Manipulierte, ungültige oder abgelaufene Tokens ablehnen.
- Lizenz-Token lokal in Android Secure Storage speichern und beim App-Start erneut verifizieren. Fehlerzustände und Ablauf sauber behandeln.
- Tests: gültiges Token, ungültige Signatur, manipulierte Payload, falscher Claim/Version, ungültige UUID, fehlende Pflichtfelder, abgelaufene und Lifetime-Lizenz.
- Referenzimplementierungen:
  - Topf Secret: `app/src/main/java/de/topfsecret/app/LicenseVerifier.kt`
  - ASTRALIUM: `lib/infrastructure/licensing/tsl1_license_verifier.dart` und `lib/services/tsl1_license_service.dart`
- **Schutzregeln:** Nur der öffentliche Prüfschlüssel darf im Client liegen. Private Signierschlüssel und andere Geheimnisse bleiben ausschließlich in Licence Studio bzw. geschützter Backend-/Secret-Konfiguration. Niemals private Schlüssel, echte Tokens oder Zugangsdaten in Quellcode, Handoff, Logs oder APK-Ressourcen schreiben.
- Licence Studio nicht unaufgefordert umbauen. Zunächst die Client-Kompatibilität mit dem vorhandenen TSL1-Vertrag umsetzen; falls Backend-/Aktivierungsänderungen nötig sind, vorher abstimmen.
- Eine lokale Signaturprüfung bestätigt die Echtheit des Tokens, verhindert aber allein keine Token-Kopie zwischen Geräten. Gerätebindung/Widerruf/Online-Prüfung nur ergänzen, wenn der vorhandene Licence-Studio-Vertrag dies unterstützt und die Details geklärt sind.

## Geplante Funktionen
- M3U/M3U8-Import per URL und lokaler Datei.
- Sendergruppen und Favoriten.
- EPG / elektronische Programmzeitschrift.
- Suche.
- Vollbild-Wiedergabe.
- Kleiner integrierter Browser für erlaubte/offizielle Streaming-Webseiten und gespeicherte Links.
- Später optional VPN.

## VPN
- AVG Secure VPN perspektivisch ersetzen, möglichst ohne laufende Kosten.
- Niederlande ist ein erster möglicher VPN-Ausgang; WireGuard benötigt dafür einen erreichbaren Server im Zielland.
- Kosten, Limits, Verfügbarkeit, Datenschutz und Nutzungsbedingungen vor Einsatz prüfen.
- AVG erst kündigen, wenn eine Alternative eingerichtet, getestet und zuverlässig nutzbar ist.

## GitHub-Arbeitsregeln
- Repository: `firetvstick2k2-afk/NEBULA`.
- Ausschließlich auf Branch `development entwickeln.
- `main` niemals verändern, außer der Nutzer sagt ausdrücklich: **„Please overwrite main“**.
- Keine Änderungen an anderen Projekten im Rahmen der Nebula-Arbeit.
- Nach jedem Push GitHub Actions prüfen; Erfolg nur nach tatsächlicher Verifikation melden.
- Nach abgeschlossenen Schritten den Actions-Link bereitstellen.

## Kommunikationsstil
Kurze, klare Statusmeldungen auf Deutsch; freundlich und locker. Bei roten Runs zuerst den tatsächlichen Fehler untersuchen, keine geratenen Änderungen.
