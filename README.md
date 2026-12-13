# SMPCore

All-in-one SMP-Plugin für **Paper 1.21.4+** (Java 21) mit **Bedrock-Support** (Geyser/Floodgate).

## Features
- **Eigene Economy** (Geld + Kristalle), `/balance`, `/pay`, `/top`, `/eco` (Admin), Kurzformen: `1k`, `2.5m`, `1b`
- **Shop** (Kategorien -> Item -> Kauf/Verkauf 1/16/64/Alles), `/sell hand|all`
- **Auktionshaus** `/ah`, `/ah sell <preis>`, `/ah search <text>`, Sortierung, Ablauf, Steuer, "Meine Items"
- **Kopfgelder** `/bounty`, `/bounty <spieler> <betrag>`, Auszahlung beim Kill
- **Kristalle (Shards)**: Kills, Spielzeit, Daily, Kristall-Shop `/crystalshop`
- **Crates mit Keys**: Vorschau (Linksklick), Öffnen mit Animation (Rechtsklick), Partikel, Broadcast bei seltenen Gewinnen
- **Admin Panel** `/ap`: Spieler (Geld/Kristalle/Keys/TP/Heilen/Kick), Kopfgelder, Crates, Feature-Schalter, Reload
- **Extras**: Scoreboard, Homes, `/tpa`, `/rtp`, Spawn, `/daily` mit Streak, `/stats`, Bestenlisten

## Neu: Bankkonten, Combat-Tag, Freund- & Famous-Rang
- **Bankkonto** (`/bank`, Alias `/konto`): Menü zum Ein-/Auszahlen mit einem Tap, `/bank deposit|withdraw <Betrag|all|half>`, `/bank top`. Geld auf dem Konto ist sicher vor dem Tod und kann nicht per `/pay` verschickt werden. Zinsen, Maximum und Limits in `config.yml` unter `bank:`. Platzhalter `%bank%` für das Scoreboard.
- **Combat-Tag**: 15 s im Kampf nach PvP-Treffern (auch Pfeile). Befehle/Teleports/Menüs sind gesperrt, Ausloggen im Kampf = Tod mit Item-Verlust. Einstellungen unter `combat:`, Ausnahme per Permission `smpcore.combat.bypass`.
- **Neue Ränge** `freund` und `famous` (zwischen VIP und MEDIA) und neue Verlaufs-Prefixes für alle Ränge in `ranks.yml`. Bestehende `ranks.yml` auf dem Server werden nicht überschrieben: den Inhalt aus dem Repo übernehmen oder die Datei löschen, damit sie neu erzeugt wird.

- **/manhunt <Spieler> <Preis> <Währung> <Zeit>**: Preisgeld auf einen Spieler (money/stars/gems, z. B. `30m`, `2h`). Stirbt er in der Zeit, zeigt der Chat „Am meisten Damage an <Spieler> Rangliste“ (Top 3) und zahlt aus (`manhunt.payout-split`); sonst Rückerstattung. `/manhunt list`, `/manhunt cancel <Spieler>`.
- **Bans**: `/ban <Spieler> [Dauer] <Grund>`, `/tempban <Spieler> <Dauer> <Grund>`, `/unban`, `/banlist`, `/lookup <Spieler>` (Infos + Strafen-Verlauf). Mods (`smpcore.cmd.ban`) bannen nur zeitlich bis `ban.mod-max-duration` (7d), dauerhaft nur mit `smpcore.ban.permanent`; Team/gleich- oder höherrangige Spieler sind geschützt.
- **/pay * <Betrag>** (auch `/crystals pay * <Menge>`): Jeder andere Spieler online bekommt den Betrag (Kosten = Betrag x Anzahl).
- **/upgrades** (`upgrades.yml`): Spieler kaufen dauerhafte Upgrades (Endertruhen-Reihen, Homes, AH-Angebote) mit Geld, Stars oder Gems. Admin: `/upgrades set <Spieler> <id> <Stufe>`.
- **Zeitbegrenzte Tools**: `/smptools give <Spieler> <Tool> [Zeit] [Anzahl]` (Zeit z. B. `3d`, `12h`, `perm`). Ohne Zeit gelten `tools.default-duration` (Standard 3 Tage); danach geht das Tool kaputt.
- **Mehrere/geteilte Bankkonten**: `/bank create <Name>`, `accounts`, `info`, `share|unshare <Konto> <Spieler>`, `deposit|withdraw <Betrag> [Konto]`, `leave`, `delete`.
- **Homes teilen**: `/home share|unshare <Home> <Spieler>`, `/home shared`, `/home Besitzer:Name`.
- **/spoof** (nur Owner, Permission `smpcore.spoof`): `/spoof <Spieler>` übernimmt dessen Account **nur auf diesem Server** (Geld, Rang, Homes, Endertruhe, Clan sowie Inventar, XP, Leben, Hunger, Effekte, Gamemode, Position). Du bekommst temporär OP, der Spieler kann nicht beitreten. `/spoof off` bringt dich zurück zu deinem eigenen Zustand; Änderungen am Spieler-Zustand bekommt er beim nächsten Join. `/spoof list`, `/spoof release <Spieler>` (auch Konsole) für Notfälle. Absturz-sicher (`spoof-active.yml`), Protokoll in `spoof.log`. Grenzen: Der echte Minecraft-Name/Skin bleibt deiner; Spieler müssen seit dem Update einmal online gewesen sein (Zustands-Snapshot); AH-Angebote/Orders während des Spoofs laufen auf dein Konto. Einstellungen: `spoof:` in der config.yml.
- **XuroMarket-Konto** (`/verify <Code>`, `/verify logout`): Verknüpft den Minecraft-Account mit der Website. Danach sieht der Spieler dort privat sein Inventar und seine Endertruhe. Nur verknüpfte Spieler werden übertragen, nur bei Änderungen (`web-api.push.inventory-seconds`). Braucht `web-api.push.market-url`.

## Neu in v3
- **Zwei Währungen:** **Kristalle = AFK-Währung** (verdient in der AFK-Zone, Shop: `/crystalshop`) und **Gems = Store-Währung** (Shop: `/gemshop`).
  Gems vergibst du per Befehl, z.B. aus Tebex: `gems give <Spieler> <Menge>`.
- **AFK-Zone:** Admin setzt sie mit `/afk pos1`, `/afk pos2`, `/afk setspawn`. Spieler kommen mit `/afk` hin und bekommen alle X Sekunden Kristalle (Rang-Bonus über `afk-bonus` in `ranks.yml`).
- **Clan-System:** `/clan` öffnet das Menü (Bedrock-freundlich). Erstellen, Einladen per Tap, Rollen (Leader/Offizier/Mitglied), Bank, Home, Clan-Chat, Friendly-Fire, Top-Clans, Clan-Tag im Chat und `%clan%` im Scoreboard.

## Neu in v2
- **Chat-Prefix pro Befehl** (`AH ▸`, `HOME ▸`, `SHOP ▸` ... max. 4 Zeichen) – Einstellung unter `prefixes:` in der config.yml
- **Ränge** (`ranks.yml`): Prefix im Chat/Tab, Permissions mit Vererbung, Home-/AH-Limits. `/rank list|set|info`
- **SmartSpawner** (`spawners.yml`): Spawner lagern Loot + XP virtuell, Menü per Rechtsklick (Lager, XP, Verkaufen, Stapeln). `/spawner give <Spieler> <Typ> [Anzahl]`
- **3x3-Tools** (`tools.yml`): Hammer, Excavator, Mega-Hammer (5x5), Holzfäller-Axt. Sneaken = 1 Block. `/tool give <Spieler> <id> [Anzahl]`
- **Keyall** mit Countdown im Scoreboard (`keyall:` in der config.yml), `/keyall`, `/keyall now`, `/keyall set <min>`
- **Crate-Editor** im Admin Panel: Crates erstellen/löschen, Rewards hinzufügen (Item aus der Hand, Geld, Kristalle), Chancen ändern, Modus **RANDOM** oder **CHOOSE** (Spieler wählt seinen Reward selbst)
- **Admin Panel (`/ap`, `/ap <Name>`)**: Spieler (inkl. Rang ändern), Kopfgelder, Crate-Editor, Spawner/Tools geben, Keyall, Server-Tools (Features, Wartungsmodus, Reload)
- **Shop im HugoSMP-Look** (3 Reihen, Kategorien mittig, kein Füll-Glas) und **Scoreboard** im HugoSMP-Look

## Bedrock
Alle Menüs sind normale Kisten-GUIs und mit **einem Tap** bedienbar (kein Shift-Klick, kein Chat-Input nötig).
Käufe im AH/Kristall-Shop haben ein Bestätigungsmenü. Spielerdaten laufen über UUIDs, Floodgate-Namen (`.Name`)
werden mit und ohne Prefix gefunden (`bedrock-prefix` in der config.yml).

## Web-API (für Websites)
Eingebaute, schreibgeschützte JSON-API. Aktivieren in `config.yml` unter `web-api:` (`enabled: true`, langen `api-key` setzen, Port freigeben), dann `/smpcore reload`.
Jeder Aufruf braucht den Header `X-API-Key`. Den Key nur serverseitig verwenden, nie im Browser-JavaScript.

| Endpoint | Inhalt |
|---|---|
| `GET /api/status` | Online-Zahl, Spieler gesamt, Clans |
| `GET /api/players/online` | Online-Spieler (ohne Vanish) |
| `GET /api/top/{money\|crystals\|gems\|kills\|deaths\|playtime}?limit=10` | Bestenlisten |
| `GET /api/player/{name\|uuid}` | Statistiken eines Spielers |
| `GET /api/clans` / `GET /api/clans/{name}` | Clan-Liste / Clan mit Mitgliedern |

**Push-Modus (kein offener Port nötig):** Mit `web-api.push.enabled: true` und `push.url` sendet das Plugin die Daten alle 120 s per HTTPS an die Website (z. B. SquizyyWeb `/api/ingest`). `web-api.enabled` kann dann `false` bleiben.

Beispiel: `curl -H "X-API-Key: DEIN_KEY" http://server:8085/api/top/money?limit=5`

## JAR über GitHub bekommen
1. Neues Repo auf GitHub anlegen und diesen Ordnerinhalt hochladen (Push auf `main`).
2. Tab **Actions** -> der Workflow "Build SMPCore" läuft automatisch.
3. Fertige JAR: **Releases -> "Latest Build"** (wird bei jedem Push neu gebaut) oder unter dem Run als Artifact.
4. Für feste Versionen: Tag pushen, z.B. `git tag v1.0.0 && git push --tags` -> eigenes Release.

## Installation
JAR in `plugins/`, Server starten, Configs unter `plugins/SMPCore/` anpassen (`config.yml`, `shop.yml`, `crates.yml`, `crystalshop.yml`).
Danach: `/setspawn`, Crate-Block anschauen und `/crate set common`, Keys geben mit `/crate give <spieler> common 5`.

## Rechte
`smpcore.admin` (OP), `smpcore.tp.bypass` (kein Teleport-Delay). Alles andere ist für alle erlaubt.

## Eigene Plugins anbinden
`SMPCore.get().economy().add(uuid, 100)` usw. (Vault-Bridge ist nicht enthalten).

## Weihnachten
- **/advent** – Adventskalender: startet automatisch am 1. Dezember, 24 Türchen. Ein Türchen geht **nur am eigenen Tag** auf (kein Nachholen). Wer alle 24 am richtigen Tag öffnet, bekommt am 24.12. den Treue-Bonus. Belohnungen in `advent.yml`.
- **/xmas** – Infos, `/xmas snow` schaltet den Schneefall um dich an/aus. **/gift <Spieler>** – verschenkt den Gegenstand in der Hand.
- Heiligabend 18 Uhr: **Bescherung** (Weihnachts-Keys + Gems für alle Online-Spieler). Die `weihnachten`-Crate legt das Plugin selbst an.
- Testen als Admin: `/advent admin date 2026-12-05` (zurück: `/advent admin date off`), `/advent admin reset <Spieler>`.
- **Battle Pass XMAS EDITION:** läuft automatisch von 27.11. bis 06.01. (`battlepass.yml` → `xmas:`). Zusätzliche Weihnachts-Quests, +25 % Quest-XP, Extra-Belohnungen (Weihnachts-Keys, Geschenk, Plätzchen, Weihnachtsstern). Neu im Pass: Bonus-XP für alle Tages-/Wochen-Quests, `/bp claim` (alles abholen) und Quest-Typ PLACE.
