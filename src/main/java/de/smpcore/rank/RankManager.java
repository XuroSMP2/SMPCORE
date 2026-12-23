package de.smpcore.rank;

import de.smpcore.SMPCore;
import de.smpcore.data.PlayerData;
import de.smpcore.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;

import java.io.File;
import java.util.*;

/** Eigenes Rang-System: Prefix, Permissions (mit Vererbung), Home-/AH-Limits. */
public final class RankManager {
    public static final class Rank {
        public final String id;
        public String display = "", prefix = "", rawPrefix = "";
        /** Prefix mit bewegtem Regenbogen: {rainbow:TEXT} im Prefix, phase 0..1 verschiebt die Farben. */
        public boolean animated() { return rawPrefix.contains("{rainbow:"); }
        public String prefixAt(double phase) { return animated() ? de.smpcore.util.Rainbow.apply(rawPrefix, phase) : prefix; }
        public int weight, homes, listings, afkBonus, signLimit, ecRows;
        public final List<String> inherits = new ArrayList<>();
        public final List<String> permissions = new ArrayList<>();
        Rank(String id) { this.id = id; }
    }

    /** Alte Rang-IDs (vor den 12 festen Rängen) -> neuer Rang. */
    public static String legacy(String id) {
        if (id == null) return null;
        return switch (id.toLowerCase(Locale.ROOT)) {
            case "elite", "mvp", "ultra" -> "vip";
            case "freund" -> "famous";
            default -> id;
        };
    }

    private final SMPCore plugin;
    private final Map<String, Rank> ranks = new LinkedHashMap<>();
    private final Map<UUID, PermissionAttachment> attachments = new HashMap<>();
    private String defaultRank = "spieler";

    public RankManager(SMPCore plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> { for (Player q : Bukkit.getOnlinePlayers()) rankOf(q.getUniqueId()); }, 1200L, 1200L);
    }

    public void load() {
        ranks.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "ranks.yml"));
        defaultRank = y.getString("default-rank", "spieler").toLowerCase(Locale.ROOT);
        ConfigurationSection s = y.getConfigurationSection("ranks");
        if (s != null) {
            for (String id : s.getKeys(false)) {
                ConfigurationSection c = s.getConfigurationSection(id);
                if (c == null) continue;
                Rank r = new Rank(id.toLowerCase(Locale.ROOT));
                r.display = de.smpcore.util.Rainbow.apply(c.getString("display", id), 0);
                r.rawPrefix = c.getString("prefix", "");
                r.prefix = de.smpcore.util.Rainbow.apply(r.rawPrefix, 0);
                r.weight = c.getInt("weight");
                r.homes = c.getInt("homes");
                r.listings = c.getInt("listings");
                r.afkBonus = c.getInt("afk-bonus");
                r.signLimit = c.getInt("sign-limit");
                r.ecRows = c.getInt("ec-rows");
                r.inherits.addAll(c.getStringList("inherits"));
                r.permissions.addAll(c.getStringList("permissions"));
                ranks.put(r.id, r);
            }
        }
        if (!ranks.containsKey(defaultRank)) {
            Rank r = new Rank(defaultRank);
            r.display = "<gray>Spieler";
            r.prefix = "<gray>";
            ranks.put(defaultRank, r);
        }
        for (Player p : Bukkit.getOnlinePlayers()) apply(p);
    }

    public List<Rank> all() {
        List<Rank> l = new ArrayList<>(ranks.values());
        l.sort(Comparator.comparingInt((Rank r) -> r.weight).reversed());
        return l;
    }

    public Rank get(String id) { return id == null ? null : ranks.get(id.toLowerCase(Locale.ROOT)); }

    public Rank rankOf(UUID id) {
        PlayerData d = plugin.data().get(id);
        if (d != null && d.rankUntil > 0 && System.currentTimeMillis() >= d.rankUntil) expire(d);
        Rank r = d == null || d.rank == null ? null : ranks.get(d.rank.toLowerCase(Locale.ROOT));
        return r != null ? r : ranks.get(defaultRank);
    }

    /** Laufzeit in Tagen für einen Rang laut config.yml (rank-duration-days.<rang>), 0 = dauerhaft. */
    public int defaultDays(String rankId) {
        return plugin.getConfig().getInt("rank-duration-days." + rankId.toLowerCase(Locale.ROOT), 0);
    }

    /** Setzt den Rang; zeitlich begrenzte Ränge (z.B. PREMIUM = 30 Tage) laufen automatisch ab. */
    public void setRank(UUID id, String rankId) { setRank(id, rankId, defaultDays(rankId)); }

    /** days > 0: Rang läuft nach so vielen Tagen ab (verlängert sich, wenn derselbe Rang noch aktiv ist). days <= 0: dauerhaft. */
    public void setRank(UUID id, String rankId, int days) {
        PlayerData d = plugin.data().get(id);
        if (d == null) return;
        String key = rankId.toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        if (days > 0 && key.equals(d.rank) && d.rankUntil > now) d.rankUntil += days * 86_400_000L;
        else d.rankUntil = days > 0 ? now + days * 86_400_000L : 0;
        d.rank = key.equals(defaultRank) ? null : key;
        if (d.rank == null) d.rankUntil = 0;
        Player p = Bukkit.getPlayer(id);
        if (p != null) {
            apply(p);
            String prev = Msg.current();
            Msg.use("rank");
            try { Msg.send(p, "Dein Rang ist jetzt: " + rankOf(id).display); } finally { Msg.use(prev); }
        }
    }

    /** Abgelaufener Rang -> zurück auf den Standardrang. */
    private void expire(PlayerData d) {
        String old = d.rank;
        d.rank = null;
        d.rankUntil = 0;
        Player p = Bukkit.getPlayer(d.uuid);
        if (p != null) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                apply(p);
                Msg.send(p, "<yellow>Dein Rang <white>" + Msg.esc(old == null ? "" : old.toUpperCase(Locale.ROOT)) + "<yellow> ist abgelaufen. Du kannst ihn im Gem-Shop verlängern.");
            });
        }
    }

    /** Verbleibende Tage des zeitlich begrenzten Rangs (0 = dauerhaft/keiner). */
    public long daysLeft(UUID id) {
        PlayerData d = plugin.data().get(id);
        if (d == null || d.rankUntil <= 0) return 0;
        return Math.max(1, (d.rankUntil - System.currentTimeMillis() + 86_399_999L) / 86_400_000L);
    }

    public void apply(Player p) {
        remove(p);
        Rank r = rankOf(p.getUniqueId());
        if (r == null) return;
        PermissionAttachment att = p.addAttachment(plugin);
        for (String node : effective(r, new HashSet<>())) {
            if (node.startsWith("-")) att.setPermission(node.substring(1), false);
            else att.setPermission(node, true);
        }
        attachments.put(p.getUniqueId(), att);
        p.recalculatePermissions();
        p.playerListName(Msg.c(r.prefix + Msg.esc(p.getName())));
    }

    public void remove(Player p) {
        PermissionAttachment a = attachments.remove(p.getUniqueId());
        if (a != null) {
            try { p.removeAttachment(a); } catch (IllegalArgumentException ignored) { }
        }
    }

    private Set<String> effective(Rank r, Set<String> seen) {
        Set<String> out = new LinkedHashSet<>();
        if (!seen.add(r.id)) return out;
        for (String in : r.inherits) {
            Rank x = ranks.get(in.toLowerCase(Locale.ROOT));
            if (x != null) out.addAll(effective(x, seen));
        }
        out.addAll(r.permissions);
        return out;
    }

    private int maxOf(Rank r, java.util.function.ToIntFunction<Rank> f, Set<String> seen) {
        if (r == null || !seen.add(r.id)) return 0;
        int best = f.applyAsInt(r);
        for (String in : r.inherits) best = Math.max(best, maxOf(ranks.get(in.toLowerCase(Locale.ROOT)), f, seen));
        return best;
    }

    private int up(Player p, String effect) { return plugin.upgrades() == null ? 0 : plugin.upgrades().bonus(p.getUniqueId(), effect); }

    public int homes(Player p) {
        int v = maxOf(rankOf(p.getUniqueId()), r -> r.homes, new HashSet<>());
        return (v > 0 ? v : plugin.getConfig().getInt("homes.max", 3)) + up(p, "HOMES");
    }

    public int listings(Player p) {
        int v = maxOf(rankOf(p.getUniqueId()), r -> r.listings, new HashSet<>());
        return (v > 0 ? v : plugin.getConfig().getInt("auction.max-listings", 10)) + up(p, "LISTINGS");
    }

    /** Reihen der erweiterten Endertruhe (3-6). */
    public int ecRows(Player p) {
        int v = maxOf(rankOf(p.getUniqueId()), r -> r.ecRows, new HashSet<>());
        return Math.max(1, Math.min(6, (v > 0 ? v : plugin.getConfig().getInt("enderchest.default-rows", 3)) + up(p, "EC_ROWS")));
    }

    /** Erlaubte /sign-Nutzungen pro Tag. */
    public int signLimit(Player p) {
        int v = maxOf(rankOf(p.getUniqueId()), r -> r.signLimit, new HashSet<>());
        return v > 0 ? v : plugin.getConfig().getInt("sign.daily-limit", 1);
    }

    /** Bonus in Prozent auf AFK-Stars. */
    public int afkBonus(Player p) {
        return maxOf(rankOf(p.getUniqueId()), r -> r.afkBonus, new HashSet<>());
    }
}
