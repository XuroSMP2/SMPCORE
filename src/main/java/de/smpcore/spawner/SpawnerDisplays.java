package de.smpcore.spawner;

import de.smpcore.SMPCore;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

/**
 * Optik der Spawner (Resource Pack): Item im Inventar = Kaefig mit Mob-Kopf auf den Seiten,
 * platzierter Block = Kaefig + Item-Display mit den Koepfen. Ohne Resource Pack ueber
 * config.yml "spawner.custom-model: false" abschalten (dann bleibt alles Vanilla).
 */
public final class SpawnerDisplays implements Listener {
    /** Mobs, fuer die das Resource Pack ein Kopf-Modell hat. */
    private static final Set<EntityType> HEADS = EnumSet.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER, EntityType.CREEPER,
            EntityType.BLAZE, EntityType.ZOMBIFIED_PIGLIN, EntityType.IRON_GOLEM, EntityType.COW, EntityType.PIG, EntityType.CHICKEN,
            EntityType.ENDERMAN, EntityType.WITHER_SKELETON, EntityType.SLIME);

    private final SMPCore plugin;
    private final Map<String, UUID> displays = new HashMap<>();

    public SpawnerDisplays(SMPCore plugin) { this.plugin = plugin; }

    public static boolean hasModel(EntityType t) { return t != null && HEADS.contains(t); }

    public boolean itemModelEnabled() { return plugin.getConfig().getBoolean("spawner.custom-model", true); }
    public boolean displayEnabled() { return itemModelEnabled() && plugin.getConfig().getBoolean("spawner.head-display", true); }

    /** Menue-/Shop-Symbole: heisst ein Spawner-Item "<Mob> SPAWNER", bekommt es dasselbe Kaefig-Modell wie das echte Item. */
    public static void decorate(ItemMeta meta, String name) {
        SMPCore pl = SMPCore.get();
        if (meta == null || name == null || pl == null || !pl.getConfig().getBoolean("spawner.custom-model", true)) return;
        String n = name.replaceAll("<[^>]+>", "").trim().toUpperCase(Locale.ROOT);
        if (!n.endsWith(" SPAWNER")) return;
        n = n.substring(0, n.length() - 8).trim().replace(' ', '_');
        if (n.equals("ZOMBIE_PIGLIN")) n = "ZOMBIFIED_PIGLIN";
        try {
            EntityType t = EntityType.valueOf(n);
            if (hasModel(t)) meta.setItemModel(modelKey(t, false));
        } catch (IllegalArgumentException ignored) { }
    }

    public static NamespacedKey modelKey(EntityType t, boolean headsOnly) {
        return new NamespacedKey("xurosmp", "spawner/" + t.name().toLowerCase(Locale.ROOT) + (headsOnly ? "_heads" : ""));
    }

    public void start() {
        Bukkit.getScheduler().runTaskLater(plugin, this::refreshAll, 40L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::refreshAll, 600L, 600L);   // Sicherheitsnetz alle 30 s
    }

    public void stop() {
        for (UUID id : displays.values()) { Entity e = Bukkit.getEntity(id); if (e != null) e.remove(); }
        displays.clear();
    }

    /** Beim Reload: Displays je nach Config neu aufbauen oder entfernen. */
    public void rebuild() {
        stop();
        refreshAll();
    }

    private void refreshAll() {
        for (SpawnerManager.Spawner s : plugin.spawners().all()) ensure(s);
    }

    public void ensure(SpawnerManager.Spawner s) {
        if (!displayEnabled() || !hasModel(s.type)) { remove(s); return; }
        World w = Bukkit.getWorld(s.world);
        if (w == null || !w.isChunkLoaded(s.x >> 4, s.z >> 4)) return;
        if (w.getBlockAt(s.x, s.y, s.z).getType() != Material.SPAWNER) { remove(s); return; }
        UUID id = displays.get(s.key);
        if (id != null) {
            Entity e = Bukkit.getEntity(id);
            if (e != null && e.isValid()) return;
        }
        ItemStack it = new ItemStack(Material.STICK);
        ItemMeta m = it.getItemMeta();
        m.setItemModel(modelKey(s.type, true));
        it.setItemMeta(m);
        Location loc = new Location(w, s.x + 0.5, s.y + 0.5, s.z + 0.5);
        ItemDisplay d = w.spawn(loc, ItemDisplay.class, e -> {
            e.setItemStack(it);
            e.setPersistent(false);
            e.setViewRange(0.6f);
            e.setBrightness(new org.bukkit.entity.Display.Brightness(13, 13));
            e.addScoreboardTag("smp_spawner_display");
        });
        displays.put(s.key, d.getUniqueId());
    }

    public void remove(SpawnerManager.Spawner s) {
        UUID id = displays.remove(s.key);
        if (id == null) return;
        Entity e = Bukkit.getEntity(id);
        if (e != null) e.remove();
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        if (!displayEnabled()) return;
        String world = e.getWorld().getName();
        int cx = e.getChunk().getX(), cz = e.getChunk().getZ();
        List<SpawnerManager.Spawner> inChunk = new ArrayList<>();
        for (SpawnerManager.Spawner s : plugin.spawners().all())
            if (s.world.equals(world) && (s.x >> 4) == cx && (s.z >> 4) == cz) inChunk.add(s);
        if (inChunk.isEmpty()) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> inChunk.forEach(this::ensure), 5L);
    }
}
