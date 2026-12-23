# CoralMC (Ordner covesmp): Server aufsetzen

Gleiches Plugin wie SquizyySMP (SMPCore), nur mit eigener Config und eigenem Pack. Der Server ist komplett getrennt: eigene Daten, eigene Welt, eigene Spieler-Stats.

## 1. Server vorbereiten
1. Neuen Minecraft-Server bei deinem Hoster anlegen (eigener Server, eigener Port, z. B. 25566, wenn er auf derselben Maschine laeuft).
2. Paper in derselben Version wie bei SquizyySMP (Paper 26.3) herunterladen, einmal starten, `eula=true` setzen.
3. In `server.properties`: `motd`, `server-port`, `online-mode=true`, `level-seed` leer lassen (zufaellige Welt).
4. Domain/Subdomain `coralmc.endermc.cloud` auf die neue IP (und ggf. SRV-Eintrag fuer den Port) zeigen lassen.

## 2. Plugins
Aus `plugins/` des SquizyySMP-Servers (oder den GitHub-Releases) kopieren:
- `SMPCore.jar` (neuestes Build von XuroSMP2/SMPCORE)
- Die gleichen Zusatzplugins wie bei SquizyySMP (z. B. Floodgate/Geyser fuer Bedrock, falls genutzt)

Server einmal starten, dann stoppen. Es entsteht `plugins/SMPCore/`.

## 3. Config
1. `covesmp/config.yml` aus diesem Ordner nach `plugins/SMPCore/config.yml` kopieren (alte Datei ersetzen).
2. Zusätzlich aus diesem Ordner nach `plugins/SMPCore/` kopieren: `ranks.yml` (Ränge ohne Symbole, MEDIA in Lila), `upgrades.yml` (ohne AFK-Block-Upgrade) sowie `tools.yml`, `crystalshop.yml` und `crates.yml` (Tools im CoralMC-Namen, z. B. Coral Crusher, Abyss Digger, Poseidon Multitool). Alle anderen Dateien von `src/main/resources/` werden automatisch angelegt.
3. In der Config pruefen:
   - `server-ip` (steht auf `coralmc.endermc.cloud`)
   - `links.discord` (Einladungslink für `/discord`), `links.web`, `links.wiki` eintragen, sobald es sie gibt
   - `maintenance: true` ist an, damit niemand vor der Eroeffnung joint. Zum Start auf `false` setzen oder im Admin-Panel ausschalten.
4. `/smpcore reload` oder Server neu starten.

## 4. Resource-Pack
- Datei: `resourcepack/CoralMC-Pack.zip` im SMPCORE-Repo, Link steht schon in der Config:
  `https://raw.githubusercontent.com/XuroSMP2/SMPCORE/main/resourcepack/CoralMC-Pack.zip`
- SHA1 steht in `resourcepack/SHA1-Cove.txt` und in der Config.
- Wer das Pack aendert (`python3 resourcepack/make_covesmp.py`), muss die neue SHA1 in `resourcepack.sha1` eintragen.
- Spieler sehen: COVESMP-Logo in TAB-Liste und Scoreboard, tuerkise Galaxie Tools.
- Test im Spiel: `/smpcore packsend`.

## 5. Spawn, Welt und Team
1. Als Owner joinen: eigenes Team mit `/rank set <Name> owner`.
2. Spawn setzen: `/setspawn`. Schematics laden: `//schem load xurosmp-spawn` und `//paste -a` (oder eine eigene Cove-Insel bauen).
3. Border, AFK-Zone (`/afk pos1`, `pos2`, `setspawn`), Warps, Crates (`/crate set`), Holos (`/holo hall`).
4. Zum Schluss `maintenance` aus, Discord-Link eintragen, ankuendigen.

## 6. Optional: Website und Bot
Nicht im Lieferumfang. Die Web-API ist abgeschaltet (`web-api.push.enabled: false`), damit CoralMC keine Daten an die SquizyySMP-Seite schickt. Wenn es eine eigene Seite gibt: URL und neuen API-Key eintragen.

## 7. Admin-Befehle für CoralMC
- `/afk block [Anzahl]`: Admins geben sich den AFK-Block selbst (kein Upgrade-Kauf für Spieler).
- Bankkonten (`features.bank`) und Kontostand unter dem Namen sind aus. Shop-Kategorien haben nur eine Seite (`shop.max-pages: 1`).
