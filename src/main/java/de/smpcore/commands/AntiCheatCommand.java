package de.smpcore.commands;

import de.smpcore.SMPCore;
import de.smpcore.data.PlayerData;
import de.smpcore.util.Msg;
import de.smpcore.util.Players;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;

/** /ac alerts | /ac info <Spieler> | /ac reset <Spieler> */
public final class AntiCheatCommand implements TabExecutor {
    private final SMPCore plugin;

    public AntiCheatCommand(SMPCore plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!s.hasPermission("smpcore.anticheat")) { Msg.error(s, "Keine Rechte."); return true; }
        String sub = a.length == 0 ? "help" : a[0].toLowerCase();
        switch (sub) {
            case "alerts" -> {
                if (!(s instanceof Player p)) { Msg.error(s, "Nur für Spieler."); return true; }
                boolean on = plugin.antiCheat().toggleAlerts(p);
                Msg.ok(s, "Anticheat-Warnungen " + (on ? "an" : "aus") + ".");
            }
            case "info", "reset" -> {
                PlayerData d = a.length > 1 ? plugin.data().find(a[1]) : null;
                if (d == null) { Msg.error(s, "Nutzung: /ac " + sub + " <Spieler>"); return true; }
                if (sub.equals("reset")) { plugin.antiCheat().reset(d.uuid); Msg.ok(s, "VL von " + Msg.esc(d.name) + " zurückgesetzt."); }
                else Msg.send(s, "<gray>" + Msg.esc(d.name) + ": <white>" + plugin.antiCheat().info(d.uuid));
            }
            default -> {
                Msg.send(s, "<gold>Anticheat <gray>(Fly, Speed, Reach, KillAura, AutoClicker, X-Ray)");
                s.sendMessage(Msg.c("<gray> /ac alerts <dark_gray>- Warnungen an/aus"));
                s.sendMessage(Msg.c("<gray> /ac info <Spieler> <dark_gray>- Violation Level ansehen"));
                s.sendMessage(Msg.c("<gray> /ac reset <Spieler> <dark_gray>- VL zurücksetzen"));
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        if (a.length == 1) return Players.complete(a[0], List.of("alerts", "info", "reset"));
        if (a.length == 2 && !a[0].equalsIgnoreCase("alerts")) return Players.names(a[1]);
        return List.of();
    }
}
