package de.xurosmp.goldenesgeschenk;

import de.xurosmp.goldenesgeschenk.StatsDatabase.Board;
import de.xurosmp.goldenesgeschenk.StatsDatabase.Find;
import de.xurosmp.goldenesgeschenk.StatsDatabase.Global;
import de.xurosmp.goldenesgeschenk.StatsDatabase.Metric;
import de.xurosmp.goldenesgeschenk.StatsDatabase.Page;
import de.xurosmp.goldenesgeschenk.StatsDatabase.Profile;
import de.xurosmp.goldenesgeschenk.StatsDatabase.Row;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;

/**
 * Menue fuer das Goldene Geschenk: Profil, Rangliste, eigene Funde seit Start, Belohnungen mit Chancen,
 * letzte Funde der Community, Server-Bilanz und Tages-Kisten. Alle Daten kommen asynchron aus der Datenbank.
 */
public final class GiftGui implements Listener {
    public enum Scope { ALL, EVENT; Scope flip() { return this == ALL ? EVENT : ALL; } }

    private static final int PAGE = 28;
    private static final int[] LIST = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
    private static final int[] TOP = {13, 21, 23, 28, 29, 30, 31, 32, 33, 34};
    private static final String[] PLACE_COLOR = {"<gold>", "<gray>", "<#cd7f32>"};

    private final GoldenesGeschenk plugin;

    public GiftGui(GoldenesGeschenk plugin) { this.plugin = plugin; }

    private static final class Holder implements InventoryHolder {
        Inventory inv;
        final Map<Integer, Consumer<Player>> actions = new HashMap<>();
        @Override public Inventory getInventory() { return inv; }
    }

    // ------------------------------------------------------------ Helfer
    private static Component mm(String s) { return Messages.MM.deserialize(s).decoration(TextDecoration.ITALIC, false); }

    private ItemStack item(Material mat, String name, List<String> lore, boolean glint) {
        ItemStack it = new ItemStack(mat);
        ItemMeta m = it.getItemMeta();
        if (m == null) return it;
        m.displayName(mm(name));
        if (lore != null && !lore.isEmpty()) {
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(mm(s));
            m.lore(l);
        }
        m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        if (glint) m.setEnchantmentGlintOverride(true);
        it.setItemMeta(m);
        return it;
    }

    private ItemStack head(UUID id, String name, List<String> lore) {
        ItemStack it = new ItemStack(Material.PLAYER_HEAD);
        if (it.getItemMeta() instanceof SkullMeta sm) {
            sm.setOwningPlayer(Bukkit.getOfflinePlayer(id));
            sm.displayName(mm(name));
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(mm(s));
            sm.lore(l);
            it.setItemMeta(sm);
        }
        return it;
    }

    private Holder frame(String title) {
        Holder h = new Holder();
        h.inv = Bukkit.createInventory(h, 54, Messages.MM.deserialize(title));
        ItemStack dark = item(Material.BLACK_STAINED_GLASS_PANE, " ", null, false);
        ItemStack gold = item(Material.ORANGE_STAINED_GLASS_PANE, " ", null, false);
        for (int i = 0; i < 54; i++) {
            boolean edge = i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8;
            h.inv.setItem(i, edge ? gold : dark);
        }
        return h;
    }

    private void put(Holder h, int slot, ItemStack it, Consumer<Player> click) {
        h.inv.setItem(slot, it);
        if (click != null) h.actions.put(slot, click);
    }

    private void show(Player p, Holder h) {
        if (!p.isOnline()) return;
        p.openInventory(h.inv);
    }

    private long since(Scope s) { return s == Scope.EVENT ? plugin.events().since() : 0L; }

    private String scopeName(Scope s) { return s == Scope.EVENT && plugin.events().since() > 0 ? "Seit Event-Start" : "Gesamt"; }

    private ItemStack scopeButton(Scope s) {
        List<String> lore = new ArrayList<>();
        long since = plugin.events().since();
        lore.add("<gray>Gesamt: <white>alle Funde");
        lore.add("<gray>Seit Event-Start: <white>" + (since > 0 ? "ab " + date(since) : "noch kein Event"));
        lore.add("");
        lore.add("<yellow>Klicken zum Wechseln");
        return item(Material.CLOCK, "<gold><bold>Zeitraum: <white>" + scopeName(s), lore, false);
    }

    private ZoneId zone() {
        try { return ZoneId.of(plugin.getConfig().getString("daily.timezone", "Europe/Berlin")); } catch (Exception e) { return ZoneId.of("Europe/Berlin"); }
    }

    private String date(long ts) {
        return DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.GERMANY).format(Instant.ofEpochMilli(ts).atZone(zone()));
    }

    private static String ago(long ts) {
        long s = Math.max(0, (System.currentTimeMillis() - ts) / 1000);
        if (s < 60) return "gerade eben";
        long m = s / 60;
        if (m < 60) return "vor " + m + " Min.";
        long h = m / 60;
        if (h < 24) return "vor " + h + " Std.";
        long d = h / 24;
        return "vor " + d + (d == 1 ? " Tag" : " Tagen");
    }

    private static String num(double v) { return Effects.fmtMoney(v); }
    private static String money(double v) { return "<green>$" + Effects.fmtMoney(v); }
    private String rarity(Rarity r) { return plugin.effects().rarityName(r); }

    private boolean dbOk(Player p, Object result) {
        if (result != null) return true;
        plugin.messages().send(p, "stats-disabled");
        return false;
    }

    private ItemStack back(Holder h, Scope s) {
        h.actions.put(45, pl -> openHub(pl, s));
        return item(Material.ARROW, "<yellow>Zurueck", List.of("<gray>Zum Hauptmenue"), false);
    }

    private ItemStack close(Holder h) {
        h.actions.put(49, Player::closeInventory);
        return item(Material.BARRIER, "<red>Schliessen", null, false);
    }

    // ------------------------------------------------------------ Hauptmenue
    public void openHub(Player p, Scope s) {
        long since = since(s);
        UUID id = p.getUniqueId();
        plugin.db().profile(id, since, prof -> {
            if (!dbOk(p, prof)) return;
            plugin.db().global(since, glob -> {
                if (!dbOk(p, glob)) return;
                buildHub(p, s, prof, glob);
            });
        });
    }

    private void buildHub(Player p, Scope s, Profile prof, Global glob) {
        Holder h = frame("<gold><bold>Goldenes Geschenk");
        EventManager ev = plugin.events();
        var cfg = plugin.getConfig();

        // Event-Status
        List<String> el = new ArrayList<>();
        double base = cfg.getDouble("drops.base-chance") * 100;
        if (ev.isActive()) {
            el.add("<gray>Noch <white>" + Messages.time(ev.remainingSeconds()));
            el.add("<gray>Chance: <white>x" + cfg.getDouble("event.chance-multiplier", 1.0) + " <gray>(Grundchance " + String.format(Locale.GERMANY, "%.2f", base) + "%)");
            el.add("");
            el.add("<gray>Baue Erze ab und finde Belohnungen!");
            put(h, 4, item(Material.BEACON, "<green><bold>Event laeuft", el, true), null);
        } else {
            el.add(cfg.getBoolean("event.require-event", true) ? "<gray>Drops gibt es nur waehrend eines Events." : "<gray>Drops sind immer aktiv.");
            long auto = ev.secondsUntilAuto();
            if (auto >= 0) el.add("<gray>Naechstes Event in: <white>" + Messages.time(auto));
            put(h, 4, item(Material.CLOCK, "<red><bold>Kein Event aktiv", el, false), null);
        }

        // Profil
        UUID id = p.getUniqueId();
        var st = prof.stats();
        List<String> pl = new ArrayList<>();
        pl.add("<gray>Zeitraum: <white>" + scopeName(s));
        pl.add("");
        if (st.total() == 0) {
            pl.add("<gray>Noch keine Funde. Baue Erze ab!");
        } else {
            pl.add("<gray>Funde: <white>" + num(st.total()));
            pl.add("<gray>Geld gefunden: " + money(st.money()));
            pl.add("<gray>Spawner: <white>" + num(st.spawners()));
            pl.add("<gray>Bester Geld-Fund: " + money(prof.best()));
            pl.add("<gray>Geld-Rang: " + (prof.money().myRank() > 0 ? "<gold>#" + prof.money().myRank() + " <dark_gray>von " + prof.money().players() : "<dark_gray>-"));
            pl.add("");
            for (Rarity r : Rarity.values()) {
                int n = st.byRarity().getOrDefault(r, 0);
                if (n > 0) pl.add(rarity(r) + "<gray>: <white>" + n);
            }
            pl.add("");
            pl.add("<gray>Erster Fund: <white>" + date(prof.first()));
            pl.add("<gray>Letzter Fund: <white>" + ago(prof.last()));
        }
        put(h, 13, head(id, "<gold><bold>Dein Profil", pl), null);

        put(h, 11, item(Material.GOLD_INGOT, "<gold><bold>Rangliste",
                List.of("<gray>Wer hat am meisten Geld gemacht?", "<gray>Dazu Funde, Spawner und Seltene.", "", "<yellow>Klicken zum Oeffnen"), false),
                x -> openBoard(x, Metric.MONEY, s));
        put(h, 15, item(Material.WRITABLE_BOOK, "<aqua><bold>Meine Funde",
                List.of("<gray>Alle deine Belohnungen,", "<gray>die neuesten zuerst.", "", "<yellow>Klicken zum Oeffnen"), false),
                x -> openHistory(x, s, 0, true));

        // Server-Bilanz
        put(h, 22, item(Material.GOLD_BLOCK, "<yellow><bold>Server-Bilanz", List.of(
                "<gray>Zeitraum: <white>" + scopeName(s), "",
                "<gray>Funde: <white>" + num(glob.finds()),
                "<gray>Ausgezahltes Geld: " + money(glob.money()),
                "<gray>Spawner: <white>" + num(glob.spawners()),
                "<gray>Goldene Geschenke: <gold>" + num(glob.gifts()),
                "<gray>Spieler mit Fund: <white>" + num(glob.players())), false), null);

        // Tages-Kisten
        DailyManager d = plugin.daily();
        if (d.isUnlocked(id)) {
            put(h, 29, item(Material.CHEST, "<green><bold>Tages-Kisten", List.of(
                    "<gray>Heute noch <white>" + d.left(id) + "<gray> von " + d.picksPerDay() + " Crates.", "", "<yellow>Klicken zum Waehlen"), true),
                    x -> d.open(x));
        } else {
            put(h, 29, item(Material.ENDER_CHEST, "<red><bold>Tages-Kisten gesperrt", List.of(
                    "<gray>Finde das <gold>Goldene Geschenk<gray>,", "<gray>dann darfst du jeden Tag", "<gray>Crates deiner Wahl holen."), false), null);
        }

        put(h, 31, item(Material.AMETHYST_SHARD, "<light_purple><bold>Belohnungen & Chancen",
                List.of("<gray>Was kann man finden und", "<gray>wie wahrscheinlich ist es?", "", "<yellow>Klicken zum Oeffnen"), false),
                x -> openPool(x, s));
        put(h, 33, item(Material.SPYGLASS, "<white><bold>Letzte Funde",
                List.of("<gray>Was andere Spieler", "<gray>zuletzt gefunden haben.", "", "<yellow>Klicken zum Oeffnen"), false),
                x -> openHistory(x, s, 0, false));

        put(h, 45, scopeButton(s), x -> openHub(x, s.flip()));
        put(h, 49, close(h), null);
        show(p, h);
    }

    // ------------------------------------------------------------ Rangliste
    public void openBoard(Player p, Metric m, Scope s) {
        long since = since(s);
        plugin.db().board(m, since, p.getUniqueId(), b -> {
            if (!dbOk(p, b)) return;
            buildBoard(p, m, s, b);
        });
    }

    private String metricName(Metric m) {
        return switch (m) { case MONEY -> "Geld"; case FINDS -> "Funde"; case SPAWNERS -> "Spawner"; case RARE -> "Seltene Funde"; };
    }

    private String metricValue(Metric m, double v) {
        return switch (m) {
            case MONEY -> money(v);
            case FINDS -> "<white>" + num(v) + " Funde";
            case SPAWNERS -> "<white>" + num(v) + " Spawner";
            case RARE -> "<white>" + num(v) + " Legendary/Mythic";
        };
    }

    private void buildBoard(Player p, Metric m, Scope s, Board b) {
        Holder h = frame("<gold><bold>Rangliste <dark_gray>» <white>" + metricName(m));
        Metric[] tabs = {Metric.MONEY, Metric.FINDS, Metric.SPAWNERS, Metric.RARE};
        Material[] icons = {Material.GOLD_INGOT, Material.CHEST, Material.SPAWNER, Material.NETHER_STAR};
        String[] desc = {"Wer am meisten Geld gefunden hat", "Wer die meisten Belohnungen gefunden hat", "Wer die meisten Spawner gefunden hat", "Wer die meisten Legendary- und Mythic-Funde hat"};
        for (int i = 0; i < tabs.length; i++) {
            Metric t = tabs[i];
            boolean sel = t == m;
            put(h, 1 + i * 2, item(icons[i], (sel ? "<green><bold>" : "<yellow>") + metricName(t),
                    List.of("<gray>" + desc[i], "", sel ? "<green>Ausgewaehlt" : "<yellow>Klicken zum Anzeigen"), sel),
                    sel ? null : x -> openBoard(x, t, s));
        }

        for (int i = 0; i < TOP.length; i++) {
            int slot = TOP[i];
            if (i >= b.top().size()) {
                put(h, slot, item(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray>#" + (i + 1) + " <gray>Noch frei",
                        List.of("<gray>Hier ist noch niemand."), false), null);
                continue;
            }
            Row r = b.top().get(i);
            String col = i < 3 ? PLACE_COLOR[i] : "<white>";
            boolean me = r.uuid().equals(p.getUniqueId());
            List<String> lore = new ArrayList<>();
            lore.add(metricValue(m, r.value()));
            if (me) { lore.add(""); lore.add("<green>Das bist du!"); }
            put(h, slot, head(r.uuid(), col + "<bold>#" + (i + 1) + " <white>" + Messages.esc(r.name()), lore), null);
        }

        // eigener Platz
        List<String> own = new ArrayList<>();
        if (b.myRank() > 0) {
            own.add("<gray>Wert: " + metricValue(m, b.myValue()));
            own.add("<gray>Platz <gold>#" + b.myRank() + " <gray>von <white>" + b.players());
            if (b.prev() >= 0) own.add("<gray>Bis zum Platz davor: <white>" + num(Math.max(0, b.prev() - b.myValue())) + (m == Metric.MONEY ? "$" : ""));
            else own.add("<gold>Du bist auf Platz 1!");
        } else {
            own.add("<gray>Du hast hier noch keinen Eintrag.");
            own.add("<gray>Baue Erze ab und finde Belohnungen!");
        }
        put(h, 22, head(p.getUniqueId(), "<yellow><bold>Dein Platz", own), null);

        put(h, 45, back(h, s), null);
        put(h, 49, close(h), null);
        put(h, 53, scopeButton(s), x -> openBoard(x, m, s.flip()));
        show(p, h);
    }

    // ------------------------------------------------------------ Funde (eigene / alle)
    public void openHistory(Player p, Scope s, int page, boolean mine) {
        long since = since(s);
        int pg = Math.max(0, page);
        plugin.db().history(mine ? p.getUniqueId() : null, since, pg * PAGE, PAGE, res -> {
            if (!dbOk(p, res)) return;
            if (res.items().isEmpty() && pg > 0) { openHistory(p, s, 0, mine); return; }
            buildHistory(p, s, pg, mine, res);
        });
    }

    private Material iconFor(Find f, Reward r) {
        if (r != null && r.icon != null) return r.icon;
        switch (f.type()) {
            case "MONEY": return f.amount() >= 400_000 ? Material.GOLD_BLOCK : f.amount() >= 100_000 ? Material.GOLD_INGOT : Material.GOLD_NUGGET;
            case "SPAWNER": return Material.SPAWNER;
            case "GIFT": return Material.NETHER_STAR;
            case "ITEM": return r != null && r.material != null ? r.material : Material.PAPER;
            default: return Material.TRIPWIRE_HOOK;
        }
    }

    private void buildHistory(Player p, Scope s, int page, boolean mine, Page res) {
        int pages = Math.max(1, (res.total() + PAGE - 1) / PAGE);
        Holder h = frame(mine ? "<gold><bold>Meine Funde" : "<gold><bold>Letzte Funde");
        for (int i = 0; i < res.items().size() && i < LIST.length; i++) {
            Find f = res.items().get(i);
            Reward r = plugin.rewards().get(f.reward());
            String name = r != null ? r.display : Messages.esc(f.reward());
            List<String> lore = new ArrayList<>();
            lore.add(rarity(f.rarity()));
            if ("MONEY".equals(f.type())) lore.add("<gray>Gewinn: " + money(f.amount()));
            if (!mine) lore.add("<gray>Gefunden von: <white>" + Messages.esc(f.name()));
            lore.add("");
            lore.add("<gray>" + ago(f.ts()));
            lore.add("<dark_gray>" + date(f.ts()));
            put(h, LIST[i], item(iconFor(f, r), name, lore, f.rarity() == Rarity.MYTHIC || f.rarity() == Rarity.LEGENDARY), null);
        }
        if (res.items().isEmpty()) {
            put(h, 22, item(Material.BARRIER, "<red>Noch keine Funde",
                    List.of(mine ? "<gray>Baue Erze ab, um Belohnungen zu finden." : "<gray>In diesem Zeitraum wurde noch nichts gefunden."), false), null);
        }
        put(h, 45, back(h, s), null);
        if (page > 0) put(h, 47, item(Material.SPECTRAL_ARROW, "<yellow>Vorherige Seite", null, false), x -> openHistory(x, s, page - 1, mine));
        put(h, 49, item(Material.PAPER, "<white>Seite " + (page + 1) + " von " + pages,
                List.of("<gray>" + num(res.total()) + " Funde", "<gray>Zeitraum: <white>" + scopeName(s)), false), null);
        h.actions.put(49, Player::closeInventory);
        if ((page + 1) * PAGE < res.total()) put(h, 51, item(Material.SPECTRAL_ARROW, "<yellow>Naechste Seite", null, false), x -> openHistory(x, s, page + 1, mine));
        put(h, 53, scopeButton(s), x -> openHistory(x, s.flip(), 0, mine));
        show(p, h);
    }

    // ------------------------------------------------------------ Belohnungen & Chancen
    public void openPool(Player p, Scope s) {
        plugin.db().profile(p.getUniqueId(), since(s), prof -> {
            if (!dbOk(p, prof)) return;
            buildPool(p, s, prof);
        });
    }

    private void buildPool(Player p, Scope s, Profile prof) {
        Holder h = frame("<light_purple><bold>Belohnungen & Chancen");
        RewardManager rm = plugin.rewards();
        double base = plugin.getConfig().getDouble("drops.base-chance");
        double mult = plugin.getConfig().getDouble("event.chance-multiplier", 1.0);
        List<Reward> all = new ArrayList<>();
        for (Rarity r : Rarity.values()) {
            List<Reward> l = new ArrayList<>(rm.list(r));
            l.sort((a, b) -> Double.compare(b.weight, a.weight));
            all.addAll(l);
        }
        for (int i = 0; i < all.size() && i < LIST.length; i++) {
            Reward r = all.get(i);
            double sum = 0;
            for (Reward x : rm.list(r.rarity)) sum += x.weight;
            double pct = sum <= 0 ? 0 : rm.percent(r.rarity) * (r.weight / sum);
            double perOre = base * mult * pct / 100.0;
            List<String> lore = new ArrayList<>();
            lore.add(rarity(r.rarity));
            lore.add("");
            switch (r.type) {
                case MONEY -> lore.add("<gray>Betrag: " + money(r.min) + " <gray>bis " + money(r.max));
                case SPAWNER -> lore.add("<gray>Spawner fuer <white>" + r.mob.name().toLowerCase(Locale.ROOT).replace('_', ' '));
                case ITEM -> lore.add("<gray>Item: <white>" + r.amount + "x " + r.material.name().toLowerCase(Locale.ROOT).replace('_', ' '));
                case GIFT -> lore.add("<gray>Schaltet jeden Tag Crates frei");
                case COMMAND -> lore.add("<gray>Crate-Key");
            }
            lore.add("<gray>Chance beim Drop: <white>" + String.format(Locale.GERMANY, "%.2f", pct) + "%");
            if (perOre > 0) lore.add("<gray>Etwa 1 von <white>" + num(Math.round(1.0 / perOre)) + " <gray>Erzen");
            int got = prof.byReward().getOrDefault(r.id, 0);
            lore.add("");
            lore.add(got > 0 ? "<green>Von dir gefunden: <white>" + got + "x" : "<dark_gray>Noch nicht gefunden");
            Material icon = r.icon != null ? r.icon : switch (r.type) {
                case MONEY -> r.max >= 400_000 ? Material.GOLD_BLOCK : r.max >= 100_000 ? Material.GOLD_INGOT : Material.GOLD_NUGGET;
                case SPAWNER -> Material.SPAWNER;
                case ITEM -> r.material;
                case GIFT -> Material.NETHER_STAR;
                case COMMAND -> Material.TRIPWIRE_HOOK;
            };
            put(h, LIST[i], item(icon, r.display, lore, got > 0), null);
        }
        put(h, 4, item(Material.BOOK, "<white><bold>So funktioniert's", List.of(
                "<gray>Erz abbauen, Chance, Seltenheit, Belohnung.",
                "<gray>Grundchance pro Erz: <white>" + String.format(Locale.GERMANY, "%.2f", base * 100) + "%",
                "<gray>Im Event: <white>x" + mult,
                "<gray>Leuchtende Eintraege hast du schon gefunden."), false), null);
        put(h, 45, back(h, s), null);
        put(h, 49, close(h), null);
        put(h, 53, scopeButton(s), x -> openPool(x, s.flip()));
        show(p, h);
    }

    // ------------------------------------------------------------ Klicks
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        Consumer<Player> a = h.actions.get(e.getSlot());
        if (a == null) return;
        p.playSound(p.getLocation(), "minecraft:ui.button.click", org.bukkit.SoundCategory.MASTER, 0.6f, 1.2f);
        a.accept(p);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }
}
