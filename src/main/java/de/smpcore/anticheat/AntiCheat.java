package de.smpcore.anticheat;

import de.smpcore.SMPCore;
import de.smpcore.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Eingebauter Basis-Anticheat (serverseitig, ohne Zusatzplugin).
 * Prueft: Fly, Speed, Reach, KillAura (Blickwinkel), AutoClicker (CPS), X-Ray (Erzquote).
 * Jeder Verstoss gibt Violation Level (VL). Das Team bekommt Warnungen (smpcore.anticheat.alerts).
 * Bei hohem VL gibt es einen Rueckschritt (Fly/Speed) und optional Kick oder einen eigenen Strafbefehl.
 * Er ersetzt keinen spezialisierten Anticheat (z. B. GrimAC), faengt aber die haeufigsten Hacks ab.
 */
public final class AntiCheat implements Listener {
    public enum Check { FLY, SPEED, REACH, KILLAURA, AUTOCLICK, XRAY }

    private static final class State {
        final EnumMap<Check, Double> vl = new EnumMap<>(Check.class);
        long joined = System.currentTimeMillis(), lastVelocity, lastTeleport, lastDamaged;
        Location lastGround;
        int airTicks, hover;
        double startY, lastY;
        long winStart; double winDist; int speedStrikes;
        final ArrayDeque<Long> clicks = new ArrayDeque<>();
        int stone, ores; long xrayStart = System.currentTimeMillis();
        long lastAlert;
        double vl(Check c) { return vl.getOrDefault(c, 0.0); }
    }

    private final SMPCore plugin;
    private final Map<UUID, State> states = new ConcurrentHashMap<>();
    private final Set<UUID> alertsOff = new HashSet<>();

    public AntiCheat(SMPCore plugin) { this.plugin = plugin; }

    // ------------------------------------------------------------ Config
    private boolean enabled() { return plugin.getConfig().getBoolean("anticheat.enabled", true); }
    private boolean on(Check c) { return plugin.getConfig().getBoolean("anticheat.checks." + c.name().toLowerCase() + ".enabled", true); }
    private double num(String path, double def) { return plugin.getConfig().getDouble("anticheat." + path, def); }

    public void start() {
        // VL langsam abbauen, damit einzelne Ausreisser (Lag) nicht aufsummiert werden
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            double decay = num("vl-decay", 0.5);
            for (State s : states.values())
                for (Check c : Check.values()) {
                    double v = s.vl(c);
                    if (v > 0) s.vl.put(c, Math.max(0, v - decay));
                }
        }, 200L, 200L);
    }

    public boolean toggleAlerts(Player p) { return alertsOff.remove(p.getUniqueId()) ? true : !alertsOff.add(p.getUniqueId()) ; }

    public String info(UUID id) {
        State s = states.get(id);
        if (s == null) return "keine Daten";
        StringBuilder b = new StringBuilder();
        for (Check c : Check.values()) b.append(c.name()).append(' ').append(String.format("%.1f", s.vl(c))).append("  ");
        return b.toString().trim();
    }

    public void reset(UUID id) { State s = states.get(id); if (s != null) s.vl.clear(); }

    // ------------------------------------------------------------ Hilfen
    private State st(Player p) { return states.computeIfAbsent(p.getUniqueId(), k -> new State()); }

    private boolean exempt(Player p) {
        if (!enabled()) return true;
        if (p.hasPermission("smpcore.anticheat.bypass")) return true;
        GameMode g = p.getGameMode();
        return g == GameMode.CREATIVE || g == GameMode.SPECTATOR || p.isDead();
    }

    private void flag(Player p, Check c, double add, String detail) {
        if (!on(c)) return;
        State s = st(p);
        double v = s.vl(c) + add;
        s.vl.put(c, v);
        double alertAt = num("alert-vl", 3);
        if (v >= alertAt && System.currentTimeMillis() - s.lastAlert > 1500) {
            s.lastAlert = System.currentTimeMillis();
            String msg = "<red><bold>[AC]</bold> <white>" + Msg.esc(p.getName()) + " <gray>" + c.name() + " <red>VL " + String.format("%.1f", v) + " <dark_gray>" + Msg.esc(detail)
                    + " <gray>(" + p.getPing() + "ms)";
            plugin.getLogger().info("[AC] " + p.getName() + " " + c + " VL " + String.format("%.1f", v) + " " + detail);
            for (Player t : Bukkit.getOnlinePlayers())
                if (t.hasPermission("smpcore.anticheat.alerts") && !alertsOff.contains(t.getUniqueId())) t.sendMessage(Msg.c(msg));
        }
        double kickAt = num("kick-vl", 25);
        if (kickAt > 0 && v >= kickAt) {
            s.vl.put(c, 0.0);
            String cmd = plugin.getConfig().getString("anticheat.punish-command", "");
            if (cmd != null && !cmd.isBlank()) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()).replace("%check%", c.name()));
            else if (plugin.getConfig().getBoolean("anticheat.kick", true)) p.kick(Msg.c("<red>Du wurdest wegen verdächtigem Verhalten (" + c.name() + ") entfernt."));
        }
    }

    private void setback(Player p, State s) {
        if (!plugin.getConfig().getBoolean("anticheat.setback", true)) return;
        Location to = s.lastGround;
        if (to != null && to.getWorld() == p.getWorld()) {
            s.lastTeleport = System.currentTimeMillis();
            p.teleport(to, PlayerTeleportEvent.TeleportCause.PLUGIN);
        }
    }

    private static boolean solidAt(Location l, double dx, double dy, double dz) {
        Block b = l.clone().add(dx, dy, dz).getBlock();
        Material m = b.getType();
        return !b.isPassable() || m == Material.WATER || m == Material.LAVA || m == Material.LADDER || m == Material.VINE
                || m == Material.SCAFFOLDING || m == Material.COBWEB || m == Material.HONEY_BLOCK || m == Material.BUBBLE_COLUMN
                || m == Material.TWISTING_VINES || m == Material.TWISTING_VINES_PLANT || m == Material.WEEPING_VINES || m == Material.WEEPING_VINES_PLANT
                || m == Material.CAVE_VINES || m == Material.CAVE_VINES_PLANT || m == Material.POWDER_SNOW || m == Material.SWEET_BERRY_BUSH;
    }

    /** Steht oder haengt etwas (Block, Fluessigkeit, Kletterblock) in Reichweite des Spielers? */
    private static boolean supported(Location l) {
        for (double dx = -0.31; dx <= 0.31; dx += 0.31)
            for (double dz = -0.31; dz <= 0.31; dz += 0.31)
                for (double dy = -0.6; dy <= 1.9; dy += 0.5)
                    if (solidAt(l, dx, dy, dz)) return true;
        return false;
    }

    private static boolean onGroundBlock(Location l) {
        for (double dx = -0.31; dx <= 0.31; dx += 0.31)
            for (double dz = -0.31; dz <= 0.31; dz += 0.31)
                if (solidAt(l, dx, -0.2, dz)) return true;
        return false;
    }

    private boolean special(Player p) {
        return p.getAllowFlight() || p.isFlying() || p.isGliding() || p.isRiptiding() || p.isInsideVehicle() || p.isSwimming()
                || p.hasPotionEffect(PotionEffectType.LEVITATION) || p.hasPotionEffect(PotionEffectType.SLOW_FALLING);
    }

    private static int amp(Player p, PotionEffectType t) {
        PotionEffect e = p.getPotionEffect(t);
        return e == null ? -1 : e.getAmplifier();
    }

    // ------------------------------------------------------------ Events
    @EventHandler public void onJoin(PlayerJoinEvent e) { State s = st(e.getPlayer()); s.joined = System.currentTimeMillis(); s.lastGround = e.getPlayer().getLocation(); }
    @EventHandler public void onQuit(PlayerQuitEvent e) { states.remove(e.getPlayer().getUniqueId()); alertsOff.remove(e.getPlayer().getUniqueId()); }
    @EventHandler public void onRespawn(PlayerRespawnEvent e) { State s = st(e.getPlayer()); s.lastTeleport = System.currentTimeMillis(); s.airTicks = 0; s.hover = 0; }
    @EventHandler public void onTp(PlayerTeleportEvent e) { State s = st(e.getPlayer()); s.lastTeleport = System.currentTimeMillis(); s.airTicks = 0; s.hover = 0; s.winDist = 0; s.winStart = 0; s.lastGround = e.getTo(); }
    @EventHandler public void onVelocity(PlayerVelocityEvent e) { st(e.getPlayer()).lastVelocity = System.currentTimeMillis(); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (exempt(p) || e.getTo() == null) return;
        Location from = e.getFrom(), to = e.getTo();
        if (from.getWorld() != to.getWorld()) return;
        double dx = to.getX() - from.getX(), dy = to.getY() - from.getY(), dz = to.getZ() - from.getZ();
        if (dx == 0 && dy == 0 && dz == 0) return;
        State s = st(p);
        long now = System.currentTimeMillis();
        boolean grace = now - s.joined < 4000 || now - s.lastTeleport < 2500 || now - s.lastVelocity < 2500;

        boolean ground = onGroundBlock(to);
        if (ground || supported(to) && special(p)) {
            s.airTicks = 0; s.hover = 0; s.startY = to.getY();
            if (ground) s.lastGround = to.clone();
        }

        // ---------------- FLY ----------------
        if (on(Check.FLY) && !grace && !special(p) && !supported(to)) {
            s.airTicks++;
            if (s.airTicks == 1) s.startY = from.getY();
            int jump = amp(p, PotionEffectType.JUMP_BOOST) + 1;
            double maxRise = 1.35 + 0.55 * jump;
            if (to.getY() - s.startY > maxRise) {
                flag(p, Check.FLY, 2, "steigt " + String.format("%.1f", to.getY() - s.startY) + " Blöcke in der Luft");
                setback(p, s);
                s.airTicks = 0;
                return;
            }
            // Schweben: lange in der Luft und kaum Fallbewegung
            if (s.airTicks > 12 && dy > -0.03) s.hover++; else if (dy < -0.1) s.hover = Math.max(0, s.hover - 2);
            if (s.hover >= 10) {
                flag(p, Check.FLY, 1.5, "schwebt (" + s.airTicks + " Ticks in der Luft)");
                setback(p, s);
                s.hover = 0; s.airTicks = 0;
                return;
            }
        }

        // ---------------- SPEED ----------------
        if (on(Check.SPEED) && !grace && !special(p)) {
            if (s.winStart == 0) { s.winStart = now; s.winDist = 0; }
            s.winDist += Math.hypot(dx, dz);
            long dt = now - s.winStart;
            if (dt >= 1000) {
                double bps = s.winDist * 1000.0 / dt;
                int sp = amp(p, PotionEffectType.SPEED) + 1;
                double limit = num("checks.speed.max-bps", 10.5) * (1 + 0.2 * sp);
                Material below = to.clone().add(0, -0.5, 0).getBlock().getType();
                String bn = below.name();
                if (bn.contains("ICE") || below == Material.SLIME_BLOCK) limit *= 1.7;
                if (bps > limit) {
                    if (++s.speedStrikes >= 2) {   // erst wenn zwei Sekunden hintereinander zu schnell (Lag-Schutz)
                        flag(p, Check.SPEED, 1 + Math.min(3, (bps - limit) / 2), String.format("%.1f Blöcke/s (Limit %.1f)", bps, limit));
                        setback(p, s);
                        s.speedStrikes = 0;
                    }
                } else s.speedStrikes = 0;
                s.winStart = now; s.winDist = 0;
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p) || exempt(p)) return;
        Entity t = e.getEntity();
        if (!(t instanceof LivingEntity) || e.getCause() != org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        State s = st(p);
        Location eye = p.getEyeLocation();
        BoundingBox bb = t.getBoundingBox();
        double cx = Math.max(Math.max(bb.getMinX() - eye.getX(), 0), eye.getX() - bb.getMaxX());
        double cy = Math.max(Math.max(bb.getMinY() - eye.getY(), 0), eye.getY() - bb.getMaxY());
        double cz = Math.max(Math.max(bb.getMinZ() - eye.getZ(), 0), eye.getZ() - bb.getMaxZ());
        double dist = Math.sqrt(cx * cx + cy * cy + cz * cz);
        double allowed = num("checks.reach.max", 4.4) + Math.min(1.0, p.getPing() / 400.0);   // Ping-Toleranz
        if (dist > allowed) flag(p, Check.REACH, dist > allowed + 1 ? 3 : 1.5, String.format("Reichweite %.2f (max %.2f)", dist, allowed));

        // Blickwinkel: trifft man jemanden, der klar hinter oder neben einem steht?
        Vector toT = bb.getCenter().subtract(eye.toVector());
        if (toT.lengthSquared() > 2.25) {
            double ang = Math.toDegrees(eye.getDirection().angle(toT.normalize()));
            if (ang > num("checks.killaura.max-angle", 75)) flag(p, Check.KILLAURA, ang > 110 ? 3 : 1.5, String.format("Winkel %.0f°", ang));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwing(PlayerAnimationEvent e) {
        Player p = e.getPlayer();
        if (exempt(p)) return;
        State s = st(p);
        long now = System.currentTimeMillis();
        s.clicks.add(now);
        while (!s.clicks.isEmpty() && now - s.clicks.peek() > 1000) s.clicks.poll();
        int max = (int) num("checks.autoclick.max-cps", 24);
        if (s.clicks.size() > max) flag(p, Check.AUTOCLICK, 1, s.clicks.size() + " CPS (Limit " + max + ")");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (exempt(p) || !on(Check.XRAY)) return;
        State s = st(p);
        Material m = e.getBlock().getType();
        String n = m.name();
        if (n.equals("STONE") || n.equals("DEEPSLATE") || n.equals("NETHERRACK") || n.equals("COBBLESTONE") || n.equals("ANDESITE") || n.equals("DIORITE") || n.equals("GRANITE") || n.equals("TUFF")) s.stone++;
        else if (n.equals("DIAMOND_ORE") || n.equals("DEEPSLATE_DIAMOND_ORE") || n.equals("ANCIENT_DEBRIS") || n.equals("EMERALD_ORE") || n.equals("DEEPSLATE_EMERALD_ORE")) s.ores++;
        long now = System.currentTimeMillis();
        if (s.stone >= 150) {
            double rate = (double) s.ores / s.stone;
            if (s.ores >= 12 && rate > num("checks.xray.max-ratio", 0.10))
                flag(p, Check.XRAY, 4, "Erzquote " + String.format("%.0f%%", rate * 100) + " (" + s.ores + " Erze auf " + s.stone + " Stein)");
            s.stone = 0; s.ores = 0; s.xrayStart = now;
        } else if (now - s.xrayStart > 30 * 60_000L) { s.stone = 0; s.ores = 0; s.xrayStart = now; }
    }
}
