package de.smpcore.commands;

import de.smpcore.SMPCore;
import de.smpcore.gui.MetaMenu;
import de.smpcore.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** /meta (GUI) und /changelog (Chat) – Inhalt kommt aus meta.yml / changelog.yml. */
public final class InfoCommands implements TabExecutor {
    private final SMPCore plugin;

    public InfoCommands(SMPCore plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (c.getName().equalsIgnoreCase("meta")) {
            if (!(s instanceof Player p)) { Msg.error(s, "Nur für Spieler."); return true; }
            new MetaMenu(p).open();
            return true;
        }
        changelog(s, a);
        return true;
    }

    private void changelog(CommandSender s, String[] a) {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "changelog.yml"));
        List<Map<?, ?>> list = y.getMapList("entries");
        if (list.isEmpty()) { Msg.error(s, "Es gibt noch keinen Changelog."); return; }
        if (a.length > 0 && a[0].equalsIgnoreCase("list")) {
            Msg.send(s, "<gold><bold>Changelog <gray>– Versionen:");
            for (int i = 0; i < list.size(); i++) {
                Map<?, ?> m = list.get(i);
                s.sendMessage(Msg.c("<gray> " + (i + 1) + ". <white>" + m.get("version") + " <dark_gray>(" + m.get("date") + ") <gray>" + m.get("title")));
            }
            s.sendMessage(Msg.c("<dark_gray>Mit <gray>/changelog <Nr> <dark_gray>öffnest du eine Version."));
            return;
        }
        int idx = 0;
        if (a.length > 0) {
            try { idx = Integer.parseInt(a[0]) - 1; } catch (NumberFormatException e) { Msg.error(s, "Nutzung: /changelog [Nr|list]"); return; }
        }
        if (idx < 0 || idx >= list.size()) { Msg.error(s, "Diese Version gibt es nicht. /changelog list"); return; }
        Map<?, ?> e = list.get(idx);
        s.sendMessage(Msg.c("<gradient:#ffc24d:#ff7a9c><bold>━━ Update " + e.get("version") + " ━━</bold></gradient> <dark_gray>" + e.get("date")));
        s.sendMessage(Msg.c("<white><bold>" + e.get("title")));
        Object secs = e.get("sections");
        if (secs instanceof List<?> sl) {
            for (Object o : sl) {
                if (!(o instanceof Map<?, ?> sec)) continue;
                s.sendMessage(Msg.c(""));
                s.sendMessage(Msg.c("<yellow>" + sec.get("name")));
                if (sec.get("items") instanceof List<?> items) for (Object it : items) s.sendMessage(Msg.c("<dark_gray> • <gray>" + it));
            }
        }
        s.sendMessage(Msg.c(""));
        String web = plugin.getConfig().getString("changelog.website", "");
        s.sendMessage(Msg.c("<dark_gray>/changelog list" + (web.isEmpty() ? "" : " · Alle Updates: <aqua>" + web)));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        if (c.getName().equalsIgnoreCase("changelog") && a.length == 1) {
            List<String> r = new ArrayList<>(List.of("list", "1", "2", "3"));
            r.removeIf(x -> !x.startsWith(a[0].toLowerCase(Locale.ROOT)));
            return r;
        }
        return List.of();
    }
}
