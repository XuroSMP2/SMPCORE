package de.smpcore.bossbar;

import de.smpcore.SMPCore;
import de.smpcore.util.Msg;
import de.smpcore.util.Placeholders;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Bossbar oben im Bildschirm. Alle Nachrichten, Farben, Stile und Zeiten stehen in plugins/SMPCore/bossbar.yml
 * und lassen sich im Spiel mit /bossbar (Admin) einrichten. Spieler können sie mit /bossbar toggle für sich ausblenden.
 */
public final class BossbarManager implements Listener {
    public record Entry(String text, BossBar.Color color, BossBar.Overlay style, int seconds) {}

    public static final Map<String, BossBar.Color> COLORS = new LinkedHashMap<>();
    static {
        COLORS.put("pink", BossBar.Color.PINK); COLORS.put("blau", BossBar.Color.BLUE); COLORS.put("rot", BossBar.Color.RED);
        COLORS.put("gruen", BossBar.Color.GREEN); COLORS.put("grün", BossBar.Color.GREEN); COLORS.put("gelb", BossBar.Color.YELLOW);
        COLORS.put("lila", BossBar.Color.PURPLE); COLORS.put("weiss", BossBar.Color.WHITE); COLORS.put("weiß", BossBar.Color.WHITE);
    }
    public static final List<String> STYLES = List.of("voll", "6", "10", "12", "20");

    private final SMPCore plugin;
    private final File file;
    private final NamespacedKey hiddenKey;
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private final List<Entry> entries = new ArrayList<>();
    private boolean enabled = true, timerProgress = true;
    private int interval = 20;
    private BukkitTask task;
    private long tick;

    public BossbarManager(SMPCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "bossbar.yml");
        this.hiddenKey = new NamespacedKey(plugin, "bossbar_hidden");
    }

    // ------------------------------------------------------------ Laden / Speichern
    public void load() {
        if (!file.exists()) plugin.saveResource("bossbar.yml", false);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        enabled = y.getBoolean("enabled", true);
        interval = Math.max(3, y.getInt("interval-seconds", 20));
        timerProgress = !y.getString("progress", "timer").equalsIgnoreCase("full");
        entries.clear();
        for (Map<?, ?> m : y.getMapList("messages")) {
            Object t = m.get("text");
            if (t == null) continue;
            entries.add(new Entry(String.valueOf(t), color(String.valueOf(m.get("color") == null ? "lila" : m.get("color"))),
                    style(String.valueOf(m.get("style") == null ? "voll" : m.get("style"))), m.get("seconds") instanceof Number n ? n.intValue() : 0));
        }
        if (entries.isEmpty()) entries.add(new Entry("<light_purple><bold>Willkommen auf <white>SquizyySMP", BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS, 0));
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().header("Bossbar oben im Bildschirm. Einrichten im Spiel mit /bossbar oder hier direkt (danach /bossbar reload).\n"
                + "color: pink, blau, rot, gruen, gelb, lila, weiss | style: voll, 6, 10, 12, 20 (Striche) | seconds: Anzeigedauer dieser Nachricht (0 = interval-seconds)\n"
                + "Platzhalter: %player% %online% %max% %money% %gems% %crystals% %rank% %ip% %server% %playtime% %kills% %deaths% %ping%");
        y.set("enabled", enabled);
        y.set("interval-seconds", interval);
        y.set("progress", timerProgress ? "timer" : "full");
        List<Map<String, Object>> out = new ArrayList<>();
        for (Entry e : entries) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("text", e.text()); m.put("color", colorName(e.color())); m.put("style", styleName(e.style())); m.put("seconds", e.seconds());
            out.add(m);
        }
        y.set("messages", out);
        try { y.save(file); } catch (IOException ex) { plugin.getLogger().warning("bossbar.yml konnte nicht gespeichert werden: " + ex.getMessage()); }
    }

    // ------------------------------------------------------------ Betrieb
    public void start() {
        stop();
        for (Player p : Bukkit.getOnlinePlayers()) show(p);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void stop() {
        if (task != null) { task.cancel(); task = null; }
        for (Map.Entry<UUID, BossBar> e : bars.entrySet()) { Player p = Bukkit.getPlayer(e.getKey()); if (p != null) p.hideBossBar(e.getValue()); }
        bars.clear();
    }

    public void reload() { load(); start(); }

    private int slot(Entry e) { return e.seconds() > 0 ? e.seconds() : interval; }

    private void tick() {
        tick++;
        if (!enabled) { for (Player p : Bukkit.getOnlinePlayers()) hide(p); return; }
        long total = 0; for (Entry e : entries) total += slot(e);
        long pos = tick % Math.max(1, total), acc = 0; int idx = 0; float prog = 1f;
        for (int i = 0; i < entries.size(); i++) {
            int s = slot(entries.get(i));
            if (pos < acc + s) { idx = i; prog = 1f - (pos - acc) / (float) s; break; }
            acc += s;
        }
        Entry e = entries.get(idx);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (isHidden(p)) { hide(p); continue; }
            BossBar bar = bars.computeIfAbsent(p.getUniqueId(), k -> { BossBar b = BossBar.bossBar(Msg.c(""), 1f, e.color(), e.style()); p.showBossBar(b); return b; });
            bar.name(Msg.c(Placeholders.apply(e.text(), p)));
            bar.color(e.color()); bar.overlay(e.style());
            bar.progress(timerProgress ? Math.max(0f, Math.min(1f, prog)) : 1f);
        }
    }

    private void show(Player p) { if (enabled && !isHidden(p)) tickSoon(); }
    private void tickSoon() { Bukkit.getScheduler().runTask(plugin, this::tick); }

    private void hide(Player p) { BossBar b = bars.remove(p.getUniqueId()); if (b != null) p.hideBossBar(b); }

    public boolean isHidden(Player p) { return p.getPersistentDataContainer().getOrDefault(hiddenKey, PersistentDataType.BYTE, (byte) 0) == 1; }

    public boolean toggle(Player p) {
        boolean nowHidden = !isHidden(p);
        p.getPersistentDataContainer().set(hiddenKey, PersistentDataType.BYTE, (byte) (nowHidden ? 1 : 0));
        if (nowHidden) hide(p); else tickSoon();
        return !nowHidden;
    }

    @EventHandler public void onJoin(PlayerJoinEvent e) { show(e.getPlayer()); }
    @EventHandler public void onQuit(PlayerQuitEvent e) { bars.remove(e.getPlayer().getUniqueId()); }

    // ------------------------------------------------------------ Bearbeiten (für /bossbar)
    public List<Entry> entries() { return entries; }
    public boolean enabled() { return enabled; }
    public void setEnabled(boolean on) { enabled = on; save(); if (!on) for (Player p : Bukkit.getOnlinePlayers()) hide(p); else tickSoon(); }
    public int interval() { return interval; }
    public void setInterval(int s) { interval = Math.max(3, Math.min(3600, s)); save(); }
    public boolean timerProgress() { return timerProgress; }
    public void setTimerProgress(boolean t) { timerProgress = t; save(); }
    public void add(Entry e) { entries.add(e); save(); }
    public boolean remove(int i) { if (entries.size() <= 1 || i < 0 || i >= entries.size()) return false; entries.remove(i); save(); return true; }
    public void replace(int i, Entry e) { entries.set(i, e); save(); }

    public static BossBar.Color color(String s) { return COLORS.getOrDefault(s.toLowerCase(Locale.ROOT), BossBar.Color.PURPLE); }
    public static BossBar.Overlay style(String s) {
        return switch (s.toLowerCase(Locale.ROOT)) { case "6" -> BossBar.Overlay.NOTCHED_6; case "10" -> BossBar.Overlay.NOTCHED_10;
            case "12" -> BossBar.Overlay.NOTCHED_12; case "20" -> BossBar.Overlay.NOTCHED_20; default -> BossBar.Overlay.PROGRESS; };
    }
    public static String colorName(BossBar.Color c) {
        return switch (c) { case PINK -> "pink"; case BLUE -> "blau"; case RED -> "rot"; case GREEN -> "gruen"; case YELLOW -> "gelb"; case PURPLE -> "lila"; case WHITE -> "weiss"; };
    }
    public static String styleName(BossBar.Overlay o) {
        return switch (o) { case NOTCHED_6 -> "6"; case NOTCHED_10 -> "10"; case NOTCHED_12 -> "12"; case NOTCHED_20 -> "20"; default -> "voll"; };
    }
}
