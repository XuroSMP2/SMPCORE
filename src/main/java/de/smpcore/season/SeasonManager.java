package de.smpcore.season;

import de.smpcore.SMPCore;
import de.smpcore.data.PlayerData;
import de.smpcore.economy.EconomyManager;
import de.smpcore.util.Msg;
import de.smpcore.util.Num;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Seasons: /seasonnew <Zahl> setzt Geld, Stats usw. aller Spieler zurueck (siehe config.yml: season.reset).
 * Vorher wird ein Backup aller Daten angelegt und die Bestenliste gespeichert.
 */
public final class SeasonManager implements Listener {
    private final SMPCore plugin;
    private final File file;
    private int current = 1;
    private final Set<UUID> pending = new HashSet<>();      // Spieler, die beim naechsten Login noch zurueckgesetzt werden (Inventar / Start-Befehle)
    private final Map<String, long[]> confirms = new HashMap<>();   // Sender -> {Zahl, Ablaufzeit}

    public SeasonManager(SMPCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "season.yml");
    }

    public int current() { return current; }

    public void load() {
        pending.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        current = Math.max(1, y.getInt("current", plugin.getConfig().getInt("season.start-number", 1)));
        for (String s : y.getStringList("pending")) {
            try { pending.add(UUID.fromString(s)); } catch (IllegalArgumentException ignored) { }
        }
    }

    private void save(YamlConfiguration extra) {
        YamlConfiguration y = extra != null ? extra : YamlConfiguration.loadConfiguration(file);
        y.set("current", current);
        y.set("pending", pending.stream().map(UUID::toString).toList());
        try {
            plugin.getDataFolder().mkdirs();
            Files.writeString(file.toPath(), y.saveToString(), StandardCharsets.UTF_8);
        } catch (IOException e) { plugin.getLogger().warning("[Season] Speichern fehlgeschlagen: " + e.getMessage()); }
    }

    private boolean r(String key, boolean def) { return plugin.getConfig().getBoolean("season.reset." + key, def); }

    // ------------------------------------------------------------------ Bestaetigung

    /** /seasonnew <n>: zeigt, was passiert, und wartet auf "confirm". */
    public void preview(CommandSender by, int n) {
        if (n == current) { Msg.error(by, "Season " + n + " läuft schon."); return; }
        confirms.put(by.getName(), new long[]{n, System.currentTimeMillis() + 60_000});
        Msg.send(by, "<gold><bold>Season " + current + " → Season " + n);
        by.sendMessage(Msg.c("<gray>Das wird für <white>alle Spieler <gray>zurückgesetzt:"));
        List<String> lines = new ArrayList<>();
        if (r("money", true)) lines.add("Geld (auf " + EconomyManager.fmt(startMoney()) + ")");
        if (r("bank", true)) lines.add("Bank");
        if (r("stars", true)) lines.add("Stars (auf " + startStars() + ")");
        if (r("gems", false)) lines.add("Gems");
        if (r("kills", true)) lines.add("Kills");
        if (r("deaths", true)) lines.add("Tode");
        if (r("playtime", true)) lines.add("Spielzeit");
        if (r("daily", true)) lines.add("Daily-Serie");
        if (r("keys", true)) lines.add("Keys");
        if (r("kits", true)) lines.add("Kit-Cooldowns");
        if (r("upgrades", true)) lines.add("Upgrades");
        if (r("homes", true)) lines.add("Homes");
        if (r("rank", true)) lines.add("Ränge (Team-Ränge bleiben)");
        if (r("clans", true)) lines.add("Clans");
        if (r("battlepass", true)) lines.add("Battle Pass (Fortschritt und Premium-Pass)");
        if (r("bounties", true)) lines.add("Kopfgelder");
        if (r("auction", true)) lines.add("Auktionshaus-Angebote");
        if (r("world", true)) lines.add("Welt (neue Karte mit neuem Seed, die alte wird gesichert, der Server startet neu)");
        if (r("wipe-enderchests", true)) lines.add("Endertruhen");
        if (r("wipe-inventories", true)) lines.add("Inventare");
        for (String l : lines) by.sendMessage(Msg.c("<gray> • <white>" + l));
        by.sendMessage(Msg.c("<gray>Vorher wird automatisch ein <white>Backup <gray>angelegt und die Bestenliste gespeichert."));
        by.sendMessage(Msg.c("<red><bold>Das lässt sich nicht rückgängig machen (nur über das Backup).</bold>"));
        by.sendMessage(Msg.c("<yellow>Bestätigen innerhalb 60 Sekunden: <white>/seasonnew " + n + " confirm"));
    }

    public void confirm(CommandSender by, int n) {
        long[] c = confirms.remove(by.getName());
        if (c == null || c[0] != n || System.currentTimeMillis() > c[1]) {
            Msg.error(by, "Keine gültige Bestätigung. Starte mit /seasonnew " + n + " und bestätige dann.");
            return;
        }
        start(by, n);
    }

    // ------------------------------------------------------------------ Reset

    private double startMoney() { return plugin.getConfig().getDouble("season.start-money", plugin.getConfig().getDouble("economy.starting-money", 1000)); }
    private long startStars() { return plugin.getConfig().getLong("season.start-stars", plugin.getConfig().getLong("economy.starting-crystals", 0)); }

    private void start(CommandSender by, int n) {
        int old = current;
        // 1. alles speichern, dann Backup
        for (Player p : Bukkit.getOnlinePlayers()) p.closeInventory();
        plugin.saveAll(false);
        String backup = backup(old);

        // 2. Bestenliste vor dem Reset festhalten
        List<PlayerData> all = new ArrayList<>(plugin.data().all());
        List<String> topMoney = top(all, Comparator.comparingDouble((PlayerData d) -> d.money + d.bank).reversed(), d -> EconomyManager.fmt(d.money + d.bank));
        List<String> topKills = top(all, Comparator.comparingInt((PlayerData d) -> d.kills).reversed(), d -> d.kills + " Kills");
        List<String> topTime = top(all, Comparator.comparingLong((PlayerData d) -> d.playtime).reversed(), d -> Num.duration(d.playtime * 1000));

        // 3. Spieler zuruecksetzen
        boolean wipeInv = r("wipe-inventories", true), wipeEc = r("wipe-enderchests", true);
        List<String> startCmds = plugin.getConfig().getStringList("season.start-commands");
        for (PlayerData d : all) {
            if (r("money", true)) d.money = startMoney();
            if (r("bank", true)) d.bank = 0;
            if (r("stars", true)) d.crystals = startStars();
            if (r("gems", false)) d.gems = plugin.getConfig().getLong("season.start-gems", 0);
            if (r("kills", true)) d.kills = 0;
            if (r("deaths", true)) d.deaths = 0;
            if (r("playtime", true)) d.playtime = 0;
            if (r("daily", true)) { d.lastDaily = 0; d.dailyStreak = 0; }
            if (r("keys", true)) d.keys.clear();
            if (r("kits", true)) d.kitUsed.clear();
            if (r("upgrades", true)) d.upgrades.clear();
            if (r("homes", true)) { d.homes.clear(); d.homeShares.clear(); }
            if (r("rank", true) && d.rank != null && !plugin.getConfig().getStringList("season.keep-ranks").contains(d.rank.toLowerCase())) { d.rank = null; d.rankUntil = 0; }
            if ((wipeInv || wipeEc || !startCmds.isEmpty()) && Bukkit.getPlayer(d.uuid) == null) pending.add(d.uuid);
        }
        if (r("clans", true)) { plugin.clans().clearAll(); plugin.clans().save(false); }
        if (r("battlepass", true)) { plugin.battlePass().clearAll(); plugin.battlePass().save(false); }
        if (r("bounties", true)) { plugin.bounties().clearAll(); plugin.bounties().save(false); }
        if (r("auction", true)) { plugin.auctions().clearAll(); plugin.auctions().save(false); }
        if (wipeEc) { plugin.enderChests().clearAll(); plugin.enderChests().save(false); }

        // 4. neue Season
        current = n;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        String h = "history." + old + ".";
        y.set(h + "ended", new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date()));
        y.set(h + "next", n);
        y.set(h + "top-money", topMoney);
        y.set(h + "top-kills", topKills);
        y.set(h + "top-playtime", topTime);
        y.set(h + "backup", backup);
        save(y);

        for (Player p : Bukkit.getOnlinePlayers()) applyPlayer(p, wipeInv, wipeEc, startCmds);
        plugin.saveAll(false);

        // 5. Ansage
        Bukkit.broadcast(Msg.c("<gradient:#ffd700:#ff8800><bold>SEASON " + n + " BEGINNT!</bold></gradient>"));
        if (!topMoney.isEmpty()) {
            Bukkit.broadcast(Msg.c("<gold>Die Besten der Season " + old + ":"));
            Bukkit.broadcast(Msg.c("<yellow>Reichste: <white>" + String.join("<gray>, <white>", topMoney)));
            if (!topKills.isEmpty()) Bukkit.broadcast(Msg.c("<yellow>Meiste Kills: <white>" + String.join("<gray>, <white>", topKills)));
            if (!topTime.isEmpty()) Bukkit.broadcast(Msg.c("<yellow>Meiste Spielzeit: <white>" + String.join("<gray>, <white>", topTime)));
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showTitle(net.kyori.adventure.title.Title.title(Msg.c("<gradient:#ffd700:#ff8800><bold>SEASON " + n + "</bold></gradient>"),
                    Msg.c("<gray>Alles auf Anfang – viel Erfolg!"),
                    net.kyori.adventure.title.Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofSeconds(1))));
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }
        Msg.ok(by, "Season " + n + " gestartet. <gray>Backup: <white>" + Msg.esc(backup));
        plugin.getLogger().info("[Season] Season " + old + " -> " + n + " durch " + by.getName() + ", Backup: " + backup);
        if (r("world", true)) resetWorld(old);
    }

    // ------------------------------------------------------------------ Welt

    /**
     * Neue Welt: Die Ordner aller Welten werden beim Herunterfahren nach season-worlds/season-<alt>/ verschoben
     * (nicht geloescht). Beim naechsten Start erzeugt Paper automatisch neue Welten.
     * Dafuer faehrt der Server nach 20 Sekunden herunter (der Hoster/das Startskript muss ihn neu starten).
     */
    private void resetWorld(int old) {
        List<File> folders = new ArrayList<>();
        for (org.bukkit.World w : Bukkit.getWorlds()) {
            File f = w.getWorldFolder().getAbsoluteFile();
            if (!folders.contains(f)) folders.add(f);
        }
        File root = Bukkit.getWorldContainer().getAbsoluteFile();
        File target = new File(root, "season-worlds/season-" + old + "-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()));
        YamlConfiguration m = new YamlConfiguration();
        List<String> names = new ArrayList<>();
        for (File f : folders) names.add(f.getName());
        m.set("old-season", old);
        m.set("moved-to", target.getPath());
        m.set("folders", names);
        try { m.save(new File(plugin.getDataFolder(), "world-reset.yml")); } catch (IOException ignored) { }

        // Wartungsmodus nur im Speicher an (Config-Datei bleibt unveraendert), damit niemand vor dem Herunterfahren joint
        plugin.getConfig().set("maintenance", true);

        Bukkit.broadcast(Msg.c("<red><bold>Neue Welt!</bold> <gray>Der Server startet in <white>20 Sekunden <gray>neu und erzeugt die Karte für Season " + current + " neu."));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers())
                p.kick(Msg.c("<gold>Season " + current + " beginnt!\n<gray>Der Server startet mit einer neuen Welt neu.\n<gray>Gleich wieder joinen."));
            for (org.bukkit.World w : Bukkit.getWorlds()) w.setAutoSave(true);
            registerMoveHook(folders, target);
            Bukkit.getScheduler().runTaskLater(plugin, Bukkit::shutdown, 40L);
        }, 20L * 20);
    }

    /** Verschiebt die Welten erst, wenn der Server-Thread komplett beendet ist (Welten sind dann gespeichert). */
    private void registerMoveHook(List<File> folders, File target) {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                long end = System.currentTimeMillis() + 180_000;
                boolean found = false;
                while (System.currentTimeMillis() < end) {
                    boolean alive = false;
                    for (Thread t : Thread.getAllStackTraces().keySet())
                        if (t.getName().equals("Server thread") && t.isAlive()) { alive = true; found = true; }
                    if (!alive) break;
                    Thread.sleep(500);
                }
                if (!found) Thread.sleep(15_000);
                Thread.sleep(1500);
                Files.createDirectories(target.toPath());
                for (File f : folders) {
                    if (f.exists()) Files.move(f.toPath(), new File(target, f.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (Exception ex) {
                System.err.println("[SMPCore] Welt-Reset fehlgeschlagen: " + ex);
            }
        }, "SMPCore-WorldReset"));
    }

    private interface Fmt { String of(PlayerData d); }

    private List<String> top(List<PlayerData> all, Comparator<PlayerData> cmp, Fmt f) {
        List<String> out = new ArrayList<>();
        List<PlayerData> sorted = new ArrayList<>(all);
        sorted.sort(cmp);
        for (int i = 0; i < Math.min(3, sorted.size()); i++) out.add(Msg.esc(sorted.get(i).name) + " (" + f.of(sorted.get(i)) + ")");
        return out;
    }

    /** Kopiert alle YAML-Dateien des Plugins nach backups/season-<alt>-<Zeit>/. */
    private String backup(int old) {
        String dir = "backups/season-" + old + "-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
        File target = new File(plugin.getDataFolder(), dir);
        target.mkdirs();
        File[] files = plugin.getDataFolder().listFiles((d, name) -> name.endsWith(".yml"));
        if (files != null) for (File f : files) {
            try { Files.copy(f.toPath(), new File(target, f.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING); }
            catch (IOException e) { plugin.getLogger().warning("[Season] Backup von " + f.getName() + " fehlgeschlagen: " + e.getMessage()); }
        }
        return dir;
    }

    private void applyPlayer(Player p, boolean wipeInv, boolean wipeEc, List<String> startCmds) {
        if (wipeInv) { p.getInventory().clear(); p.setLevel(0); p.setExp(0f); }
        if (wipeEc) { p.getEnderChest().clear(); plugin.enderChests().clear(p.getUniqueId()); }
        for (String c : startCmds) {
            String cmd = c.replace("%player%", p.getName());
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.startsWith("/") ? cmd.substring(1) : cmd);
        }
    }

    /** Wer beim Reset offline war: Inventar/Start-Befehle beim naechsten Login nachholen. */
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (!pending.contains(p.getUniqueId())) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || !pending.remove(p.getUniqueId())) return;
            applyPlayer(p, r("wipe-inventories", true), r("wipe-enderchests", true), plugin.getConfig().getStringList("season.start-commands"));
            save(null);
        }, 20L);
    }
}
