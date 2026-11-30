package de.xurosmp.goldenesgeschenk;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.scheduler.BukkitRunnable;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Duration;
import java.util.Locale;

/** Sounds, Partikel, Titel, Chat, Broadcast und Animationen je nach Seltenheit. */
public final class Effects {
    private static final DecimalFormat MONEY = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.GERMANY));
    private final GoldenesGeschenk plugin;

    public Effects(GoldenesGeschenk plugin) { this.plugin = plugin; }

    public static String fmtMoney(double v) { synchronized (MONEY) { return MONEY.format(v); } }

    private ConfigurationSection rc(Rarity r) { return plugin.getConfig().getConfigurationSection("rarities." + r.id()); }

    public String rarityName(Rarity r) {
        ConfigurationSection c = rc(r);
        return c == null ? r.name() : c.getString("name", r.name());
    }

    public String rarityColor(Rarity r) {
        ConfigurationSection c = rc(r);
        return c == null ? "<white>" : c.getString("color", "<white>");
    }

    /** Komplette Fund-Praesentation. origin = Position des Erzes (oder Spielerposition bei /give). */
    public void announce(Player p, RewardManager.Grant g, Location origin) {
        Reward r = g.reward();
        Rarity ra = r.rarity;
        ConfigurationSection c = rc(ra);
        if (c == null) return;
        Messages m = plugin.messages();
        String rname = rarityName(ra);
        String disp = r.display;

        // Chat
        String key = switch (r.type) { case MONEY -> "found-money"; case SPAWNER -> "found-spawner"; case GIFT -> "found-gift"; default -> "found"; };
        p.sendMessage(m.p(key, "reward", disp, "amount", g.amountText(), "rarity", rname, "picks", plugin.daily().picksPerDay()));
        if (r.type == Reward.Type.MONEY) countUp(p, g.money());
        if (g.inventoryFull()) p.sendMessage(m.p("inventory-full"));

        // Titel
        String t = c.getString("title", "");
        String sub = m.raw(r.type == Reward.Type.MONEY ? "title-sub-money" : "title-sub");
        p.showTitle(Title.title(Messages.MM.deserialize(t + " " + rname),
                Messages.MM.deserialize(Messages.fill(sub, "reward", disp, "amount", g.amountText())),
                Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(3000), Duration.ofMillis(800))));

        // Sounds
        float pitch = (float) c.getDouble("pitch", 1.0);
        sound(p, origin, c.getString("sound", ""), pitch);
        String s2 = c.getString("sound2", "");
        if (!s2.isEmpty()) sound(p, origin, s2, 1.0f);

        // Partikel
        Location center = origin.clone().add(0.5, 0.5, 0.5);
        particle(center, c.getString("particle", "HAPPY_VILLAGER"), c.getInt("particles", 20));

        // Broadcast
        boolean bc = c.getBoolean("broadcast", false);
        double min = plugin.getConfig().getDouble("drops.broadcast-money-min", 0);
        if (!bc && r.type == Reward.Type.MONEY && min > 0 && g.money() >= min) bc = true;
        if (bc) {
            String amt = r.type == Reward.Type.MONEY ? " <gray>(<green>" + g.amountText() + "$<gray>)" : "";
            Bukkit.broadcast(m.p("broadcast", "player", Messages.esc(p.getName()), "reward", disp, "amount", amt, "rarity", rname));
        }

        // Animation
        String anim = c.getString("animation", "NONE").toUpperCase(Locale.ROOT);
        switch (anim) {
            case "BURST" -> particle(center, "END_ROD", 30);
            case "HELIX" -> helix(origin, c.getString("particle", "END_ROD"), 1, 50, false);
            case "MYTHIC" -> helix(origin, "FLAME", 2, 70, true);
            default -> { }
        }
    }

    /** Geld-Anzeige unten: Zahl zaehlt von 0 auf den gefundenen Betrag hoch (das Geld ist bereits gutgeschrieben). */
    private void countUp(Player p, double target) {
        var cfg = plugin.getConfig();
        if (!cfg.getBoolean("count-up.enabled", true)) return;
        final int ticks = Math.max(5, cfg.getInt("count-up.ticks", 50));
        final int hold = Math.max(0, cfg.getInt("count-up.hold-ticks", 40));
        new BukkitRunnable() {
            int t = 0;
            @Override public void run() {
                if (!p.isOnline() || t > ticks + hold) { cancel(); if (p.isOnline()) p.sendActionBar(Component.empty()); return; }
                double f = Math.min(1.0, (double) t / ticks);
                double eased = 1 - Math.pow(1 - f, 3);              // schnell am Anfang, am Ende langsam
                p.sendActionBar(plugin.messages().c("actionbar-money", "amount", fmtMoney(Math.floor(target * eased))));
                if (t <= ticks && t % 2 == 0) p.playSound(p.getLocation(), "minecraft:block.note_block.hat", SoundCategory.MASTER, 0.4f, 0.6f + (float) f * 1.4f);
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void sound(Player p, Location at, String key, float pitch) {
        if (key == null || key.isEmpty()) return;
        try { p.playSound(at, key, SoundCategory.MASTER, 1.0f, pitch); } catch (Exception ignored) { }
    }

    private void particle(Location l, String name, int count) {
        try {
            Particle pa = Particle.valueOf(name.toUpperCase(Locale.ROOT));
            l.getWorld().spawnParticle(pa, l, count, 0.4, 0.4, 0.4, 0.05);
        } catch (Exception e) {
            plugin.getLogger().warning("Partikel '" + name + "' konnte nicht gespielt werden: " + e.getMessage());
        }
    }

    /** Aufsteigende Spirale; beim Mythic-Finale Blitz (nur Effekt, kein Schaden) + Feuerwerk. */
    private void helix(Location base, String particleName, int arms, int ticks, boolean finale) {
        final World w = base.getWorld();
        Particle pa;
        try { pa = Particle.valueOf(particleName.toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { pa = Particle.END_ROD; }
        final Particle fpa = pa;
        new BukkitRunnable() {
            int t = 0;
            @Override public void run() {
                if (t >= ticks) {
                    cancel();
                    Location top = base.clone().add(0.5, 0.5, 0.5);
                    if (finale) {
                        w.strikeLightningEffect(top);
                        w.spawnParticle(Particle.TOTEM_OF_UNDYING, top, 120, 0.6, 0.8, 0.6, 0.4);
                    }
                    firework(top, finale);
                    return;
                }
                double a = t * 0.45;
                double y = t * 0.06;
                double rad = 1.1 - t * 0.008;
                for (int k = 0; k < arms; k++) {
                    double ang = a + k * Math.PI * 2 / arms;
                    Location l = base.clone().add(0.5 + Math.cos(ang) * rad, 0.2 + y, 0.5 + Math.sin(ang) * rad);
                    w.spawnParticle(fpa, l, 1, 0, 0, 0, 0);
                }
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void firework(Location l, boolean mythic) {
        try {
            Firework fw = l.getWorld().spawn(l, Firework.class, f -> {
                FireworkMeta meta = f.getFireworkMeta();
                meta.addEffect(FireworkEffect.builder()
                        .with(mythic ? FireworkEffect.Type.BALL_LARGE : FireworkEffect.Type.STAR)
                        .withColor(mythic ? Color.RED : Color.YELLOW, Color.ORANGE)
                        .withFade(Color.WHITE).trail(true).flicker(true).build());
                f.setFireworkMeta(meta);
            });
            fw.detonate();
        } catch (Exception e) {
            plugin.getLogger().warning("Feuerwerk-Effekt fehlgeschlagen: " + e.getMessage());
        }
    }
}
