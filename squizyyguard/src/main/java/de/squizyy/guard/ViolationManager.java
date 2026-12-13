package de.squizyy.guard;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Verwaltet Violation Levels, Warnungen, Protokoll, Discord und Strafen. */
public final class ViolationManager {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("HH:mm:ss");
    private final GuardPlugin plugin;
    private final Map<UUID, PlayerData> data = new ConcurrentHashMap<>();
    private final Set<UUID> alertsOff = new HashSet<>();
    private final Map<UUID, Integer> punishCount = new ConcurrentHashMap<>();
    private final Map<String, Long> hookCooldown = new HashMap<>();
    public final EnumMap<CheckType, Integer> stats = new EnumMap<>(CheckType.class);
    private final HttpClient http = HttpClient.newHttpClient();

    public ViolationManager(GuardPlugin plugin) { this.plugin = plugin; }

    public PlayerData data(Player p) {
        PlayerData d = data.computeIfAbsent(p.getUniqueId(), PlayerData::new);
        d.punishments = punishCount.getOrDefault(p.getUniqueId(), 0);
        return d;
    }
    public PlayerData peek(UUID id) { return data.get(id); }
    public void remove(UUID id) { data.remove(id); alertsOff.remove(id); }
    public Iterable<PlayerData> all() { return data.values(); }

    public boolean toggleAlerts(Player p) {
        if (alertsOff.remove(p.getUniqueId())) return true;
        alertsOff.add(p.getUniqueId());
        return false;
    }

    private FileConfiguration cfg() { return plugin.getConfig(); }

    public boolean enabled(CheckType c) { return cfg().getBoolean("checks." + c.key + ".enabled", true); }
    public double num(CheckType c, String key, double def) { return cfg().getDouble("checks." + c.key + "." + key, def); }

    /**
     * Meldet einen Verstoss. Gibt true zurueck, wenn danach eine Strafe (Kick/Ban) ausgeloest wurde.
     * {@code weight} wird mit dem Gewicht aus der Config multipliziert.
     */
    public boolean flag(Player p, CheckType c, double weight, String detail) {
        if (!enabled(c)) return false;
        PlayerData d = data(p);
        double add = weight * num(c, "weight", 1.0);
        double v = d.vl(c) + add;
        d.vl.put(c, v);
        stats.merge(c, 1, Integer::sum);
        String line = LocalDateTime.now().format(TS) + " " + c.display + " VL " + String.format("%.1f", v) + " " + detail + " (" + p.getPing() + "ms, TPS " + String.format("%.1f", Env.tps()) + ")";
        d.history.addFirst(line);
        while (d.history.size() > 60) d.history.removeLast();

        double alertVl = cfg().getDouble("alerts.min-vl", 2.0);
        long now = System.currentTimeMillis();
        if (v >= alertVl && now - d.lastAlert >= cfg().getLong("alerts.cooldown-ms", 1200)) {
            d.lastAlert = now;
            alert(p, c, v, detail);
            fileLog(p.getName() + " " + line);
            webhook(p, c, v, detail);
        }
        double punishVl = num(c, "punish-vl", cfg().getDouble("punish.vl", 30));
        if (punishVl > 0 && v >= punishVl) { d.vl.put(c, 0.0); return punish(p, d, c); }
        return false;
    }

    private void alert(Player p, CheckType c, double v, String detail) {
        String raw = cfg().getString("alerts.format",
                "<dark_gray>[<gradient:#B14BFF:#FFC83D>Guard</gradient><dark_gray>] <white><player> <gray>→ <gold><check> <dark_gray>(<detail>) <red>VL <vl> <gray><ping>ms");
        String msg = raw.replace("<player>", p.getName()).replace("<check>", c.display).replace("<detail>", detail.replace("<", "‹"))
                .replace("<vl>", String.format("%.1f", v)).replace("<ping>", String.valueOf(p.getPing()));
        Component comp;
        try { comp = MM.deserialize(msg); } catch (Exception e) { comp = Component.text("[Guard] " + p.getName() + " " + c.display + " VL " + String.format("%.1f", v)); }
        comp = comp.clickEvent(ClickEvent.runCommand("/tp " + p.getName()))
                .hoverEvent(HoverEvent.showText(Component.text("Klick: zu " + p.getName() + " teleportieren")));
        plugin.getLogger().info("[AC] " + p.getName() + " " + c.display + " VL " + String.format("%.1f", v) + " " + detail);
        for (Player t : Bukkit.getOnlinePlayers())
            if (t.hasPermission("squizyyguard.alerts") && !alertsOff.contains(t.getUniqueId())) t.sendMessage(comp);
    }

    private boolean punish(Player p, PlayerData d, CheckType c) {
        String mode = cfg().getString("punish.mode", "KICK").toUpperCase();
        int count = punishCount.merge(p.getUniqueId(), 1, Integer::sum);
        d.punishments = count;
        fileLog(p.getName() + " BESTRAFT (" + c.display + ", Stufe " + count + ")");
        if (mode.equals("NONE")) return false;
        int banAfter = cfg().getInt("punish.ban-after", 0);
        String reason = cfg().getString("punish.reason", "Unerlaubte Modifikationen (%check%)").replace("%check%", c.display);
        if (banAfter > 0 && count >= banAfter) {
            String cmd = cfg().getString("punish.ban-command", "ban %player% [SquizyyGuard] %reason%");
            run(cmd, p, c, reason);
            return true;
        }
        if (mode.equals("COMMAND")) {
            List<String> cmds = cfg().getStringList("punish.commands");
            for (String cmd : cmds) run(cmd, p, c, reason);
        } else {
            p.kick(Component.text(reason));
        }
        return true;
    }

    private void run(String cmd, Player p, CheckType c, String reason) {
        String out = cmd.replace("%player%", p.getName()).replace("%check%", c.display).replace("%reason%", reason);
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), out);
    }

    // ---------------------------------------------------------------- Protokoll
    private void fileLog(String line) {
        if (!cfg().getBoolean("log.enabled", true)) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                Path dir = plugin.getDataFolder().toPath().resolve("logs");
                Files.createDirectories(dir);
                Files.writeString(dir.resolve("violations-" + LocalDate.now() + ".log"), line + System.lineSeparator(), StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException ignored) { }
        });
    }

    // ---------------------------------------------------------------- Discord
    private void webhook(Player p, CheckType c, double v, String detail) {
        if (!cfg().getBoolean("discord.enabled", false)) return;
        String url = cfg().getString("discord.webhook-url", "");
        if (url == null || url.isBlank() || v < cfg().getDouble("discord.min-vl", 10)) return;
        long now = System.currentTimeMillis();
        String key = p.getUniqueId() + ":" + c.key;
        Long last = hookCooldown.get(key);
        if (last != null && now - last < 60_000) return;
        hookCooldown.put(key, now);
        String text = "**" + esc(p.getName()) + "** " + c.display + " VL " + String.format("%.1f", v) + " - " + esc(detail) + " (" + p.getPing() + "ms)";
        String body = "{\"username\":\"SquizyyGuard\",\"content\":\"" + esc(text) + "\"}";
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build();
        http.sendAsync(req, HttpResponse.BodyHandlers.discarding());
    }

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ");
    }

    // ---------------------------------------------------------------- Pflege
    public void decay() {
        double decay = cfg().getDouble("vl-decay", 0.5);
        for (PlayerData d : data.values())
            for (CheckType c : CheckType.values()) {
                double v = d.vl(c);
                if (v > 0) d.vl.put(c, Math.max(0, v - decay));
            }
    }

    public void reset(UUID id) { PlayerData d = data.get(id); if (d != null) d.vl.clear(); punishCount.remove(id); }
    public void resetAll() { for (PlayerData d : data.values()) d.vl.clear(); punishCount.clear(); }
}
