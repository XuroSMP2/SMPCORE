package de.smpcore.gui;

import de.smpcore.settings.SettingsManager;
import de.smpcore.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** /settings: persönliche Einstellungen per Klick an/aus bzw. durchschalten (bis zu 14 Einträge). */
public final class SettingsMenu extends Menu {
    public SettingsMenu(Player v) { super(v, 54, "<aqua><bold>Einstellungen"); }

    @Override protected String tag() { return "settings"; }

    @Override
    protected void build() {
        int i = 0;
        for (SettingsManager.Def d : plugin.settings().all()) {
            if (i >= 14) break;
            int row = i / 7, col = i % 7;
            int slot = 10 + row * 18 + col;
            boolean locked = d.permission() != null && !viewer.hasPermission(d.permission());
            List<String> lore = new ArrayList<>(d.lore());
            lore.add("");
            ItemStack icon, state;
            Consumer<InventoryClickEvent> act = e -> {
                if (d.choice()) plugin.settings().cycle(viewer, d.id()); else plugin.settings().toggle(viewer, d.id());
                refresh();
            };
            if (d.choice()) {
                String cur = plugin.settings().choice(viewer.getUniqueId(), d.id());
                boolean off = cur.equals(d.options().get(0));
                lore.add("<gray>Aktuell: <white><bold>" + plugin.settings().choiceLabel(viewer.getUniqueId(), d.id()));
                lore.add("<yellow>Klicken zum Durchschalten");
                icon = Items.make(d.icon(), (off ? "<gray>" : "<green>") + d.name(), lore.toArray(new String[0]));
                state = Items.make(off ? Material.GRAY_DYE : Material.LIME_DYE, (off ? "<gray>" : "<green>") + plugin.settings().choiceLabel(viewer.getUniqueId(), d.id()),
                        "<gray>" + d.name(), "<yellow>Klicken zum Durchschalten");
            } else {
                boolean on = plugin.settings().on(viewer.getUniqueId(), d.id()) && !locked;
                lore.add(locked ? "<red>Kein Zugriff" : on ? "<green><bold>AN <gray>- klicken zum Ausschalten" : "<red><bold>AUS <gray>- klicken zum Einschalten");
                icon = Items.make(d.icon(), (on ? "<green>" : "<red>") + d.name(), lore.toArray(new String[0]));
                state = Items.make(locked ? Material.BARRIER : on ? Material.LIME_DYE : Material.GRAY_DYE,
                        (on ? "<green>AN" : "<red>AUS"), "<gray>" + d.name());
            }
            if (locked) { set(slot, icon); set(slot + 9, state); }
            else { set(slot, icon, act); set(slot + 9, state, act); }
            i++;
        }
        set(49, Items.make(Material.BARRIER, "<gray>Schließen"), e -> closeLater());
        fill(Items.filler());
    }
}
