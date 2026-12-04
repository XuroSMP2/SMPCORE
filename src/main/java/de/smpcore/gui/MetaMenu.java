package de.smpcore.gui;

import de.smpcore.util.Items;
import de.smpcore.util.Msg;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** /meta: aktuelle Meta (Farmen, Verkaufen, Tools ...) – komplett aus meta.yml editierbar. */
public final class MetaMenu extends Menu {
    private final YamlConfiguration y;

    private static YamlConfiguration load() {
        return YamlConfiguration.loadConfiguration(new File(de.smpcore.SMPCore.get().getDataFolder(), "meta.yml"));
    }

    public MetaMenu(Player v) { this(v, load()); }

    private MetaMenu(Player v, YamlConfiguration y) {
        super(v, 45, y.getString("menu-title", "<gold><bold>Aktuelle Meta"));
        this.y = y;
    }

    @Override
    protected void build() {
        String upd = y.getString("updated", "");
        set(4, Items.make(Material.BOOK, y.getString("title", "<gold><bold>Aktuelle Meta"),
                "<gray>Die besten Wege, um Geld, Stars und Gems zu machen.", upd.isEmpty() ? "" : "<dark_gray>Stand: " + upd));
        List<Map<?, ?>> list = y.getMapList("entries");
        int[] slots = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};
        for (int i = 0; i < list.size() && i < slots.length; i++) {
            Map<?, ?> m = list.get(i);
            Material mat = Material.matchMaterial(String.valueOf(m.get("icon")));
            List<String> lore = new ArrayList<>();
            Object l = m.get("lore");
            if (l instanceof List<?> ll) for (Object o : ll) lore.add(String.valueOf(o));
            String rating = m.get("rating") == null ? "" : String.valueOf(m.get("rating"));
            if (!rating.isEmpty()) { lore.add(0, "<gray>Bewertung: " + rating); lore.add(1, ""); }
            ItemStack it = Items.make(mat == null ? Material.PAPER : mat, 1, String.valueOf(m.get("name")), lore);
            set(slots[i], it);
        }
        set(40, Items.make(Material.BARRIER, "<red>Schließen"), e -> closeLater());
        fill(Items.filler());
    }
}
