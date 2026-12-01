package de.xurosmp.goldenesgeschenk;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/** Erz-Abbau -> Drop-Wurf, plus Schutz vor Exploits (platzierte Erze, Kolben, Doppel-Events, gefaelschte Spawner). */
public final class DropListener implements Listener {
    private final GoldenesGeschenk plugin;
    private final Map<Material, Double> ores = new EnumMap<>(Material.class);
    private final Set<String> handledThisTick = new HashSet<>();
    private final Map<UUID, Long> lastDrop = new HashMap<>();
    private final Set<String> worlds = new HashSet<>();
    private boolean requirePickaxe, allowSilk, allowCreative, requireEvent;
    private double baseChance;
    private long cooldown;
    private boolean miningParticles; private int particleCount; private org.bukkit.Color particleColor = org.bukkit.Color.fromRGB(255, 200, 40);

    public DropListener(GoldenesGeschenk plugin) { this.plugin = plugin; }

    public void reload() {
        ores.clear(); worlds.clear();
        var cfg = plugin.getConfig();
        var s = cfg.getConfigurationSection("drops.ores");
        if (s != null) {
            for (String k : s.getKeys(false)) {
                Material m = Material.matchMaterial(k);
                if (m == null) { plugin.getLogger().warning("drops.ores: unbekanntes Material " + k); continue; }
                ores.put(m, Math.max(0, s.getDouble(k, 1.0)));
            }
        }
        worlds.addAll(cfg.getStringList("drops.worlds"));
        requirePickaxe = cfg.getBoolean("drops.require-pickaxe", true);
        allowSilk = cfg.getBoolean("drops.allow-silk-touch", false);
        allowCreative = cfg.getBoolean("drops.allow-creative", false);
        requireEvent = cfg.getBoolean("event.require-event", true);
        baseChance = cfg.getDouble("drops.base-chance", 0.015);
        cooldown = cfg.getLong("drops.cooldown-ms", 0);
        miningParticles = cfg.getBoolean("mining-particles.enabled", true);
        particleCount = Math.max(1, Math.min(100, cfg.getInt("mining-particles.count", 18)));
        try {
            String[] c = cfg.getString("mining-particles.color", "255,200,40").split(",");
            particleColor = org.bukkit.Color.fromRGB(Integer.parseInt(c[0].trim()), Integer.parseInt(c[1].trim()), Integer.parseInt(c[2].trim()));
        } catch (Exception ex) { particleColor = org.bukkit.Color.fromRGB(255, 200, 40); }
    }

    /** Goldene Partikel am abgebauten Erz - NUR waehrend das Event laeuft. */
    private void goldParticles(Block b) {
        var loc = b.getLocation().add(.5, .5, .5);
        var w = b.getWorld();
        w.spawnParticle(org.bukkit.Particle.DUST, loc, particleCount, .38, .38, .38, 0, new org.bukkit.Particle.DustOptions(particleColor, 1.3f));
        w.spawnParticle(org.bukkit.Particle.WAX_ON, loc, Math.max(2, particleCount / 3), .4, .4, .4, 0);
        w.spawnParticle(org.bukkit.Particle.END_ROD, loc, 3, .25, .25, .25, .02);
    }

    private static String key(Block b) { return b.getWorld().getName() + ":" + b.getX() + ":" + b.getY() + ":" + b.getZ(); }

    // ------------------------------------------------------------ Abbau
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (!ores.containsKey(b.getType())) return;
        // Platzierte Erze geben nie etwas (Markierung wird immer entfernt)
        if (plugin.placed().consume(b)) return;
        // Mehrfach-Ausloesung im selben Tick (z.B. andere Plugins) verhindern
        String k = key(b);
        if (!handledThisTick.add(k)) return;
        Bukkit.getScheduler().runTask(plugin, () -> handledThisTick.remove(k));

        Player p = e.getPlayer();
        if (requireEvent && !plugin.events().isActive()) return;
        if (!worlds.isEmpty() && !worlds.contains(b.getWorld().getName())) return;
        GameMode gm = p.getGameMode();
        if (gm == GameMode.SPECTATOR || (gm == GameMode.CREATIVE && !allowCreative)) return;
        if (miningParticles && plugin.events().isActive()) goldParticles(b);
        ItemStack tool = p.getInventory().getItemInMainHand();
        if (requirePickaxe && !tool.getType().name().endsWith("_PICKAXE")) return;
        if (!allowSilk && tool.containsEnchantment(Enchantment.SILK_TOUCH)) return;
        if (cooldown > 0) {
            long now = System.currentTimeMillis();
            Long last = lastDrop.get(p.getUniqueId());
            if (last != null && now - last < cooldown) return;
        }
        double chance = baseChance * ores.get(b.getType()) * plugin.events().multiplier();
        if (chance <= 0 || java.util.concurrent.ThreadLocalRandom.current().nextDouble() >= chance) return;
        Reward r = plugin.rewards().roll();
        if (r == null) return;
        if (cooldown > 0) lastDrop.put(p.getUniqueId(), System.currentTimeMillis());
        plugin.give(p, r, b.getLocation());
    }

    // ------------------------------------------------------------ Platzierte Erze / Kolben
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Block b = e.getBlockPlaced();
        if (ores.containsKey(b.getType())) plugin.placed().mark(b);
        if (b.getType() == Material.SPAWNER) {
            SpawnerItems.Check c = plugin.spawners().verify(e.getItemInHand());
            if (c.state() == SpawnerItems.State.VALID) {
                plugin.db().markSpawnerUsed(c.id());
                BlockState st = b.getState();
                if (st instanceof CreatureSpawner cs) { cs.setSpawnedType(c.mob()); cs.update(true, false); }
            }
        }
    }

    /** Fruehe Pruefung: gefaelschte oder doppelt benutzte Spawner-Items werden abgelehnt und entfernt. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlaceCheck(BlockPlaceEvent e) {
        if (e.getBlockPlaced().getType() != Material.SPAWNER) return;
        ItemStack hand = e.getItemInHand();
        SpawnerItems.Check c = plugin.spawners().verify(hand);
        if (c.state() == SpawnerItems.State.NONE) return;
        Player p = e.getPlayer();
        if (c.state() == SpawnerItems.State.INVALID) {
            e.setCancelled(true);
            p.getInventory().setItem(e.getHand(), new ItemStack(Material.AIR));
            plugin.messages().send(p, "spawner-fake");
            plugin.getLogger().warning("Gefaelschter Spawner von " + p.getName() + " entfernt (ID " + c.id() + ").");
        } else if (plugin.db().isSpawnerUsed(c.id())) {
            e.setCancelled(true);
            p.getInventory().setItem(e.getHand(), new ItemStack(Material.AIR));
            plugin.messages().send(p, "spawner-used");
            plugin.getLogger().warning("Duplizierter Spawner von " + p.getName() + " entfernt (ID " + c.id() + ").");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) { moved(e.getBlocks(), e.getDirection()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) { moved(e.getBlocks(), e.getDirection()); }

    /** Verschobene Erze werden als "platziert" markiert (am Ziel), die alte Markierung entfaellt. */
    private void moved(List<Block> blocks, BlockFace dir) {
        for (Block b : blocks) {
            if (!ores.containsKey(b.getType())) continue;
            plugin.placed().consume(b);
            plugin.placed().mark(b.getRelative(dir));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) { plugin.events().showTo(e.getPlayer()); }
}
