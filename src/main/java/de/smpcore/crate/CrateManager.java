package de.smpcore.crate;

import de.smpcore.SMPCore;
import de.smpcore.data.PlayerData;
import de.smpcore.gui.CrateMenus;
import de.smpcore.util.Items;
import de.smpcore.util.Msg;
import de.smpcore.util.Num;
import de.smpcore.util.Persist;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public final class CrateManager {
    public record Reward(String type, ItemStack icon, double weight, double amount, String command, ItemStack give, String label) {
        public Reward withWeight(double w) {
            return new Reward(type, icon, Math.max(0.01, w), amount, command, give, label);
        }
    }

    public static final class Crate {
        public final String id;
        public String name, keyName;
        public String mode = "RANDOM"; // RANDOM = Zufall, CHOOSE = Spieler wählt selbst
        public Material icon;
        public final List<Reward> rewards = new ArrayList<>();
        public double total;

        public Crate(String id, String name, String keyName, Material icon) {
            this.id = id; this.name = name; this.keyName = keyName; this.icon = icon;
        }

        public void recalc() { total = rewards.stream().mapToDouble(Reward::weight).sum(); }

        public double chance(Reward r) { return total <= 0 ? 0 : r.weight() / total * 100.0; }

        public Reward pick() {
            double r = ThreadLocalRandom.current().nextDouble() * total;
            for (Reward x : rewards) {
                r -= x.weight();
                if (r < 0) return x;
            }
            return rewards.get(rewards.size() - 1);
        }
    }

    private final SMPCore plugin;
    private final File file;
    private final Map<String, Crate> crates = new LinkedHashMap<>();

    public CrateManager(SMPCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "crates.yml");
    }

    // ---------- Reward-Fabriken (auch für den Editor) ----------
    public static Reward money(double amount, double chance) {
        String label = "$" + Num.format(amount);
        return new Reward("MONEY", Items.make(Material.GOLD_INGOT, "<gold>" + label), chance, amount, null, null, label);
    }

    public static Reward crystals(long amount, double chance) {
        String label = Num.format(amount) + " Stars";
        return new Reward("CRYSTALS", Items.make(Material.AMETHYST_SHARD, "<light_purple>" + label), chance, amount, null, null, label);
    }

    public static Reward item(ItemStack give, double chance) {
        String label = give.getAmount() + "x " + Items.pretty(give.getType());
        return new Reward("ITEM", give.clone(), chance, give.getAmount(), null, give.clone(), label);
    }

    // ---------- Laden / Speichern ----------
    public void load() {
        crates.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection cs = y.getConfigurationSection("crates");
        if (cs == null) return;
        for (String id : cs.getKeys(false)) {
            ConfigurationSection c = cs.getConfigurationSection(id);
            if (c == null) continue;
            Material icon = Material.matchMaterial(c.getString("icon", "CHEST"));
            Crate crate = new Crate(id.toLowerCase(Locale.ROOT), c.getString("name", id),
                    c.getString("key-name", "<white>" + id + " Key"), icon == null ? Material.CHEST : icon);
            crate.mode = c.getString("mode", "RANDOM").toUpperCase(Locale.ROOT);
            for (Map<?, ?> m : c.getMapList("rewards")) {
                Reward r = parseReward(m);
                if (r != null) crate.rewards.add(r);
            }
            if (crate.rewards.isEmpty()) {
                plugin.getLogger().warning("Crate '" + id + "' hat keine gültigen Rewards.");
                continue;
            }
            crate.recalc();
            crates.put(crate.id, crate);
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Crate c : crates.values()) {
            String b = "crates." + c.id + ".";
            y.set(b + "name", c.name);
            y.set(b + "key-name", c.keyName);
            y.set(b + "icon", c.icon.name());
            y.set(b + "mode", c.mode);
            List<Map<String, Object>> list = new ArrayList<>();
            for (Reward r : c.rewards) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("type", r.type());
                m.put("chance", r.weight());
                switch (r.type()) {
                    case "ITEM" -> m.put("item", Items.encode(r.give()));
                    case "COMMAND" -> {
                        m.put("command", r.command());
                        m.put("icon", r.icon().getType().name());
                        m.put("name", r.label());
                    }
                    default -> m.put("amount", r.amount());
                }
                list.add(m);
            }
            y.set(b + "rewards", list);
        }
        Persist.write(plugin, file, y.saveToString(), true);
    }

    private static String str(Map<?, ?> m, String k, String def) {
        Object o = m.get(k);
        return o == null ? def : String.valueOf(o);
    }
    private static double num(Object o) { return o instanceof Number n ? n.doubleValue() : 0; }

    private Reward parseReward(Map<?, ?> m) {
        String type = str(m, "type", "ITEM").toUpperCase(Locale.ROOT);
        double chance = num(m.get("chance"));
        if (chance <= 0) return null;
        double amount = num(m.get("amount"));
        if (amount <= 0) amount = 1;
        String custom = m.get("name") == null ? null : String.valueOf(m.get("name"));
        if (type.equals("ITEM")) {
            ItemStack give;
            String enc = m.get("item") == null ? null : String.valueOf(m.get("item"));
            if (enc != null) {
                try { give = Items.decode(enc); } catch (Exception ex) { return null; }
            } else {
                Material mt = Material.matchMaterial(str(m, "material", "STONE"));
                if (mt == null || !mt.isItem()) return null;
                give = new ItemStack(mt, (int) amount);
                if (custom != null) give = Items.named(give, custom);
            }
            if (plugin.getConfig().getStringList("shop-blacklist").contains(give.getType().name())) {
                plugin.getLogger().warning("Crate: " + give.getType() + " steht auf der Blacklist und wird übersprungen.");
                return null;
            }
            String label = custom != null ? custom : give.getAmount() + "x " + Items.pretty(give.getType());
            return new Reward(type, give.clone(), chance, give.getAmount(), null, give, label);
        }
        if (type.equals("MONEY")) return money(amount, chance);
        if (type.equals("CRYSTALS")) return crystals((long) amount, chance);
        if (type.equals("COMMAND")) {
            String cmd = str(m, "command", null);
            if (cmd == null) return null;
            Material mt = Material.matchMaterial(str(m, "icon", "PAPER"));
            String label = custom != null ? custom : cmd;
            return new Reward(type, Items.make(mt == null ? Material.PAPER : mt, label), chance, amount, cmd, null, label);
        }
        return null;
    }

    // ---------- Crate-Verwaltung ----------
    public Collection<Crate> all() { return crates.values(); }
    public Crate get(String id) { return id == null ? null : crates.get(id.toLowerCase(Locale.ROOT)); }

    public Crate create(String id) {
        String k = id.toLowerCase(Locale.ROOT);
        if (crates.containsKey(k)) return null;
        Crate c = new Crate(k, "<white><bold>" + id + " Crate", "<white>" + id + " Key", Material.CHEST);
        c.rewards.add(money(1000, 10));
        c.recalc();
        crates.put(k, c);
        save();
        return c;
    }

    public boolean delete(String id) {
        Crate c = crates.remove(id.toLowerCase(Locale.ROOT));
        if (c == null) return false;
        plugin.data().removeCratesOf(c.id);
        plugin.data().save(true);
        save();
        return true;
    }

    // ---------- Keys ----------
    public int keys(UUID id, String crate) {
        PlayerData d = plugin.data().get(id);
        return d == null ? 0 : d.keys.getOrDefault(crate.toLowerCase(Locale.ROOT), 0);
    }

    public void addKeys(UUID id, String crate, int amount) {
        PlayerData d = plugin.data().get(id);
        if (d == null) return;
        String k = crate.toLowerCase(Locale.ROOT);
        int n = Math.max(0, d.keys.getOrDefault(k, 0) + amount);
        if (n == 0) d.keys.remove(k);
        else d.keys.put(k, n);
    }

    // ---------- Öffnen ----------
    public void open(Player p, Crate c) {
        if (keys(p.getUniqueId(), c.id) <= 0) {
            Msg.error(p, "Du hast keinen Key für diese Crate! Keys gibt es im Stars-Shop (/crystalshop).");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        if (c.mode.equals("CHOOSE")) {
            new CrateMenus.Choose(p, c).open();
            return;
        }
        addKeys(p.getUniqueId(), c.id, -1);
        Reward r = c.pick();
        give(p, r);
        new CrateMenus.Roll(p, c, r).start();
    }

    /** CHOOSE-Modus: Spieler hat sich einen Reward ausgesucht. */
    public void claim(Player p, Crate c, Reward r) {
        if (keys(p.getUniqueId(), c.id) <= 0) { Msg.error(p, "Du hast keinen Key mehr."); return; }
        addKeys(p.getUniqueId(), c.id, -1);
        give(p, r);
        Msg.send(p, "<green>Du hast gewählt: <white>" + r.label());
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
    }

    public void give(Player p, Reward r) {
        switch (r.type()) {
            case "ITEM" -> p.getInventory().addItem(r.give().clone())
                    .values().forEach(i -> p.getWorld().dropItemNaturally(p.getLocation(), i));
            case "MONEY" -> plugin.economy().add(p.getUniqueId(), r.amount());
            case "CRYSTALS" -> plugin.economy().addCrystals(p.getUniqueId(), (long) r.amount());
            case "COMMAND" -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), r.command().replace("%player%", p.getName()));
            default -> { }
        }
    }

    // ---------- Design der Crate-Blöcke: Doppelhelix in Crate-Farbe + schwebender Titel ----------
    private final Map<String, UUID> holos = new HashMap<>();
    private int tick;

    /** Farbe einer Crate (nach ID, sonst Squizyy-Lila). */
    public static Color themeColor(String id) {
        return switch (id.toLowerCase(Locale.ROOT)) {
            case "common" -> Color.fromRGB(0x4ADE80);
            case "rare" -> Color.fromRGB(0x38BDF8);
            case "epic" -> Color.fromRGB(0xA855F7);
            case "legendary" -> Color.fromRGB(0xFBBF24);
            case "mythic" -> Color.fromRGB(0xFB923C);
            case "special" -> Color.fromRGB(0xE879F9);
            case "choose" -> Color.fromRGB(0xFDE047);
            default -> Color.fromRGB(0xB14BFF);
        };
    }

    /** Seltenheit nach Gewinnchance in % (für Animation und Vorschau). */
    public static String rarityName(double chance) {
        return chance <= 1 ? "<gold>Mythisch" : chance <= 3 ? "<light_purple>Legendär" : chance <= 8 ? "<dark_purple>Episch"
                : chance <= 20 ? "<aqua>Selten" : "<gray>Gewöhnlich";
    }

    public static Material rarityPane(double chance) {
        return chance <= 1 ? Material.ORANGE_STAINED_GLASS_PANE : chance <= 3 ? Material.MAGENTA_STAINED_GLASS_PANE
                : chance <= 8 ? Material.PURPLE_STAINED_GLASS_PANE : chance <= 20 ? Material.LIGHT_BLUE_STAINED_GLASS_PANE
                : Material.GRAY_STAINED_GLASS_PANE;
    }

    public void startParticles() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            tick += 2;
            boolean holoPass = tick % 100 == 2 || tick == 2;
            boolean holoOn = plugin.getConfig().getBoolean("crates.hologram", true);
            Set<String> alive = new HashSet<>();
            for (Map.Entry<String, String> en : new ArrayList<>(plugin.data().crateBlocks().entrySet())) {
                String[] s = en.getKey().split(";");
                if (s.length < 4) continue;
                World w = Bukkit.getWorld(s[0]);
                if (w == null) continue;
                try {
                    int x = Integer.parseInt(s[1]), y = Integer.parseInt(s[2]), z = Integer.parseInt(s[3]);
                    if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                    alive.add(en.getKey());
                    Location base = new Location(w, x + 0.5, y + 1.0, z + 0.5);
                    if (w.getNearbyPlayers(base, 32).isEmpty()) continue;
                    Color col = themeColor(en.getValue());
                    Particle.DustOptions dust = new Particle.DustOptions(col, 1.1f);
                    double h = (tick % 50) / 50.0 * 1.7;
                    for (int i = 0; i < 2; i++) {
                        double a = tick * 0.16 + i * Math.PI;
                        w.spawnParticle(Particle.DUST, base.getX() + Math.cos(a) * 0.75, base.getY() + h, base.getZ() + Math.sin(a) * 0.75, 1, 0, 0, 0, 0, dust);
                    }
                    if (tick % 10 == 0)
                        for (int i = 0; i < 12; i++) {
                            double a = i * Math.PI / 6;
                            w.spawnParticle(Particle.DUST, base.getX() + Math.cos(a) * 0.62, base.getY() + 0.05, base.getZ() + Math.sin(a) * 0.62, 1, 0, 0, 0, 0,
                                    new Particle.DustOptions(Color.fromRGB(0xFFC83D), 0.8f));
                        }
                    if (tick % 20 == 0) w.spawnParticle(Particle.END_ROD, base.getX(), base.getY() + 1.9, base.getZ(), 2, 0.2, 0.15, 0.2, 0.01);
                    if (holoPass && holoOn) hologram(en.getKey(), en.getValue(), base.clone().add(0, 1.55, 0));
                } catch (NumberFormatException ignored) { }
            }
            if (holoPass || !holoOn) {
                Iterator<Map.Entry<String, UUID>> it = holos.entrySet().iterator();
                while (it.hasNext()) {
                    Map.Entry<String, UUID> h = it.next();
                    if (holoOn && alive.contains(h.getKey())) continue;
                    Entity e = Bukkit.getEntity(h.getValue());
                    if (e != null) e.remove();
                    it.remove();
                }
            }
        }, 40L, 2L);
    }

    private void hologram(String key, String crateId, Location at) {
        Crate c = crates.get(crateId.toLowerCase(Locale.ROOT));
        if (c == null) return;
        net.kyori.adventure.text.Component text = Msg.c(c.name + "\n<dark_gray>━━━━━━━━━━\n<gray>Rechtsklick: <yellow>Öffnen\n<gray>Linksklick: <yellow>Vorschau");
        UUID id = holos.get(key);
        Entity e = id == null ? null : Bukkit.getEntity(id);
        if (e instanceof TextDisplay td && td.isValid()) { td.text(text); return; }
        TextDisplay td = at.getWorld().spawn(at, TextDisplay.class, d -> {
            d.text(text);
            d.setBillboard(Display.Billboard.CENTER);
            d.setBackgroundColor(Color.fromARGB(110, 8, 3, 19));
            d.setShadowed(true);
            d.setPersistent(false);
            d.setAlignment(TextDisplay.TextAlignment.CENTER);
            d.setViewRange(0.6f);
        });
        holos.put(key, td.getUniqueId());
    }

    public void shutdown() {
        for (UUID id : holos.values()) { Entity e = Bukkit.getEntity(id); if (e != null) e.remove(); }
        holos.clear();
    }
}
