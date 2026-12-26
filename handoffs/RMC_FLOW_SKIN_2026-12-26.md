# Rocky Media Center – RMC Flow / Retro-Skins (26.12.2026)

- [x] Andre wünscht ausdrücklich einen Ersatz des zu NEON BARS optisch doppelten RETRO LCD: Original-RMC-Skin im Stil fließender, farbiger Spiralvisualisierungen (keine fremden Presets, Grafik, Logo oder Musikbasis).
- [x] Windows und Android zeigen RMC FLOW als neuen Namen, Schlüssel RETRO_LCD/RETRO LCD bewusst erhalten (gespeicherte Wahl bleibt). Android: RadioCockpitPage, RadioVisualizerSkin, MusicArtworkMode und RetroMode konsistent. Die anderen Skins inklusive NEON BARS/CRT SCOPE/ANALOG RMS/Skull/Viking/DJane bleiben unverändert.
- [x] Originale, gemeinsame begrenzte Geometrie: vier Spiralribbons mit 97 Punkten, Farben Cyan/Magenta/Türkis/Lavendel. Echte 24 PCM-Bänder und vorhandene Wellenform bestimmen Energie, Drehung und Form deterministisch. Ohne gültiges Signal/Stille keine Ribbons; keine Zeit-/Audio-Simulation. Android nutzt den bestehenden aktiven Capture-Pfad, für Radio Flow zusätzlich vorhandenes Waveform-Capture wie CRT; kein separater Player, kein zusätzlicher Timer. Path-Objekte wiederverwendet.
- [x] Reiner Unit-Test für stabile gespeicherte Identität, Stille/ungültige Werte, 388 begrenzte Punkte, deterministische und signalabhängige Geometrie.
- [ ] Automatische Share-/Personal-CI und reale Wiedergabe/Optik auf S22 prüfen. Package-ID, Signierung, Version, Privatbereich unverändert.
