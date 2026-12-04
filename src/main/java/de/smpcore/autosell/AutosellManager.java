package de.smpcore.autosell;

import de.smpcore.SMPCore;
import de.smpcore.economy.EconomyManager;
import de.smpcore.util.Msg;
import de.smpcore.util.Persist;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.util.*;

/** Autosell-Kiste: Alles Verkaufbare, das hineingelegt wird, wird automatisch an den Besitzer verkauft. */
public final class AutosellManager implements Listener {
    private final SMPCore plugin;
    private final File file;
    private final NamespacedKey key;
    /** "welt;x;y;z" -> Besitzer */
    private final Map<String, UUID> chests = new HashMap<>();
    private int task = -1;

    public AutosellManager(SMPCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "autosell.yml");
        this.key = new NamespacedKey(plugin, "autosell_chest");
    }

    private static String k(Block b) { return b.getWorld().getName() + ";" + b.getX() + ";" + b.getY() + ";" + b.getZ(); }

    // ---------- Item ----------
    public ItemStack create(int amount) {
        ItemStack it = new ItemStack(Material.CHEST, Math.max(1, amount));
        ItemMeta m = it.getItemMeta();
        m.displayName(Msg.item("<green><bold>Autosell-Kiste"));
        m.lore(List.of(
                Msg.item("<gray>Items, die du hineinlegst, werden"),
                Msg.item("<gray>automatisch für <gold>Coins <gray>verkauft."),
                Msg.item("<dark_gray>Hoppers funktionieren auch.")));
        m.setEnchantmentGlintOverride(true);
        m.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(m);
        return it;
    }

    public boolean isItem(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    public boolean isAutosell(Block b) { return b != null && chests.containsKey(k(b)); }

    // ---------- Daten ----------
    public void load() {
        chests.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("chests");
        if (s == null) return;
        for (String id : s.getKeys(false)) {
            try { chests.put(s.getString(id + ".loc", ""), UUID.fromString(s.getString(id + ".owner", ""))); }
            catch (IllegalArgumentException ignored) {}
        }
    }

    public void save(boolean async) {
        YamlConfiguration y = new YamlConfiguration();
        int i = 0;
        for (Map.Entry<String, UUID> e : chests.entrySet()) {
            y.set("chests." + i + ".loc", e.getKey());
            y.set("chests." + i + ".owner", e.getValue().toString());
            i++;
        }
        Persist.write(plugin, file, y.saveToString(), async);
    }

    public void start() {
        stop();
        int sec = Math.max(1, plugin.getConfig().getInt("autosell.interval-seconds", 5));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::sweep, 40L, sec * 20L).getTaskId();
    }

    public void stop() {
        if (task != -1) Bukkit.getScheduler().cancelTask(task);
        task = -1;
    }

    // ---------- Verkaufen ----------
    private Block block(String loc) {
        String[] p = loc.split(";");
        if (p.length != 4) return null;
        World w = Bukkit.getWorld(p[0]);
        if (w == null) return null;
        try {
            int x = Integer.parseInt(p[1]), y = Integer.parseInt(p[2]), z = Integer.parseInt(p[3]);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) return null;
            return w.getBlockAt(x, y, z);
        } catch (NumberFormatException e) { return null; }
    }

    private void sweep() {
        Map<UUID, double[]> sums = new HashMap<>();
        boolean dirty = false;
        for (Iterator<Map.Entry<String, UUID>> it = chests.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, UUID> e = it.next();
            Block b = block(e.getKey());
            if (b == null) continue;
            if (b.getType() != Material.CHEST) { it.remove(); dirty = true; continue; }
            double[] r = sell(b, e.getValue());
            if (r[0] > 0) {
                double[] s = sums.computeIfAbsent(e.getValue(), u -> new double[2]);
                s[0] += r[0]; s[1] += r[1];
            }
        }
        if (dirty) save(true);
        notifyOwners(sums);
    }

    private void notifyOwners(Map<UUID, double[]> sums) {
        for (Map.Entry<UUID, double[]> e : sums.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) continue;
            p.sendActionBar(Msg.c("<green>Autosell: <white>" + (int) e.getValue()[1] + " Items <gray>→ <gold>" + EconomyManager.fmt(e.getValue()[0])));
            plugin.battlePass().addProgress(p, "SELL", null, (long) e.getValue()[0]);
        }
    }

    /** @return {Summe, Anzahl} */
    private double[] sell(Block b, UUID owner) {
        if (!(b.getState() instanceof Chest c)) return new double[2];
        Inventory inv = c.getInventory();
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
        if (total > 0) plugin.economy().add(owner, total);
        return new double[]{total, count};
    }

    private void sellNow(Block b) {
        UUID owner = chests.get(k(b));
        if (owner == null || b.getType() != Material.CHEST) return;
        double[] r = sell(b, owner);
        if (r[0] > 0) notifyOwners(Map.of(owner, r));
    }

    // ---------- Events ----------
    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Block b = e.getBlockPlaced();
        boolean mine = isItem(e.getItemInHand());
        if (b.getType() != Material.CHEST && b.getType() != Material.TRAPPED_CHEST) return;
        for (BlockFace f : SIDES) {
            Block n = b.getRelative(f);
            boolean nChest = n.getType() == Material.CHEST || n.getType() == Material.TRAPPED_CHEST;
            if (!nChest) continue;
            if (mine || isAutosell(n)) {
                e.setCancelled(true);
                Msg.error(e.getPlayer(), "Neben einer Autosell-Kiste darf keine andere Kiste stehen.");
                return;
            }
        }
        if (!mine) return;
        if (b.getType() != Material.CHEST) return;
        chests.put(k(b), e.getPlayer().getUniqueId());
        save(true);
        Msg.ok(e.getPlayer(), "Autosell-Kiste platziert. Alles Verkaufbare darin wird automatisch verkauft.");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        UUID owner = chests.get(k(b));
        if (owner == null) return;
        Player p = e.getPlayer();
        if (!owner.equals(p.getUniqueId()) && !p.hasPermission("smpcore.admin")) {
            e.setCancelled(true);
            Msg.error(p, "Das ist nicht deine Autosell-Kiste.");
            return;
        }
        chests.remove(k(b));
        save(true);
        e.setDropItems(false);
        b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.5, 0.5), create(1));
    }

    @EventHandler(ignoreCancelled = true)
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Chest c && isAutosell(c.getBlock())) sellNow(c.getBlock());
    }

    @EventHandler(ignoreCancelled = true)
    public void onHopper(InventoryMoveItemEvent e) {
        if (e.getDestination().getHolder() instanceof Chest c && isAutosell(c.getBlock())) {
            Block b = c.getBlock();
            Bukkit.getScheduler().runTask(plugin, () -> sellNow(b));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) { e.blockList().removeIf(this::isAutosell); }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) { e.blockList().removeIf(this::isAutosell); }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) { if (isAutosell(e.getBlock())) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        for (Block b : e.getBlocks()) if (isAutosell(b)) { e.setCancelled(true); return; }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        for (Block b : e.getBlocks()) if (isAutosell(b)) { e.setCancelled(true); return; }
    }
}
