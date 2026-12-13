package de.squizyy.guard;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.Iterator;

/** Kampfpruefungen: Reach, KillAura, MultiAura, AutoClick. */
public final class CombatChecks {
    private final ViolationManager vm;
    private final MovementChecks mv;

    public CombatChecks(ViolationManager vm, MovementChecks mv) { this.vm = vm; this.mv = mv; }

    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p)) return;
        if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;   // Fegeangriff, Dornen usw. ignorieren
        Entity t = e.getEntity();
        if (t == p || !(t instanceof LivingEntity)) return;
        PlayerData d = vm.data(p);
        if (p.hasPermission("squizyyguard.bypass") || p.getGameMode() != GameMode.SURVIVAL && p.getGameMode() != GameMode.ADVENTURE) return;
        if (Env.tagged(p)) return;   // Squizyy-Tools mit Spezialwirkung
        long now = System.currentTimeMillis();
        if (now < d.exemptUntil) return;

        Location eye = p.getEyeLocation();
        BoundingBox bb = t.getBoundingBox();
        double cx = Math.max(bb.getMinX(), Math.min(eye.getX(), bb.getMaxX()));
        double cy = Math.max(bb.getMinY(), Math.min(eye.getY(), bb.getMaxY()));
        double cz = Math.max(bb.getMinZ(), Math.min(eye.getZ(), bb.getMaxZ()));
        double dist = Math.sqrt(Math.pow(eye.getX() - cx, 2) + Math.pow(eye.getY() - cy, 2) + Math.pow(eye.getZ() - cz, 2));

        // ---------------------------------------------------------------- REACH
        if (vm.enabled(CheckType.REACH) && Env.tps() >= 17.5) {
            double range = 3.0;
            AttributeInstance a = Env.attr(p, "entity_interaction_range", "player.entity_interaction_range");
            if (a != null) range = a.getValue();
            double ping = Math.min(p.getPing(), 300) / 300.0;
            double allowed = range + vm.num(CheckType.REACH, "tolerance", 0.25) + ping * vm.num(CheckType.REACH, "ping-bonus", 0.6);
            if (dist > allowed + 0.15) {
                vm.flag(p, CheckType.REACH, Math.min(4.0, 1.0 + (dist - allowed) * 2), String.format("%.2f Bloecke (max %.2f)", dist, allowed));
                if (dist > allowed + vm.num(CheckType.REACH, "cancel-margin", 0.5)) { e.setCancelled(true); return; }
            }
        }

        // ---------------------------------------------------------------- KILLAURA
        if (vm.enabled(CheckType.KILLAURA) && dist > 1.5) {
            Vector look = eye.getDirection().normalize();
            Vector to = bb.getCenter().subtract(eye.toVector()).normalize();
            double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, look.dot(to)))));
            if (angle > vm.num(CheckType.KILLAURA, "max-angle", 75)) {
                vm.flag(p, CheckType.KILLAURA, 1.5, String.format("Winkel %.0f Grad", angle));
                if (angle > 110) { e.setCancelled(true); return; }
            }
        }

        // ---------------------------------------------------------------- MULTIAURA
        if (vm.enabled(CheckType.MULTIAURA)) {
            d.hits.addLast(new long[]{now, t.getEntityId()});
            while (!d.hits.isEmpty() && now - d.hits.peekFirst()[0] > 500) d.hits.pollFirst();
            long distinct = d.hits.stream().mapToLong(h -> h[1]).distinct().count();
            if (distinct >= (long) vm.num(CheckType.MULTIAURA, "min-targets", 3)) {
                vm.flag(p, CheckType.MULTIAURA, 2, distinct + " Ziele in 0,5 s");
                d.hits.clear();
                e.setCancelled(true);
            }
        }
    }

    public void onSwing(PlayerAnimationEvent e) {
        if (e.getAnimationType() != PlayerAnimationType.ARM_SWING || !vm.enabled(CheckType.AUTOCLICK)) return;
        Player p = e.getPlayer();
        if (p.hasPermission("squizyyguard.bypass") || Env.creativeLike(p)) return;
        PlayerData d = vm.data(p);
        long now = System.currentTimeMillis();
        if (now - d.lastDig < 800 || now < d.exemptUntil) { d.clicks.clear(); d.clickLog.clear(); return; }

        d.clicks.addLast(now);
        while (!d.clicks.isEmpty() && now - d.clicks.peekFirst() > 1000) d.clicks.pollFirst();
        double max = vm.num(CheckType.AUTOCLICK, "max-cps", 22);
        if (d.clicks.size() > max) {
            vm.flag(p, CheckType.AUTOCLICK, 1 + (d.clicks.size() - max) / 4.0, d.clicks.size() + " CPS");
            d.clicks.clear();
            return;
        }

        // gleichmaessige Abstaende = Maschine
        d.clickLog.addLast(now);
        while (d.clickLog.size() > 30) d.clickLog.pollFirst();
        if (d.clickLog.size() >= 30 && now - d.clickLog.peekFirst() < 4500) {
            double[] gaps = new double[d.clickLog.size() - 1];
            Iterator<Long> it = d.clickLog.iterator();
            long prev = it.next();
            int i = 0;
            double sum = 0;
            while (it.hasNext()) { long c = it.next(); gaps[i] = c - prev; sum += gaps[i]; prev = c; i++; }
            double avg = sum / gaps.length, var = 0;
            for (double g : gaps) var += (g - avg) * (g - avg);
            double sd = Math.sqrt(var / gaps.length);
            if (avg < 140 && sd < vm.num(CheckType.AUTOCLICK, "min-deviation", 7)) {
                vm.flag(p, CheckType.AUTOCLICK, 2, String.format("zu gleichmaessig (Abw. %.1f ms)", sd));
                d.clickLog.clear();
            }
        }
    }
}
