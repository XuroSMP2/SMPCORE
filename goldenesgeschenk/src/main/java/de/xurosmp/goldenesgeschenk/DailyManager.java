package de.xurosmp.goldenesgeschenk;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/** Goldenes Geschenk gefunden = taeglich N Crates nach Wahl (Menue). Daten in players.yml. */
public final class DailyManager implements Listener {
    private final GoldenesGeschenk plugin;
    private final File file;
    private YamlConfiguration data = new YamlConfiguration();

    private static final class Holder implements InventoryHolder {
        final Map<Integer, String> slots = new HashMap<>();
        Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    public DailyManager(GoldenesGeschenk plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "players.yml");
    }

    public void load() { data = YamlConfiguration.loadConfiguration(file); }

    private void save() {
        try { data.save(file); } catch (IOException e) { plugin.getLogger().warning("players.yml konnte nicht gespeichert werden: " + e.getMessage()); }
    }

    public int picksPerDay() { return Math.max(1, plugin.getConfig().getInt("daily.picks-per-day", 2)); }

    private long today() {
        ZoneId z;
        try { z = ZoneId.of(plugin.getConfig().getString("daily.timezone", "Europe/Berlin")); } catch (Exception e) { z = ZoneId.of("Europe/Berlin"); }
        return LocalDate.now(z).toEpochDay();
    }

    // ------------------------------------------------------------ Freischaltung
    public void unlock(Player p) { unlock(p.getUniqueId()); }

    public void unlock(UUID id) {
        int days = plugin.getConfig().getInt("daily.unlock-days", 0);
        String base = id + ".";
        long now = System.currentTimeMillis();
        long old = data.getLong(base + "until", 0);
        data.set(base + "unlocked", true);
        data.set(base + "until", days > 0 ? Math.max(now, old) + days * 86_400_000L : 0L);
        save();
    }

    public void lock(UUID id) { data.set(id.toString(), null); save(); }

    public boolean isUnlocked(UUID id) {
        String base = id + ".";
        if (!data.getBoolean(base + "unlocked", false)) return false;
        long until = data.getLong(base + "until", 0);
        return until == 0 || System.currentTimeMillis() < until;
    }

    public int left(UUID id) {
        String base = id + ".";
        if (data.getLong(base + "day", -1) != today()) return picksPerDay();
        return Math.max(0, picksPerDay() - data.getInt(base + "used", 0));
    }

    // ------------------------------------------------------------ Menue
    public void open(Player p) {
        Messages m = plugin.messages();
        if (!isUnlocked(p.getUniqueId())) {
            boolean was = data.getBoolean(p.getUniqueId() + ".unlocked", false);
            m.send(p, was ? "daily-expired" : "daily-locked");
            return;
        }
        ConfigurationSection cs = plugin.getConfig().getConfigurationSection("daily.crates");
        Holder h = new Holder();
        int size = 27;
        h.inv = Bukkit.createInventory(h, size, m.c("daily-title"));
        ItemStack pane = named(Material.BLACK_STAINED_GLASS_PANE, Component.text(" "), List.of());
        for (int i = 0; i < size; i++) h.inv.setItem(i, pane);
        int picks = picksPerDay(), left = left(p.getUniqueId());
        h.inv.setItem(4, named(Material.NETHER_STAR, m.c("daily-info-name", "left", left, "picks", picks), List.of(m.c("daily-info-lore"), m.c("daily-info-lore2"))));
        if (cs != null) {
            List<String> ids = new ArrayList<>(cs.getKeys(false));
            int n = Math.min(ids.size(), 9);
            int start = 9 + (9 - n) / 2;
            for (int i = 0; i < n; i++) {
                String id = ids.get(i);
                ConfigurationSection c = cs.getConfigurationSection(id);
                if (c == null) continue;
                Material mat = Material.matchMaterial(c.getString("icon", "CHEST"));
                if (mat == null || !mat.isItem()) mat = Material.CHEST;
                int slot = start + i;
                h.slots.put(slot, id);
                h.inv.setItem(slot, named(mat, Messages.MM.deserialize(c.getString("name", id)), List.of()));
            }
        }
        p.openInventory(h.inv);
    }

    private ItemStack named(Material mat, Component name, List<Component> lore) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(name.decoration(TextDecoration.ITALIC, false));
        List<Component> l = new ArrayList<>();
        for (Component c : lore) l.add(c.decoration(TextDecoration.ITALIC, false));
        if (!l.isEmpty()) meta.lore(l);
        it.setItemMeta(meta);
        return it;
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        String crate = h.slots.get(e.getSlot());
        if (crate == null) return;
        pick(p, crate);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    private void pick(Player p, String crateId) {
        Messages m = plugin.messages();
        UUID id = p.getUniqueId();
        if (!isUnlocked(id)) { p.closeInventory(); m.send(p, "daily-locked"); return; }
        int picks = picksPerDay();
        if (left(id) <= 0) { p.closeInventory(); m.send(p, "daily-none-left", "picks", picks); return; }
        ConfigurationSection c = plugin.getConfig().getConfigurationSection("daily.crates." + crateId);
        if (c == null) return;
        // Erst zaehlen, dann geben -> kein Doppelklick-Exploit
        String base = id + ".";
        if (data.getLong(base + "day", -1) != today()) { data.set(base + "day", today()); data.set(base + "used", 0); }
        data.set(base + "used", data.getInt(base + "used", 0) + 1);
        save();
        String cmd = plugin.getConfig().getString("daily.give-command", "crate give %player% %crate% 1");
        boolean ok = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()).replace("%crate%", crateId));
        if (!ok) {
            data.set(base + "used", Math.max(0, data.getInt(base + "used", 1) - 1));
            save();
            m.send(p, "daily-failed");
            plugin.getLogger().warning("daily.give-command fehlgeschlagen fuer " + p.getName() + " / " + crateId);
            return;
        }
        p.playSound(p.getLocation(), "minecraft:entity.player.levelup", org.bukkit.SoundCategory.MASTER, 1f, 1.3f);
        m.send(p, "daily-picked", "crate", c.getString("name", crateId), "left", left(id));
        open(p);   // Menue aktualisieren
    }
}
