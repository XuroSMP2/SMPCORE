package de.smpcore.edit;

import de.smpcore.util.Msg;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Edit-Wand: Linksklick = Position 1, Rechtsklick = Position 2. */
public final class EditListener implements Listener {
    private final EditManager edit;

    public EditListener(EditManager edit) { this.edit = edit; }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent e) {
        Action a = e.getAction();
        if (a != Action.LEFT_CLICK_BLOCK && a != Action.RIGHT_CLICK_BLOCK) return;
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        if (!edit.isWand(p.getInventory().getItemInMainHand())) return;
        e.setCancelled(true);
        if (!p.hasPermission("smpcore.edit")) return;
        if (!edit.enabled()) { Msg.error(p, "Das Edit-System ist deaktiviert."); return; }
        Block b = e.getClickedBlock();
        if (b == null) return;
        int which = a == Action.LEFT_CLICK_BLOCK ? 1 : 2;
        EditManager.Session s = edit.session(p);
        s.setPos(p, which, b.getX(), b.getY(), b.getZ());
        int[] sel = s.sel(p);
        String size = "";
        if (sel != null) {
            long v = (long) (sel[3] - sel[0] + 1) * (sel[4] - sel[1] + 1) * (sel[5] - sel[2] + 1);
            size = " <gray>(" + v + " Bloecke)";
        }
        Msg.ok(p, "Position " + which + ": <white>" + b.getX() + ", " + b.getY() + ", " + b.getZ() + size);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent e) {
        if (edit.isWand(e.getPlayer().getInventory().getItemInMainHand())) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { edit.forget(e.getPlayer()); }
}
