# Changelog – Goldenes Geschenk

## Version 1.0.0 – Erstes Release

### Neu
- **Geschenk-Drops beim Erzabbau:** Beim Abbau natürlicher Erze (Kohle bis Antiker Schutt) kann ein Drop fallen. Seltene Erze haben eine höhere Chance.
- **Seltenheiten:** Common, Rare, Epic, Legendary und Mythic, jeweils mit eigenem Sound, eigenen Partikeln, Titel und Animation.
- **Geld-Drops:** Das Geld wird direkt gutgeschrieben. Der Betrag zählt unten im Bildschirm hoch.
  - Goldnugget: 1.000 bis 100.000
  - Goldbarren: 100.000 bis 1.000.000
- **Spawner-Drops:** Zombie, Skelett, Creeper, Blaze und Eisengolem, je seltener desto wertvoller.
- **Crate-Drops:** Rare, Epic und Legendary Crate als Key. Sie werden wie normale Crates behandelt.
- **Das Goldene Geschenk:** Der seltenste Drop (Mythic).
  - Wer es findet, darf sich jeden Tag mit `/geschenk kisten` zwei Crates seiner Wahl aussuchen.
  - Zur Auswahl stehen Common, Rare, Epic, Legendary, Mythic und Special Crate.
  - Der Tag setzt sich um Mitternacht (Europe/Berlin) zurück.
- **Event-System:** Drops gibt es nur während eines laufenden Events.
  - Dauer standardmäßig **3 Wochen** (bis zu 90 Tage möglich).
  - Countdown als Bossbar und Ansagen im Chat (1 Woche, 1 Tag, 1 Stunde, 10 Minuten, 1 Minute, 10 Sekunden).
  - Optional: automatische Events in festem Abstand.
- **Statistiken:** Pro Spieler werden Drops, Geld und Funde gespeichert (SQLite oder MySQL).
- **Anti-Dupe:** Selbst platzierte Blöcke zählen nicht, ebenso wenig Creative-Modus und optional Behutsamkeit.
- **Vault-Anbindung:** Geld läuft über Vault, mit Fallback auf einen eigenen Befehl (`eco give`).
- **Vollständig auf Deutsch**, alle Texte in `messages.yml`, alle Werte in `config.yml`.

### Befehle
| Befehl | Wirkung |
|---|---|
| `/goldenesgeschenk start [Minuten]` | Event starten |
| `/goldenesgeschenk stop` | Event beenden |
| `/goldenesgeschenk reload` | Konfiguration neu laden |
| `/goldenesgeschenk info` | Status und Restzeit anzeigen |
| `/goldenesgeschenk give <Spieler> <Belohnung>` | Belohnung direkt vergeben |
| `/goldenesgeschenk stats <Spieler>` | Statistik eines Spielers |
| `/geschenk kisten` | Tägliche Crates abholen (nur mit Goldenem Geschenk) |

### Hinweise
- Alle Wahrscheinlichkeiten und Beträge sind **eigene Platzhalter-Werte** und keine Originalwerte von HugoSMP. Du kannst sie in der `config.yml` frei einstellen.
- Wenn du das Plugin schon einmal gestartet hast, lösche vor dem Update die alte `config.yml` und `messages.yml`, damit die neuen Standardwerte (3 Wochen, Crate-Auswahl) erzeugt werden.
- Die Crate-IDs unter `daily.crates` müssen zu deiner `crates.yml` in SMPCore passen.

### Verlauf der Entwicklung
- Event dauert standardmäßig 3 Wochen, Tage-Anzeige und Ansagen über Wochen.
- Crates in SMPCore überarbeitet (ausgewogene Stufen, mehr Belohnungen).
- Nuggets, Barren, Spawner und Crate-Keys, Hochzähl-Anzeige, tägliche Crate-Auswahl.
- Erste Version des Plugins.
