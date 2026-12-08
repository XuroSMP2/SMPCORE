package de.smpcore.guard;

import de.smpcore.SMPCore;
import de.smpcore.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Regionen-Schutz (WorldGuard-Ersatz): Regionen, Flags, Besitzer/Mitglieder, Abfragen. */
public final class GuardManager {
    private static final int CELL = 6;   // Index-Zellen: 64x64 Bloecke

    private final SMPCore plugin;
    private final File file;
    private final Map<String, Region> regions = new LinkedHashMap<>();
    private final Map<String, Region> zones = new LinkedHashMap<>();   // automatische Zonen (Spawn/AFK), nicht gespeichert
    private final Map<String, Map<Long, List<Region>>> index = new HashMap<>();
    private final Map<String, List<Region>> globals = new HashMap<>();
    private final Set<UUID> bypassOff = new HashSet<>();
    private final Map<UUID, Long> msgCooldown = new HashMap<>();

    public GuardManager(SMPCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "guard.yml");
    }

    // ------------------------------------------------------------------ Laden / Speichern

    public boolean enabled() { return plugin.getConfig().getBoolean("guard.enabled", true); }

    public void load() {
        regions.clear();
        if (file.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
            ConfigurationSection sec = y.getConfigurationSection("regions");
            if (sec != null) for (String key : sec.getKeys(false)) {
                ConfigurationSection c = sec.getConfigurationSection(key);
                if (c == null) continue;
                Region r = new Region(key, c.getString("world", "world"));
                r.minX = c.getInt("min.x"); r.minY = c.getInt("min.y"); r.minZ = c.getInt("min.z");
                r.maxX = c.getInt("max.x"); r.maxY = c.getInt("max.y"); r.maxZ = c.getInt("max.z");
                r.priority = c.getInt("priority", 0);
                for (String s : c.getStringList("owners")) uuid(s, r.owners);
                for (String s : c.getStringList("members")) uuid(s, r.members);
                ConfigurationSection f = c.getConfigurationSection("flags");
                if (f != null) for (String fk : f.getKeys(false)) r.flags.put(fk, f.getString(fk, ""));
                regions.put(key.toLowerCase(Locale.ROOT), r);
            }
        }
        rebuild();
        plugin.getLogger().info("[Guard] " + regions.size() + " Regionen geladen.");
    }

    private static void uuid(String s, Set<UUID> into) {
        try { into.add(UUID.fromString(s)); } catch (IllegalArgumentException ignored) { }
    }

    public void save(boolean async) {
        YamlConfiguration y = new YamlConfiguration();
        for (Region r : regions.values()) {
            String p = "regions." + r.name + ".";
            y.set(p + "world", r.world);
            y.set(p + "min.x", r.minX); y.set(p + "min.y", r.minY); y.set(p + "min.z", r.minZ);
            y.set(p + "max.x", r.maxX); y.set(p + "max.y", r.maxY); y.set(p + "max.z", r.maxZ);
            y.set(p + "priority", r.priority);
            y.set(p + "owners", r.owners.stream().map(UUID::toString).toList());
            y.set(p + "members", r.members.stream().map(UUID::toString).toList());
            for (Map.Entry<String, String> f : r.flags.entrySet()) y.set(p + "flags." + f.getKey(), f.getValue());
        }
        String data = y.saveToString();
        Runnable w = () -> {
            try {
                plugin.getDataFolder().mkdirs();
                Files.writeString(file.toPath(), data, StandardCharsets.UTF_8);
            } catch (IOException e) { plugin.getLogger().warning("[Guard] Speichern fehlgeschlagen: " + e.getMessage()); }
        };
        if (async && plugin.isEnabled()) Bukkit.getScheduler().runTaskAsynchronously(plugin, w); else w.run();
    }

    // ------------------------------------------------------------------ Regionen verwalten

    public Region get(String name) {
        if (name == null) return null;
        String k = name.toLowerCase(Locale.ROOT);
        Region r = regions.get(k);
        return r != null ? r : zones.get(k);
    }

    /** Spawn-/AFK-Zonen neu berechnen (nach /setspawn, /afk setspawn, Reload). */
    public void refreshZones() { rebuild(); }

    private static final Map<String, String> ZONE_FLAGS = new LinkedHashMap<>();
    static {
        for (String f : new String[]{"pvp", "mob-damage", "mob-spawning", "mob-grief", "creeper-explosion", "tnt",
                "explosions", "fire-spread", "fall-damage", "hunger"}) ZONE_FLAGS.put(f, "deny");
    }

    private void buildZone(String id, org.bukkit.Location center, int defRadius) {
        String base = "guard.zones." + id + ".";
        org.bukkit.configuration.file.FileConfiguration c = plugin.getConfig();
        if (center == null || center.getWorld() == null || !c.getBoolean(base + "enabled", true)) return;
        Region r = new Region("zone-" + id, center.getWorld().getName());
        r.radius = Math.max(1, c.getInt(base + "radius", defRadius));
        r.cx = center.getBlockX(); r.cz = center.getBlockZ();
        r.minX = r.cx - r.radius; r.maxX = r.cx + r.radius; r.minZ = r.cz - r.radius; r.maxZ = r.cz + r.radius;
        r.minY = center.getWorld().getMinHeight(); r.maxY = center.getWorld().getMaxHeight();
        r.priority = c.getInt(base + "priority", -10);
        r.passive = !c.getBoolean(base + "build-protection", false);
        ConfigurationSection f = c.getConfigurationSection(base + "flags");
        if (f != null) for (String k : f.getKeys(false)) {
            if (Flags.ALL.containsKey(k)) r.flags.put(k, f.getString(k, "deny"));
        } else r.flags.putAll(ZONE_FLAGS);
        zones.put(r.name, r);
    }

    public java.util.Collection<Region> all() { return regions.values(); }

    public Region create(String name, String world) {
        Region r = new Region(name.equals(Region.GLOBAL) ? name : name.toLowerCase(Locale.ROOT), world);
        regions.put(r.name.toLowerCase(Locale.ROOT), r);
        changed();
        return r;
    }

    public boolean remove(String name) {
        boolean ok = regions.remove(name.toLowerCase(Locale.ROOT)) != null;
        if (ok) changed();
        return ok;
    }

    /** Nach jeder Aenderung: Index neu bauen und speichern. */
    public void changed() { rebuild(); save(true); }

    private void rebuild() {
        index.clear();
        globals.clear();
        zones.clear();
        if (plugin.data() != null) {
            buildZone("spawn", plugin.data().spawn(), 1000);
            org.bukkit.Location afk = plugin.data().afk(3);
            if (afk == null) {
                org.bukkit.Location a1 = plugin.data().afk(1), a2 = plugin.data().afk(2);
                if (a1 != null && a2 != null && a1.getWorld() != null && a1.getWorld().equals(a2.getWorld()))
                    afk = new org.bukkit.Location(a1.getWorld(), (a1.getX() + a2.getX()) / 2, a1.getY(), (a1.getZ() + a2.getZ()) / 2);
            }
            buildZone("afk", afk, 2500);
        }
        java.util.List<Region> all = new ArrayList<>(regions.values());
        all.addAll(zones.values());
        for (Region r : all) {
            if (r.global()) { globals.computeIfAbsent(r.world, k -> new ArrayList<>()).add(r); continue; }
            Map<Long, List<Region>> m = index.computeIfAbsent(r.world, k -> new HashMap<>());
            for (int cx = r.minX >> CELL; cx <= r.maxX >> CELL; cx++)
                for (int cz = r.minZ >> CELL; cz <= r.maxZ >> CELL; cz++)
                    m.computeIfAbsent(key(cx, cz), k -> new ArrayList<>()).add(r);
        }
    }

    private static long key(int cx, int cz) { return ((long) cx << 32) ^ (cz & 0xffffffffL); }

    public boolean hasRegions(String world) { return index.containsKey(world) || globals.containsKey(world); }

    /** Alle Regionen an dieser Stelle, hoechste Prioritaet zuerst. */
    public List<Region> at(String world, int x, int y, int z) {
        List<Region> out = new ArrayList<>(2);
        Map<Long, List<Region>> m = index.get(world);
        if (m != null) {
            List<Region> cell = m.get(key(x >> CELL, z >> CELL));
            if (cell != null) for (Region r : cell) if (r.contains(x, y, z)) out.add(r);
        }
        List<Region> g = globals.get(world);
        if (g != null) out.addAll(g);
        if (out.size() > 1) out.sort(Comparator.comparingInt((Region r) -> r.priority).reversed());
        return out;
    }

    public List<Region> at(org.bukkit.Location l) {
        return at(l.getWorld().getName(), l.getBlockX(), l.getBlockY(), l.getBlockZ());
    }

    // ------------------------------------------------------------------ Abfragen

    public boolean bypass(Player p) {
        return p != null && p.hasPermission("smpcore.guard.bypass") && !bypassOff.contains(p.getUniqueId());
    }

    public boolean toggleBypass(Player p) {
        if (!bypassOff.remove(p.getUniqueId())) { bypassOff.add(p.getUniqueId()); return false; }
        return true;
    }

    /** TRUE/FALSE aus der hoechsten Prioritaet, die das Flag setzt; null = nirgends gesetzt. deny gewinnt bei Gleichstand. */
    public Boolean explicit(List<Region> rs, String flag) {
        Boolean res = null;
        int prio = Integer.MIN_VALUE;
        for (Region r : rs) {
            String v = r.flags.get(flag);
            if (v == null) continue;
            if (res != null && r.priority < prio) break;
            boolean allow = !v.equalsIgnoreCase("deny");
            if (res == null) { res = allow; prio = r.priority; }
            else if (!allow) res = false;
        }
        return res;
    }

    public String text(List<Region> rs, String flag) {
        for (Region r : rs) { String v = r.flags.get(flag); if (v != null && !v.isBlank()) return v; }
        return null;
    }

    /** Schutz-Check (Bauen, Benutzen ...). chain = Flags in Reihenfolge, das erste gesetzte entscheidet. */
    public boolean can(Player p, String world, int x, int y, int z, String... chain) {
        if (!enabled() || bypass(p) || !hasRegions(world)) return true;
        List<Region> rs = at(world, x, y, z);
        if (rs.isEmpty()) return true;
        for (String f : chain) { Boolean e = explicit(rs, f); if (e != null) return e; }
        boolean any = false;
        for (Region r : rs) {
            if (r.global() || r.passive) continue;
            any = true;
            if (p == null || !r.isMember(p.getUniqueId())) return false;
        }
        return true;
    }

    public boolean can(Player p, org.bukkit.Location l, String... chain) {
        return can(p, l.getWorld().getName(), l.getBlockX(), l.getBlockY(), l.getBlockZ(), chain);
    }

    /** Normale Flags (ohne Mitglieder-Regel), Standardwert siehe Flags. */
    public boolean allowed(String world, int x, int y, int z, String flag) {
        if (!enabled() || !hasRegions(world)) return Flags.ALL.get(flag).defaultAllow();
        Boolean e = explicit(at(world, x, y, z), flag);
        return e != null ? e : Flags.ALL.get(flag).defaultAllow();
    }

    public boolean allowed(org.bukkit.Location l, String flag) {
        return allowed(l.getWorld().getName(), l.getBlockX(), l.getBlockY(), l.getBlockZ(), flag);
    }

    /** Fuer das Edit-System: darf der Spieler (kann null sein) hier Bloecke aendern? */
    public boolean canEdit(Player p, World w, int x, int y, int z) {
        return can(p, w.getName(), x, y, z, "build");
    }

    public void deny(Player p, List<Region> rs, String fallback) {
        long now = System.currentTimeMillis();
        Long last = msgCooldown.get(p.getUniqueId());
        if (last != null && now - last < 1500) return;
        msgCooldown.put(p.getUniqueId(), now);
        String custom = rs == null ? null : text(rs, "deny-message");
        p.sendActionBar(Msg.c("<red>" + (custom != null ? custom : fallback)));
    }

    public void forget(Player p) { msgCooldown.remove(p.getUniqueId()); }
}
