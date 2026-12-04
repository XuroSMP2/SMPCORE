package de.smpcore.commands;

import de.smpcore.SMPCore;
import de.smpcore.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.Sound;
import de.smpcore.util.Persist;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * /report <Spieler> <Grund>  – meldet einen Spieler an das Team.
 * Team (Permission smpcore.report.view): /report list, /report close <id>.
 */
public final class ReportCommand implements TabExecutor {
    private final SMPCore plugin;
    private final File file;
    private final Map<UUID, Long> cooldown = new HashMap<>();

    public ReportCommand(SMPCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "reports.yml");
    }

    private YamlConfiguration read() { return YamlConfiguration.loadConfiguration(file); }
    private void write(YamlConfiguration y) { Persist.write(plugin, file, y.saveToString(), true); }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        boolean staff = s.hasPermission("smpcore.report.view") || s.hasPermission("smpcore.admin");
        if (a.length > 0 && a[0].equalsIgnoreCase("list")) {
            if (!staff) { Msg.error(s, "Keine Rechte."); return true; }
            YamlConfiguration y = read();
            ConfigurationSection r = y.getConfigurationSection("reports");
            int n = 0;
            Msg.send(s, "<gold><bold>Offene Reports:");
            if (r != null) {
                for (String id : r.getKeys(false)) {
                    if (r.getBoolean(id + ".closed")) continue;
                    n++;
                    s.sendMessage(Msg.c("<gray> #" + id + " <white>" + Msg.esc(r.getString(id + ".target", "?")) + " <dark_gray>von <gray>" + Msg.esc(r.getString(id + ".reporter", "?"))
                            + " <dark_gray>(" + r.getString(id + ".time", "") + ") <yellow>" + Msg.esc(r.getString(id + ".reason", ""))));
                }
            }
            if (n == 0) s.sendMessage(Msg.c("<gray> Keine offenen Reports."));
            else s.sendMessage(Msg.c("<dark_gray>Schließen: /report close <id>"));
            return true;
        }
        if (a.length > 0 && a[0].equalsIgnoreCase("close")) {
            if (!staff) { Msg.error(s, "Keine Rechte."); return true; }
            if (a.length < 2) { Msg.error(s, "Nutzung: /report close <id>"); return true; }
            YamlConfiguration y = read();
            if (!y.contains("reports." + a[1])) { Msg.error(s, "Report #" + Msg.esc(a[1]) + " gibt es nicht."); return true; }
            y.set("reports." + a[1] + ".closed", true);
            y.set("reports." + a[1] + ".closed-by", s.getName());
            write(y);
            Msg.ok(s, "Report #" + Msg.esc(a[1]) + " geschlossen.");
            return true;
        }
        if (!(s instanceof Player p)) { Msg.error(s, "Nur für Spieler."); return true; }
        if (a.length < 2) { Msg.error(s, "Nutzung: /report <Spieler> <Grund>"); return true; }
        OfflinePlayer t = Bukkit.getPlayerExact(a[0]);
        if (t == null) t = plugin.data().find(a[0]) == null ? null : Bukkit.getOfflinePlayer(plugin.data().find(a[0]).uuid);
        if (t == null) { Msg.error(p, "Spieler nicht gefunden."); return true; }
        if (t.getUniqueId().equals(p.getUniqueId())) { Msg.error(p, "Du kannst dich nicht selbst melden."); return true; }
        long wait = plugin.getConfig().getLong("report.cooldown-seconds", 60) * 1000L;
        long now = System.currentTimeMillis();
        long left = cooldown.getOrDefault(p.getUniqueId(), 0L) + wait - now;
        if (left > 0) { Msg.error(p, "Bitte warte noch " + (left / 1000 + 1) + " Sekunden."); return true; }
        String reason = String.join(" ", Arrays.copyOfRange(a, 1, a.length));
        if (reason.length() > 200) reason = reason.substring(0, 200);
        cooldown.put(p.getUniqueId(), now);
        YamlConfiguration y = read();
        int id = y.getInt("next-id", 1);
        y.set("next-id", id + 1);
        String b = "reports." + id + ".";
        String tname = t.getName() == null ? a[0] : t.getName();
        y.set(b + "reporter", p.getName());
        y.set(b + "reporter-uuid", p.getUniqueId().toString());
        y.set(b + "target", tname);
        y.set(b + "target-uuid", t.getUniqueId().toString());
        y.set(b + "reason", reason);
        y.set(b + "time", new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date()));
        y.set(b + "world", p.getWorld().getName());
        y.set(b + "x", p.getLocation().getBlockX());
        y.set(b + "y", p.getLocation().getBlockY());
        y.set(b + "z", p.getLocation().getBlockZ());
        y.set(b + "closed", false);
        write(y);
        Msg.ok(p, "Danke! Dein Report #" + id + " gegen <white>" + Msg.esc(tname) + " <green>wurde ans Team gesendet.");
        String msg = "<red><bold>REPORT #" + id + " <gray>" + Msg.esc(p.getName()) + " <dark_gray>→ <white>" + Msg.esc(tname) + "<gray>: <yellow>" + Msg.esc(reason);
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.hasPermission("smpcore.report.view") || o.hasPermission("smpcore.admin")) {
                Msg.send(o, msg);
                o.playSound(o.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f);
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        if (a.length == 1) {
            List<String> r = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) r.add(p.getName());
            if (s.hasPermission("smpcore.report.view") || s.hasPermission("smpcore.admin")) r.addAll(List.of("list", "close"));
            r.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(a[0].toLowerCase(Locale.ROOT)));
            return r;
        }
        return List.of();
    }
}
