package de.smpcore.listeners;

import de.smpcore.SMPCore;
import de.smpcore.tools.ToolManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.Tag;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import de.smpcore.economy.EconomyManager;
import de.smpcore.util.Msg;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.RayTraceResult;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class ToolListener implements Listener {
    private final SMPCore plugin;
    private final Set<UUID> processing = new HashSet<>();
    private final java.util.Map<UUID, Long> sellCooldown = new java.util.HashMap<>();

    public ToolListener(SMPCore plugin) { this.plugin = plugin; }

    /** Bricht einen Block mit Tool-Zusatzfunktionen (schmelzen, Magnet). Ohne Zusatz: normaler Abbau. */
    private void dropBlock(Player p, Block b, ItemStack hand, ToolManager.Tool tool) {
        if (!tool.smelt() && !tool.magnet()) { b.breakNaturally(hand); return; }
        java.util.Collection<ItemStack> drops = b.getDrops(hand, p);
        org.bukkit.Location loc = b.getLocation().add(0.5, 0.5, 0.5);
        b.setType(Material.AIR);
        giveDrops(p, loc, drops, tool);
    }

    private void giveDrops(Player p, org.bukkit.Location loc, java.util.Collection<ItemStack> drops, ToolManager.Tool tool) {
        for (ItemStack d : drops) {
            if (d == null || d.getType().isAir()) continue;
            ItemStack out = tool.smelt() ? plugin.tools().smelted(d) : d;
            if (tool.magnet()) {
                for (ItemStack left : p.getInventory().addItem(out).values()) loc.getWorld().dropItemNaturally(loc, left);
            } else loc.getWorld().dropItemNaturally(loc, out);
        }
    }

    private static boolean isOre(Material m) { return m.name().endsWith("_ORE") || m == Material.ANCIENT_DEBRIS; }

    private static String oreBase(Material m) { return m.name().replace("DEEPSLATE_", "").replace("NETHER_", ""); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (processing.contains(p.getUniqueId())) return;
        ItemStack hand = p.getInventory().getItemInMainHand();
        ToolManager.Tool tool = plugin.tools().of(hand);
        if (tool == null) return;
        Block origin = e.getBlock();

        // Schmelzen / Magnet für den angeklickten Block (Container & Co. bleiben vanilla, damit der Inhalt nicht verloren geht)
        if ((tool.smelt() || tool.magnet()) && !(origin.getState() instanceof org.bukkit.block.TileState) && e.isDropItems()) {
            java.util.Collection<ItemStack> drops = origin.getDrops(hand, p);
            e.setDropItems(false);
            giveDrops(p, origin.getLocation().add(0.5, 0.5, 0.5), drops, tool);
        }

        if (p.isSneaking()) return; // Sneaken = nur 1 Block
        if (tool.tree()) { fell(e, p, hand, tool); return; }
        if (tool.vein()) { vein(e, p, hand, tool); return; }
        if (tool.size() <= 1) return;

        BlockFace face = BlockFace.UP;
        RayTraceResult rt = p.rayTraceBlocks(6.0);
        if (rt != null && rt.getHitBlockFace() != null) face = rt.getHitBlockFace();

        int extra = 0;
        processing.add(p.getUniqueId());
        try {
            for (Block b : plugin.tools().area(origin, face, tool.size())) {
                if (b.equals(origin) || !plugin.tools().canBreak(b, hand)) continue;
                BlockBreakEvent ev = new BlockBreakEvent(b, p); // damit Schutz-Plugins mitreden können
                Bukkit.getPluginManager().callEvent(ev);
                if (ev.isCancelled()) continue;
                if (ev.isDropItems()) dropBlock(p, b, hand, tool);
                else b.setType(Material.AIR);
                extra++;
            }
        } finally {
            processing.remove(p.getUniqueId());
        }
        if (extra > 0) damage(p, hand, extra);
    }

    /** Vein Drill: baut die ganze zusammenhängende Erzader (gleiche Sorte, auch Deepslate-Variante) ab. */
    private void vein(BlockBreakEvent e, Player p, ItemStack hand, ToolManager.Tool tool) {
        Block origin = e.getBlock();
        if (!isOre(origin.getType())) return;
        String base = oreBase(origin.getType());
        int cap = tool.maxBlocks();
        if (hand.getItemMeta() instanceof Damageable dm) cap = Math.min(cap, Math.max(1, hand.getType().getMaxDurability() - dm.getDamage()));
        Set<Block> found = new LinkedHashSet<>();
        Deque<Block> queue = new ArrayDeque<>();
        found.add(origin);
        queue.add(origin);
        while (!queue.isEmpty() && found.size() < cap) {
            Block b = queue.poll();
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dy == 0 && dz == 0) continue;
                Block n = b.getRelative(dx, dy, dz);
                if (found.size() >= cap || found.contains(n) || !isOre(n.getType()) || !oreBase(n.getType()).equals(base)) continue;
                if (Math.abs(n.getX() - origin.getX()) > 12 || Math.abs(n.getY() - origin.getY()) > 12 || Math.abs(n.getZ() - origin.getZ()) > 12) continue;
                found.add(n);
                queue.add(n);
            }
        }
        int broken = 0;
        processing.add(p.getUniqueId());
        try {
            for (Block b : found) {
                if (b.equals(origin)) continue;
                BlockBreakEvent ev = new BlockBreakEvent(b, p);
                Bukkit.getPluginManager().callEvent(ev);
                if (ev.isCancelled()) continue;
                if (ev.isDropItems()) dropBlock(p, b, hand, tool); else b.setType(Material.AIR);
                broken++;
            }
        } finally {
            processing.remove(p.getUniqueId());
        }
        if (broken > 0) damage(p, hand, broken);
    }

    /** Multitool: jeder Block bricht sofort. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMultiDamage(org.bukkit.event.block.BlockDamageEvent e) {
        ToolManager.Tool tool = plugin.tools().of(e.getItemInHand());
        if (tool == null || !tool.multi() || !plugin.tools().canBreakAny(e.getBlock())) return;
        e.setInstaBreak(true);
    }

    /** Multitool: Rechtsklick wechselt zwischen Glück und Behutsamkeit. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onMultiToggle(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        ToolManager.Tool tool = plugin.tools().of(hand);
        if (tool == null || !tool.multi()) return;
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null && e.getClickedBlock().getType().isInteractable() && !p.isSneaking()) return;
        long now = System.currentTimeMillis();
        if (now - sellCooldown.getOrDefault(p.getUniqueId(), 0L) < 300) return;
        sellCooldown.put(p.getUniqueId(), now);
        String mode = plugin.tools().toggleMulti(hand, tool);
        p.getInventory().setItemInMainHand(hand);
        p.sendActionBar(Msg.item("silk".equals(mode) ? "<aqua><bold>Behutsamkeit" : "<green><bold>Glück " + tool.fortune()));
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, "silk".equals(mode) ? 1.6f : 1.0f);
    }


    /** Squizyy Midas (mode: sell): Rechtsklick auf eine Kiste/Fass/Shulker verkauft den Inhalt (ohne Ausrüstung und Verzaubertes). Sneaken = Kiste normal öffnen. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSellAxe(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null) return;
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        ToolManager.Tool tool = plugin.tools().of(hand);
        if (tool == null || !tool.sell() || p.isSneaking()) return;
        org.bukkit.block.BlockState st = e.getClickedBlock().getState();
        if (!(st instanceof org.bukkit.block.Chest) && !(st instanceof org.bukkit.block.Barrel) && !(st instanceof org.bukkit.block.ShulkerBox)) return;
        e.setCancelled(true);
        long now = System.currentTimeMillis();
        if (now - sellCooldown.getOrDefault(p.getUniqueId(), 0L) < 700) return;
        sellCooldown.put(p.getUniqueId(), now);
        Inventory inv = ((org.bukkit.block.Container) st).getInventory();
        double total = 0;
        int count = 0;
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || it.getType().isAir() || !plugin.shop().canSell(it) || plugin.shop().isGear(it)) continue;
            total += plugin.shop().priceOf(it) * it.getAmount();
            count += it.getAmount();
            inv.setItem(i, null);
        }
        total = Math.round(total * 100) / 100.0;
        String prev = Msg.current();
        Msg.use("sell");
        try {
            if (total <= 0) { Msg.send(p, "<red>In dieser Kiste ist nichts Verkaufbares."); return; }
            plugin.economy().add(p.getUniqueId(), total);
            plugin.battlePass().addProgress(p, "SELL", null, (long) total);
            Msg.send(p, "Squizyy Midas: <white>" + count + " Items <gray>für <gold>" + EconomyManager.fmt(total) + " <gray>verkauft");
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.1f);
            if (tool.uses() > 0) {
                int left = plugin.tools().usesLeft(hand, tool) - 1;
                if (left <= 0) {
                    p.getInventory().setItemInMainHand(null);
                    Msg.send(p, "<red>Deine Squizyy Midas ist verbraucht.");
                    p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 1f);
                } else {
                    ItemStack upd = hand.clone();
                    plugin.tools().setUses(upd, tool, left);
                    p.getInventory().setItemInMainHand(upd);
                }
            }
        } finally { Msg.use(prev); }
    }

    /** Squizyy-Flasks (mode: infinite): wird beim Platzieren von Wasser/Lava nie leer. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        ItemStack used = e.getPlayer().getInventory().getItem(e.getHand());
        ToolManager.Tool t = plugin.tools().of(used);
        if (t != null && t.infinite()) e.setItemStack(used.clone()); // Eimer bleibt gefüllt (inkl. Ablaufzeit/Name)
    }

    /** Squizyy Timber: fällt den ganzen Baum (zusammenhängende Stämme + optional natürliche Blätter). */
    private void fell(BlockBreakEvent e, Player p, ItemStack hand, ToolManager.Tool tool) {
        Block origin = e.getBlock();
        if (!Tag.LOGS.isTagged(origin.getType())) return;
        int cap = tool.maxBlocks();
        if (hand.getItemMeta() instanceof Damageable dm) cap = Math.min(cap, Math.max(1, hand.getType().getMaxDurability() - dm.getDamage()));

        Set<Block> logs = new LinkedHashSet<>();
        Deque<Block> queue = new ArrayDeque<>();
        logs.add(origin);
        queue.add(origin);
        while (!queue.isEmpty() && logs.size() < cap) {
            Block b = queue.poll();
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dy == 0 && dz == 0) continue;
                Block n = b.getRelative(dx, dy, dz);
                if (logs.size() >= cap || logs.contains(n) || !Tag.LOGS.isTagged(n.getType())) continue;
                if (Math.abs(n.getX() - origin.getX()) > 10 || Math.abs(n.getZ() - origin.getZ()) > 10) continue;
                if (n.getY() < origin.getY() || n.getY() - origin.getY() > 60) continue; // nur nach oben, nie Nachbarbäume unterhalb
                logs.add(n);
                queue.add(n);
            }
        }
        // Natürliche Blätter (nicht vom Spieler gesetzt) in der Nähe der Stämme
        Set<Block> leaves = new LinkedHashSet<>();
        for (Block b : logs) {
            for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 2; dy++) for (int dz = -2; dz <= 2; dz++) {
                Block n = b.getRelative(dx, dy, dz);
                if (leaves.size() < 400 && Tag.LEAVES.isTagged(n.getType()) && n.getBlockData() instanceof Leaves lv && !lv.isPersistent()) leaves.add(n);
            }
        }
        if (tool.requireLeaves() && leaves.isEmpty()) return; // kein Baum (z. B. Holzhaus): normal 1 Block abbauen

        int broken = 0;
        processing.add(p.getUniqueId());
        try {
            for (Block b : logs) {
                if (b.equals(origin)) continue;
                BlockBreakEvent ev = new BlockBreakEvent(b, p);
                Bukkit.getPluginManager().callEvent(ev);
                if (ev.isCancelled()) continue;
                if (ev.isDropItems()) dropBlock(p, b, hand, tool); else b.setType(Material.AIR);
                broken++;
            }
            if (tool.leaves()) {
                for (Block b : leaves) {
                    BlockBreakEvent ev = new BlockBreakEvent(b, p);
                    Bukkit.getPluginManager().callEvent(ev);
                    if (ev.isCancelled()) continue;
                    if (ev.isDropItems()) dropBlock(p, b, hand, tool); else b.setType(Material.AIR);
                }
            }
        } finally {
            processing.remove(p.getUniqueId());
        }
        if (broken > 0) damage(p, hand, broken);
    }

    private void damage(Player p, ItemStack hand, int blocks) {
        ItemMeta meta = hand.getItemMeta();
        if (!(meta instanceof Damageable d)) return;
        int unb = hand.getEnchantmentLevel(Enchantment.UNBREAKING);
        int dmg = 0;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < blocks; i++) if (unb == 0 || rnd.nextInt(unb + 1) == 0) dmg++;
        d.setDamage(d.getDamage() + dmg);
        if (d.getDamage() >= hand.getType().getMaxDurability()) {
            p.getInventory().setItemInMainHand(null);
            p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 1f);
        } else {
            hand.setItemMeta(d);
        }
    }
}
