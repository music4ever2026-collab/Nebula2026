# NEBULA – Neustart des privaten Containers

Stand: 15.12.2026

## Verbindlicher Neustart

Der bisherige Private Vault wurde aus der aktiven App-Implementierung entfernt. Es wird keine bestehende Tresor-Datei, kein bisheriges Containerformat und keine bisherige Verschlüsselungs- oder Speicherarchitektur weiterverwendet.

### Was bleibt

- Der versteckte Einstieg über sechs Berührungen oben rechts im Explorer.
- Die bestehende Verknüpfung von diesem Einstieg zur Activity `VaultAccessActivity`.
- Eine eigenständige Startoberfläche mit der Schaltfläche **„Container erstellen“**.
- Die übrige NEBULA-App bleibt unverändert.

### Neues Dateiformat

- Festgelegte Dateiendung: **`.NFC`**.
- `.NFC` ist die Dateiendung unseres neuen NEBULA-Containerformats.
- Die Endung ist nicht mit dem NFC-Funkstandard oder NFC-Chip gleichzusetzen.
- Format, Passwortverfahren, Datenlayout, Inhaltsverzeichnis, Integritätsprüfung und Speicherablauf werden neu entworfen.
- Keine Übernahme von NFAULT01, alten Headern, Schlüsselumschlägen, Kryptoparametern, SAF-Updateverfahren oder alten Manifesten.

## Arbeitsregeln

- Repository: `music4ever2026-collab/Nebula2026`
- Ausschließlich Branch `development`; `main` bleibt unangetastet.
- Package/Application ID bleibt `de.firetvstick2k2.nebulastream`.
- Lizenzsystem, TSL1, Licence Studio, Product Claim, Topf-Secret-Admin-Activation und Ephemeriden-Engine bleiben unangetastet.
- Vor jeder Dateiänderung aktuellen Branch-HEAD und Blob-SHA der betroffenen Datei abrufen.
- Keine unnötigen Builds oder GitHub-Actions starten.
- Keine Build-, Test- oder Geräteerfolge behaupten, ohne sie tatsächlich geprüft zu haben.
- Vorhandene alte Containerdateien des Benutzers niemals automatisch verändern oder löschen.

## Neustart-Audit / erledigt

- Die alte Container-Engine `NebulaVaultContainer` wurde entfernt.
- Die alte SAF-Speicher- und Update-Engine `VaultSafContainerStore` wurde entfernt.
- Die alten Schlüssel-/Krypto-Komponenten `VaultCryptoStore` und `VaultBiometricKeyStore` wurden entfernt.
- Die alte Dateiregistrierung, Dateiauswahl und Medienansicht wurden entfernt.
- Die zugehörigen alten Crypto-/Container-Tests und Format-/Restart-Spezifikationen wurden entfernt.
- `VaultAccessActivity` ist jetzt nur noch eine Startoberfläche mit deaktiviertem Button „Container erstellen“ und Hinweis auf das neue Format.
- Der Sechs-Tap-Einstieg in `MainActivity.kt` wurde nicht verändert.
- Package/Application ID und Lizenz-/Aktivierungslogik wurden nicht verändert.

## Noch offen

1. Verbleibende alte Vault-Strings und Diagnosebeschriftungen aufräumen, ohne die allgemeine Diagnosefunktion zu beschädigen.
2. Prüfen, ob Vault-spezifische Gradle-Abhängigkeiten ausschließlich vom alten Code benötigt wurden.
3. Neue .NFC-Produktspezifikation von null an entwerfen.
4. Erst danach die neue Container-Erstellung implementieren.
5. Tests für das neue Format von Grund auf schreiben.

## Verifizierungsstatus

- Keine Builds, Tests oder GitHub Actions in diesem Neustartschritt gestartet.
- Kompilierung und Geräteverhalten sind daher noch nicht bestätigt.
