package de.squizyy.guard;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class GuardPlugin extends JavaPlugin implements TabExecutor {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private ViolationManager vm;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        vm = new ViolationManager(this);
        MovementChecks mv = new MovementChecks(this, vm);
        CombatChecks combat = new CombatChecks(vm, mv);
        WorldChecks world = new WorldChecks(vm);
        Bukkit.getPluginManager().registerEvents(new GuardListener(vm, mv, combat, world), this);
        var cmd = getCommand("guard");
        if (cmd != null) { cmd.setExecutor(this); cmd.setTabCompleter(this); }
        long every = Math.max(20, getConfig().getLong("vl-decay-interval-ticks", 100));
        Bukkit.getScheduler().runTaskTimer(this, vm::decay, every, every);
        for (Player p : Bukkit.getOnlinePlayers()) vm.data(p).lastSafe = p.getLocation().clone();
        getLogger().info("SquizyyGuard aktiv - " + CheckType.values().length + " Pruefungen.");
    }

    private void msg(CommandSender s, String mm) { s.sendMessage(MM.deserialize("<gradient:#B14BFF:#FFC83D>Guard</gradient> <dark_gray>» <gray>" + mm)); }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!s.hasPermission("squizyyguard.admin")) { msg(s, "<red>Keine Berechtigung."); return true; }
        String sub = a.length == 0 ? "help" : a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "alerts" -> {
                if (!(s instanceof Player p)) { msg(s, "Nur im Spiel."); return true; }
                msg(s, vm.toggleAlerts(p) ? "Warnungen <green>an" : "Warnungen <red>aus");
            }
            case "info" -> {
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
                if (t == null) { msg(s, "<red>/guard info <Spieler> (online)"); return true; }
                PlayerData d = vm.data(t);
                StringBuilder sb = new StringBuilder("<white>" + t.getName() + "<gray> | Ping " + t.getPing() + "ms | Strafen " + d.punishments);
                boolean any = false;
                for (CheckType ct : CheckType.values()) if (d.vl(ct) > 0.05) { sb.append("\n <gold>").append(ct.display).append("<gray>: <red>").append(String.format("%.1f", d.vl(ct))); any = true; }
                if (!any) sb.append("\n <green>Keine Verstoesse.");
                msg(s, sb.toString());
            }
            case "history" -> {
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
                if (t == null) { msg(s, "<red>/guard history <Spieler> [Anzahl]"); return true; }
                int n = 10;
                try { if (a.length > 2) n = Math.max(1, Math.min(40, Integer.parseInt(a[2]))); } catch (NumberFormatException ignored) { }
                PlayerData d = vm.data(t);
                if (d.history.isEmpty()) { msg(s, "Keine Eintraege."); return true; }
                msg(s, "Letzte Eintraege von <white>" + t.getName());
                int i = 0;
                for (String h : d.history) { if (i++ >= n) break; s.sendMessage(Component.text(" " + h)); }
            }
            case "reset" -> {
                if (a.length > 1 && a[1].equalsIgnoreCase("all")) { vm.resetAll(); msg(s, "Alle Violation Levels zurueckgesetzt."); return true; }
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
                if (t == null) { msg(s, "<red>/guard reset <Spieler|all>"); return true; }
                vm.reset(t.getUniqueId());
                msg(s, "Zurueckgesetzt: <white>" + t.getName());
            }
            case "exempt" -> {
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
                if (t == null) { msg(s, "<red>/guard exempt <Spieler> [Minuten]"); return true; }
                int min = 5;
                try { if (a.length > 2) min = Math.max(1, Math.min(240, Integer.parseInt(a[2]))); } catch (NumberFormatException ignored) { }
                vm.data(t).exemptUntil = System.currentTimeMillis() + min * 60_000L;
                msg(s, "<white>" + t.getName() + "<gray> wird " + min + " Min. nicht geprueft.");
            }
            case "stats" -> {
                StringBuilder sb = new StringBuilder("Verstoesse seit Start (TPS " + String.format("%.1f", Env.tps()) + "):");
                for (CheckType ct : CheckType.values()) { int n = vm.stats.getOrDefault(ct, 0); if (n > 0) sb.append("\n <gold>").append(ct.display).append("<gray>: ").append(n); }
                if (vm.stats.isEmpty()) sb.append("\n <green>Keine.");
                msg(s, sb.toString());
            }
            case "reload" -> { reloadConfig(); msg(s, "Config neu geladen."); }
            default -> msg(s, "<white>/guard <gold>alerts<gray> | <gold>info <p><gray> | <gold>history <p> [n]<gray> | <gold>reset <p|all><gray> | <gold>exempt <p> [min]<gray> | <gold>stats<gray> | <gold>reload");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> out = new ArrayList<>();
        if (!s.hasPermission("squizyyguard.admin")) return out;
        if (a.length == 1) {
            for (String x : List.of("alerts", "info", "history", "reset", "exempt", "stats", "reload")) if (x.startsWith(a[0].toLowerCase(Locale.ROOT))) out.add(x);
        } else if (a.length == 2 && List.of("info", "history", "reset", "exempt").contains(a[0].toLowerCase(Locale.ROOT))) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(a[1].toLowerCase(Locale.ROOT))) out.add(p.getName());
            if (a[0].equalsIgnoreCase("reset")) out.add("all");
        }
        return out;
    }
}
