package de.smpcore.commands;

import de.smpcore.SMPCore;
import de.smpcore.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;

/** /autosell give <Spieler> [Anzahl] (Admin / Stars-Shop). */
public final class AutosellCommand implements TabExecutor {
    private final SMPCore plugin;

    public AutosellCommand(SMPCore plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!s.hasPermission("smpcore.admin")) { Msg.error(s, "Keine Rechte."); return true; }
        if (a.length < 2 || !a[0].equalsIgnoreCase("give")) { Msg.error(s, "/autosell give <Spieler> [Anzahl]"); return true; }
        Player t = Bukkit.getPlayerExact(a[1]);
        if (t == null) { Msg.error(s, "Spieler nicht online."); return true; }
        int amount = 1;
        if (a.length > 2) {
            try { amount = Math.max(1, Math.min(64, Integer.parseInt(a[2]))); }
            catch (NumberFormatException e) { Msg.error(s, "Ungültige Anzahl."); return true; }
        }
        t.getInventory().addItem(plugin.autosell().create(amount)).values()
                .forEach(it -> t.getWorld().dropItemNaturally(t.getLocation(), it));
        Msg.ok(s, amount + "x Autosell-Kiste an " + Msg.esc(t.getName()) + " gegeben.");
        if (s != t) Msg.ok(t, "Du hast " + amount + "x <white>Autosell-Kiste <green>erhalten.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        if (!s.hasPermission("smpcore.admin")) return List.of();
        if (a.length == 1) return List.of("give");
        if (a.length == 2) return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        return List.of();
    }
}
