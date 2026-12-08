package de.smpcore.edit;

import de.smpcore.SMPCore;
import de.smpcore.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntFunction;

/**
 * Eigenes Edit-System (WorldEdit-Ersatz): Auswahl per Wand, set/replace/walls/sphere/cyl/copy/paste/undo ...
 * Alle Aenderungen laufen in Zeitscheiben ueber die Ticks (kein Lag), jede Aktion ist rueckgaengig machbar.
 */
public final class EditManager {
    public static final int NORMAL = 0, UNDO = 1, REDO = 2;

    private final SMPCore plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final ArrayDeque<Job> queue = new ArrayDeque<>();
    private BukkitTask task;
    public final NamespacedKey wandKey;

    public EditManager(SMPCore plugin) {
        this.plugin = plugin;
        this.wandKey = new NamespacedKey(plugin, "edit_wand");
    }

    public void start() {
        if (task != null) task.cancel();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
        queue.clear();
    }

    // ------------------------------------------------------------------ Konfiguration

    public boolean enabled() { return plugin.getConfig().getBoolean("edit.enabled", true); }
    public int maxBlocks() { return Math.max(1000, plugin.getConfig().getInt("edit.max-blocks", 500_000)); }
    public int maxRadius() { return Math.max(1, plugin.getConfig().getInt("edit.max-radius", 64)); }
    private int history() { return Math.max(1, plugin.getConfig().getInt("edit.history", 20)); }
    private long budgetNanos() { return Math.max(2, plugin.getConfig().getInt("edit.budget-ms", 25)) * 1_000_000L; }
    public Material wandMaterial() {
        Material m = Material.matchMaterial(plugin.getConfig().getString("edit.wand", "WOODEN_AXE"));
        return m == null ? Material.WOODEN_AXE : m;
    }

    public boolean worldAllowed(World w) {
        List<String> off = plugin.getConfig().getStringList("edit.disabled-worlds");
        for (String s : off) if (s.equalsIgnoreCase(w.getName())) return false;
        return true;
    }

    public int limit(Player p) { return p.hasPermission("smpcore.edit.unlimited") ? Integer.MAX_VALUE : maxBlocks(); }

    // ------------------------------------------------------------------ Wand

    public ItemStack wand() {
        ItemStack it = new ItemStack(wandMaterial());
        ItemMeta m = it.getItemMeta();
        m.displayName(Msg.item("<gradient:#7cf:#a7f><bold>Edit-Wand"));
        m.lore(List.of(Msg.item("<gray>Linksklick: <white>Position 1"), Msg.item("<gray>Rechtsklick: <white>Position 2")));
        m.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(m);
        return it;
    }

    public boolean isWand(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return false;
        return it.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }

    // ------------------------------------------------------------------ Sitzungen

    public static final class Session {
        public World world;
        public int[] p1, p2;
        public Clip clip;
        public final ArrayDeque<Change> undo = new ArrayDeque<>();
        public final ArrayDeque<Change> redo = new ArrayDeque<>();
        public int pending;

        public void setPos(Player p, int which, int x, int y, int z) {
            if (world == null || !world.equals(p.getWorld())) { world = p.getWorld(); p1 = null; p2 = null; }
            if (which == 1) p1 = new int[]{x, y, z}; else p2 = new int[]{x, y, z};
        }

        /** {minX,minY,minZ,maxX,maxY,maxZ} oder null. */
        public int[] sel(Player p) {
            if (p1 == null || p2 == null || world == null || !world.equals(p.getWorld())) return null;
            return new int[]{Math.min(p1[0], p2[0]), Math.min(p1[1], p2[1]), Math.min(p1[2], p2[2]),
                    Math.max(p1[0], p2[0]), Math.max(p1[1], p2[1]), Math.max(p1[2], p2[2])};
        }

        public void setSel(int[] s) { p1 = new int[]{s[0], s[1], s[2]}; p2 = new int[]{s[3], s[4], s[5]}; }
    }

    public Session session(Player p) { return sessions.computeIfAbsent(p.getUniqueId(), k -> new Session()); }
    public void forget(Player p) { sessions.remove(p.getUniqueId()); }

    // ------------------------------------------------------------------ Aenderungen / Rueckgaengig

    public static final class Change {
        final World world;
        int[] x = new int[256], y = new int[256], z = new int[256];
        BlockData[] old = new BlockData[256];
        final Map<Integer, BlockState> states = new HashMap<>();
        int n;

        Change(World w) { world = w; }

        void add(int px, int py, int pz, BlockData d, BlockState st) {
            if (n == x.length) {
                int c = n * 2;
                x = Arrays.copyOf(x, c); y = Arrays.copyOf(y, c); z = Arrays.copyOf(z, c); old = Arrays.copyOf(old, c);
            }
            x[n] = px; y[n] = py; z[n] = pz; old[n] = d;
            if (st != null) states.put(n, st);
            n++;
        }

        public int size() { return n; }
    }

    /** Kopierte Bloecke (relativ zum Kopierpunkt). */
    public static final class Clip {
        public int n;
        public int[] rx, ry, rz;
        public BlockData[] data;
        public BlockState[] states;

        public int[] size() {
            if (n == 0) return new int[]{0, 0, 0};
            int a = Integer.MAX_VALUE, b = Integer.MAX_VALUE, c = Integer.MAX_VALUE;
            int d = Integer.MIN_VALUE, e = Integer.MIN_VALUE, f = Integer.MIN_VALUE;
            for (int i = 0; i < n; i++) {
                a = Math.min(a, rx[i]); b = Math.min(b, ry[i]); c = Math.min(c, rz[i]);
                d = Math.max(d, rx[i]); e = Math.max(e, ry[i]); f = Math.max(f, rz[i]);
            }
            return new int[]{d - a + 1, e - b + 1, f - c + 1};
        }
    }

    private static final class Job {
        final UUID owner; final World world; final Positions pos;
        final IntFunction<BlockData> target; final IntFunction<BlockState> states;
        final int kind; final Change change; final String label; int idx; Player who;

        Job(UUID owner, World world, Positions pos, IntFunction<BlockData> target, IntFunction<BlockState> states,
            int kind, String label) {
            this.owner = owner; this.world = world; this.pos = pos; this.target = target; this.states = states;
            this.kind = kind; this.label = label; this.change = new Change(world);
        }
    }

    /** true = angenommen. Prueft Welt und Groesse. */
    public boolean submit(Player p, World w, Positions pos, IntFunction<BlockData> target,
                          IntFunction<BlockState> states, String label, int kind) {
        if (!enabled()) { Msg.error(p, "Das Edit-System ist deaktiviert."); return false; }
        if (!worldAllowed(w)) { Msg.error(p, "In dieser Welt ist das Edit-System gesperrt."); return false; }
        if (pos.size > limit(p)) {
            Msg.error(p, "Zu gross: " + pos.size + " Bloecke (Maximum " + maxBlocks() + ").");
            return false;
        }
        Session s = session(p);
        s.pending++;
        queue.add(new Job(p.getUniqueId(), w, pos, target, states, kind, label));
        int ahead = queue.size() - 1;
        Msg.send(p, "<gray>" + pos.size + " Bloecke in der Warteschlange" + (ahead > 0 ? " (" + ahead + " davor)" : "") + " ...");
        return true;
    }

    private void tick() {
        Job j = queue.peek();
        if (j == null) return;
        long end = System.nanoTime() + budgetNanos();
        int minH = j.world.getMinHeight(), maxH = j.world.getMaxHeight();
        j.who = Bukkit.getPlayer(j.owner);
        try {
            while (j.idx < j.pos.size) {
                for (int k = 0; k < 128 && j.idx < j.pos.size; k++) step(j, minH, maxH);
                if (System.nanoTime() > end) return;
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("[Edit] Fehler: " + t);
            j.idx = j.pos.size;
        }
        queue.poll();
        finish(j);
    }

    private void step(Job j, int minH, int maxH) {
        int i = j.idx++;
        int x = j.pos.x[i], y = j.pos.y[i], z = j.pos.z[i];
        if (y < minH || y >= maxH) return;
        BlockData nd = j.target.apply(i);
        if (nd == null) return;
        if (j.kind == NORMAL && plugin.guard() != null && !plugin.guard().canEdit(j.who, j.world, x, y, z)) return;
        Block b = j.world.getBlockAt(x, y, z);
        BlockData od = b.getBlockData();
        BlockState st = j.states == null ? null : j.states.apply(i);
        boolean tile = hasTile(od.getMaterial());
        if (od.equals(nd) && !tile && st == null) return;
        j.change.add(x, y, z, od, tile ? b.getState() : null);
        b.setBlockData(nd, false);
        if (st != null) {
            try { st.copy(b.getLocation()).update(true, false); } catch (Throwable ignored) { }
        }
    }

    private void finish(Job j) {
        Session s = sessions.get(j.owner);
        Player p = Bukkit.getPlayer(j.owner);
        if (s != null) {
            s.pending = Math.max(0, s.pending - 1);
            if (j.change.n > 0) {
                ArrayDeque<Change> into = j.kind == UNDO ? s.redo : s.undo;
                into.push(j.change);
                while (into.size() > history()) into.removeLast();
                if (j.kind == NORMAL) s.redo.clear();
            }
        }
        if (p != null) Msg.ok(p, j.label + ": <white>" + j.change.n + " <green>Bloecke geaendert.");
    }

    /** Macht die letzte Aktion rueckgaengig (undo=true) bzw. stellt sie wieder her. */
    public boolean revert(Player p, boolean undo) {
        Session s = session(p);
        if (s.pending > 0) { Msg.error(p, "Warte, bis deine laufende Aktion fertig ist."); return false; }
        Change c = (undo ? s.undo : s.redo).poll();
        if (c == null) { Msg.error(p, undo ? "Nichts zum Rueckgaengigmachen." : "Nichts zum Wiederherstellen."); return false; }
        Positions pos = new Positions();
        BlockData[] data = new BlockData[c.n];
        BlockState[] st = new BlockState[c.n];
        for (int i = c.n - 1, k = 0; i >= 0; i--, k++) {   // rueckwaerts, damit ueberlappende Schritte stimmen
            pos.add(c.x[i], c.y[i], c.z[i]);
            data[k] = c.old[i];
            st[k] = c.states.get(i);
        }
        return submit(p, c.world, pos, k -> data[k], k -> st[k], undo ? "Rueckgaengig" : "Wiederhergestellt", undo ? UNDO : REDO);
    }

    // ------------------------------------------------------------------ Hilfen

    public static boolean hasTile(Material m) {
        String n = m.name();
        return n.endsWith("CHEST") || n.equals("BARREL") || n.endsWith("FURNACE") || n.equals("SMOKER")
                || n.endsWith("SHULKER_BOX") || n.equals("HOPPER") || n.equals("DISPENSER") || n.equals("DROPPER")
                || n.endsWith("_SIGN") || n.endsWith("_BANNER") || n.equals("SPAWNER") || n.equals("BREWING_STAND")
                || n.equals("LECTERN") || n.equals("JUKEBOX") || n.equals("DECORATED_POT") || n.equals("CHISELED_BOOKSHELF")
                || n.endsWith("_HEAD") || n.endsWith("_SKULL") || n.endsWith("COMMAND_BLOCK") || n.equals("BEACON")
                || n.equals("ENCHANTING_TABLE") || n.equals("COMPARATOR") || n.equals("DAYLIGHT_DETECTOR")
                || n.equals("CRAFTER") || n.equals("SCULK_SENSOR") || n.equals("SCULK_SHRIEKER") || n.endsWith("_BED");
    }

    public Clip copy(Player p, int[] s) {
        World w = p.getWorld();
        int ox = p.getLocation().getBlockX(), oy = p.getLocation().getBlockY(), oz = p.getLocation().getBlockZ();
        int total = (s[3] - s[0] + 1) * (s[4] - s[1] + 1) * (s[5] - s[2] + 1);
        Clip c = new Clip();
        c.rx = new int[total]; c.ry = new int[total]; c.rz = new int[total];
        c.data = new BlockData[total]; c.states = new BlockState[total];
        int n = 0;
        for (int y = s[1]; y <= s[4]; y++)
            for (int z = s[2]; z <= s[5]; z++)
                for (int x = s[0]; x <= s[3]; x++) {
                    Block b = w.getBlockAt(x, y, z);
                    c.rx[n] = x - ox; c.ry[n] = y - oy; c.rz[n] = z - oz;
                    c.data[n] = b.getBlockData();
                    if (hasTile(b.getType())) c.states[n] = b.getState();
                    n++;
                }
        c.n = n;
        return c;
    }

    public boolean paste(Player p, Clip c, boolean skipAir) {
        int ox = p.getLocation().getBlockX(), oy = p.getLocation().getBlockY(), oz = p.getLocation().getBlockZ();
        Positions pos = new Positions();
        for (int i = 0; i < c.n; i++) pos.add(ox + c.rx[i], oy + c.ry[i], oz + c.rz[i]);
        final BlockData[] data = c.data;
        final BlockState[] st = c.states;
        return submit(p, p.getWorld(), pos, i -> (skipAir && data[i].getMaterial().isAir()) ? null : data[i],
                i -> (skipAir && data[i].getMaterial().isAir()) ? null : st[i], "Eingefuegt", NORMAL);
    }

    public Clip rotate(Clip c, int quarterTurns) {
        int k = ((quarterTurns % 4) + 4) % 4;
        Clip r = new Clip();
        r.n = c.n; r.rx = new int[c.n]; r.ry = c.ry.clone(); r.rz = new int[c.n];
        r.data = new BlockData[c.n]; r.states = c.states.clone();
        for (int i = 0; i < c.n; i++) {
            int x = c.rx[i], z = c.rz[i];
            for (int t = 0; t < k; t++) { int nx = -z, nz = x; x = nx; z = nz; }
            r.rx[i] = x; r.rz[i] = z;
            BlockData d = c.data[i];
            try {
                if (k > 0) {
                    d = d.clone();
                    for (int t = 0; t < k; t++) d.rotate(org.bukkit.block.structure.StructureRotation.CLOCKWISE_90);
                }
            } catch (Throwable ignored) { d = c.data[i]; }
            r.data[i] = d;
        }
        return r;
    }

    /** axis: 0 = X spiegeln, 1 = Y, 2 = Z. */
    public Clip flip(Clip c, int axis) {
        Clip r = new Clip();
        r.n = c.n; r.rx = c.rx.clone(); r.ry = c.ry.clone(); r.rz = c.rz.clone();
        r.data = new BlockData[c.n]; r.states = c.states.clone();
        for (int i = 0; i < c.n; i++) {
            if (axis == 0) r.rx[i] = -c.rx[i];
            else if (axis == 1) r.ry[i] = -c.ry[i];
            else r.rz[i] = -c.rz[i];
            BlockData d = c.data[i];
            try {
                if (axis != 1) {
                    d = d.clone();
                    d.mirror(axis == 0 ? org.bukkit.block.structure.Mirror.FRONT_BACK : org.bukkit.block.structure.Mirror.LEFT_RIGHT);
                }
            } catch (Throwable ignored) { d = c.data[i]; }
            r.data[i] = d;
        }
        return r;
    }
}
