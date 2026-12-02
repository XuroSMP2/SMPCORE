package de.xurosmp.goldenesgeschenk;

import org.bukkit.entity.Player;
import org.bukkit.Location;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/** Goldenes Geschenk: zufaellige Belohnungen beim Erzabbau. */
public final class GoldenesGeschenk extends JavaPlugin {
    private Messages messages;
    private RewardManager rewards;
    private EconomyHook economy;
    private EventManager events;
    private StatsDatabase db;
    private Effects effects;
    private SpawnerItems spawners;
    private PlacedBlocks placed;
    private DropListener listener;
    private DailyManager daily;
    private GiftGui gui;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        messages = new Messages(this);
        messages.load();
        economy = new EconomyHook(this);
        economy.setup();
        spawners = new SpawnerItems(this);
        spawners.loadSecret();
        placed = new PlacedBlocks(this);
        effects = new Effects(this);
        rewards = new RewardManager(this);
        rewards.load();
        db = new StatsDatabase(this);
        db.start();
        daily = new DailyManager(this);
        daily.load();
        getServer().getPluginManager().registerEvents(daily, this);
        gui = new GiftGui(this);
        getServer().getPluginManager().registerEvents(gui, this);
        events = new EventManager(this);
        events.enable();
        listener = new DropListener(this);
        listener.reload();
        getServer().getPluginManager().registerEvents(listener, this);

        PluginCommand cmd = getCommand("goldenesgeschenk");
        if (cmd != null) {
            GiftCommand gc = new GiftCommand(this);
            cmd.setExecutor(gc);
            cmd.setTabCompleter(gc);
        }
        getLogger().info("Goldenes Geschenk bereit: " + rewards.all().size() + " Belohnungen.");
    }

    @Override
    public void onDisable() {
        if (events != null) events.disable();
        if (db != null) db.stop();
    }

    /** Config, Nachrichten, Belohnungen und Wirtschaft neu laden (Datenbank/Speichertyp: Neustart noetig). */
    public void reloadAll() {
        reloadConfig();
        messages.load();
        economy.setup();
        rewards.load();
        listener.reload();
    }

    /** Eine Belohnung vergeben + Effekte, Event- und Datenbank-Statistik. Nur im Hauptthread aufrufen. */
    public void give(Player p, Reward r, Location origin) {
        RewardManager.Grant g = rewards.grant(p, r);
        effects.announce(p, g, origin);
        events.record(p, g.money());
        db.recordFind(p.getUniqueId(), p.getName(), r, g.money());
        getLogger().info(p.getName() + " erhielt " + r.id + " (" + r.rarity.id() + ")" + (g.money() > 0 ? " " + Effects.fmtMoney(g.money()) : ""));
    }

    public DailyManager daily() { return daily; }
    public GiftGui gui() { return gui; }
    public Messages messages() { return messages; }
    public RewardManager rewards() { return rewards; }
    public EconomyHook economy() { return economy; }
    public EventManager events() { return events; }
    public StatsDatabase db() { return db; }
    public Effects effects() { return effects; }
    public SpawnerItems spawners() { return spawners; }
    public PlacedBlocks placed() { return placed; }
}
