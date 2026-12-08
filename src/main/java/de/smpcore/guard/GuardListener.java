package de.smpcore.guard;

import de.smpcore.util.Msg;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vehicle;
import org.bukkit.entity.ArmorStand;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Setzt die Regionen-Flags durch. */
public final class GuardListener implements Listener {
    private static final String[] BREAK = {"block-break", "build"};
    private static final String[] PLACE = {"block-place", "build"};
    private static final String[] INTERACT = {"interact"};
    private static final String[] USE = {"use", "interact"};
    private static final String[] CHEST = {"chest-access", "interact"};
    private static final String[] LIGHTER = {"lighter", "build"};

    private final GuardManager g;

    public GuardListener(GuardManager g) { this.g = g; }

    /** Schutz pruefen; bei Sperre Event abbrechen + Meldung. */
    private boolean block(Player p, Location l, Cancellable e, String msg, String... chain) {
        if (g.can(p, l, chain)) return false;
        e.setCancelled(true);
        g.deny(p, g.at(l), msg);
        return true;
    }

    private static Player playerOf(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        return null;
    }

    // ------------------------------------------------------------------ Bloecke

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        block(e.getPlayer(), e.getBlock().getLocation(), e, "Du darfst hier nichts abbauen.", BREAK);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        block(e.getPlayer(), e.getBlockPlaced().getLocation(), e, "Du darfst hier nicht bauen.", PLACE);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        block(e.getPlayer(), e.getBlock().getLocation(), e, "Du darfst hier nicht bauen.", PLACE);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        block(e.getPlayer(), e.getBlock().getLocation(), e, "Du darfst hier nichts abbauen.", BREAK);
    }

    // ------------------------------------------------------------------ Benutzen

    private static boolean container(Material m) {
        String n = m.name();
        return n.equals("CHEST") || n.equals("TRAPPED_CHEST") || n.equals("BARREL") || n.endsWith("SHULKER_BOX")
                || n.endsWith("FURNACE") || n.equals("SMOKER") || n.equals("HOPPER") || n.equals("DISPENSER")
                || n.equals("DROPPER") || n.equals("BREWING_STAND") || n.equals("CHISELED_BOOKSHELF")
                || n.equals("DECORATED_POT") || n.equals("CRAFTER") || n.equals("JUKEBOX") || n.equals("LECTERN");
    }

    private static boolean usable(Material m) {
        String n = m.name();
        return n.endsWith("_DOOR") || n.endsWith("_TRAPDOOR") || n.endsWith("_FENCE_GATE") || n.endsWith("_BUTTON")
                || n.equals("LEVER") || n.endsWith("_PRESSURE_PLATE") || n.equals("BELL") || n.equals("REPEATER")
                || n.equals("COMPARATOR") || n.equals("DAYLIGHT_DETECTOR") || n.equals("NOTE_BLOCK")
                || n.endsWith("CAKE") || n.startsWith("POTTED_") || n.equals("FLOWER_POT") || n.equals("CAMPFIRE")
                || n.equals("SOUL_CAMPFIRE") || n.equals("TRIPWIRE") || n.equals("TRIPWIRE_HOOK");
    }

    private static boolean placesThings(Material m) {
        String n = m.name();
        return n.endsWith("_SPAWN_EGG") || n.equals("ARMOR_STAND") || n.endsWith("_BOAT") || n.endsWith("_RAFT")
                || n.endsWith("MINECART") || n.equals("END_CRYSTAL") || n.equals("BONE_MEAL") || n.endsWith("_HOE")
                || n.endsWith("_AXE") || n.endsWith("_SHOVEL") || n.endsWith("_DYE") || n.equals("GLOW_INK_SAC")
                || n.equals("INK_SAC") || n.equals("HONEYCOMB") || n.equals("SHEARS") || n.equals("PAINTING")
                || n.endsWith("ITEM_FRAME");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null) return;
        Player p = e.getPlayer();
        Material m = b.getType();
        Location l = b.getLocation();
        if (e.getAction() == Action.PHYSICAL) {
            if (m == Material.FARMLAND || m == Material.TURTLE_EGG || m == Material.SNIFFER_EGG) {
                block(p, l, e, "Du darfst hier nichts abbauen.", BREAK);
            } else if (usable(m)) {
                block(p, l, e, "Du darfst das hier nicht benutzen.", USE);
            }
            return;
        }
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK && e.getAction() != Action.LEFT_CLICK_BLOCK) return;
        if (e.getAction() == Action.LEFT_CLICK_BLOCK) {
            // Linksklick auf Knoepfe/Tueren/Notenbloecke = benutzen
            if (usable(m) && !m.name().endsWith("_DOOR") && !m.name().endsWith("_TRAPDOOR") && !m.name().endsWith("_FENCE_GATE"))
                block(p, l, e, "Du darfst das hier nicht benutzen.", USE);
            return;
        }
        if (container(m)) { block(p, l, e, "Du darfst diese Kiste hier nicht öffnen.", CHEST); return; }
        if (usable(m)) { block(p, l, e, "Du darfst das hier nicht benutzen.", USE); return; }
        Material hand = e.getItem() == null ? Material.AIR : e.getItem().getType();
        if (hand == Material.FLINT_AND_STEEL || hand == Material.FIRE_CHARGE) {
            block(p, b.getRelative(e.getBlockFace()).getLocation(), e, "Du darfst hier kein Feuer legen.", LIGHTER);
        } else if (placesThings(hand)) {
            block(p, b.getRelative(e.getBlockFace()).getLocation(), e, "Du darfst hier nicht bauen.", PLACE);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        Entity t = e.getRightClicked();
        if (t instanceof Player) return;
        block(e.getPlayer(), t.getLocation(), e, "Du darfst hier nicht interagieren.", INTERACT);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        block(e.getPlayer(), e.getRightClicked().getLocation(), e, "Du darfst hier nicht interagieren.", INTERACT);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent e) {
        if (e.getPlayer() == null) return;
        block(e.getPlayer(), e.getEntity().getLocation(), e, "Du darfst hier nicht bauen.", PLACE);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent e) {
        Player p = playerOf(e.getRemover());
        Location l = e.getEntity().getLocation();
        if (p != null) {
            block(p, l, e, "Du darfst hier nichts abbauen.", BREAK);
        } else if (!g.can(null, l, BREAK) && e.getRemover() != null && !(e.getRemover() instanceof Player)) {
            e.setCancelled(true);   // Mobs/Explosionen duerfen in geschuetzten Regionen keine Rahmen/Bilder zerstoeren
        }
    }

    // ------------------------------------------------------------------ Kampf / Schaden

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent e) {
        Player att = playerOf(e.getDamager());
        Entity v = e.getEntity();
        if (v instanceof Player victim) {
            if (att != null) {
                if (att.equals(victim)) return;
                if (!g.allowed(victim.getLocation(), "pvp") || !g.allowed(att.getLocation(), "pvp")) {
                    e.setCancelled(true);
                    g.deny(att, g.at(victim.getLocation()), "PvP ist hier deaktiviert.");
                }
            } else if (e.getDamager() instanceof Monster || (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Monster)) {
                if (!g.allowed(victim.getLocation(), "mob-damage")) e.setCancelled(true);
            }
            return;
        }
        if (att == null) return;
        // Spieler schlaegt Tiere, Rahmen, Ruestungsstaender, Fahrzeuge
        if (v instanceof Animals || v instanceof Hanging || v instanceof ArmorStand || v instanceof Vehicle) {
            block(att, v.getLocation(), e, "Du darfst hier nicht interagieren.", INTERACT);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        Location l = p.getLocation();
        if (g.allowed(l, "invincible")) { e.setCancelled(true); return; }
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL && !g.allowed(l, "fall-damage")) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (e.getFoodLevel() < p.getFoodLevel() && !g.allowed(p.getLocation(), "hunger")) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ Explosionen / Feuer / Mobs

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        String specific = switch (e.getEntityType()) {
            case CREEPER -> "creeper-explosion";
            case TNT, TNT_MINECART -> "tnt";
            default -> null;
        };
        e.blockList().removeIf(b -> {
            String w = b.getWorld().getName();
            int x = b.getX(), y = b.getY(), z = b.getZ();
            return !g.allowed(w, x, y, z, "explosions") || (specific != null && !g.allowed(w, x, y, z, specific));
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> !g.allowed(b.getWorld().getName(), b.getX(), b.getY(), b.getZ(), "explosions"));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (!g.allowed(e.getBlock().getLocation(), "fire-spread")) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        Location l = e.getBlock().getLocation();
        Player p = e.getPlayer();
        if (p != null) { block(p, l, e, "Du darfst hier kein Feuer legen.", LIGHTER); return; }
        if (!g.allowed(l, "fire-spread")) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLeaves(LeavesDecayEvent e) {
        if (!g.allowed(e.getBlock().getLocation(), "leaf-decay")) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent e) {
        switch (e.getSpawnReason()) {
            // nur natuerliches Spawnen sperren: Spawner, Zucht, Eier, Befehle und Plugins bleiben unberuehrt
            case NATURAL, CHUNK_GEN, REINFORCEMENTS, VILLAGE_INVASION, PATROL, RAID, TRAP -> { }
            default -> { return; }
        }
        if (!g.allowed(e.getLocation(), "mob-spawning")) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMobGrief(EntityChangeBlockEvent e) {
        Entity en = e.getEntity();
        if (en instanceof Player p) { block(p, e.getBlock().getLocation(), e, "Du darfst hier nichts abbauen.", BREAK); return; }
        if (en.getType() == EntityType.FALLING_BLOCK) return;
        if (!g.allowed(e.getBlock().getLocation(), "mob-grief")) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ Kolben

    private Set<String> names(Block b) {
        Set<String> s = new HashSet<>();
        for (Region r : g.at(b.getLocation())) if (!r.global()) s.add(r.name);
        return s;
    }

    private boolean crosses(Block piston, List<Block> moved, BlockFace dir) {
        Set<String> home = names(piston);
        for (Block b : moved) {
            if (!home.containsAll(names(b))) return true;
            if (!home.containsAll(names(b.getRelative(dir)))) return true;
        }
        return !home.containsAll(names(piston.getRelative(dir)));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        if (!g.hasRegions(e.getBlock().getWorld().getName())) return;
        if (crosses(e.getBlock(), e.getBlocks(), e.getDirection())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (!g.hasRegions(e.getBlock().getWorld().getName()) || e.getBlocks().isEmpty()) return;
        if (crosses(e.getBlock(), e.getBlocks(), e.getDirection().getOppositeFace())) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ Items

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (!g.allowed(e.getPlayer().getLocation(), "item-drop")) {
            e.setCancelled(true);
            g.deny(e.getPlayer(), g.at(e.getPlayer().getLocation()), "Hier darfst du nichts wegwerfen.");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && !g.allowed(p.getLocation(), "item-pickup")) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ Bewegung

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (e.getTo() == null) return;
        PlayerTeleportEvent.TeleportCause c = e.getCause();
        if ((c == PlayerTeleportEvent.TeleportCause.ENDER_PEARL || c == PlayerTeleportEvent.TeleportCause.CHORUS_FRUIT)
                && !g.bypass(e.getPlayer()) && !g.allowed(e.getTo(), "enderpearl")) {
            e.setCancelled(true);
            g.deny(e.getPlayer(), g.at(e.getTo()), "Hier kannst du dich nicht hin teleportieren.");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location f = e.getFrom(), t = e.getTo();
        if (t == null || (f.getBlockX() == t.getBlockX() && f.getBlockY() == t.getBlockY()
                && f.getBlockZ() == t.getBlockZ() && f.getWorld().equals(t.getWorld()))) return;
        String wf = f.getWorld().getName(), wt = t.getWorld().getName();
        if (!g.hasRegions(wf) && !g.hasRegions(wt)) return;
        Player p = e.getPlayer();
        List<Region> rf = g.at(f), rt = g.at(t);
        Set<String> nf = new HashSet<>(), nt = new HashSet<>();
        for (Region r : rf) nf.add(r.name);
        for (Region r : rt) nt.add(r.name);
        if (!g.bypass(p)) {
            for (Region r : rt) {
                if ("deny".equalsIgnoreCase(r.flags.get("entry")) && !r.isMember(p.getUniqueId()) && !nf.contains(r.name)) {
                    e.setCancelled(true);
                    g.deny(p, rt, "Du darfst diesen Bereich nicht betreten.");
                    return;
                }
            }
            for (Region r : rf) {
                if ("deny".equalsIgnoreCase(r.flags.get("exit")) && !r.isMember(p.getUniqueId()) && !nt.contains(r.name)) {
                    e.setCancelled(true);
                    g.deny(p, rf, "Du darfst diesen Bereich nicht verlassen.");
                    return;
                }
            }
        }
        for (Region r : rt) {
            String m = r.flags.get("greeting");
            if (m != null && !m.isBlank() && !nf.contains(r.name)) p.sendMessage(Msg.c(m));
        }
        for (Region r : rf) {
            String m = r.flags.get("farewell");
            if (m != null && !m.isBlank() && !nt.contains(r.name)) p.sendMessage(Msg.c(m));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { g.forget(e.getPlayer()); }
}
