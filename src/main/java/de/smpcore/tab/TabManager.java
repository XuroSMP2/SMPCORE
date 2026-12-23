package de.smpcore.tab;

import de.smpcore.SMPCore;
import de.smpcore.clan.ClanManager;
import de.smpcore.rank.RankManager;
import de.smpcore.util.Msg;
import de.smpcore.util.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Eigene TAB-Liste: Header/Footer (config.yml -> tab), Name mit [CLAN] + Rang-Prefix,
 * Sortierung nach Rang (über Teams "xr###_rang"), optional Rang-Prefix über dem Kopf.
 */
public final class TabManager {
    private final SMPCore plugin;

    public TabManager(SMPCore plugin) { this.plugin = plugin; }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(), 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> animTick(), 4L, 4L);   // bewegter Regenbogen-Prefix
    }

    /** Aktuelle Farbverschiebung (0..1), ein voller Durchlauf dauert ca. 3 Sekunden. */
    private static double phase() { return (System.currentTimeMillis() % 3000L) / 3000.0; }

    private void animTick() {
        if (!plugin.getConfig().getBoolean("tab.enabled", true)) return;
        boolean any = false;
        for (Player p : Bukkit.getOnlinePlayers()) {
            RankManager.Rank r = plugin.ranks().rankOf(p.getUniqueId());
            if (r != null && r.animated()) { any = true; p.playerListName(listName(p)); }
        }
        if (any) syncTeams();
    }

    private void tick() {
        if (!plugin.getConfig().getBoolean("tab.enabled", true)) return;
        String header = String.join("\n", plugin.getConfig().getStringList("tab.header"));
        String footer = String.join("\n", plugin.getConfig().getStringList("tab.footer"));
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendPlayerListHeaderAndFooter(Msg.c(Placeholders.apply(header, p)), Msg.c(Placeholders.apply(footer, p)));
            p.playerListName(listName(p));
        }
        syncTeams();
    }

    private Component listName(Player p) {
        ClanManager.Clan clan = plugin.clans().of(p.getUniqueId());
        RankManager.Rank r = plugin.ranks().rankOf(p.getUniqueId());
        String clanTag = clan == null ? "" : plugin.clans().tagPrefix(clan);
        String nc = plugin.getConfig().getString("tab.name-color", "<white>");
        return Msg.c(clanTag + (r == null ? "" : r.prefixAt(phase())) + nc + Msg.esc(p.getName()) + plugin.live().suffix(p));
    }

    /** Ein Team pro Spieler (damit jeder seinen eigenen Clan-Tag über dem Kopf haben kann), sortiert nach Rang, dann nach Name. */
    private static String teamName(RankManager.Rank r, Player q) {
        String nm = q.getName().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        if (nm.length() > 9) nm = nm.substring(0, 9);
        char h = Character.forDigit(Math.floorMod(q.getName().hashCode(), 36), 36);
        return String.format("xr%03d_", Math.max(0, Math.min(999, 999 - r.weight))) + nm + h;
    }

    /** Sortiert die TAB-Liste nach Rang und setzt das Namensschild: [CLAN] Rang-Prefix Name. */
    private void syncTeams() {
        List<Scoreboard> all = new ArrayList<>(plugin.scoreboards().boards());
        all.add(Bukkit.getScoreboardManager().getMainScoreboard());
        boolean nametag = plugin.getConfig().getBoolean("tab.nametag-prefix", true);
        boolean clanTag = plugin.getConfig().getBoolean("tab.nametag-clan", true);
        String nc = plugin.getConfig().getString("tab.name-color", "<white>");
        for (Scoreboard sb : all) {
            for (Player q : Bukkit.getOnlinePlayers()) {
                RankManager.Rank r = plugin.ranks().rankOf(q.getUniqueId());
                if (r == null) continue;
                String tn = teamName(r, q);
                Team t = sb.getTeam(tn);
                if (t == null) t = sb.registerNewTeam(tn);
                ClanManager.Clan clan = clanTag ? plugin.clans().of(q.getUniqueId()) : null;
                Component prefix = nametag ? Msg.c((clan == null ? "" : plugin.clans().tagPrefix(clan)) + r.prefixAt(phase()) + nc) : Component.empty();
                if (!prefix.equals(t.prefix())) t.prefix(prefix);
                Team cur = sb.getEntryTeam(q.getName());
                if (cur != t) {
                    if (cur != null && cur.getName().startsWith("xr")) cur.removeEntry(q.getName());
                    t.addEntry(q.getName());
                }
            }
            for (Team t : new ArrayList<>(sb.getTeams())) {
                if (!t.getName().startsWith("xr")) continue;
                for (String entry : new HashSet<>(t.getEntries())) {
                    if (Bukkit.getPlayerExact(entry) == null) t.removeEntry(entry);
                }
                if (t.getEntries().isEmpty()) t.unregister();
            }
        }
    }
}
