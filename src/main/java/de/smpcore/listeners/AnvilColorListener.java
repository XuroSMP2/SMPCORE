package de.smpcore.listeners;

import de.smpcore.util.ColorText;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Amboss-Farben: &a, &l und &#rrggbb beim Umbenennen, je nach Rang. */
public final class AnvilColorListener implements Listener {
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPrepare(PrepareAnvilEvent e) {
        ItemStack result = e.getResult();
        if (result == null || result.getType().isAir()) return;
        String text = e.getView().getRenameText();
        if (!ColorText.hasCodes(text)) return;
        if (!(e.getView().getPlayer() instanceof Player p)) return;
        ColorText.Allowed a = ColorText.anvil(p);
        if (!a.any()) return;
        Component name = ColorText.parse(text, a);
        ItemStack out = result.clone();
        ItemMeta m = out.getItemMeta();
        if (m == null) return;
        m.displayName(name.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
        out.setItemMeta(m);
        e.setResult(out);
    }
}
