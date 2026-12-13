package de.smpcore.recipe;

import de.smpcore.SMPCore;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ersetzt das Vanilla-Rezept der End Crystals durch ein festes Muster (Reihenfolge im Gitter zaehlt).
 * Standard (auch ohne Eintrag in der config.yml):
 * <pre>
 *  Diamant  Netherit-Schrott  Diamant
 *  Schrott  Enderauge         Schrott
 *  Ghast-Traene  Glas         Ghast-Traene
 * </pre>
 */
public final class EndCrystalRecipe {
    private static final List<String> DEFAULT_SHAPE = List.of("DSD", "SES", "TGT");
    private static final Map<Character, String> DEFAULT_ING = Map.of(
            'D', "DIAMOND", 'S', "NETHERITE_SCRAP", 'E', "ENDER_EYE", 'T', "GHAST_TEAR", 'G', "GLASS");
    private final SMPCore plugin;
    private final NamespacedKey key;

    public EndCrystalRecipe(SMPCore plugin) { this.plugin = plugin; this.key = new NamespacedKey(plugin, "end_crystal_hard"); }

    public void load() {
        Bukkit.removeRecipe(key);
        ConfigurationSection c = plugin.getConfig().getConfigurationSection("endcrystal-recipe");
        boolean enabled = c == null || c.getBoolean("enabled", true);
        if (!enabled) return;
        int amount = c == null ? 1 : Math.max(1, c.getInt("amount", 1));
        boolean removeVanilla = c == null || c.getBoolean("remove-vanilla", true);
        List<String> shape = c != null && c.isList("shape") ? c.getStringList("shape") : DEFAULT_SHAPE;
        Map<Character, String> ing = new HashMap<>(DEFAULT_ING);
        ConfigurationSection is = c == null ? null : c.getConfigurationSection("ingredients");
        if (is != null && c.isList("shape")) {
            ing.clear();
            for (String k : is.getKeys(false)) if (!k.isEmpty()) ing.put(k.charAt(0), is.getString(k, ""));
        }
        try {
            ShapedRecipe r = new ShapedRecipe(key, new ItemStack(Material.END_CRYSTAL, amount));
            r.shape(shape.toArray(new String[0]));
            for (Map.Entry<Character, String> en : ing.entrySet()) {
                Material m = Material.matchMaterial(en.getValue().trim());
                if (m == null) { plugin.getLogger().warning("End-Crystal-Rezept: ungueltige Zutat '" + en.getValue() + "'"); return; }
                boolean used = false;
                for (String row : shape) if (row.indexOf(en.getKey()) >= 0) used = true;
                if (used) r.setIngredient(en.getKey(), m);
            }
            if (removeVanilla) Bukkit.removeRecipe(NamespacedKey.minecraft("end_crystal"));
            Bukkit.addRecipe(r);
            plugin.getLogger().info("End-Crystal-Rezept aktiv (Muster " + String.join("/", shape) + ").");
        } catch (Exception ex) {
            plugin.getLogger().warning("End-Crystal-Rezept ungueltig: " + ex.getMessage());
        }
    }
}
