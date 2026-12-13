package de.squizyy.guard;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.vehicle.VehicleExitEvent;

public final class GuardListener implements Listener {
    private final ViolationManager vm;
    private final MovementChecks mv;
    private final CombatChecks combat;
    private final WorldChecks world;

    public GuardListener(ViolationManager vm, MovementChecks mv, CombatChecks combat, WorldChecks world) {
        this.vm = vm; this.mv = mv; this.combat = combat; this.world = world;
    }

    private static long now() { return System.currentTimeMillis(); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) { mv.onMove(e); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) { combat.onHit(e); }

    @EventHandler(ignoreCancelled = true)
    public void onSwing(PlayerAnimationEvent e) { combat.onSwing(e); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDmgBlock(BlockDamageEvent e) { world.onDamage(e); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) { world.onBreak(e); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) { world.onPlace(e); }

    // ---------------------------------------------------------------- Schonfristen
    @EventHandler(priority = EventPriority.MONITOR)
    public void onTeleport(PlayerTeleportEvent e) {
        PlayerData d = vm.data(e.getPlayer());
        d.lastTeleport = now();
        d.resetMovement();
        d.lastSafe = e.getTo() == null ? null : e.getTo().clone();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent e) {
        PlayerData d = vm.data(e.getPlayer());
        d.lastTeleport = now();
        d.resetMovement();
        d.lastSafe = e.getRespawnLocation().clone();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onVelocity(PlayerVelocityEvent e) { vm.data(e.getPlayer()).lastVelocity = now(); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p) vm.data(p).lastDamage = now();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onFlight(PlayerToggleFlightEvent e) { vm.data(e.getPlayer()).lastFlight = now(); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onGlide(EntityToggleGlideEvent e) {
        if (e.getEntity() instanceof Player p) vm.data(p).lastGlide = now();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRiptide(PlayerRiptideEvent e) { vm.data(e.getPlayer()).lastGlide = now(); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onVehicleEnter(VehicleEnterEvent e) {
        if (e.getEntered() instanceof Player p) vm.data(p).lastVehicle = now();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onVehicleExit(VehicleExitEvent e) {
        if (e.getExited() instanceof Player p) vm.data(p).lastVehicle = now();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onGameMode(PlayerGameModeChangeEvent e) { vm.data(e.getPlayer()).lastGameMode = now(); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        PlayerData d = vm.data(e.getPlayer());
        d.joined = now();
        d.resetMovement();
        d.lastSafe = e.getPlayer().getLocation().clone();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) { vm.remove(e.getPlayer().getUniqueId()); }
}
