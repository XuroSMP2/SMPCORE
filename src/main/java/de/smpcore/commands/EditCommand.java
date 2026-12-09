package de.smpcore.commands;

import de.smpcore.SMPCore;
import java.io.File;
import de.smpcore.edit.Schem;
import de.smpcore.edit.EditManager;
import de.smpcore.edit.EditManager.Clip;
import de.smpcore.edit.EditManager.Session;
import de.smpcore.edit.Pattern;
import de.smpcore.edit.Positions;
import de.smpcore.edit.Shape;
import de.smpcore.util.Msg;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Eigenes WorldEdit: alle Befehle gibt es als //set, //copy ... und als /we set, /we copy ...
 * Rechte: smpcore.edit (Nutzung), smpcore.edit.unlimited (keine Groessenbegrenzung).
 */
public final class EditCommand implements TabExecutor {
    public static final List<String> NAMES = List.of(
            "wand", "pos1", "pos2", "sel", "size", "count", "expand", "contract", "shift",
            "set", "replace", "walls", "faces", "hollow", "sphere", "hsphere", "cyl", "hcyl",
            "copy", "cut", "paste", "rotate", "flip", "clearclipboard", "stack", "move",
            "undo", "redo", "jumpto", "up", "schem");

    private static final List<String> DIRS = List.of("me", "north", "south", "east", "west", "up", "down");
    private final SMPCore plugin;
    private final EditManager edit;
    private List<String> blockNames;

    public EditCommand(SMPCore plugin, EditManager edit) { this.plugin = plugin; this.edit = edit; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!(sender instanceof Player p)) { Msg.error(sender, "Nur im Spiel."); return true; }
        if (!p.hasPermission("smpcore.edit")) { Msg.error(p, "Keine Rechte."); return true; }
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        if (name.startsWith("/")) name = name.substring(1);
        String[] args = a;
        if (name.equals("we")) {
            if (a.length == 0 || a[0].equalsIgnoreCase("help")) { help(p); return true; }
            name = a[0].toLowerCase(Locale.ROOT);
            if (name.startsWith("/")) name = name.substring(1);
            args = Arrays.copyOfRange(a, 1, a.length);
        }
        try {
            run(p, name, args);
        } catch (IllegalArgumentException e) {
            Msg.error(p, Msg.esc(e.getMessage() == null ? "Fehler" : e.getMessage()));
        }
        return true;
    }

    private void help(Player p) {
        Msg.send(p, "<gradient:#7cf:#a7f><bold>Edit-System</bold></gradient> <gray>(alle Befehle auch als <white>//befehl<gray>)");
        p.sendMessage(Msg.c("<gray>Auswahl: <white>wand, pos1, pos2, sel, size, expand, contract, shift"));
        p.sendMessage(Msg.c("<gray>Bauen: <white>set, replace, walls, faces, hollow, sphere, hsphere, cyl, hcyl, stack, move"));
        p.sendMessage(Msg.c("<gray>Zwischenablage: <white>copy, cut, paste [-a], rotate, flip, clearclipboard, schem load|save|list"));
        p.sendMessage(Msg.c("<gray>Sonstiges: <white>undo [n], redo [n], count, jumpto, up"));
        p.sendMessage(Msg.c("<gray>Muster: <white>stone  |  50%stone,50%dirt  |  hand  |  oak_stairs[facing=north]"));
    }

    private int[] need(Player p, Session s) {
        int[] sel = s.sel(p);
        if (sel == null) throw new IllegalArgumentException("Setze erst Position 1 und 2 (//wand).");
        return sel;
    }

    private static int num(String s, String what) {
        try { return Integer.parseInt(s); }
        catch (NumberFormatException e) { throw new IllegalArgumentException(what + " muss eine Zahl sein."); }
    }

    private static String arg(String[] a, int i, String usage) {
        if (a.length <= i) throw new IllegalArgumentException("Benutzung: " + usage);
        return a[i];
    }

    private void run(Player p, String name, String[] a) {
        Session s = edit.session(p);
        World w = p.getWorld();
        Location loc = p.getLocation();
        int px = loc.getBlockX(), py = loc.getBlockY(), pz = loc.getBlockZ();
        switch (name) {
            case "wand" -> {
                p.getInventory().addItem(edit.wand()).values().forEach(it -> w.dropItemNaturally(loc, it));
                Msg.ok(p, "Edit-Wand erhalten. <gray>Linksklick = Pos 1, Rechtsklick = Pos 2.");
            }
            case "pos1" -> { s.setPos(p, 1, px, py, pz); Msg.ok(p, "Position 1: <white>" + px + ", " + py + ", " + pz); }
            case "pos2" -> { s.setPos(p, 2, px, py, pz); Msg.ok(p, "Position 2: <white>" + px + ", " + py + ", " + pz); }
            case "sel" -> { s.p1 = null; s.p2 = null; Msg.ok(p, "Auswahl geloescht."); }
            case "size" -> {
                int[] sel = need(p, s);
                int dx = sel[3] - sel[0] + 1, dy = sel[4] - sel[1] + 1, dz = sel[5] - sel[2] + 1;
                Msg.send(p, "<gray>Auswahl: <white>" + dx + " x " + dy + " x " + dz + " <gray>= <white>" + ((long) dx * dy * dz) + " <gray>Bloecke");
                if (s.clip != null) Msg.send(p, "<gray>Zwischenablage: <white>" + s.clip.n + " <gray>Bloecke");
            }
            case "count" -> {
                int[] sel = need(p, s);
                Pattern.Mask m = Pattern.Mask.parse(p, arg(a, 0, "//count <Block>"));
                long vol = (long) (sel[3] - sel[0] + 1) * (sel[4] - sel[1] + 1) * (sel[5] - sel[2] + 1);
                if (vol > edit.limit(p)) throw new IllegalArgumentException("Auswahl zu gross.");
                long n = 0;
                for (int y = sel[1]; y <= sel[4]; y++)
                    for (int z = sel[2]; z <= sel[5]; z++)
                        for (int x = sel[0]; x <= sel[3]; x++)
                            if (m.test(w.getBlockAt(x, y, z).getBlockData())) n++;
                Msg.ok(p, "Gefunden: <white>" + n + " <green>Bloecke.");
            }
            case "expand", "contract", "shift" -> selectionResize(p, s, name, a);
            case "set" -> {
                int[] sel = need(p, s);
                Pattern pat = Pattern.parse(p, arg(a, 0, "//set <Muster>"));
                fill(p, Shape.cuboid(sel), pat, "Gesetzt");
            }
            case "walls" -> fill(p, Shape.walls(need(p, s)), Pattern.parse(p, arg(a, 0, "//walls <Muster>")), "Waende");
            case "faces" -> fill(p, Shape.faces(need(p, s)), Pattern.parse(p, arg(a, 0, "//faces <Muster>")), "Aussenflaechen");
            case "hollow" -> {
                int[] sel = need(p, s);
                Pattern pat = Pattern.parse(p, a.length > 0 ? a[0] : "air");
                if (sel[3] - sel[0] < 2 || sel[4] - sel[1] < 2 || sel[5] - sel[2] < 2)
                    throw new IllegalArgumentException("Die Auswahl ist zu klein zum Aushoehlen.");
                fill(p, Shape.interior(sel), pat, "Ausgehoehlt");
            }
            case "replace" -> {
                int[] sel = need(p, s);
                if (a.length == 0) throw new IllegalArgumentException("Benutzung: //replace [von] <nach>");
                Pattern.Mask from = a.length >= 2 ? Pattern.Mask.parse(p, a[0]) : Pattern.Mask.nonAir();
                Pattern to = Pattern.parse(p, a[a.length >= 2 ? 1 : 0]);
                Shape sh = Shape.cuboid(sel);
                if (sh.bbox() > edit.limit(p)) throw new IllegalArgumentException("Auswahl zu gross (" + sh.bbox() + ").");
                Positions pos = new Positions();
                for (int y = sel[1]; y <= sel[4]; y++)
                    for (int z = sel[2]; z <= sel[5]; z++)
                        for (int x = sel[0]; x <= sel[3]; x++)
                            if (from.test(w.getBlockAt(x, y, z).getBlockData())) pos.add(x, y, z);
                var rnd = ThreadLocalRandom.current();
                edit.submit(p, w, pos, i -> to.pick(rnd), null, "Ersetzt", EditManager.NORMAL);
            }
            case "sphere", "hsphere" -> {
                Pattern pat = Pattern.parse(p, arg(a, 0, "//" + name + " <Muster> <Radius>"));
                int r = radius(a, 1, "//" + name + " <Muster> <Radius>");
                fill(p, Shape.sphere(px, py, pz, r, name.equals("hsphere")), pat, "Kugel");
            }
            case "cyl", "hcyl" -> {
                Pattern pat = Pattern.parse(p, arg(a, 0, "//" + name + " <Muster> <Radius> [Hoehe]"));
                int r = radius(a, 1, "//" + name + " <Muster> <Radius> [Hoehe]");
                int h = a.length > 2 ? num(a[2], "Hoehe") : 1;
                if (h < 1 || h > 320) throw new IllegalArgumentException("Hoehe 1-320.");
                fill(p, Shape.cylinder(px, py, pz, r, h, name.equals("hcyl")), pat, "Zylinder");
            }
            case "copy" -> {
                int[] sel = need(p, s);
                long vol = (long) (sel[3] - sel[0] + 1) * (sel[4] - sel[1] + 1) * (sel[5] - sel[2] + 1);
                if (vol > edit.limit(p)) throw new IllegalArgumentException("Auswahl zu gross (" + vol + ").");
                s.clip = edit.copy(p, sel);
                Msg.ok(p, s.clip.n + " Bloecke kopiert. <gray>Mit //paste an deiner Position einfuegen.");
            }
            case "cut" -> {
                int[] sel = need(p, s);
                long vol = (long) (sel[3] - sel[0] + 1) * (sel[4] - sel[1] + 1) * (sel[5] - sel[2] + 1);
                if (vol > edit.limit(p)) throw new IllegalArgumentException("Auswahl zu gross (" + vol + ").");
                s.clip = edit.copy(p, sel);
                BlockData air = Material.AIR.createBlockData();
                edit.submit(p, w, Shape.cuboid(sel).positions(), i -> air, null, "Ausgeschnitten", EditManager.NORMAL);
            }
            case "paste" -> {
                if (s.clip == null) throw new IllegalArgumentException("Die Zwischenablage ist leer (//copy).");
                boolean skipAir = Arrays.asList(a).contains("-a");
                edit.paste(p, s.clip, skipAir);
            }
            case "rotate" -> {
                if (s.clip == null) throw new IllegalArgumentException("Die Zwischenablage ist leer (//copy).");
                int deg = num(arg(a, 0, "//rotate <90|180|270>"), "Winkel");
                if (deg % 90 != 0) throw new IllegalArgumentException("Nur Vielfache von 90 Grad.");
                s.clip = edit.rotate(s.clip, deg / 90);
                Msg.ok(p, "Zwischenablage um " + deg + " Grad gedreht.");
            }
            case "flip" -> {
                if (s.clip == null) throw new IllegalArgumentException("Die Zwischenablage ist leer (//copy).");
                int[] d = dir(p, a.length > 0 ? a[0] : "me");
                int axis = d[0] != 0 ? 0 : d[1] != 0 ? 1 : 2;
                s.clip = edit.flip(s.clip, axis);
                Msg.ok(p, "Zwischenablage gespiegelt.");
            }
            case "schem", "schematic" -> {
                String sub = arg(a, 0, "//schem <load|save|list> [Name]").toLowerCase(Locale.ROOT);
                File dir = new File(plugin.getDataFolder(), "schematics");
                dir.mkdirs();
                if (sub.equals("list")) {
                    String[] names = dir.list((d, n) -> n.endsWith(".schem"));
                    Msg.send(p, "Schematics: <white>" + (names == null || names.length == 0 ? "keine" : String.join(", ", Arrays.stream(names).map(n -> n.substring(0, n.length() - 6)).toList())));
                    return;
                }
                String nm = arg(a, 1, "//schem " + sub + " <Name>").replaceAll("[^A-Za-z0-9_-]", "");
                if (nm.isEmpty()) throw new IllegalArgumentException("Ungueltiger Name.");
                File f = new File(dir, nm + ".schem");
                try {
                    if (sub.equals("load")) {
                        if (!f.exists()) throw new IllegalArgumentException("Schematic nicht gefunden: " + nm + " (//schem list)");
                        s.clip = Schem.load(f);
                        int[] sz = s.clip.size();
                        Msg.ok(p, "Geladen: " + nm + " (" + sz[0] + "x" + sz[1] + "x" + sz[2] + "). <gray>Mit //paste einfuegen, //paste -a ohne Luft.");
                    } else if (sub.equals("save")) {
                        if (s.clip == null) throw new IllegalArgumentException("Die Zwischenablage ist leer (//copy).");
                        Schem.save(f, s.clip);
                        Msg.ok(p, "Gespeichert als " + nm + ".schem");
                    } else throw new IllegalArgumentException("//schem <load|save|list> [Name]");
                } catch (java.io.IOException ex) {
                    throw new IllegalArgumentException("Datei-Fehler: " + ex.getMessage());
                }
            }
            case "clearclipboard" -> { s.clip = null; Msg.ok(p, "Zwischenablage geleert."); }
            case "stack" -> {
                int[] sel = need(p, s);
                int count = a.length > 0 ? num(a[0], "Anzahl") : 1;
                int[] d = dir(p, a.length > 1 ? a[1] : "me");
                moveOrStack(p, s, sel, d, count, false);
            }
            case "move" -> {
                int[] sel = need(p, s);
                int dist = a.length > 0 ? num(a[0], "Distanz") : 1;
                int[] d = dir(p, a.length > 1 ? a[1] : "me");
                moveOrStack(p, s, sel, d, dist, true);
            }
            case "undo", "redo" -> {
                int n = a.length > 0 ? Math.max(1, Math.min(10, num(a[0], "Anzahl"))) : 1;
                // bei mehreren Schritten nacheinander: erst den ersten starten, die weiteren warten
                if (n > 1) Msg.send(p, "<gray>Es wird immer nur ein Schritt auf einmal zurueckgenommen.");
                edit.revert(p, name.equals("undo"));
            }
            case "jumpto" -> {
                Block b = p.getTargetBlockExact(300);
                if (b == null) throw new IllegalArgumentException("Kein Block in Sicht.");
                Location t = b.getLocation().add(0.5, 1, 0.5);
                t.setYaw(loc.getYaw()); t.setPitch(loc.getPitch());
                p.teleport(t);
                Msg.ok(p, "Teleportiert.");
            }
            case "up" -> {
                int n = num(arg(a, 0, "//up <Hoehe>"), "Hoehe");
                if (n < 1 || n > 256) throw new IllegalArgumentException("Hoehe 1-256.");
                Location t = loc.clone().add(0, n, 0);
                if (t.getBlockY() >= w.getMaxHeight()) throw new IllegalArgumentException("Zu hoch.");
                Block under = t.clone().subtract(0, 1, 0).getBlock();
                if (under.getType().isAir()) under.setType(Material.GLASS, false);
                p.teleport(t);
                Msg.ok(p, "Nach oben.");
            }
            default -> help(p);
        }
    }

    private int radius(String[] a, int i, String usage) {
        int r = num(arg(a, i, usage), "Radius");
        if (r < 1 || r > edit.maxRadius()) throw new IllegalArgumentException("Radius 1-" + edit.maxRadius() + ".");
        return r;
    }

    private void fill(Player p, Shape shape, Pattern pat, String label) {
        if (shape.bbox() > (long) edit.limit(p) * 2L && shape.bbox() > 2_000_000L)
            throw new IllegalArgumentException("Bereich zu gross (" + shape.bbox() + ").");
        Positions pos = shape.positions();
        var rnd = ThreadLocalRandom.current();
        edit.submit(p, p.getWorld(), pos, i -> pat.pick(rnd), null, label, EditManager.NORMAL);
    }

    /** {dx,dy,dz} Einheitsvektor. */
    private int[] dir(Player p, String s) {
        switch (s.toLowerCase(Locale.ROOT)) {
            case "north", "n" -> { return new int[]{0, 0, -1}; }
            case "south", "s" -> { return new int[]{0, 0, 1}; }
            case "east", "e" -> { return new int[]{1, 0, 0}; }
            case "west", "w" -> { return new int[]{-1, 0, 0}; }
            case "up", "u" -> { return new int[]{0, 1, 0}; }
            case "down", "d" -> { return new int[]{0, -1, 0}; }
            case "me" -> {
                Location l = p.getLocation();
                if (l.getPitch() < -60) return new int[]{0, 1, 0};
                if (l.getPitch() > 60) return new int[]{0, -1, 0};
                float yaw = (l.getYaw() % 360 + 360) % 360;
                if (yaw >= 315 || yaw < 45) return new int[]{0, 0, 1};      // Sueden
                if (yaw < 135) return new int[]{-1, 0, 0};                  // Westen
                if (yaw < 225) return new int[]{0, 0, -1};                  // Norden
                return new int[]{1, 0, 0};                                  // Osten
            }
            default -> throw new IllegalArgumentException("Unbekannte Richtung: " + s + " (north, south, east, west, up, down, me)");
        }
    }

    private void selectionResize(Player p, Session s, String name, String[] a) {
        int[] sel = need(p, s);
        if (name.equals("expand") && a.length > 0 && a[0].equalsIgnoreCase("vert")) {
            sel[1] = p.getWorld().getMinHeight(); sel[4] = p.getWorld().getMaxHeight() - 1;
            s.setSel(sel);
            Msg.ok(p, "Auswahl vertikal erweitert.");
            return;
        }
        int n = num(arg(a, 0, "//" + name + " <Anzahl> [Richtung]"), "Anzahl");
        int[] d = dir(p, a.length > 1 ? a[1] : "me");
        for (int ax = 0; ax < 3; ax++) {
            int v = d[ax];
            if (v == 0) continue;
            switch (name) {
                case "expand" -> { if (v > 0) sel[3 + ax] += n; else sel[ax] -= n; }
                case "contract" -> { if (v > 0) sel[3 + ax] -= n; else sel[ax] += n; }
                default -> { sel[ax] += v * n; sel[3 + ax] += v * n; }
            }
        }
        for (int ax = 0; ax < 3; ax++) if (sel[ax] > sel[3 + ax]) throw new IllegalArgumentException("Die Auswahl waere leer.");
        s.setSel(sel);
        long v = (long) (sel[3] - sel[0] + 1) * (sel[4] - sel[1] + 1) * (sel[5] - sel[2] + 1);
        Msg.ok(p, "Auswahl: <white>" + v + " <green>Bloecke.");
    }

    private void moveOrStack(Player p, Session s, int[] sel, int[] d, int amount, boolean move) {
        if (amount < 1) throw new IllegalArgumentException("Anzahl muss mindestens 1 sein.");
        World w = p.getWorld();
        int sx = sel[3] - sel[0] + 1, sy = sel[4] - sel[1] + 1, sz = sel[5] - sel[2] + 1;
        long vol = (long) sx * sy * sz;
        long total = vol * (move ? 2 : amount);
        if (total > edit.limit(p)) throw new IllegalArgumentException("Zu gross (" + total + " Bloecke).");
        Positions src = Shape.cuboid(sel).positions();
        BlockData[] data = new BlockData[src.size];
        BlockState[] st = new BlockState[src.size];
        for (int i = 0; i < src.size; i++) {
            Block b = w.getBlockAt(src.x[i], src.y[i], src.z[i]);
            data[i] = b.getBlockData();
            if (EditManager.hasTile(b.getType())) st[i] = b.getState();
        }
        Positions pos = new Positions();
        List<BlockData> dl = new ArrayList<>();
        List<BlockState> sl = new ArrayList<>();
        BlockData air = Material.AIR.createBlockData();
        if (move) {
            for (int i = 0; i < src.size; i++) { pos.add(src.x[i], src.y[i], src.z[i]); dl.add(air); sl.add(null); }
            for (int i = 0; i < src.size; i++) {
                pos.add(src.x[i] + d[0] * amount, src.y[i] + d[1] * amount, src.z[i] + d[2] * amount);
                dl.add(data[i]); sl.add(st[i]);
            }
        } else {
            int stepX = d[0] * sx, stepY = d[1] * sy, stepZ = d[2] * sz;
            for (int k = 1; k <= amount; k++)
                for (int i = 0; i < src.size; i++) {
                    pos.add(src.x[i] + stepX * k, src.y[i] + stepY * k, src.z[i] + stepZ * k);
                    dl.add(data[i]); sl.add(st[i]);
                }
        }
        BlockData[] da = dl.toArray(new BlockData[0]);
        BlockState[] sa = sl.toArray(new BlockState[0]);
        boolean ok = edit.submit(p, w, pos, i -> da[i], i -> sa[i], move ? "Verschoben" : "Gestapelt", EditManager.NORMAL);
        if (ok && move) {   // Auswahl mitverschieben
            int[] n = sel.clone();
            for (int ax = 0; ax < 3; ax++) { n[ax] += d[ax] * amount; n[3 + ax] += d[ax] * amount; }
            s.setSel(n);
        }
    }

    // ------------------------------------------------------------------ Tab-Completion

    private List<String> blocks() {
        if (blockNames == null) {
            List<String> l = new ArrayList<>();
            for (Material m : Material.values()) if (m.isBlock() && !m.isLegacy()) l.add(m.name().toLowerCase(Locale.ROOT));
            blockNames = l;
        }
        return blockNames;
    }

    private List<String> match(List<String> src, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        String lead = "";
        int i = Math.max(p.lastIndexOf(','), p.lastIndexOf('%'));
        if (i >= 0) { lead = prefix.substring(0, i + 1); p = p.substring(i + 1); }
        List<String> out = new ArrayList<>();
        for (String s : src) {
            if (s.startsWith(p)) { out.add(lead + s); if (out.size() >= 40) break; }
        }
        return out;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] a) {
        if (!sender.hasPermission("smpcore.edit")) return List.of();
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        if (name.startsWith("/")) name = name.substring(1);
        String[] args = a;
        if (name.equals("we")) {
            if (a.length == 1) return match(NAMES, a[0]);
            name = a[0].toLowerCase(Locale.ROOT);
            if (name.startsWith("/")) name = name.substring(1);
            args = Arrays.copyOfRange(a, 1, a.length);
        }
        int pos = args.length;           // 1-basiert
        String cur = args[pos - 1];
        switch (name) {
            case "set", "walls", "faces", "hollow", "sphere", "hsphere", "cyl", "hcyl", "count" -> {
                if (pos == 1) return match(withHand(blocks()), cur);
            }
            case "replace" -> {
                if (pos <= 2) return match(withHand(blocks()), cur);
            }
            case "expand", "contract", "shift" -> { if (pos == 2) return match(DIRS, cur); }
            case "flip" -> { if (pos == 1) return match(DIRS, cur); }
            case "stack", "move" -> { if (pos == 2) return match(DIRS, cur); }
            case "rotate" -> { if (pos == 1) return match(List.of("90", "180", "270"), cur); }
            case "paste" -> { return match(List.of("-a"), cur); }
            case "schem", "schematic" -> {
                if (pos == 1) return match(List.of("load", "save", "list"), cur);
                if (pos == 2 && !args[0].equalsIgnoreCase("save")) {
                    String[] ns = new File(plugin.getDataFolder(), "schematics").list((d, n) -> n.endsWith(".schem"));
                    if (ns != null) return match(Arrays.stream(ns).map(n -> n.substring(0, n.length() - 6)).toList(), cur);
                }
            }
            default -> { }
        }
        return List.of();
    }

    private static List<String> withHand(List<String> l) {
        List<String> r = new ArrayList<>(l);
        r.add(0, "hand");
        return r;
    }
}
