package de.smpcore.commands;

import de.smpcore.SMPCore;
import de.smpcore.data.PlayerData;
import de.smpcore.util.Msg;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /chatcolor <Farbe|#hex|reset>: Standardfarbe der eigenen Chat-Nachrichten. */
public final class ChatColorCommand implements org.bukkit.command.TabExecutor {
    private static final String[][] DE = {
            {"schwarz", "black"}, {"dunkelblau", "dark_blue"}, {"dunkelgruen", "dark_green"}, {"dunkelaqua", "dark_aqua"},
            {"dunkelrot", "dark_red"}, {"lila", "dark_purple"}, {"gold", "gold"}, {"grau", "gray"}, {"dunkelgrau", "dark_gray"},
            {"blau", "blue"}, {"gruen", "green"}, {"aqua", "aqua"}, {"rot", "red"}, {"pink", "light_purple"}, {"gelb", "yellow"}, {"weiss", "white"}};
    private final SMPCore plugin;

    public ChatColorCommand(SMPCore plugin) { this.plugin = plugin; }

    /** Gespeicherte Farbe des Spielers oder null. */
    public static TextColor of(SMPCore plugin, Player p) {
        PlayerData d = plugin.data().get(p.getUniqueId());
        if (d == null) return null;
        String v = d.prefs.get("chatcolor");
        return v == null ? null : TextColor.fromHexString(v);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player p)) { Msg.error(s, "Nur für Spieler."); return true; }
        PlayerData d = plugin.data().get(p.getUniqueId());
        if (d == null) return true;
        if (a.length == 0) {
            Msg.send(p, "Nutzung: <white>/chatcolor <Farbe|#rrggbb|reset><gray>. Farben: " + String.join(", ", names()));
            return true;
        }
        String in = a[0].toLowerCase(Locale.ROOT);
        if (in.equals("reset") || in.equals("aus")) {
            d.prefs.remove("chatcolor");
            Msg.ok(p, "Chat-Farbe zurückgesetzt.");
            return true;
        }
        TextColor col = null;
        if (in.startsWith("#")) {
            if (!p.hasPermission("smpcore.color.hex") && !p.hasPermission("smpcore.admin")) { Msg.error(p, "Hex-Farben gibt es ab dem Rang MEDIA."); return true; }
            col = TextColor.fromHexString(in);
        } else {
            for (String[] x : DE) if (x[0].equals(in) || x[1].equals(in)) col = NamedTextColor.NAMES.value(x[1]);
        }
        if (col == null) { Msg.error(p, "Unbekannte Farbe. Möglich: " + String.join(", ", names()) + " oder #rrggbb"); return true; }
        d.prefs.put("chatcolor", col.asHexString());
        Msg.ok(p, "Deine Chat-Farbe ist jetzt <" + col.asHexString() + ">diese Farbe<green>.");
        return true;
    }

    private static List<String> names() {
        List<String> l = new ArrayList<>();
        for (String[] x : DE) l.add(x[0]);
        return l;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (a.length != 1) return List.of();
        List<String> o = names();
        o.add("reset");
        o.removeIf(x -> !x.startsWith(a[0].toLowerCase(Locale.ROOT)));
        return o;
    }
}
