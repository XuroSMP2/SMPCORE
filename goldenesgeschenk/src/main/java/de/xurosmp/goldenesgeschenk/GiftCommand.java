package de.xurosmp.goldenesgeschenk;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.*;

/** /goldenesgeschenk [menu|top|funde|start|stop|reload|info|give|stats|kisten] */
public final class GiftCommand implements TabExecutor {
    private final GoldenesGeschenk plugin;

    public GiftCommand(GoldenesGeschenk plugin) { this.plugin = plugin; }

    private boolean admin(CommandSender s) {
        if (s.hasPermission("goldenesgeschenk.admin")) return true;
        plugin.messages().send(s, "no-permission");
        return false;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        Messages m = plugin.messages();
        String sub = a.length == 0 ? (s instanceof Player && s.hasPermission("goldenesgeschenk.gui") ? "menu" : "info") : a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "menu", "gui", "top", "rangliste", "funde" -> {
                if (!(s instanceof Player p)) { info(s); return true; }
                if (!s.hasPermission("goldenesgeschenk.gui")) { m.send(s, "no-permission"); return true; }
                switch (sub) {
                    case "top", "rangliste" -> plugin.gui().openBoard(p, StatsDatabase.Metric.MONEY, GiftGui.Scope.ALL);
                    case "funde" -> plugin.gui().openHistory(p, GiftGui.Scope.ALL, 0, true);
                    default -> plugin.gui().openHub(p, GiftGui.Scope.ALL);
                }
            }
            case "start" -> {
                if (!admin(s)) return true;
                int min = plugin.getConfig().getInt("event.default-duration-minutes", 60);
                if (a.length > 1) {
                    try { min = Integer.parseInt(a[1]); } catch (NumberFormatException e) { m.send(s, "number-invalid", "value", a[1]); return true; }
                    if (min < 1 || min > 129_600) { m.send(s, "number-invalid", "value", a[1]); return true; }
                }
                if (!plugin.events().start(min)) { m.send(s, "event-already"); return true; }
                m.send(s, "event-started", "duration", Messages.duration(min));
            }
            case "stop" -> {
                if (!admin(s)) return true;
                if (!plugin.events().stop(false)) m.send(s, "event-not-running");
                else m.send(s, "event-stopped");
            }
            case "reload" -> {
                if (!admin(s)) return true;
                plugin.reloadAll();
                m.send(s, "reloaded", "rewards", plugin.rewards().all().size());
                if (plugin.rewards().warnings() > 0) m.send(s, "reload-warnings", "count", plugin.rewards().warnings());
            }
            case "info" -> info(s);
            case "give" -> {
                if (!admin(s)) return true;
                if (a.length < 3) { s.sendMessage(m.p("unknown-command")); return true; }
                Player t = Bukkit.getPlayerExact(a[1]);
                if (t == null) { m.send(s, "player-not-found", "player", Messages.esc(a[1])); return true; }
                Reward r = plugin.rewards().get(a[2]);
                if (r == null) { m.send(s, "reward-not-found", "reward", Messages.esc(a[2])); return true; }
                plugin.give(t, r, t.getLocation());
                m.send(s, "given", "player", Messages.esc(t.getName()), "reward", r.display);
            }
            case "stats" -> stats(s, a);
            case "kisten", "daily", "tageskisten", "crates" -> {
                if (!(s instanceof Player p)) { m.send(s, "player-not-found", "player", "-"); return true; }
                if (!s.hasPermission("goldenesgeschenk.daily")) { m.send(s, "no-permission"); return true; }
                plugin.daily().open(p);
            }
            case "unlock", "lock" -> {
                if (!admin(s)) return true;
                if (a.length < 2) { s.sendMessage(m.p("unknown-command")); return true; }
                OfflinePlayer t = Bukkit.getPlayerExact(a[1]);
                if (t == null) t = Bukkit.getOfflinePlayerIfCached(a[1]);
                if (t == null) { m.send(s, "player-not-found", "player", Messages.esc(a[1])); return true; }
                if (sub.equals("unlock")) { plugin.daily().unlock(t.getUniqueId()); m.send(s, "unlocked", "player", Messages.esc(a[1])); }
                else { plugin.daily().lock(t.getUniqueId()); m.send(s, "locked", "player", Messages.esc(a[1])); }
            }
            default -> m.send(s, "unknown-command");
        }
        return true;
    }

    private void info(CommandSender s) {
        if (!s.hasPermission("goldenesgeschenk.info")) { plugin.messages().send(s, "no-permission"); return; }
        Messages m = plugin.messages();
        var cfg = plugin.getConfig();
        s.sendMessage(m.c("info-header"));
        if (plugin.events().isActive()) s.sendMessage(m.c("info-status-active", "time", Messages.time(plugin.events().remainingSeconds())));
        else s.sendMessage(m.c("info-status-inactive", "required", cfg.getBoolean("event.require-event", true) ? "ja" : "nein"));
        s.sendMessage(m.c("info-chance", "chance", String.format(Locale.GERMANY, "%.2f", cfg.getDouble("drops.base-chance") * 100), "mult", cfg.getDouble("event.chance-multiplier", 1.0)));
        for (Rarity r : Rarity.values()) {
            if (plugin.rewards().count(r) == 0) continue;
            s.sendMessage(m.c("info-rarity", "rarity", plugin.effects().rarityName(r), "percent", String.format(Locale.GERMANY, "%.2f", plugin.rewards().percent(r)), "count", plugin.rewards().count(r)));
        }
        long auto = plugin.events().secondsUntilAuto();
        if (auto >= 0) s.sendMessage(m.c("info-next-auto", "time", Messages.time(auto)));
    }

    private void stats(CommandSender s, String[] a) {
        Messages m = plugin.messages();
        OfflinePlayer target;
        if (a.length > 1) {
            if (!admin(s)) return;
            Player online = Bukkit.getPlayerExact(a[1]);
            target = online != null ? online : Bukkit.getOfflinePlayerIfCached(a[1]);
            if (target == null) { m.send(s, "player-not-found", "player", Messages.esc(a[1])); return; }
        } else {
            if (!(s instanceof Player p)) { m.send(s, "player-not-found", "player", "-"); return; }
            if (!s.hasPermission("goldenesgeschenk.stats")) { m.send(s, "no-permission"); return; }
            target = p;
        }
        final String name = target.getName() == null ? a[1] : target.getName();
        plugin.db().stats(target.getUniqueId(), st -> {
            if (st == null) { m.send(s, "stats-disabled"); return; }
            s.sendMessage(m.c("stats-header", "player", Messages.esc(name)));
            if (st.total() == 0) { s.sendMessage(m.c("stats-none")); return; }
            for (Rarity r : Rarity.values()) {
                int n = st.byRarity().getOrDefault(r, 0);
                if (n > 0) s.sendMessage(m.c("stats-line", "rarity", plugin.effects().rarityName(r), "count", n));
            }
            s.sendMessage(m.c("stats-total", "count", st.total(), "money", Effects.fmtMoney(st.money()), "spawners", st.spawners()));
        });
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            List<String> subs = s.hasPermission("goldenesgeschenk.admin") ? List.of("menu", "top", "funde", "start", "stop", "reload", "info", "give", "stats", "kisten", "unlock", "lock") : List.of("menu", "top", "funde", "info", "stats", "kisten");
            for (String x : subs) if (x.startsWith(a[0].toLowerCase(Locale.ROOT))) out.add(x);
        } else if (a.length == 2 && (a[0].equalsIgnoreCase("give") || a[0].equalsIgnoreCase("stats") || a[0].equalsIgnoreCase("unlock") || a[0].equalsIgnoreCase("lock")) && s.hasPermission("goldenesgeschenk.admin")) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(a[1].toLowerCase(Locale.ROOT))) out.add(p.getName());
        } else if (a.length == 3 && a[0].equalsIgnoreCase("give") && s.hasPermission("goldenesgeschenk.admin")) {
            for (Reward r : plugin.rewards().all()) if (r.id.startsWith(a[2].toLowerCase(Locale.ROOT))) out.add(r.id);
        } else if (a.length == 2 && a[0].equalsIgnoreCase("start")) {
            out.addAll(List.of("60", "1440", "10080", "30240"));
        }
        return out;
    }
}
