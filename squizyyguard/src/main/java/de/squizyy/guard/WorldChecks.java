package de.squizyy.guard;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.util.Vector;
import org.bukkit.Bukkit;

/** Weltpruefungen: FastBreak, Nuker, Scaffold, FastPlace, XRay. */
public final class WorldChecks {
    private final ViolationManager vm;

    public WorldChecks(ViolationManager vm) { this.vm = vm; }

    private boolean skip(Player p) {
        return p.hasPermission("squizyyguard.bypass") || Env.creativeLike(p);
    }

    public void onDamage(BlockDamageEvent e) {
        Player p = e.getPlayer();
        PlayerData d = vm.data(p);
        d.lastDig = System.currentTimeMillis();
        d.digBlock = e.getInstaBreak() ? null : e.getBlock();
        d.digStart = d.lastDig;
    }

    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (skip(p)) return;
        PlayerData d = vm.data(p);
        long now = System.currentTimeMillis();
        d.lastDig = now;
        Block b = e.getBlock();
        boolean tagged = Env.tagged(p);

        // ---------------------------------------------------------------- NUKER
        if (vm.enabled(CheckType.NUKER) && !tagged) {
            int tick = Bukkit.getCurrentTick();
            if (tick == d.lastBreakTick) d.breaksThisTick++; else { d.lastBreakTick = tick; d.breaksThisTick = 1; }
            double dist = p.getEyeLocation().distance(b.getLocation().add(0.5, 0.5, 0.5));
            if (d.breaksThisTick > (int) vm.num(CheckType.NUKER, "max-per-tick", 2)) {
                vm.flag(p, CheckType.NUKER, 2, d.breaksThisTick + " Bloecke im selben Tick");
                e.setCancelled(true);
                return;
            }
            if (dist > vm.num(CheckType.NUKER, "max-distance", 7.0)) {
                vm.flag(p, CheckType.NUKER, 2, String.format("Block %.1f Bloecke entfernt", dist));
                e.setCancelled(true);
                return;
            }
        }

        // ---------------------------------------------------------------- FASTBREAK
        if (vm.enabled(CheckType.FASTBREAK) && !tagged && d.digBlock != null && d.digBlock.equals(b)) {
            float speed = b.getBreakSpeed(p);   // Schaden pro Tick, beruecksichtigt Werkzeug, Effizienz, Haste
            if (speed > 0 && speed < 1) {
                double needMs = Math.ceil(1.0 / speed) * 50.0;
                double elapsed = now - d.digStart;
                double min = needMs * vm.num(CheckType.FASTBREAK, "factor", 0.7) - Math.min(p.getPing(), 250);
                if (elapsed < min) {
                    vm.flag(p, CheckType.FASTBREAK, 1.5, String.format("%.0f ms statt %.0f ms", elapsed, needMs));
                    e.setCancelled(true);
                }
            }
        }
        d.digBlock = null;

        // ---------------------------------------------------------------- XRAY
        if (vm.enabled(CheckType.XRAY) && !tagged) {
            Material m = b.getType();
            if (m == Material.STONE || m == Material.DEEPSLATE || m == Material.NETHERRACK) d.stone++;
            else if (m == Material.DIAMOND_ORE || m == Material.DEEPSLATE_DIAMOND_ORE || m == Material.ANCIENT_DEBRIS
                    || m == Material.EMERALD_ORE || m == Material.DEEPSLATE_EMERALD_ORE) {
                boolean hidden = true;
                for (BlockFace f : new BlockFace[]{BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST})
                    if (b.getRelative(f).isPassable()) { hidden = false; break; }
                if (hidden) d.ores++;
            }
            if (d.stone >= (int) vm.num(CheckType.XRAY, "sample", 150)) {
                double ratio = (double) d.ores / d.stone;
                if (d.ores >= (int) vm.num(CheckType.XRAY, "min-ores", 4) && ratio > vm.num(CheckType.XRAY, "max-ratio", 0.04))
                    vm.flag(p, CheckType.XRAY, 4, d.ores + " versteckte Erze auf " + d.stone + " Stein");
                d.stone = 0; d.ores = 0;
            }
        }
    }

    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if (skip(p)) return;
        PlayerData d = vm.data(p);
        long now = System.currentTimeMillis();

        // ---------------------------------------------------------------- FASTPLACE
        if (vm.enabled(CheckType.FASTPLACE)) {
            d.places.addLast(now);
            while (!d.places.isEmpty() && now - d.places.peekFirst() > 1000) d.places.pollFirst();
            double max = vm.num(CheckType.FASTPLACE, "max-per-second", 14);
            if (d.places.size() > max) {
                vm.flag(p, CheckType.FASTPLACE, 1.5, d.places.size() + " Bloecke/s");
                e.setCancelled(true);
                return;
            }
        }

        // ---------------------------------------------------------------- SCAFFOLD
        if (vm.enabled(CheckType.SCAFFOLD) && !Env.tagged(p)) {
            Location eye = p.getEyeLocation();
            Vector toBlock = e.getBlockAgainst().getLocation().add(0.5, 0.5, 0.5).toVector().subtract(eye.toVector());
            double dist = toBlock.length();
            if (dist >= 1.5) {
                double ang = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, eye.getDirection().normalize().dot(toBlock.normalize())))));
                if (ang > vm.num(CheckType.SCAFFOLD, "max-angle", 80)) {
                    vm.flag(p, CheckType.SCAFFOLD, 1.5, String.format("Platziert ohne hinzusehen (%.0f Grad)", ang));
                    if (ang > 110) e.setCancelled(true);
                }
            }
        }
    }
}
