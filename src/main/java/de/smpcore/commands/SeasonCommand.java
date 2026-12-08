package de.smpcore.commands;

import de.smpcore.SMPCore;
import de.smpcore.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;

import java.util.List;
import java.util.Locale;

/** /season (aktuelle Season) und /seasonnew <Zahl> [confirm] (Admin: neue Season starten). */
public final class SeasonCommand implements TabExecutor {
    private final SMPCore plugin;

    public SeasonCommand(SMPCore plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (c.getName().equalsIgnoreCase("season")) {
            Msg.send(s, "<gray>Aktuelle Season: <gold><bold>" + plugin.season().current());
            return true;
        }
        if (!s.hasPermission("smpcore.season")) { Msg.error(s, "Keine Rechte."); return true; }
        if (a.length == 0) { Msg.error(s, "Nutzung: /seasonnew <Zahl>  (aktuell: Season " + plugin.season().current() + ")"); return true; }
        int n;
        try { n = Integer.parseInt(a[0]); }
        catch (NumberFormatException e) { Msg.error(s, "Die Season-Nummer muss eine Zahl sein."); return true; }
        if (n < 1 || n > 9999) { Msg.error(s, "Die Season-Nummer muss zwischen 1 und 9999 liegen."); return true; }
        if (a.length > 1 && (a[1].equalsIgnoreCase("confirm") || a[1].equalsIgnoreCase("bestaetigen") || a[1].equalsIgnoreCase("ja")))
            plugin.season().confirm(s, n);
        else plugin.season().preview(s, n);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        if (!c.getName().equalsIgnoreCase("seasonnew") || !s.hasPermission("smpcore.season")) return List.of();
        if (a.length == 1) return List.of(String.valueOf(plugin.season().current() + 1));
        if (a.length == 2 && "confirm".startsWith(a[1].toLowerCase(Locale.ROOT))) return List.of("confirm");
        return List.of();
    }
}
