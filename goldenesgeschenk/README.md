# GoldenesGeschenk

Paper-Plugin (1.21.4+, Java 21): zufällige Belohnungen beim Abbau **natürlicher Erze**.

- Drops: Goldnuggets (1.000–100.000 $, häufig), Goldbarren (100.000–1.000.000 $, seltener), Spawner und Crate-Keys (noch seltener) und das **Goldene Geschenk** (am seltensten)
- Geld wird sofort gutgeschrieben; unten (Actionbar) zählt die Zahl von 0 auf den Betrag hoch
- **Goldenes Geschenk gefunden = jeden Tag 2 Crates nach Wahl** (`/geschenk kisten`) 
- Seltenheiten: Common, Rare, Epic, Legendary, Mythic – Gewichte frei einstellbar
- Effekte: Partikel, Sounds, Titel, Chat, Broadcast, Helix-/Mythic-Animation
- Events: zeitlich begrenzt, Bossbar-Countdown, Ansagen, Auto-Events, Event-Statistik
- **Menü** (`/geschenk`): Profil, Rangliste (Geld, Funde, Spawner, Seltene), eigene Funde seit Start, Belohnungen mit Chancen, letzte Funde aller Spieler, Server-Bilanz, Tages-Kisten – jeweils „Gesamt“ oder „Seit Event-Start“
- Statistiken: SQLite oder MySQL
- Schutz: platzierte/verschobene Erze zählen nicht, Spawner sind signiert (HMAC) und einmalig (Duplikat-/Fälschungsschutz)

> Alle Wahrscheinlichkeiten und Beträge in der Config sind **eigene Platzhalter-Werte**, keine Originalwerte von HugoSMP.

## Installation
1. `GoldenesGeschenk.jar` in `plugins/` legen (Download: Releases → *GoldenesGeschenk (Latest Build)*).
2. Server starten, `plugins/GoldenesGeschenk/config.yml` und `messages.yml` anpassen.
3. `/goldenesgeschenk reload`
4. Event starten: `/goldenesgeschenk start` (Standard: **3 Wochen**) oder `/goldenesgeschenk start <Minuten>`

### Geld
`economy.mode: AUTO` nutzt Vault, falls eine Economy vorhanden ist, sonst den Konsolenbefehl `economy.command`.
Der Standard (`eco give %player% %amount%`) passt zu **SMPCore**.

## Befehle
| Befehl | Beschreibung | Permission |
|---|---|---|
| `/goldenesgeschenk start [Minuten]` | Event starten | goldenesgeschenk.admin |
| `/goldenesgeschenk stop` | Event beenden | goldenesgeschenk.admin |
| `/goldenesgeschenk reload` | Config neu laden | goldenesgeschenk.admin |
| `/goldenesgeschenk` (oder `menu`) | Menü öffnen | goldenesgeschenk.gui (alle) |
| `/goldenesgeschenk top` | Rangliste direkt öffnen | goldenesgeschenk.gui (alle) |
| `/goldenesgeschenk funde` | Eigene Funde direkt öffnen | goldenesgeschenk.gui (alle) |
| `/goldenesgeschenk info` | Status, Chance, Seltenheiten | goldenesgeschenk.info (alle) |
| `/goldenesgeschenk give <Spieler> <Belohnung>` | Belohnung vergeben | goldenesgeschenk.admin |
| `/goldenesgeschenk kisten` | Tages-Crates wählen (nur mit Goldenem Geschenk) | goldenesgeschenk.daily (alle) |
| `/goldenesgeschenk unlock/lock <Spieler>` | Goldenes Geschenk manuell geben/entziehen | goldenesgeschenk.admin |
| `/goldenesgeschenk stats [Spieler]` | Statistik (fremde: Admin) | goldenesgeschenk.stats (alle) |

Aliase: `/gg`, `/geschenk`.

## Eigene Belohnungen
Neuen Eintrag unter `rewards:` anlegen (`type: MONEY | SPAWNER | ITEM | COMMAND`), `rarity` und `weight` setzen, `/goldenesgeschenk reload`.
