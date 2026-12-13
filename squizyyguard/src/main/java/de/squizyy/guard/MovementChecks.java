package de.squizyy.guard;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.VoxelShape;

/** Bewegungspruefungen. Alles laeuft auf dem Hauptthread im PlayerMoveEvent. */
public final class MovementChecks {
    private final GuardPlugin plugin;
    private final ViolationManager vm;

    public MovementChecks(GuardPlugin plugin, ViolationManager vm) { this.plugin = plugin; this.vm = vm; }

    /** Gilt fuer alle Pruefungen: wann darf ein Spieler NICHT geprueft werden? */
    public boolean exempt(Player p, PlayerData d) {
        if (!p.isOnline() || p.isDead() || p.hasPermission("squizyyguard.bypass") || Env.creativeLike(p)) return true;
        long n = System.currentTimeMillis();
        if (n < d.exemptUntil) return true;
        return n - d.joined < 5000 || n - d.lastTeleport < 2500 || n - d.lastVelocity < 2500 || n - d.lastDamage < 600
                || n - d.lastGlide < 4000 || n - d.lastFlight < 3000 || n - d.lastVehicle < 3000 || n - d.lastGameMode < 3000
                || Env.special(p);
    }

    private void setback(PlayerMoveEvent e, PlayerData d) {
        Location s = d.lastSafe != null ? d.lastSafe : e.getFrom();
        Location back = s.clone();
        back.setYaw(e.getTo().getYaw());
        back.setPitch(e.getTo().getPitch());
        e.setTo(back);
        d.resetMovement();
    }

    private static boolean ice(Location l) {
        Material m = l.clone().add(0, -0.5, 0).getBlock().getType();
        return m == Material.ICE || m == Material.PACKED_ICE || m == Material.BLUE_ICE || m == Material.FROSTED_ICE;
    }

    private boolean inside(Location l, Pose pose) {
        double h = pose == Pose.SNEAKING ? 1.5 : 1.8;
        BoundingBox pb = new BoundingBox(l.getX() - 0.3, l.getY(), l.getZ() - 0.3, l.getX() + 0.3, l.getY() + h, l.getZ() + 0.3).expand(-0.1);
        int x0 = (int) Math.floor(pb.getMinX()), x1 = (int) Math.floor(pb.getMaxX());
        int y0 = (int) Math.floor(pb.getMinY()), y1 = (int) Math.floor(pb.getMaxY());
        int z0 = (int) Math.floor(pb.getMinZ()), z1 = (int) Math.floor(pb.getMaxZ());
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int z = z0; z <= z1; z++) {
                    if (!l.getWorld().isChunkLoaded(x >> 4, z >> 4)) continue;
                    Block b = l.getWorld().getBlockAt(x, y, z);
                    if (b.isPassable()) continue;
                    VoxelShape vs = b.getCollisionShape();
                    for (BoundingBox bb : vs.getBoundingBoxes())
                        if (bb.clone().shift(x, y, z).overlaps(pb)) return true;
                }
        return false;
    }

    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        PlayerData d = vm.data(p);
        Location from = e.getFrom(), to = e.getTo();
        if (to == null || from.getWorld() != to.getWorld()) { d.resetMovement(); return; }
        long now = System.currentTimeMillis();

        if (exempt(p, d)) {
            d.resetMovement();
            d.lastMoveMs = now;
            d.lastDy = 0;
            d.startY = to.getY();
            if (Env.onGround(to)) d.lastSafe = to.clone();
            return;
        }

        boolean lag = Env.tps() < plugin.getConfig().getDouble("min-tps", 17.5);

        // ---------------------------------------------------------------- TIMER
        long nano = System.nanoTime();
        if (vm.enabled(CheckType.TIMER) && d.lastNano != 0 && !lag) {
            double ms = (nano - d.lastNano) / 1_000_000.0;
            d.timerBalance += 50.0 - ms;
            if (d.timerBalance < -2500) d.timerBalance = -2500;
            if (d.timerBalance > vm.num(CheckType.TIMER, "threshold", 500)) {
                vm.flag(p, CheckType.TIMER, 1.5, "Pakete zu schnell (+" + (int) d.timerBalance + "ms)");
                d.timerBalance = -250;
            }
        } else if (lag) d.timerBalance = 0;
        d.lastNano = nano;

        double dx = to.getX() - from.getX(), dy = to.getY() - from.getY(), dz = to.getZ() - from.getZ();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz < 1e-4 && Math.abs(dy) < 1e-4) return;   // reine Kopfbewegung

        // ---------------------------------------------------------------- BADPACKET
        if (vm.enabled(CheckType.BADPACKET)) {
            double dist = Math.sqrt(horiz * horiz + dy * dy);
            if (Math.abs(to.getPitch()) > 90.5f || dist > vm.num(CheckType.BADPACKET, "max-move", 12)) {
                vm.flag(p, CheckType.BADPACKET, 2, "Pitch " + (int) to.getPitch() + ", Distanz " + String.format("%.1f", dist));
                setback(e, d);
                d.lastMoveMs = now;
                return;
            }
        }

        boolean groundTo = Env.onGround(to), groundFrom = Env.onGround(from), suppTo = Env.supported(to);
        boolean contiguous = now - d.lastMoveMs < 80;
        int jump = Env.amp(p, PotionEffectType.JUMP_BOOST);

        // bouncy Untergrund (Slime, Bett) erzeugt Geschwindigkeit ohne Velocity-Event
        Material below = to.clone().add(0, -0.5, 0).getBlock().getType();
        if (below == Material.SLIME_BLOCK || Tag.BEDS.isTagged(below)) d.lastVelocity = now;

        // ---------------------------------------------------------------- FLY
        if (groundTo) {
            d.startY = to.getY(); d.airTicks = 0; d.hover = 0; d.gravStrikes = 0;
        } else if (!suppTo) {
            d.airTicks++;
            if (d.airTicks == 1) d.startY = from.getY();
            if (vm.enabled(CheckType.FLY)) {
                double limit = vm.num(CheckType.FLY, "max-rise", 1.4) + 0.65 * (jump + 1);
                if (dy > 0 && to.getY() - d.startY > limit) {
                    vm.flag(p, CheckType.FLY, 3, "Steigt " + String.format("%.2f", to.getY() - d.startY) + " Bloecke");
                    setback(e, d);
                    d.lastMoveMs = now; d.lastDy = 0;
                    return;
                }
                if (!lag && Math.abs(dy) < 0.003) {
                    if (++d.hover >= 8) { vm.flag(p, CheckType.FLY, 1.5, "Schwebt in der Luft"); d.hover = 4; }
                } else d.hover = 0;
                if (!lag && contiguous && d.airTicks >= 4) {
                    double expected = Math.max((d.lastDy - 0.08) * 0.98, -3.92);
                    if (dy > expected + 0.04) {
                        if (++d.gravStrikes >= 4) {
                            vm.flag(p, CheckType.FLY, 1.5, "Schwerkraft dy " + String.format("%.3f", dy) + " erwartet " + String.format("%.3f", expected));
                            d.gravStrikes = 0;
                        }
                    } else d.gravStrikes = Math.max(0, d.gravStrikes - 1);
                }
            }
        } else {
            d.airTicks = 0; d.hover = 0; d.gravStrikes = 0; d.startY = to.getY();
        }

        // ---------------------------------------------------------------- NOFALL
        if (vm.enabled(CheckType.NOFALL)) {
            if (p.isOnGround() && !suppTo && dy < -0.3) {
                if (++d.nofallStrikes >= 3) {
                    vm.flag(p, CheckType.NOFALL, 2, "Bodenkontakt in der Luft");
                    d.nofallStrikes = 0;
                    setback(e, d);
                    d.lastMoveMs = now;
                    return;
                }
            } else if (suppTo) d.nofallStrikes = 0;
        }

        // ---------------------------------------------------------------- SPEED
        if (vm.enabled(CheckType.SPEED)) {
            if (lag) { d.speedWinStart = 0; d.speedWinDist = 0; }
            else {
                if (d.speedWinStart == 0) { d.speedWinStart = now; d.speedWinDist = 0; }
                d.speedWinDist += horiz;
                long el = now - d.speedWinStart;
                if (el >= 1000) {
                    if (el <= 2500) {
                        double rate = d.speedWinDist / (el / 1000.0);
                        double limit = 43.17 * Env.speedAttr(p) * 1.27 * vm.num(CheckType.SPEED, "margin", 1.2);
                        if (ice(to) || ice(from)) limit *= 2.0;
                        if (rate > limit) {
                            if (++d.speedStrikes >= 2) {
                                vm.flag(p, CheckType.SPEED, Math.min(3.0, rate / limit * 1.5),
                                        String.format("%.1f b/s (max %.1f)", rate, limit));
                                d.speedStrikes = 0;
                                setback(e, d);
                                d.lastMoveMs = now;
                                return;
                            }
                        } else d.speedStrikes = Math.max(0, d.speedStrikes - 1);
                    }
                    d.speedWinStart = now; d.speedWinDist = 0;
                }
            }
        }

        // ---------------------------------------------------------------- JESUS
        if (vm.enabled(CheckType.JESUS)) {
            Material under = to.clone().add(0, -0.3, 0).getBlock().getType();
            Material feet = to.getBlock().getType();
            boolean boots = p.getInventory().getBoots() != null && p.getInventory().getBoots().containsEnchantment(Enchantment.FROST_WALKER);
            boolean solidNear = false;
            for (double ox = -0.31; ox <= 0.31; ox += 0.31)
                for (double oz = -0.31; oz <= 0.31; oz += 0.31) {
                    Block b = to.clone().add(ox, -0.2, oz).getBlock();
                    if (!b.isPassable() && !b.isLiquid()) solidNear = true;
                }
            if (under == Material.WATER && !to.getBlock().isLiquid() && feet != Material.LILY_PAD && !solidNear && !boots
                    && Math.abs(dy) < 0.02 && horiz > 0.1) {
                if (++d.jesusTicks >= 10) {
                    vm.flag(p, CheckType.JESUS, 2, "Laeuft auf Wasser");
                    d.jesusTicks = 0;
                    setback(e, d);
                    d.lastMoveMs = now;
                    return;
                }
            } else d.jesusTicks = Math.max(0, d.jesusTicks - 1);
        }

        // ---------------------------------------------------------------- STEP
        if (vm.enabled(CheckType.STEP) && groundFrom && contiguous && !lag && !Env.liquidOrClimb(from.getBlock().getType())) {
            double limit = vm.num(CheckType.STEP, "max-step", 0.8) + 0.15 * (jump + 1);
            if (dy > limit) {
                vm.flag(p, CheckType.STEP, 2, "Stufe " + String.format("%.2f", dy) + " Bloecke");
                setback(e, d);
                d.lastMoveMs = now;
                return;
            }
        }

        // ---------------------------------------------------------------- NOSLOW
        if (vm.enabled(CheckType.NOSLOW)) {
            if (p.isHandRaised() && p.isSprinting() && horiz > 0.2) {
                if (++d.noslowTicks >= 8) { vm.flag(p, CheckType.NOSLOW, 1.5, "Sprintet beim Benutzen eines Items"); d.noslowTicks = 0; }
            } else d.noslowTicks = Math.max(0, d.noslowTicks - 1);
        }

        // ---------------------------------------------------------------- PHASE
        if (vm.enabled(CheckType.PHASE) && !lag) {
            Pose pose = p.getPose();
            if (pose == Pose.STANDING || pose == Pose.SNEAKING) {
                if (inside(to, pose) && !inside(from, pose)) {
                    if (++d.phaseTicks >= 2) {
                        vm.flag(p, CheckType.PHASE, 3, "Bewegt sich durch feste Bloecke");
                        setback(e, d);
                        d.lastMoveMs = now;
                        return;
                    }
                } else if (!inside(to, pose)) d.phaseTicks = 0;
            }
        }

        if (groundTo && !inside(to, p.getPose() == Pose.SNEAKING ? Pose.SNEAKING : Pose.STANDING)) d.lastSafe = to.clone();
        d.lastDy = dy;
        d.lastMoveMs = now;
    }
}
