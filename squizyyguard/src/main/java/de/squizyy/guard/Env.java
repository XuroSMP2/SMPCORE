package de.squizyy.guard;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Gemeinsame Hilfen: Blockabfragen, Ausnahmen, Lag-Erkennung. */
public final class Env {
    private Env() {}

    public static double tps() {
        try { double[] t = Bukkit.getTPS(); return t.length > 0 ? Math.min(20.0, t[0]) : 20.0; } catch (Throwable e) { return 20.0; }
    }

    public static boolean liquidOrClimb(Material m) {
        return m == Material.WATER || m == Material.LAVA || m == Material.LADDER || m == Material.VINE || m == Material.SCAFFOLDING
                || m == Material.COBWEB || m == Material.HONEY_BLOCK || m == Material.BUBBLE_COLUMN || m == Material.TWISTING_VINES
                || m == Material.TWISTING_VINES_PLANT || m == Material.WEEPING_VINES || m == Material.WEEPING_VINES_PLANT
                || m == Material.CAVE_VINES || m == Material.CAVE_VINES_PLANT || m == Material.POWDER_SNOW || m == Material.SWEET_BERRY_BUSH;
    }

    public static boolean solidAt(Location l, double dx, double dy, double dz) {
        Block b = l.clone().add(dx, dy, dz).getBlock();
        return !b.isPassable() || b.isLiquid() || liquidOrClimb(b.getType());
    }

    /** Haengt oder steht der Spieler an/auf etwas (Block, Fluessigkeit, Kletterblock)? */
    public static boolean supported(Location l) {
        for (double dx = -0.31; dx <= 0.31; dx += 0.31)
            for (double dz = -0.31; dz <= 0.31; dz += 0.31)
                for (double dy = -0.6; dy <= 1.9; dy += 0.5)
                    if (solidAt(l, dx, dy, dz)) return true;
        return false;
    }

    /** Befindet sich direkt unter den Fuessen etwas Festes? */
    public static boolean onGround(Location l) {
        for (double dx = -0.31; dx <= 0.31; dx += 0.31)
            for (double dz = -0.31; dz <= 0.31; dz += 0.31)
                if (solidAt(l, dx, -0.2, dz)) return true;
        return false;
    }

    public static boolean inLiquid(Location l) {
        return l.getBlock().isLiquid() || l.clone().add(0, 1, 0).getBlock().isLiquid();
    }

    /** Spezialzustaende, in denen normale Bewegungsregeln nicht gelten. */
    public static boolean special(Player p) {
        return p.getAllowFlight() || p.isFlying() || p.isGliding() || p.isRiptiding() || p.isInsideVehicle() || p.isSwimming()
                || p.hasPotionEffect(PotionEffectType.LEVITATION) || p.hasPotionEffect(PotionEffectType.SLOW_FALLING);
    }

    public static int amp(Player p, PotionEffectType t) {
        PotionEffect e = p.getPotionEffect(t);
        return e == null ? -1 : e.getAmplifier();
    }

    public static double speedAttr(Player p) {
        AttributeInstance a = attr(p, "movement_speed", "generic.movement_speed");
        double v = a == null ? 0.1 : a.getValue();
        if (p.isSprinting() && v < 0.12) v *= 1.3;   // Sprint-Bonus, falls der Server ihn nicht im Attribut fuehrt
        return v;
    }

    /** Attribut ueber die Registry suchen (unabhaengig von Umbenennungen zwischen Versionen). */
    public static AttributeInstance attr(org.bukkit.entity.LivingEntity e, String... keys) {
        for (String k : keys) {
            try {
                Attribute a = Registry.ATTRIBUTE.get(NamespacedKey.minecraft(k));
                if (a != null) { AttributeInstance i = e.getAttribute(a); if (i != null) return i; }
            } catch (Throwable ignored) { }
        }
        return null;
    }

    /** Werkzeug mit eigenen Daten (z. B. Squizyy-Tools mit Flaechenabbau) - Kampf-/Weltpruefungen ueberspringen. */
    public static boolean tagged(Player p) {
        org.bukkit.inventory.ItemStack it = p.getInventory().getItemInMainHand();
        if (it == null || it.getType().isAir() || !it.hasItemMeta()) return false;
        org.bukkit.inventory.meta.ItemMeta m = it.getItemMeta();
        return m != null && (m.hasCustomModelData() || !m.getPersistentDataContainer().getKeys().isEmpty());
    }

    public static boolean creativeLike(Player p) {
        GameMode g = p.getGameMode();
        return g == GameMode.CREATIVE || g == GameMode.SPECTATOR;
    }
}
