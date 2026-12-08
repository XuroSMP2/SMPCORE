package de.smpcore.npc;

import de.smpcore.SMPCore;
import de.smpcore.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntitiesLoadEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Eigenes NPC-System: Mobs ohne KI mit Namen, Blickrichtung zum Spieler und Klick-Aktionen
 * (Befehl als Spieler/Konsole, Nachricht, Sound). Gespeichert in npcs.yml.
 */
public final class NpcManager implements Listener {
    public static final class Npc {
        public final String id;
        public String world = "world";
        public double x, y, z;
        public float yaw, pitch;
        public EntityType type = EntityType.VILLAGER;
        public String name;
        public boolean lookat = true, glow, baby;
        public double scale = 1.0;
        public String hand;
        public long cooldown = 1000;
        public final List<String> actions = new ArrayList<>();   // "player:shop", "console:give %player% ...", "message:...", "sound:..."
        UUID entity;
        float lastYaw = Float.NaN;

        Npc(String id) { this.id = id; }

        public Location location() {
            World w = Bukkit.getWorld(world);
            return w == null ? null : new Location(w, x, y, z, yaw, pitch);
        }
    }

    private final SMPCore plugin;
    private final File file;
    private final NamespacedKey key;
    private final Map<String, Npc> npcs = new LinkedHashMap<>();
    private final Map<String, Map<UUID, Long>> cooldowns = new HashMap<>();
    private BukkitTask checkTask, lookTask;

    public NpcManager(SMPCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "npcs.yml");
        this.key = new NamespacedKey(plugin, "npc_id");
    }

    // ------------------------------------------------------------------ Laden / Speichern

    public void load() {
        removeAllEntities();
        npcs.clear();
        if (file.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
            ConfigurationSection sec = y.getConfigurationSection("npcs");
            if (sec != null) for (String id : sec.getKeys(false)) {
                ConfigurationSection c = sec.getConfigurationSection(id);
                if (c == null) continue;
                Npc n = new Npc(id);
                n.world = c.getString("world", "world");
                n.x = c.getDouble("x"); n.y = c.getDouble("y"); n.z = c.getDouble("z");
                n.yaw = (float) c.getDouble("yaw"); n.pitch = (float) c.getDouble("pitch");
                try { n.type = EntityType.valueOf(c.getString("type", "VILLAGER").toUpperCase(Locale.ROOT)); }
                catch (IllegalArgumentException ignored) { }
                n.name = c.getString("name");
                n.lookat = c.getBoolean("lookat", true);
                n.glow = c.getBoolean("glow", false);
                n.baby = c.getBoolean("baby", false);
                n.scale = c.getDouble("scale", 1.0);
                n.hand = c.getString("hand");
                n.cooldown = c.getLong("cooldown", 1000);
                n.actions.addAll(c.getStringList("actions"));
                npcs.put(id.toLowerCase(Locale.ROOT), n);
            }
        }
        plugin.getLogger().info("[NPC] " + npcs.size() + " NPCs geladen.");
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Npc n : npcs.values()) {
            String b = "npcs." + n.id + ".";
            y.set(b + "world", n.world);
            y.set(b + "x", n.x); y.set(b + "y", n.y); y.set(b + "z", n.z);
            y.set(b + "yaw", n.yaw); y.set(b + "pitch", n.pitch);
            y.set(b + "type", n.type.name());
            y.set(b + "name", n.name);
            y.set(b + "lookat", n.lookat);
            y.set(b + "glow", n.glow);
            y.set(b + "baby", n.baby);
            y.set(b + "scale", n.scale);
            y.set(b + "hand", n.hand);
            y.set(b + "cooldown", n.cooldown);
            y.set(b + "actions", n.actions);
        }
        String data = y.saveToString();
        try {
            plugin.getDataFolder().mkdirs();
            Files.writeString(file.toPath(), data, StandardCharsets.UTF_8);
        } catch (Exception e) { plugin.getLogger().warning("[NPC] Speichern fehlgeschlagen: " + e.getMessage()); }
    }

    public void start() {
        stop();
        checkTask = Bukkit.getScheduler().runTaskTimer(plugin, this::check, 20L, 100L);
        lookTask = Bukkit.getScheduler().runTaskTimer(plugin, this::look, 20L, 3L);
    }

    public void stop() {
        if (checkTask != null) checkTask.cancel();
        if (lookTask != null) lookTask.cancel();
        checkTask = null; lookTask = null;
    }

    public void shutdown() {
        stop();
        removeAllEntities();
    }

    // ------------------------------------------------------------------ Zugriff

    public Npc get(String id) { return id == null ? null : npcs.get(id.toLowerCase(Locale.ROOT)); }
    public java.util.Collection<Npc> all() { return npcs.values(); }

    public Npc create(String id, Location l, EntityType type) {
        Npc n = new Npc(id.toLowerCase(Locale.ROOT));
        n.world = l.getWorld().getName();
        n.x = l.getX(); n.y = l.getY(); n.z = l.getZ(); n.yaw = l.getYaw(); n.pitch = l.getPitch();
        n.type = type;
        npcs.put(n.id, n);
        save();
        respawn(n);
        return n;
    }

    public boolean remove(String id) {
        Npc n = npcs.remove(id.toLowerCase(Locale.ROOT));
        if (n == null) return false;
        despawn(n);
        save();
        return true;
    }

    /** Nach Aenderungen: speichern und Entity neu erzeugen. */
    public void update(Npc n) {
        save();
        respawn(n);
    }

    public static boolean allowedType(EntityType t) {
        Class<? extends Entity> c = t.getEntityClass();
        if (c == null || !t.isSpawnable() || !t.isAlive()) return false;
        return t != EntityType.PLAYER && t != EntityType.ENDER_DRAGON && t != EntityType.WITHER
                && t != EntityType.GIANT && LivingEntity.class.isAssignableFrom(c);
    }

    // ------------------------------------------------------------------ Entities

    private String tag(Entity e) { return e.getPersistentDataContainer().get(key, PersistentDataType.STRING); }

    public boolean isNpc(Entity e) { return tag(e) != null; }

    private Entity entityOf(Npc n) {
        if (n.entity == null) return null;
        Entity e = Bukkit.getEntity(n.entity);
        return e != null && e.isValid() && !e.isDead() ? e : null;
    }

    private void removeAllEntities() {
        for (World w : Bukkit.getWorlds())
            for (Entity e : w.getEntities()) if (tag(e) != null) e.remove();
        for (Npc n : npcs.values()) n.entity = null;
    }

    private void despawn(Npc n) {
        Entity e = entityOf(n);
        if (e != null) e.remove();
        n.entity = null;
    }

    public void respawn(Npc n) {
        despawn(n);
        spawn(n);
    }

    private void spawn(Npc n) {
        Location l = n.location();
        if (l == null) return;
        World w = l.getWorld();
        if (!w.isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)) return;
        for (Entity old : w.getChunkAt(l).getEntities()) if (n.id.equals(tag(old))) old.remove();   // Reste einer frueheren Sitzung
        Entity e;
        try { e = w.spawnEntity(l, n.type); }
        catch (Throwable t) { plugin.getLogger().warning("[NPC] " + n.id + ": Spawn fehlgeschlagen (" + t.getMessage() + ")"); return; }
        n.entity = e.getUniqueId();
        n.lastYaw = Float.NaN;
        apply(n, e);
    }

    private void apply(Npc n, Entity e) {
        e.getPersistentDataContainer().set(key, PersistentDataType.STRING, n.id);
        e.setPersistent(false);
        e.setInvulnerable(true);
        e.setSilent(true);
        e.setGlowing(n.glow);
        try { e.setVisualFire(false); } catch (Throwable ignored) { }
        if (e instanceof LivingEntity le) {
            le.setAI(false);
            le.setRemoveWhenFarAway(false);
            le.setCanPickupItems(false);
            le.setCollidable(false);
            if (n.name != null && !n.name.isBlank()) { le.customName(Msg.c(n.name)); le.setCustomNameVisible(true); }
            else { le.customName(null); le.setCustomNameVisible(false); }
            if (n.hand != null && le.getEquipment() != null) {
                Material m = Material.matchMaterial(n.hand);
                if (m != null && !m.isAir()) {
                    le.getEquipment().setItemInMainHand(new ItemStack(m));
                    le.getEquipment().setItemInMainHandDropChance(0f);
                }
            }
            try {
                AttributeInstance sc = le.getAttribute(Attribute.SCALE);
                if (sc != null) sc.setBaseValue(Math.max(0.0625, Math.min(16, n.scale)));
            } catch (Throwable ignored) { }
        }
        if (e instanceof Ageable a) {
            if (n.baby) a.setBaby(); else a.setAdult();
            a.setAgeLock(true);
        }
        if (e instanceof ArmorStand as) { as.setArms(true); as.setBasePlate(false); }
        if (e instanceof Mob m) m.setTarget(null);
    }

    /** Alle 5 Sekunden: fehlende NPCs (Chunk war entladen) wieder erzeugen. */
    private void check() {
        for (Npc n : npcs.values()) {
            Location l = n.location();
            if (l == null || !l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)) continue;
            Entity e = entityOf(n);
            if (e == null) spawn(n);
            else if (e.getFireTicks() > 0) e.setFireTicks(0);
        }
    }

    /** Alte NPC-Entities, die beim Chunk-Laden auftauchen (z. B. nach Absturz), entfernen. */
    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        for (Entity en : e.getEntities()) {
            String id = tag(en);
            if (id == null) continue;
            Npc n = npcs.get(id);
            if (n == null || n.entity == null || !n.entity.equals(en.getUniqueId())) en.remove();
        }
    }

    private void look() {
        double range = plugin.getConfig().getDouble("npc.look-range", 6);
        for (Npc n : npcs.values()) {
            if (!n.lookat) continue;
            Entity e = entityOf(n);
            if (e == null) continue;
            Player best = null;
            double bd = range * range;
            for (Player p : e.getWorld().getPlayers()) {
                double d = p.getLocation().distanceSquared(e.getLocation());
                if (d <= bd) { bd = d; best = p; }
            }
            float yaw = n.yaw, pitch = n.pitch;
            if (best != null) {
                Location from = e instanceof LivingEntity le ? le.getEyeLocation() : e.getLocation();
                Location to = best.getEyeLocation();
                double dx = to.getX() - from.getX(), dy = to.getY() - from.getY(), dz = to.getZ() - from.getZ();
                yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
            }
            if (Float.isNaN(n.lastYaw) || Math.abs(yaw - n.lastYaw) > 4) {
                e.setRotation(yaw, pitch);
                n.lastYaw = yaw;
            }
        }
    }

    // ------------------------------------------------------------------ Klicks

    private void trigger(Player p, Npc n) {
        long now = System.currentTimeMillis();
        Map<UUID, Long> cd = cooldowns.computeIfAbsent(n.id, k -> new HashMap<>());
        Long last = cd.get(p.getUniqueId());
        if (last != null && now - last < n.cooldown) return;
        cd.put(p.getUniqueId(), now);
        for (String a : n.actions) {
            int i = a.indexOf(':');
            if (i < 0) continue;
            String type = a.substring(0, i).toLowerCase(Locale.ROOT);
            String val = a.substring(i + 1).replace("%player%", p.getName());
            switch (type) {
                case "player" -> Bukkit.dispatchCommand(p, val.startsWith("/") ? val.substring(1) : val);
                case "console" -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), val.startsWith("/") ? val.substring(1) : val);
                case "message" -> p.sendMessage(Msg.c(val));
                case "sound" -> {
                    try { p.playSound(p.getLocation(), Sound.valueOf(val.toUpperCase(Locale.ROOT)), 1f, 1f); }
                    catch (IllegalArgumentException ignored) { }
                }
                default -> { }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEntityEvent e) {
        String id = tag(e.getRightClicked());
        if (id == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Npc n = npcs.get(id);
        if (n != null) trigger(e.getPlayer(), n);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        if (tag(e.getRightClicked()) != null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        String id = tag(e.getEntity());
        if (id == null) return;
        e.setCancelled(true);
        if (e instanceof EntityDamageByEntityEvent d && d.getDamager() instanceof Player p) {
            Npc n = npcs.get(id);
            if (n != null) trigger(p, n);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        for (Map<UUID, Long> m : cooldowns.values()) m.remove(e.getPlayer().getUniqueId());
    }
}
