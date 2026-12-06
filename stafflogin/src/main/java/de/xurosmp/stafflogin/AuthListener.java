package de.xurosmp.stafflogin;

import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.*;

import java.util.Locale;
import java.util.Set;

/** Haelt alle, die sich noch nicht angemeldet haben, komplett fest. */
final class AuthListener implements Listener {
    private static final Set<String> ALLOWED = Set.of("login", "l", "register", "reg", "stafflogin:login", "stafflogin:register");
    private final StaffLogin pl;

    AuthListener(StaffLogin pl) { this.pl = pl; }

    private boolean locked(org.bukkit.entity.Entity e) { return e instanceof Player p && pl.isRestricted(p); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) { pl.handleJoin(e.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) { pl.quit(e.getPlayer()); }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!pl.isRestricted(e.getPlayer())) return;
        String m = e.getMessage();
        String first = m.length() > 1 ? m.substring(1).split(" ", 2)[0].toLowerCase(Locale.ROOT) : "";
        if (ALLOWED.contains(first)) return;
        e.setCancelled(true);
        pl.msg(e.getPlayer(), "<red>Melde dich zuerst an: <white>/login <Passwort>");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        if (pl.isRestricted(e.getPlayer())) {
            e.setCancelled(true);
            pl.msg(e.getPlayer(), "<red>Du kannst erst schreiben, wenn du angemeldet bist.");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (pl.isRestricted(e.getPlayer()) && e.hasChangedPosition()) {
            var f = e.getFrom();
            var t = e.getTo();
            t.setX(f.getX()); t.setY(f.getY()); t.setZ(f.getZ());
            e.setTo(t);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) public void onInteract(PlayerInteractEvent e) { if (pl.isRestricted(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) public void onInteractEntity(PlayerInteractEntityEvent e) { if (pl.isRestricted(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) public void onBreak(BlockBreakEvent e) { if (pl.isRestricted(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) public void onPlace(BlockPlaceEvent e) { if (pl.isRestricted(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) public void onDrop(PlayerDropItemEvent e) { if (pl.isRestricted(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) public void onSwap(PlayerSwapHandItemsEvent e) { if (pl.isRestricted(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) public void onBucket(PlayerBucketEmptyEvent e) { if (pl.isRestricted(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) public void onPickup(EntityPickupItemEvent e) { if (locked(e.getEntity())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) public void onClick(InventoryClickEvent e) { if (locked(e.getWhoClicked())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) public void onOpen(InventoryOpenEvent e) { if (locked(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) public void onDamage(EntityDamageEvent e) { if (locked(e.getEntity())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) public void onHit(EntityDamageByEntityEvent e) { if (locked(e.getDamager())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) public void onTarget(EntityTargetEvent e) { if (locked(e.getTarget())) e.setCancelled(true); }
}
