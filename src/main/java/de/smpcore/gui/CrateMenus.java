package de.smpcore.gui;

import de.smpcore.crate.CrateManager;
import de.smpcore.util.Items;
import de.smpcore.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class CrateMenus {
    private CrateMenus() {}

    /** Übersicht: alle Crates + eigene Keys */
    public static final class Keys extends Menu {
        public Keys(Player v) { super(v, 27, "<gradient:#B14BFF:#FFC83D><bold>Crates & Keys"); }

        @Override
        protected void build() {
            int slot = 10;
            for (CrateManager.Crate c : plugin.crates().all()) {
                if (slot > 16) break;
                int keys = plugin.crates().keys(viewer.getUniqueId(), c.id);
                set(slot++, Items.make(c.icon, c.name, "", "<gray>Deine Keys: <white>" + keys, "",
                        "<yellow>Klicken für Vorschau"), e -> go(new Preview(viewer, c)));
            }
            for (int i = 0; i < 27; i++) if (i < 9 || i >= 18) set(i, Items.make((i % 2 == 0) ? Material.PURPLE_STAINED_GLASS_PANE : Material.BLACK_STAINED_GLASS_PANE, " "));
            set(22, Items.make(Material.BARRIER, "<red>Schließen"), e -> closeLater());
            fill(Items.make(Material.BLACK_STAINED_GLASS_PANE, " "));
        }
    }

    /** Vorschau aller Rewards mit Chancen */
    public static final class Preview extends PagedMenu {
        private final CrateManager.Crate crate;

        public Preview(Player v, CrateManager.Crate crate) {
            super(v, crate.name);
            this.crate = crate;
        }

        @Override
        protected List<Entry> entries() {
            List<Entry> out = new ArrayList<>();
            for (CrateManager.Reward r : crate.rewards) {
                out.add(new Entry(Items.withLore(r.icon(), List.of("", String.format(Locale.US, "<gray>Chance: <yellow>%.2f%%", crate.chance(r)), "<gray>Seltenheit: " + CrateManager.rarityName(crate.chance(r))))), null));
            }
            return out;
        }

        @Override
        protected void controls() {
            set(49, Items.make(Material.BARRIER, "<red>Zurück"), e -> go(new Keys(viewer)));
            set(47, Items.make(Material.TRIPWIRE_HOOK, crate.keyName, "<gray>Deine Keys: <white>" + plugin.crates().keys(viewer.getUniqueId(), crate.id),
                    "<gray>Modus: <white>" + (crate.mode.equals("CHOOSE") ? "Du wählst deinen Reward" : "Zufall"),
                    "<gray>Rechtsklick auf die Crate zum Öffnen"));
        }
    }

    /** Wahl-Crate: Spieler sucht sich einen Reward selbst aus. */
    public static final class Choose extends PagedMenu {
        private final CrateManager.Crate crate;

        public Choose(Player v, CrateManager.Crate crate) {
            super(v, crate.name);
            this.crate = crate;
        }

        @Override
        protected List<Entry> entries() {
            List<Entry> out = new ArrayList<>();
            for (CrateManager.Reward r : crate.rewards) {
                out.add(new Entry(Items.withLore(r.icon(), List.of("", "<yellow>Klicken zum Auswählen")),
                        e -> go(new ConfirmMenu(viewer, "<green>Reward wählen?", r.icon(),
                                () -> plugin.crates().claim(viewer, crate, r), null))));
            }
            return out;
        }

        @Override
        protected void controls() {
            set(49, Items.make(Material.BARRIER, "<red>Schließen"), e -> closeLater());
            set(47, Items.make(Material.TRIPWIRE_HOOK, crate.keyName, "<gray>Wähle deinen Reward!",
                    "<gray>Keys: <white>" + plugin.crates().keys(viewer.getUniqueId(), crate.id)));
        }
    }

    /** Öffnungs-Animation im Galaxie-Look. Der Gewinn ist beim Start schon vergeben – die Animation ist nur die Show. */
    public static final class Roll extends Menu {
        private static final int TOTAL = 30;
        private final CrateManager.Crate crate;
        private final CrateManager.Reward winner;
        private final List<CrateManager.Reward> strip = new ArrayList<>();
        private int step = 0;
        private boolean done;

        public Roll(Player v, CrateManager.Crate crate, CrateManager.Reward winner) {
            super(v, 54, crate.name);
            this.crate = crate;
            this.winner = winner;
            for (int i = 0; i < TOTAL + 9; i++) strip.add(crate.pick());
            strip.set(TOTAL + 4, winner);
        }

        private ItemStack pane(Material m) { return Items.make(m, " "); }

        @Override
        protected void build() {
            Material wp = CrateManager.rarityPane(crate.chance(winner));
            // Rahmen: lila/schwarz im Wechsel, am Ende in der Farbe des Gewinns
            for (int i = 0; i < 54; i++) {
                int row = i / 9, col = i % 9;
                boolean edge = row == 0 || row == 5 || col == 0 || col == 8;
                Material m = done ? wp : edge ? ((row + col) % 2 == 0 ? Material.PURPLE_STAINED_GLASS_PANE : Material.BLACK_STAINED_GLASS_PANE)
                        : Material.BLACK_STAINED_GLASS_PANE;
                set(i, pane(m));
            }
            if (!done) {
                for (int i = 0; i < 9; i++) {
                    CrateManager.Reward r = strip.get(step + i);
                    Material rm = CrateManager.rarityPane(crate.chance(r));
                    set(9 + i, pane(rm));          // Farbleiste oben = Seltenheit
                    set(18 + i, r.icon());          // Rolle
                    set(27 + i, pane(rm));          // Farbleiste unten
                }
                set(4, Items.make(Material.AMETHYST_SHARD, "<gold><bold>▼"));
                set(49, Items.make(Material.AMETHYST_SHARD, "<gold><bold>▲"));
                set(40, Items.make(crate.icon, crate.name, "<gray>Viel Glück!"));
            } else {
                for (int i = 0; i < 9; i++) set(18 + i, pane(wp));
                set(22, winner.icon());
                set(13, pane(Material.YELLOW_STAINED_GLASS_PANE));
                set(31, pane(Material.YELLOW_STAINED_GLASS_PANE));
                set(4, Items.make(Material.NETHER_STAR, "<gradient:#B14BFF:#FFC83D><bold>GEWONNEN"));
                set(40, Items.make(Material.NAME_TAG, "<white>" + winner.label(), "<gray>Seltenheit: " + CrateManager.rarityName(crate.chance(winner)),
                        String.format(Locale.US, "<gray>Chance: <yellow>%.2f%%", crate.chance(winner))));
                set(49, Items.make(Material.NETHER_STAR, "<gradient:#B14BFF:#FFC83D><bold>GEWONNEN"));
            }
        }

        public void start() {
            open();
            viewer.playSound(viewer.getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN, 1f, 1.2f);
            Bukkit.getScheduler().runTaskLater(plugin, () -> run(1), 4L);
        }

        private int delay(int s) {
            if (s < 14) return 2;
            if (s < 22) return 3;
            if (s < 27) return 5;
            return 9;
        }

        private void run(int s) {
            step = s;
            if (viewer.isOnline() && viewer.getOpenInventory().getTopInventory().getHolder(false) == this) {
                refresh();
                viewer.playSound(viewer.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 0.7f + 0.8f * s / TOTAL);
            }
            if (s >= TOTAL) { finish(); return; }
            Bukkit.getScheduler().runTaskLater(plugin, () -> run(s + 1), delay(s));
        }

        private void finish() {
            double chance = crate.chance(winner);
            done = true;
            if (viewer.isOnline()) {
                if (viewer.getOpenInventory().getTopInventory().getHolder(false) == this) refresh();
                viewer.playSound(viewer.getLocation(), chance <= 3 ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
                viewer.spawnParticle(org.bukkit.Particle.TOTEM_OF_UNDYING, viewer.getLocation().add(0, 1.2, 0), chance <= 8 ? 60 : 20, 0.5, 0.6, 0.5, 0.3);
                Msg.send(viewer, "<green>Du hast gewonnen: <white>" + winner.label());
            }
            double limit = plugin.getConfig().getDouble("crates.broadcast-chance-below", 5.0);
            if (chance <= limit) {
                Bukkit.broadcast(Msg.c("<dark_gray>[<gold>Crate<dark_gray>] <white>" + Msg.esc(viewer.getName())
                        + " <gray>hat <yellow>" + winner.label() + " <gray>aus " + crate.name + " <gray>gezogen!"));
            }
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (viewer.isOnline() && viewer.getOpenInventory().getTopInventory().getHolder(false) == this) viewer.closeInventory();
            }, 60L);
        }
    }
}
