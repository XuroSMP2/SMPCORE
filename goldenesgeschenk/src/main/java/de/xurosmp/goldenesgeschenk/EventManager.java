package de.xurosmp.goldenesgeschenk;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Zeitlich begrenztes Event inkl. Bossbar-Countdown, Ansagen, Auto-Start und Event-Statistik. */
public final class EventManager {
    private final GoldenesGeschenk plugin;
    private boolean active;
    private long startMillis, endMillis, nextAuto, lastStart;
    private BossBar bar;
    private BukkitTask task;
    private final Set<Integer> announced = new HashSet<>();
    private final Map<UUID, Integer> finds = new HashMap<>();
    private final Map<UUID, String> names = new HashMap<>();
    private int totalFinds;
    private double totalMoney;

    public EventManager(GoldenesGeschenk plugin) { this.plugin = plugin; }

    public boolean isActive() { return active; }
    /** Startzeit des laufenden bzw. zuletzt gestarteten Events (0 = noch keins). */
    public long since() { return startMillis > 0 ? startMillis : lastStart; }
    public long remainingSeconds() { return active ? Math.max(0, (endMillis - System.currentTimeMillis() + 999) / 1000) : 0; }
    public long secondsUntilAuto() { return plugin.getConfig().getBoolean("event.auto.enabled") && !active ? Math.max(0, (nextAuto - System.currentTimeMillis()) / 1000) : -1; }

    public void enable() {
        File f = stateFile();
        long end = 0;
        if (f.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
            end = y.getLong("end", 0);
            startMillis = y.getLong("start", 0);
            nextAuto = y.getLong("next-auto", 0);
            lastStart = y.getLong("last-start", 0);
        }
        if (nextAuto <= 0) scheduleNextAuto();
        if (end > System.currentTimeMillis()) begin(end, false);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void disable() {
        if (task != null) task.cancel();
        hideBar();
        saveState();
    }

    private File stateFile() { return new File(plugin.getDataFolder(), "state.yml"); }

    private void saveState() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("end", active ? endMillis : 0);
        y.set("start", active ? startMillis : 0);
        y.set("next-auto", nextAuto);
        y.set("last-start", since());
        try { y.save(stateFile()); } catch (IOException e) { plugin.getLogger().warning("state.yml konnte nicht gespeichert werden: " + e.getMessage()); }
    }

    private void scheduleNextAuto() {
        nextAuto = System.currentTimeMillis() + plugin.getConfig().getLong("event.auto.interval-minutes", 360) * 60_000L;
    }

    public boolean start(int minutes) {
        if (active) return false;
        startMillis = System.currentTimeMillis();
        begin(startMillis + minutes * 60_000L, true);
        return true;
    }

    private void begin(long end, boolean announce) {
        active = true;
        endMillis = end;
        announced.clear();
        if (announce) { finds.clear(); names.clear(); totalFinds = 0; totalMoney = 0; }
        if (plugin.getConfig().getBoolean("event.bossbar", true)) {
            bar = BossBar.bossBar(plugin.messages().c("bossbar", "time", Messages.time(remainingSeconds())), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
            for (Player p : Bukkit.getOnlinePlayers()) p.showBossBar(bar);
        }
        if (announce) {
            long mins = Math.max(1, Math.round((end - System.currentTimeMillis()) / 60000.0));
            Bukkit.broadcast(plugin.messages().p("event-start", "duration", Messages.duration(mins)));
            for (Player p : Bukkit.getOnlinePlayers()) p.playSound(p.getLocation(), "minecraft:ui.toast.challenge_complete", org.bukkit.SoundCategory.MASTER, 1f, 1f);
        }
        saveState();
    }

    public boolean stop(boolean natural) {
        if (!active) return false;
        active = false;
        hideBar();
        Bukkit.broadcast(plugin.messages().p("event-end", "finds", totalFinds));
        List<Map.Entry<UUID, Integer>> top = new ArrayList<>(finds.entrySet());
        top.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        for (int i = 0; i < Math.min(3, top.size()); i++) {
            Map.Entry<UUID, Integer> e = top.get(i);
            Bukkit.broadcast(plugin.messages().c("event-end-top", "place", i + 1, "player", Messages.esc(names.getOrDefault(e.getKey(), "?")), "count", e.getValue()));
        }
        if (natural) scheduleNextAuto();
        saveState();
        return true;
    }

    private void hideBar() {
        if (bar != null) { for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(bar); bar = null; }
    }

    public void showTo(Player p) { if (active && bar != null) p.showBossBar(bar); }

    public void record(Player p, double money) {
        if (!active) return;
        finds.merge(p.getUniqueId(), 1, Integer::sum);
        names.put(p.getUniqueId(), p.getName());
        totalFinds++;
        totalMoney += money;
    }

    /** Aktuelle Chance-Multiplikation: im Event der konfigurierte Wert, sonst 1. */
    public double multiplier() { return active ? plugin.getConfig().getDouble("event.chance-multiplier", 1.0) : 1.0; }

    private void tick() {
        long now = System.currentTimeMillis();
        if (!active) {
            if (plugin.getConfig().getBoolean("event.auto.enabled") && nextAuto > 0 && now >= nextAuto) {
                start(plugin.getConfig().getInt("event.auto.duration-minutes", 60));
            }
            return;
        }
        long rem = remainingSeconds();
        if (rem <= 0) { stop(true); return; }
        if (bar != null) {
            bar.name(plugin.messages().c("bossbar", "time", Messages.time(rem)));
            bar.progress(Math.max(0f, Math.min(1f, (float) (endMillis - now) / Math.max(1f, (float) (endMillis - startMillis)))));
        }
        for (int mark : plugin.getConfig().getIntegerList("event.announce-at-seconds")) {
            if (rem <= mark && announced.add(mark)) {
                // nur ansagen, wenn die Marke nicht schon beim Start unterschritten war
                if (rem >= mark - 2) Bukkit.broadcast(plugin.messages().p("event-remaining", "time", Messages.time(rem)));
            }
        }
    }
}
