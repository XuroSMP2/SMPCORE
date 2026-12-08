package de.smpcore.settings;

import de.smpcore.SMPCore;
import de.smpcore.data.PlayerData;
import org.bukkit.Material;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.List;
import java.util.UUID;

/** Persönliche Einstellungen (/settings). Gespeichert in PlayerData.settings. */
public final class SettingsManager implements Listener {
    /** options == null: Schalter (an/aus). Sonst Auswahl: options = IDs, labels = Anzeige, erste Option ist der Standard. */
    public record Def(String id, Material icon, String name, List<String> lore, boolean def, String permission,
                      List<String> options, List<String> labels) {
        public Def(String id, Material icon, String name, List<String> lore, boolean def, String permission) {
            this(id, icon, name, lore, def, permission, null, null);
        }
        public boolean choice() { return options != null; }
    }

    private final SMPCore plugin;
    private final List<Def> defs = List.of(
            new Def("mobspawns", Material.ZOMBIE_HEAD, "Monster-Spawns",
                    List.of("<gray>Aus: In deiner Nähe spawnen keine", "<gray>feindlichen Mobs (nur wenn alle Spieler", "<gray>dort das ausgeschaltet haben)."), true, null),
            new Def("scoreboard", Material.OAK_SIGN, "Scoreboard",
                    List.of("<gray>Die Seitenleiste mit deinen Stats."), true, null),
            new Def("balance_show", Material.GOLD_INGOT, "Kontostand unter meinem Namen",
                    List.of("<gray>Andere sehen dein Geld unter deinem Namen."), true, null),
            new Def("balance_see", Material.SPYGLASS, "Kontostände anderer sehen",
                    List.of("<gray>Zeigt das Geld anderer Spieler", "<gray>unter ihren Namen."), true, null),
            new Def("msg", Material.WRITABLE_BOOK, "Private Nachrichten",
                    List.of("<gray>Aus: niemand kann dir per /msg schreiben", "<gray>(das Team schon)."), true, null),
            new Def("tpa", Material.ENDER_PEARL, "TP-Anfragen",
                    List.of("<gray>Aus: niemand kann dir /tpa oder", "<gray>/tpahere schicken."), true, null),
            new Def("pay", Material.EMERALD, "Geld empfangen",
                    List.of("<gray>Aus: niemand kann dir per /pay", "<gray>Geld oder Stars senden (auch nicht /pay *)."), true, null),
            new Def("nightvision", Material.ENDER_EYE, "Nachtsicht",
                    List.of("<gray>Dauerhafte Nachtsicht.", "<dark_gray>Nur mit Berechtigung."), false, "smpcore.settings.nightvision"),
            new Def("chat_show", Material.PAPER, "Öffentlicher Chat",
                    List.of("<gray>Aus: du siehst den öffentlichen Chat nicht", "<gray>(private Nachrichten, Clan und", "<gray>System-Meldungen bleiben)."), true, null),
            new Def("mention_sound", Material.NOTE_BLOCK, "Ping bei Erwähnung",
                    List.of("<gray>Ein Ton, wenn jemand im Chat", "<gray>deinen Namen schreibt."), true, null),
            new Def("tips", Material.BELL, "Tipps im Chat",
                    List.of("<gray>Aus: keine automatischen Tipps", "<gray>und Ankündigungen im Chat."), true, null),
            new Def("ptime", Material.CLOCK, "Eigene Tageszeit",
                    List.of("<gray>Nur für dich: die Tageszeit festlegen,", "<gray>unabhängig vom Server."), false, null,
                    List.of("normal", "day", "noon", "sunset", "night"), List.of("Normal", "Morgen", "Mittag", "Sonnenuntergang", "Nacht")),
            new Def("pweather", Material.WATER_BUCKET, "Eigenes Wetter",
                    List.of("<gray>Nur für dich: immer klar oder Regen,", "<gray>unabhängig vom Server."), false, null,
                    List.of("normal", "clear", "rain"), List.of("Normal", "Immer klar", "Immer Regen")),
            new Def("kill_effect", Material.NETHERITE_SWORD, "Kill-Effekt",
                    List.of("<gray>Ein Effekt am Ort, an dem du", "<gray>einen Spieler besiegst."), false, null,
                    List.of("off", "lightning", "flames", "hearts", "totem"), List.of("Aus", "Blitz", "Flammen", "Herzen", "Totem"))
    );

    public SettingsManager(SMPCore plugin) { this.plugin = plugin; }

    public List<Def> all() { return defs; }

    public Def get(String id) { for (Def d : defs) if (d.id().equals(id)) return d; return null; }

    /** Gewaehlte Option einer Auswahl-Einstellung (erste Option = Standard). */
    public String choice(UUID id, String key) {
        Def def = get(key);
        if (def == null || !def.choice()) return "";
        PlayerData d = plugin.data().get(id);
        String v = d == null ? null : d.prefs.get(key);
        return v != null && def.options().contains(v) ? v : def.options().get(0);
    }

    public String choiceLabel(UUID id, String key) {
        Def def = get(key);
        return def == null || !def.choice() ? "" : def.labels().get(def.options().indexOf(choice(id, key)));
    }

    /** Naechste Option waehlen und anwenden. */
    public String cycle(Player p, String key) {
        Def def = get(key);
        if (def == null || !def.choice()) return "";
        PlayerData d = plugin.data().get(p.getUniqueId());
        if (d == null) return "";
        int i = def.options().indexOf(choice(p.getUniqueId(), key));
        String next = def.options().get((i + 1) % def.options().size());
        if (next.equals(def.options().get(0))) d.prefs.remove(key); else d.prefs.put(key, next);
        applyPersonal(p);
        return next;
    }

    /** Eigene Zeit/Wetter auf den Spieler anwenden. */
    public void applyPersonal(Player p) {
        switch (choice(p.getUniqueId(), "ptime")) {
            case "day" -> p.setPlayerTime(1000, false);
            case "noon" -> p.setPlayerTime(6000, false);
            case "sunset" -> p.setPlayerTime(12500, false);
            case "night" -> p.setPlayerTime(18000, false);
            default -> p.resetPlayerTime();
        }
        switch (choice(p.getUniqueId(), "pweather")) {
            case "clear" -> p.setPlayerWeather(org.bukkit.WeatherType.CLEAR);
            case "rain" -> p.setPlayerWeather(org.bukkit.WeatherType.DOWNFALL);
            default -> p.resetPlayerWeather();
        }
    }

    public boolean on(UUID id, String key) {
        PlayerData d = plugin.data().get(id);
        if (d == null) return true;
        if (key.equals("scoreboard")) return !d.scoreboardOff;
        Def def = get(key);
        Boolean v = d.settings.get(key);
        return v != null ? v : (def == null || def.def());
    }

    public void set(Player p, String key, boolean value) {
        PlayerData d = plugin.data().get(p.getUniqueId());
        if (d == null) return;
        if (key.equals("scoreboard")) d.scoreboardOff = !value;
        else d.settings.put(key, value);
        if (key.equals("nightvision")) applyNightVision(p);
    }

    public boolean toggle(Player p, String key) {
        boolean n = !on(p.getUniqueId(), key);
        set(p, key, n);
        return n;
    }

    public void applyNightVision(Player p) {
        boolean want = on(p.getUniqueId(), "nightvision") && p.hasPermission("smpcore.settings.nightvision");
        if (want) p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        else {
            PotionEffect e = p.getPotionEffect(PotionEffectType.NIGHT_VISION);
            if (e != null && e.getDuration() == PotionEffect.INFINITE_DURATION) p.removePotionEffect(PotionEffectType.NIGHT_VISION);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (!plugin.feature("settings")) return;
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!e.getPlayer().isOnline()) return;
            if (on(e.getPlayer().getUniqueId(), "nightvision")) applyNightVision(e.getPlayer());
            applyPersonal(e.getPlayer());
        }, 20L);
    }

    /** Feindliche Mobs spawnen nicht, wenn alle Spieler in der Nähe "Monster-Spawns" ausgeschaltet haben. */
    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent e) {
        if (!plugin.feature("settings") || !(e.getEntity() instanceof Enemy)) return;
        CreatureSpawnEvent.SpawnReason r = e.getSpawnReason();
        if (r != CreatureSpawnEvent.SpawnReason.NATURAL && r != CreatureSpawnEvent.SpawnReason.REINFORCEMENTS) return;
        double radius = plugin.getConfig().getDouble("settings.mobspawn-radius", 64);
        boolean any = false;
        for (Player p : e.getLocation().getNearbyPlayers(radius)) {
            any = true;
            if (on(p.getUniqueId(), "mobspawns")) return;
        }
        if (any) e.setCancelled(true);
    }

    /** Chat: wer "Öffentlicher Chat" ausgeschaltet hat, sieht ihn nicht; Erwähnung loest einen Ton aus. */
    @EventHandler(priority = org.bukkit.event.EventPriority.LOW, ignoreCancelled = true)
    public void onChatFilter(io.papermc.paper.event.player.AsyncChatEvent e) {
        if (!plugin.feature("settings")) return;
        Player sender = e.getPlayer();
        e.viewers().removeIf(a -> a instanceof Player v && !v.equals(sender) && !on(v.getUniqueId(), "chat_show"));
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void onChatMention(io.papermc.paper.event.player.AsyncChatEvent e) {
        if (!plugin.feature("settings")) return;
        String msg = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(e.message());
        Player sender = e.getPlayer();
        List<Player> hit = new java.util.ArrayList<>();
        for (Player p : org.bukkit.Bukkit.getOnlinePlayers()) {
            if (p.equals(sender) || !on(p.getUniqueId(), "mention_sound") || !on(p.getUniqueId(), "chat_show")) continue;
            if (java.util.regex.Pattern.compile("(?<![A-Za-z0-9_])" + java.util.regex.Pattern.quote(p.getName()) + "(?![A-Za-z0-9_])",
                    java.util.regex.Pattern.CASE_INSENSITIVE).matcher(msg).find()) hit.add(p);
        }
        if (hit.isEmpty()) return;
        org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
            for (Player p : hit) if (p.isOnline()) p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.4f);
        });
    }

    /** Kill-Effekt des Moerders am Ort des Todes. */
    @EventHandler
    public void onKill(org.bukkit.event.entity.PlayerDeathEvent e) {
        if (!plugin.feature("settings")) return;
        Player killer = e.getEntity().getKiller();
        if (killer == null || killer.equals(e.getEntity())) return;
        org.bukkit.Location l = e.getEntity().getLocation().add(0, 1, 0);
        switch (choice(killer.getUniqueId(), "kill_effect")) {
            case "lightning" -> l.getWorld().strikeLightningEffect(l);
            case "flames" -> l.getWorld().spawnParticle(org.bukkit.Particle.FLAME, l, 60, 0.4, 0.6, 0.4, 0.05);
            case "hearts" -> l.getWorld().spawnParticle(org.bukkit.Particle.HEART, l, 20, 0.5, 0.6, 0.5, 0);
            case "totem" -> l.getWorld().spawnParticle(org.bukkit.Particle.TOTEM_OF_UNDYING, l, 60, 0.4, 0.8, 0.4, 0.3);
            default -> { }
        }
    }
}
