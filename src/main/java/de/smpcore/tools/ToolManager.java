package de.smpcore.tools;

import de.smpcore.SMPCore;
import de.smpcore.util.Msg;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.util.*;

/** Spezial-Tools (Squizyy Quake, Squizyy Titan ...), die NxN Blöcke auf einmal abbauen. */
public final class ToolManager {
    public record Tool(String id, Material material, String name, List<String> lore, int size, Map<String, Integer> enchants, int model,
                       String mode, int maxBlocks, boolean leaves, boolean requireLeaves, String equipment, String trimPattern, String trimMaterial, int uses,
                       boolean smelt, boolean magnet, boolean vein, int fortune) {
        public boolean multi() { return "multi".equals(mode); }
        public boolean sell() { return "sell".equals(mode); }
        public boolean tree() { return "tree".equals(mode); }
        public boolean infinite() { return "infinite".equals(mode); }
    }

    private final SMPCore plugin;
    private final Map<String, Tool> tools = new LinkedHashMap<>();
    private final NamespacedKey key;
    private final NamespacedKey expKey;
    private final NamespacedKey usesKey;
    private final NamespacedKey modeKey;
    private Map<Material, Material> smeltMap;

    public ToolManager(SMPCore plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "tool_id");
        this.expKey = new NamespacedKey(plugin, "tool_expires");
        this.usesKey = new NamespacedKey(plugin, "tool_uses");
        this.modeKey = new NamespacedKey(plugin, "tool_mode");
    }

    public void load() {
        tools.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "tools.yml"));
        ConfigurationSection s = y.getConfigurationSection("tools");
        if (s == null) return;
        for (String id : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(id);
            if (c == null) continue;
            Material m = Material.matchMaterial(c.getString("material", "DIAMOND_PICKAXE"));
            if (m == null) { plugin.getLogger().warning("Tool " + id + ": unbekanntes Material"); continue; }
            int size = c.getInt("size", 3);
            if (size % 2 == 0) size++; // nur ungerade Größen (3, 5, 7)
            size = Math.max(1, Math.min(size, 9));
            Map<String, Integer> ench = new LinkedHashMap<>();
            ConfigurationSection es = c.getConfigurationSection("enchants");
            if (es != null) for (String k : es.getKeys(false)) ench.put(k, es.getInt(k));
            tools.put(id.toLowerCase(Locale.ROOT), new Tool(id.toLowerCase(Locale.ROOT), m, c.getString("name", id),
                    c.getStringList("lore"), size, ench, c.getInt("model", 0),
                    c.getString("mode", "area").toLowerCase(Locale.ROOT), Math.max(1, Math.min(500, c.getInt("max-blocks", 200))),
                    c.getBoolean("leaves", true), c.getBoolean("require-leaves", true), c.getString("equipment", ""),
                    c.getString("trim-pattern", ""), c.getString("trim-material", ""), Math.max(0, c.getInt("uses", 0)),
                    c.getBoolean("smelt", false), c.getBoolean("magnet", false), c.getBoolean("vein", false), Math.max(1, Math.min(10, c.getInt("fortune", 4)))));
        }
    }

    public Collection<Tool> all() { return tools.values(); }
    public Tool get(String id) { return id == null ? null : tools.get(id.toLowerCase(Locale.ROOT)); }

    public ItemStack create(Tool t, int amount) { return create(t, amount, 0L); }

    /** expiresAt = Zeitpunkt (ms), ab dem das Tool kaputtgeht; 0 = nie. */
    public ItemStack create(Tool t, int amount, long expiresAt) {
        ItemStack it = new ItemStack(t.material(), Math.max(1, amount));
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Msg.item(t.name()));
        if (expiresAt > 0) meta.getPersistentDataContainer().set(expKey, PersistentDataType.LONG, expiresAt);
        if (t.sell() && t.uses() > 0) meta.getPersistentDataContainer().set(usesKey, PersistentDataType.INTEGER, t.uses());
        if (t.multi()) meta.getPersistentDataContainer().set(modeKey, PersistentDataType.STRING, "fortune");
        List<net.kyori.adventure.text.Component> lore = loreFor(t, expiresAt, t.uses(), t.multi() ? "fortune" : null);
        meta.lore(lore);
        for (Map.Entry<String, Integer> e : t.enchants().entrySet()) {
            Enchantment en = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(e.getKey().toLowerCase(Locale.ROOT)));
            if (en != null) meta.addEnchant(en, e.getValue(), true);
        }
        if (t.multi()) { Enchantment f = Enchantment.FORTUNE; meta.addEnchant(f, t.fortune(), true); }
        if (t.model() > 0) meta.setCustomModelData(t.model());
        if (!t.trimPattern().isEmpty() && !t.trimMaterial().isEmpty() && meta instanceof org.bukkit.inventory.meta.ArmorMeta am) { // z. B. Silence + Amethyst
            var pat = Registry.TRIM_PATTERN.get(NamespacedKey.minecraft(t.trimPattern().toLowerCase(Locale.ROOT)));
            var mat = Registry.TRIM_MATERIAL.get(NamespacedKey.minecraft(t.trimMaterial().toLowerCase(Locale.ROOT)));
            if (pat != null && mat != null) am.setTrim(new org.bukkit.inventory.meta.trim.ArmorTrim(mat, pat));
            else plugin.getLogger().warning("Tool " + t.id() + ": unbekannter Trim " + t.trimPattern() + "/" + t.trimMaterial());
        }
        if (!t.equipment().isEmpty()) { // Resource-Pack: eigene Rüstungsoptik am Körper (assets/<ns>/equipment/<name>.json)
            NamespacedKey eqKey = NamespacedKey.fromString(t.equipment());
            if (eqKey != null) {
                var eq = meta.getEquippable();
                String mn = t.material().name();
                // Slot ausdrücklich setzen, sonst lässt sich das Teil nicht anziehen
                if (mn.endsWith("_HELMET")) eq.setSlot(org.bukkit.inventory.EquipmentSlot.HEAD);
                else if (mn.endsWith("_CHESTPLATE")) eq.setSlot(org.bukkit.inventory.EquipmentSlot.CHEST);
                else if (mn.endsWith("_LEGGINGS")) eq.setSlot(org.bukkit.inventory.EquipmentSlot.LEGS);
                else if (mn.endsWith("_BOOTS")) eq.setSlot(org.bukkit.inventory.EquipmentSlot.FEET);
                eq.setModel(eqKey);
                meta.setEquippable(eq);
            }
        }
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, t.id());
        it.setItemMeta(meta);
        return it;
    }


    /** Lore eines Tools (Basis-Lore, Hinweise, Rest-Nutzungen beim Sell-Tool, Ablaufdatum). */
    private List<net.kyori.adventure.text.Component> loreFor(Tool t, long expiresAt, int usesLeft, String multiMode) {
        List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
        for (String l : t.lore()) lore.add(Msg.item(l));
        if (t.sell()) {
            lore.add(Msg.item("<gray>Rechtsklick auf eine Kiste: verkauft den Inhalt"));
            lore.add(Msg.item("<dark_gray>Rüstung, Werkzeug und Verzaubertes bleiben drin"));
            if (t.uses() > 0) lore.add(Msg.item("<gray>Nutzungen übrig: <green>" + usesLeft + "<dark_gray>/" + t.uses()));
            else lore.add(Msg.item("<dark_gray>Unbegrenzt nutzbar"));
        } else if (t.multi()) {
            lore.add(Msg.item("<gray>Modus: " + ("silk".equals(multiMode) ? "<aqua>Behutsamkeit" : "<green>Glück " + roman(t.fortune()))));
            lore.add(Msg.item("<dark_gray>Rechtsklick = Modus wechseln"));
        } else if (t.tree()) lore.add(Msg.item("<dark_gray>Sneaken = nur 1 Block"));
        else if (t.infinite()) lore.add(Msg.item("<dark_gray>Unendlich - wird nie leer"));
        else if (t.size() > 1) lore.add(Msg.item("<gray>Abbaufläche: <white>" + t.size() + "x" + t.size()));
        if (t.smelt()) lore.add(Msg.item("<gold>Schmilzt Drops automatisch"));
        if (t.magnet()) lore.add(Msg.item("<aqua>Drops direkt im Inventar"));
        if (t.vein()) lore.add(Msg.item("<light_purple>Baut ganze Erzadern ab <dark_gray>(Sneaken = 1 Block)"));
        if (expiresAt > 0) lore.add(Msg.item("<red>Läuft ab: <white>" + new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date(expiresAt))));
        return lore;
    }

    /** Verbleibende Nutzungen eines Sell-Tools (uses des Tools, wenn noch nicht benutzt). */
    public int usesLeft(ItemStack it, Tool t) {
        if (it == null || !it.hasItemMeta()) return t.uses();
        Integer v = it.getItemMeta().getPersistentDataContainer().get(usesKey, PersistentDataType.INTEGER);
        return v == null ? t.uses() : v;
    }

    public void setUses(ItemStack it, Tool t, int left) {
        ItemMeta meta = it.getItemMeta();
        meta.getPersistentDataContainer().set(usesKey, PersistentDataType.INTEGER, left);
        meta.lore(loreFor(t, expiresAt(it), left, null));
        it.setItemMeta(meta);
    }

    private static String roman(int n) { return switch (n) { case 1 -> "I"; case 2 -> "II"; case 3 -> "III"; case 4 -> "IV"; case 5 -> "V"; default -> String.valueOf(n); }; }

    /** Multitool: wechselt zwischen Glück und Behutsamkeit. Gibt den neuen Modus zurück ("fortune" / "silk"). */
    public String toggleMulti(ItemStack it, Tool t) {
        ItemMeta meta = it.getItemMeta();
        String cur = meta.getPersistentDataContainer().get(modeKey, PersistentDataType.STRING);
        String next = "silk".equals(cur) ? "fortune" : "silk";
        meta.removeEnchant(Enchantment.FORTUNE);
        meta.removeEnchant(Enchantment.SILK_TOUCH);
        if (next.equals("silk")) meta.addEnchant(Enchantment.SILK_TOUCH, 1, true);
        else meta.addEnchant(Enchantment.FORTUNE, t.fortune(), true);
        meta.getPersistentDataContainer().set(modeKey, PersistentDataType.STRING, next);
        meta.lore(loreFor(t, expiresAt(it), t.uses(), next));
        it.setItemMeta(meta);
        return next;
    }

    /** Geschmolzene Version eines Drops (Erze, Sand, Cobblestone ...); Holz und Essen bleiben unverändert. */
    public ItemStack smelted(ItemStack in) {
        if (smeltMap == null) {
            smeltMap = new HashMap<>();
            Iterator<Recipe> it = Bukkit.recipeIterator();
            while (it.hasNext()) {
                if (it.next() instanceof FurnaceRecipe fr && fr.getInputChoice() instanceof RecipeChoice.MaterialChoice mc)
                    for (Material m : mc.getChoices()) smeltMap.putIfAbsent(m, fr.getResult().getType());
            }
        }
        Material m = in.getType();
        if (m.isEdible() || Tag.LOGS.isTagged(m)) return in;
        Material out = smeltMap.get(m);
        return out == null ? in : new ItemStack(out, in.getAmount());
    }

    public Tool of(ItemStack it) {
        if (it == null || it.getType().isAir() || !it.hasItemMeta()) return null;
        if (isExpired(it)) return null; // abgelaufene Tools haben keine Spezialfunktion mehr
        String id = it.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
        return id == null ? null : tools.get(id);
    }

    /** Ablaufzeit des Tools (ms) oder 0, wenn es unbegrenzt ist. */
    public long expiresAt(ItemStack it) {
        if (it == null || it.getType().isAir() || !it.hasItemMeta()) return 0L;
        Long v = it.getItemMeta().getPersistentDataContainer().get(expKey, PersistentDataType.LONG);
        return v == null ? 0L : v;
    }

    public boolean isExpired(ItemStack it) {
        long e = expiresAt(it);
        return e > 0 && System.currentTimeMillis() >= e;
    }

    /** Standard-Haltbarkeit neuer Tools per /smptools give (config tools.default-duration, z. B. 3d; 0 = unbegrenzt). */
    public long defaultDurationMs() {
        long v = parseDuration(plugin.getConfig().getString("tools.default-duration", "3d"));
        return Math.max(0, v);
    }

    /** "3d", "12h", "30m", "1d12h", "90s"; "perm"/"0"/"never" = 0 (unbegrenzt). Ungültig = -1. */
    public static long parseDuration(String raw) {
        if (raw == null) return -1;
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.equals("perm") || s.equals("permanent") || s.equals("never") || s.equals("off") || s.equals("0")) return 0;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)([dhms])").matcher(s);
        long total = 0; int end = 0;
        while (m.find()) {
            if (m.start() != end) return -1;
            long n = Long.parseLong(m.group(1));
            total += n * switch (m.group(2)) { case "d" -> 86_400_000L; case "h" -> 3_600_000L; case "m" -> 60_000L; default -> 1_000L; };
            end = m.end();
        }
        return end == s.length() && total > 0 ? total : -1;
    }

    /** 262800000 ms -> "3d 1h" */
    public static String fmtDuration(long ms) {
        long m = Math.max(0, ms / 60_000);
        long d = m / 1440, h = (m % 1440) / 60, mi = m % 60;
        return d > 0 ? d + "d " + h + "h" : h > 0 ? h + "h " + mi + "m" : mi + "m";
    }

    /** Prüft regelmäßig die Inventare: abgelaufene Tools gehen kaputt. */
    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                ItemStack[] c = p.getInventory().getContents();
                for (int i = 0; i < c.length; i++) {
                    if (!isExpired(c[i])) continue;
                    String id = c[i].getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
                    Tool t = id == null ? null : tools.get(id);
                    p.getInventory().setItem(i, null);
                    p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 1f);
                    p.sendMessage(Msg.c("<red>Dein Tool <white>" + (t == null ? Msg.esc(String.valueOf(id)) : t.name()) + "<red> ist abgelaufen und kaputtgegangen."));
                }
            }
        }, 200L, 200L);
    }

    /** Alle Blöcke der NxN-Fläche senkrecht zur angeklickten Seite. */
    public List<Block> area(Block origin, BlockFace face, int size) {
        int r = size / 2;
        List<Block> out = new ArrayList<>();
        for (int a = -r; a <= r; a++) {
            for (int b = -r; b <= r; b++) {
                switch (face) {
                    case UP, DOWN -> out.add(origin.getRelative(a, 0, b));
                    case NORTH, SOUTH -> out.add(origin.getRelative(a, b, 0));
                    default -> out.add(origin.getRelative(0, a, b));
                }
            }
        }
        return out;
    }

    /** Multitool: alles außer Unzerstörbarem, Flüssigkeiten, Spawnern und Crates. */
    public boolean canBreakAny(Block b) {
        Material m = b.getType();
        if (m.isAir() || b.isLiquid() || m == Material.SPAWNER || m.getHardness() < 0) return false;
        return plugin.data().crateAt(b.getLocation()) == null;
    }

    public boolean canBreak(Block b, ItemStack tool) {
        Material m = b.getType();
        if (m.isAir() || b.isLiquid() || m == Material.SPAWNER || m.getHardness() < 0) return false;
        if (plugin.data().crateAt(b.getLocation()) != null) return false;
        if (b.getState() instanceof Container) return false;
        String n = tool.getType().name();
        Tag<Material> tag = n.endsWith("_PICKAXE") ? Tag.MINEABLE_PICKAXE
                : n.endsWith("_SHOVEL") ? Tag.MINEABLE_SHOVEL
                : n.endsWith("_AXE") ? Tag.MINEABLE_AXE
                : n.endsWith("_HOE") ? Tag.MINEABLE_HOE : null;
        return tag != null && tag.isTagged(m);
    }
}
