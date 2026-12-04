package de.smpcore.gui;

import de.smpcore.economy.EconomyManager;
import de.smpcore.util.Items;
import de.smpcore.util.Msg;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.List;

/** /gems: Kontostand, Gems mit Ingame-Geld kaufen (Standard 1.000.000 = 1 Gem), Link zum Gem-Shop. */
public final class GemsMenu extends Menu {
    public GemsMenu(Player v) { super(v, 36, "<light_purple><bold>Gems"); }

    public static long price() { return Math.max(1, de.smpcore.SMPCore.get().getConfig().getLong("gems.price-money", 1_000_000)); }

    public static long maxAffordable(Player p) { return (long) Math.floor(de.smpcore.SMPCore.get().economy().balance(p.getUniqueId()) / price()); }

    /** Kauft n Gems. */
    public static boolean buy(Player p, long n) {
        var plugin = de.smpcore.SMPCore.get();
        if (!plugin.getConfig().getBoolean("gems.buy-enabled", true)) { Msg.error(p, "Gem-Kauf ist derzeit deaktiviert."); return false; }
        if (n <= 0) { Msg.error(p, "Dafür reicht dein Geld nicht (1 Gem = " + EconomyManager.fmt(price()) + ")."); return false; }
        long max = Math.max(1, plugin.getConfig().getLong("gems.max-per-purchase", 1000));
        if (n > max) { Msg.error(p, "Maximal " + max + " Gems pro Kauf."); return false; }
        double cost = (double) n * price();
        if (!plugin.economy().take(p.getUniqueId(), cost)) { Msg.error(p, "Dir fehlen " + EconomyManager.fmt(cost) + " für " + EconomyManager.fmtG(n) + "."); return false; }
        plugin.economy().addGems(p.getUniqueId(), n);
        Msg.ok(p, "Gekauft: <light_purple>" + EconomyManager.fmtG(n) + " <green>für <gold>" + EconomyManager.fmt(cost));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
        return true;
    }

    @Override
    protected void build() {
        var eco = plugin.economy();
        long gems = eco.gems(viewer.getUniqueId());
        double money = eco.balance(viewer.getUniqueId());
        set(4, Items.make(Material.AMETHYST_SHARD, "<light_purple><bold>Dein Konto",
                "<gray>Gems: <light_purple>" + EconomyManager.fmtG(gems),
                "<gray>Geld: <gold>" + EconomyManager.fmt(money),
                "",
                "<gray>Kurs: <white>" + EconomyManager.fmt(price()) + " <gray>= <light_purple>1 Gem"));
        List<Long> packs = plugin.getConfig().getLongList("gems.packs");
        if (packs.isEmpty()) packs = List.of(1L, 5L, 10L, 25L, 50L, 100L);
        int[] slots = {10, 11, 12, 13, 14, 15, 16};
        for (int i = 0; i < packs.size() && i < 6; i++) {
            long n = packs.get(i);
            boolean ok = money >= n * price();
            set(slots[i], Items.make(ok ? Material.AMETHYST_CLUSTER : Material.GRAY_DYE,
                    (ok ? "<light_purple><bold>" : "<dark_gray>") + n + " Gem" + (n == 1 ? "" : "s"),
                    "<gray>Preis: " + (ok ? "<gold>" : "<red>") + EconomyManager.fmt(n * price()),
                    "", ok ? "<green>Klicken zum Kaufen" : "<red>Nicht genug Geld"), e -> {
                if (!ok) { Msg.error(viewer, "Dafür fehlt dir Geld."); return; }
                confirm(n);
            });
        }
        long max = maxAffordable(viewer);
        set(16, Items.make(max > 0 ? Material.NETHER_STAR : Material.GRAY_DYE, (max > 0 ? "<yellow><bold>" : "<dark_gray>") + "Alles kaufen",
                "<gray>Du kannst dir <light_purple>" + max + " Gems <gray>leisten", "<gray>Preis: <gold>" + EconomyManager.fmt(max * price())), e -> {
            long m = Math.min(maxAffordable(viewer), Math.max(1, plugin.getConfig().getLong("gems.max-per-purchase", 1000)));
            if (m <= 0) { Msg.error(viewer, "Dafür fehlt dir Geld."); return; }
            confirm(m);
        });
        set(22, Items.make(Material.EMERALD, "<green><bold>Gem-Shop", "<gray>Gems ausgeben", "", "<yellow>Klicken zum Öffnen"), e -> go(new CrystalShopMenu(viewer, true)));
        fill(Items.filler());
    }

    private void confirm(long n) {
        go(new ConfirmMenu(viewer, "<light_purple><bold>" + n + " Gems kaufen?",
                Items.make(Material.AMETHYST_CLUSTER, "<light_purple><bold>" + EconomyManager.fmtG(n), "<gray>Kosten: <gold>" + EconomyManager.fmt(n * price())),
                () -> buy(viewer, n), () -> new GemsMenu(viewer)));
    }
}
