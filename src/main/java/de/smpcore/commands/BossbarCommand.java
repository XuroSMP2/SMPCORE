package de.smpcore.commands;

import de.smpcore.SMPCore;
import de.smpcore.bossbar.BossbarManager;
import de.smpcore.bossbar.BossbarManager.Entry;
import de.smpcore.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.*;

/** /bossbar toggle (alle) | list|add|remove|set|color|style|interval|progress|on|off|reload (Admin) */
public final class BossbarCommand implements TabExecutor {
    private final SMPCore plugin;

    public BossbarCommand(SMPCore plugin) { this.plugin = plugin; }

    private BossbarManager bb() { return plugin.bossbar(); }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        String sub = a.length == 0 ? "" : a[0].toLowerCase(Locale.ROOT);
        if (sub.equals("toggle")) {
            if (!(s instanceof Player p)) { Msg.error(s, "Nur für Spieler."); return true; }
            Msg.send(p, "Bossbar: " + (bb().toggle(p) ? "<green>sichtbar" : "<red>ausgeblendet"));
            return true;
        }
        if (!s.hasPermission("smpcore.admin")) { Msg.send(s, "Mit <white>/bossbar toggle <gray>blendest du die Bossbar für dich ein oder aus."); return true; }
        switch (sub) {
            case "list" -> list(s);
            case "on", "off" -> { bb().setEnabled(sub.equals("on")); Msg.ok(s, "Bossbar " + (sub.equals("on") ? "eingeschaltet." : "ausgeschaltet.")); }
            case "reload" -> { bb().reload(); Msg.ok(s, "bossbar.yml neu geladen."); }
            case "interval" -> {
                if (a.length < 2) { Msg.error(s, "/bossbar interval <Sekunden>"); return true; }
                try { bb().setInterval(Integer.parseInt(a[1])); Msg.ok(s, "Wechsel alle " + bb().interval() + " Sekunden."); } catch (NumberFormatException e) { Msg.error(s, "Keine Zahl."); }
            }
            case "progress" -> {
                if (a.length < 2) { Msg.error(s, "/bossbar progress <timer|voll>"); return true; }
                bb().setTimerProgress(!a[1].equalsIgnoreCase("voll")); Msg.ok(s, "Balken: " + (bb().timerProgress() ? "läuft runter (Timer)" : "immer voll"));
            }
            case "add" -> {
                if (a.length < 4) { Msg.error(s, "/bossbar add <farbe> <stil> <Text>"); return true; }
                if (!BossbarManager.COLORS.containsKey(a[1].toLowerCase(Locale.ROOT))) { Msg.error(s, "Farbe: " + String.join(", ", colors())); return true; }
                if (!BossbarManager.STYLES.contains(a[2].toLowerCase(Locale.ROOT))) { Msg.error(s, "Stil: " + String.join(", ", BossbarManager.STYLES)); return true; }
                bb().add(new Entry(String.join(" ", Arrays.copyOfRange(a, 3, a.length)), BossbarManager.color(a[1]), BossbarManager.style(a[2]), 0));
                Msg.ok(s, "Nachricht #" + bb().entries().size() + " hinzugefügt.");
            }
            case "remove" -> {
                int i = idx(a, 1, s); if (i < 0) return true;
                Msg.send(s, bb().remove(i) ? "<green>Nachricht entfernt." : "<red>Mindestens eine Nachricht muss bleiben.");
            }
            case "set" -> {
                int i = idx(a, 1, s); if (i < 0) return true;
                if (a.length < 3) { Msg.error(s, "/bossbar set <Nr> <Text>"); return true; }
                Entry e = bb().entries().get(i); bb().replace(i, new Entry(String.join(" ", Arrays.copyOfRange(a, 2, a.length)), e.color(), e.style(), e.seconds()));
                Msg.ok(s, "Text geändert.");
            }
            case "color" -> {
                int i = idx(a, 1, s); if (i < 0) return true;
                if (a.length < 3 || !BossbarManager.COLORS.containsKey(a[2].toLowerCase(Locale.ROOT))) { Msg.error(s, "Farbe: " + String.join(", ", colors())); return true; }
                Entry e = bb().entries().get(i); bb().replace(i, new Entry(e.text(), BossbarManager.color(a[2]), e.style(), e.seconds())); Msg.ok(s, "Farbe geändert.");
            }
            case "style" -> {
                int i = idx(a, 1, s); if (i < 0) return true;
                if (a.length < 3 || !BossbarManager.STYLES.contains(a[2].toLowerCase(Locale.ROOT))) { Msg.error(s, "Stil: " + String.join(", ", BossbarManager.STYLES)); return true; }
                Entry e = bb().entries().get(i); bb().replace(i, new Entry(e.text(), e.color(), BossbarManager.style(a[2]), e.seconds())); Msg.ok(s, "Stil geändert.");
            }
            case "time" -> {
                int i = idx(a, 1, s); if (i < 0) return true;
                try { int sec = Integer.parseInt(a[2]); Entry e = bb().entries().get(i); bb().replace(i, new Entry(e.text(), e.color(), e.style(), Math.max(0, sec))); Msg.ok(s, "Anzeigedauer: " + (sec <= 0 ? "Standard" : sec + " s")); }
                catch (Exception e) { Msg.error(s, "/bossbar time <Nr> <Sekunden> (0 = Standard)"); }
            }
            default -> help(s);
        }
        return true;
    }

    private int idx(String[] a, int pos, CommandSender s) {
        try { int i = Integer.parseInt(a[pos]) - 1; if (i >= 0 && i < bb().entries().size()) return i; } catch (Exception ignored) { }
        Msg.error(s, "Nummer zwischen 1 und " + bb().entries().size() + " angeben (siehe /bossbar list)."); return -1;
    }

    private List<String> colors() { return List.of("pink", "blau", "rot", "gruen", "gelb", "lila", "weiss"); }

    private void list(CommandSender s) {
        Msg.send(s, "<gold><bold>Bossbar <gray>(" + (bb().enabled() ? "<green>an" : "<red>aus") + "<gray>, Wechsel alle <white>" + bb().interval() + " s<gray>)");
        int i = 1;
        for (Entry e : bb().entries()) {
            s.sendMessage(Msg.c("<gray>" + i++ + ". <dark_gray>[" + BossbarManager.colorName(e.color()) + "/" + BossbarManager.styleName(e.style()) + (e.seconds() > 0 ? "/" + e.seconds() + "s" : "") + "] <white>")
                    .append(Msg.c(e.text())));
        }
    }

    private void help(CommandSender s) {
        Msg.send(s, "<gold><bold>/bossbar");
        for (String l : new String[]{"list", "add <farbe> <stil> <Text>", "set <Nr> <Text>", "color <Nr> <farbe>", "style <Nr> <voll|6|10|12|20>", "time <Nr> <Sekunden>",
                "remove <Nr>", "interval <Sekunden>", "progress <timer|voll>", "on | off | reload", "toggle <gray>(für dich ein/aus)"})
            s.sendMessage(Msg.c("<gray> • <white>/bossbar " + l));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) { out.add("toggle"); if (s.hasPermission("smpcore.admin")) out.addAll(List.of("list", "add", "set", "color", "style", "time", "remove", "interval", "progress", "on", "off", "reload")); }
        else if (s.hasPermission("smpcore.admin")) {
            String sub = a[0].toLowerCase(Locale.ROOT);
            if (a.length == 2 && sub.equals("add")) out.addAll(colors());
            if (a.length == 3 && sub.equals("add")) out.addAll(BossbarManager.STYLES);
            if (a.length == 3 && sub.equals("color")) out.addAll(colors());
            if (a.length == 3 && sub.equals("style")) out.addAll(BossbarManager.STYLES);
            if (a.length == 2 && sub.equals("progress")) out.addAll(List.of("timer", "voll"));
        }
        String last = a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
