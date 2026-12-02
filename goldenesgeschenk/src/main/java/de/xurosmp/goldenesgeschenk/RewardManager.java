package de.xurosmp.goldenesgeschenk;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** Laedt Belohnungen aus der Config, wuerfelt Seltenheit + Belohnung und uebergibt sie. */
public final class RewardManager {
    public record Grant(Reward reward, double money, String amountText, boolean inventoryFull) { }

    private final GoldenesGeschenk plugin;
    private final Map<String, Reward> rewards = new LinkedHashMap<>();
    private final EnumMap<Rarity, List<Reward>> byRarity = new EnumMap<>(Rarity.class);
    private int warnings;

    public RewardManager(GoldenesGeschenk plugin) { this.plugin = plugin; }

    public int warnings() { return warnings; }
    public Collection<Reward> all() { return rewards.values(); }
    public Reward get(String id) { return id == null ? null : rewards.get(id.toLowerCase(Locale.ROOT)); }
    public List<Reward> list(Rarity r) { return byRarity.getOrDefault(r, List.of()); }
    public int count(Rarity r) { return byRarity.getOrDefault(r, List.of()).size(); }

    private void warn(String msg) { warnings++; plugin.getLogger().warning(msg); }

    public void load() {
        rewards.clear(); byRarity.clear(); warnings = 0;
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("rewards");
        if (s == null) { warn("Abschnitt 'rewards' fehlt in der config.yml"); return; }
        for (String id : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(id);
            if (c == null) continue;
            Reward r = new Reward(id.toLowerCase(Locale.ROOT));
            try { r.type = Reward.Type.valueOf(c.getString("type", "").toUpperCase(Locale.ROOT)); }
            catch (IllegalArgumentException e) { warn("Belohnung " + id + ": unbekannter type"); continue; }
            r.rarity = Rarity.fromId(c.getString("rarity", ""));
            if (r.rarity == null) { warn("Belohnung " + id + ": unbekannte rarity"); continue; }
            r.weight = Math.max(0, c.getDouble("weight", 1));
            r.display = c.getString("name", id);
            Material ic = Material.matchMaterial(c.getString("icon", ""));
            if (ic != null && ic.isItem() && !ic.isAir()) r.icon = ic;
            switch (r.type) {
                case MONEY -> {
                    r.min = c.getDouble("min", 100);
                    r.max = Math.max(r.min, c.getDouble("max", r.min));
                    r.step = Math.max(0.01, c.getDouble("step", 1));
                }
                case SPAWNER -> {
                    try { r.mob = EntityType.valueOf(c.getString("mob", "").toUpperCase(Locale.ROOT)); }
                    catch (IllegalArgumentException e) { warn("Belohnung " + id + ": unbekannter mob"); continue; }
                }
                case ITEM -> {
                    r.material = Material.matchMaterial(c.getString("material", ""));
                    if (r.material == null || r.material.isAir() || !r.material.isItem()) { warn("Belohnung " + id + ": ungueltiges material"); continue; }
                    r.amount = Math.max(1, Math.min(64, c.getInt("amount", 1)));
                    r.lore = c.getStringList("lore");
                    ConfigurationSection en = c.getConfigurationSection("enchants");
                    if (en != null) for (String k : en.getKeys(false)) r.enchants.put(k, en.getInt(k, 1));
                }
                case GIFT -> { }
                case COMMAND -> {
                    r.commands = c.getStringList("commands");
                    if (r.commands.isEmpty()) { warn("Belohnung " + id + ": keine commands"); continue; }
                }
            }
            rewards.put(r.id, r);
            byRarity.computeIfAbsent(r.rarity, k -> new ArrayList<>()).add(r);
        }
    }

    // ------------------------------------------------------------ Wuerfeln
    public double rarityWeight(Rarity r) { return plugin.getConfig().getDouble("rarities." + r.id() + ".weight", 0); }

    /** Prozentwert einer Stufe unter den Stufen, die Belohnungen haben. */
    public double percent(Rarity r) {
        double total = 0;
        for (Rarity x : Rarity.values()) if (count(x) > 0) total += rarityWeight(x);
        return total <= 0 || count(r) == 0 ? 0 : rarityWeight(r) / total * 100.0;
    }

    public Reward roll() {
        double total = 0;
        for (Rarity x : Rarity.values()) if (count(x) > 0) total += rarityWeight(x);
        if (total <= 0) return null;
        double v = ThreadLocalRandom.current().nextDouble() * total;
        Rarity pick = null;
        for (Rarity x : Rarity.values()) {
            if (count(x) == 0) continue;
            pick = x;
            v -= rarityWeight(x);
            if (v < 0) break;
        }
        return pick == null ? null : rollIn(pick);
    }

    private Reward rollIn(Rarity r) {
        List<Reward> l = byRarity.get(r);
        if (l == null || l.isEmpty()) return null;
        double total = 0;
        for (Reward x : l) total += x.weight;
        if (total <= 0) return l.get(ThreadLocalRandom.current().nextInt(l.size()));
        double v = ThreadLocalRandom.current().nextDouble() * total;
        Reward last = l.get(0);
        for (Reward x : l) {
            last = x;
            v -= x.weight;
            if (v < 0) break;
        }
        return last;
    }

    // ------------------------------------------------------------ Uebergabe
    public Grant grant(Player p, Reward r) {
        double money = 0;
        String amountText = "";
        boolean full = false;
        switch (r.type) {
            case MONEY -> {
                double raw = r.min + ThreadLocalRandom.current().nextDouble() * (r.max - r.min);
                money = Math.max(r.step, Math.round(raw / r.step) * r.step);
                plugin.economy().give(p, money);
                amountText = Effects.fmtMoney(money);
            }
            case SPAWNER -> {
                if (plugin.getConfig().getBoolean("spawner.use-smpcore", true) && Bukkit.getPluginManager().isPluginEnabled("SMPCore")) {
                    // Smart-Spawner aus SMPCore (Loot ohne echte Mobs, stapelbar) - gleiches Design wie im Shop
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "spawner give " + p.getName() + " " + r.mob.name() + " 1");
                } else {
                    ItemStack it = plugin.spawners().create(r.mob, r.display, List.of("<gray>Aus dem Goldenen Geschenk", "<dark_gray>Echt & einmalig (signiert)"));
                    full = give(p, it);
                }
            }
            case ITEM -> {
                ItemStack it = new ItemStack(r.material, r.amount);
                ItemMeta m = it.getItemMeta();
                if (m != null) {
                    if (!r.lore.isEmpty()) {
                        List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
                        for (String l : r.lore) lore.add(Messages.MM.deserialize(l).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
                        m.lore(lore);
                    }
                    for (Map.Entry<String, Integer> e : r.enchants.entrySet()) {
                        Enchantment en = Enchantment.getByKey(NamespacedKey.minecraft(e.getKey().toLowerCase(Locale.ROOT)));
                        if (en != null) m.addEnchant(en, e.getValue(), true);
                    }
                    it.setItemMeta(m);
                }
                full = give(p, it);
            }
            case GIFT -> plugin.daily().unlock(p);
            case COMMAND -> {
                for (String cmd : r.commands)
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()));
            }
        }
        return new Grant(r, money, amountText, full);
    }

    private boolean give(Player p, ItemStack it) {
        Map<Integer, ItemStack> left = p.getInventory().addItem(it);
        for (ItemStack rest : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), rest);
        return !left.isEmpty();
    }
}
