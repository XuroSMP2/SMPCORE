package de.smpcore.edit;

import org.bukkit.Bukkit;
import org.bukkit.block.data.BlockData;

import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Liest und schreibt .schem-Dateien (Sponge Schematic v2/v3, kompatibel mit WorldEdit/FAWE). Kisten-Inhalte werden nicht gespeichert. */
public final class Schem {
    private Schem() { }

    // ---------- Lesen ----------
    public static EditManager.Clip load(File f) throws IOException {
        Object root;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new FileInputStream(f))))) {
            in.readByte();
            in.readUTF();
            root = readPayload(in, (byte) 10);
        }
        @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) root;
        if (m.get("Schematic") instanceof Map<?, ?> inner) {
            @SuppressWarnings("unchecked") Map<String, Object> mm = (Map<String, Object>) inner;
            m = mm;
        }
        int w = (Short) m.get("Width") & 0xFFFF, h = (Short) m.get("Height") & 0xFFFF, l = (Short) m.get("Length") & 0xFFFF;
        int[] off = {0, 0, 0};
        if (m.get("Offset") instanceof int[] o && o.length == 3) off = o;
        Map<String, Object> pal;
        byte[] data;
        if (m.get("Blocks") instanceof Map<?, ?> blk) {
            @SuppressWarnings("unchecked") Map<String, Object> b = (Map<String, Object>) blk;
            @SuppressWarnings("unchecked") Map<String, Object> p = (Map<String, Object>) b.get("Palette");
            pal = p; data = (byte[]) b.get("Data");
        } else {
            @SuppressWarnings("unchecked") Map<String, Object> p = (Map<String, Object>) m.get("Palette");
            pal = p; data = (byte[]) m.get("BlockData");
        }
        if (pal == null || data == null) throw new IOException("Keine Bloecke in der Datei.");
        BlockData[] byId = new BlockData[pal.size() + 1];
        for (Map.Entry<String, Object> e : pal.entrySet()) {
            int id = (Integer) e.getValue();
            if (id >= byId.length) byId = Arrays.copyOf(byId, id + 1);
            try { byId[id] = Bukkit.createBlockData(e.getKey()); } catch (IllegalArgumentException ex) { byId[id] = Bukkit.createBlockData(org.bukkit.Material.AIR); }
        }
        EditManager.Clip c = new EditManager.Clip();
        int total = w * h * l;
        int cap = total;
        if (total > 1_000_000) {
            cap = 0; int p2 = 0;
            for (int i = 0; i < total; i++) {
                int v2 = 0, sh = 0, b2;
                do { b2 = data[p2++]; v2 |= (b2 & 0x7F) << sh; sh += 7; } while ((b2 & 0x80) != 0);
                if (!(v2 < byId.length && byId[v2] != null && byId[v2].getMaterial().isAir())) cap++;
            }
        }
        c.rx = new int[cap]; c.ry = new int[cap]; c.rz = new int[cap];
        c.data = new BlockData[cap]; c.states = new org.bukkit.block.BlockState[cap];
        boolean skipAir = total > 1_000_000;   // grosse Bauten (Inseln): Luft weglassen, spart Speicher
        int pos = 0, n = 0;
        for (int i = 0; i < total; i++) {
            int v = 0, shift = 0, b;
            do { b = data[pos++]; v |= (b & 0x7F) << shift; shift += 7; } while ((b & 0x80) != 0);
            if (skipAir && v < byId.length && byId[v] != null && byId[v].getMaterial().isAir()) continue;
            int y = i / (w * l), z = (i % (w * l)) / w, x = (i % (w * l)) % w;
            c.rx[n] = x + off[0]; c.ry[n] = y + off[1]; c.rz[n] = z + off[2];
            c.data[n] = v < byId.length && byId[v] != null ? byId[v] : Bukkit.createBlockData(org.bukkit.Material.AIR);
            n++;
        }
        c.n = n;
        return c;
    }

    private static Object readPayload(DataInputStream in, byte t) throws IOException {
        switch (t) {
            case 1: return in.readByte();
            case 2: return in.readShort();
            case 3: return in.readInt();
            case 4: return in.readLong();
            case 5: return in.readFloat();
            case 6: return in.readDouble();
            case 7: { byte[] a = new byte[in.readInt()]; in.readFully(a); return a; }
            case 8: return in.readUTF();
            case 9: {
                byte it = in.readByte(); int len = in.readInt();
                List<Object> l = new ArrayList<>();
                for (int i = 0; i < len; i++) l.add(readPayload(in, it));
                return l;
            }
            case 10: {
                Map<String, Object> m = new HashMap<>();
                while (true) {
                    byte ct = in.readByte();
                    if (ct == 0) break;
                    String name = in.readUTF();
                    m.put(name, readPayload(in, ct));
                }
                return m;
            }
            case 11: { int[] a = new int[in.readInt()]; for (int i = 0; i < a.length; i++) a[i] = in.readInt(); return a; }
            case 12: { long[] a = new long[in.readInt()]; for (int i = 0; i < a.length; i++) a[i] = in.readLong(); return a; }
            default: throw new IOException("Unbekannter NBT-Typ " + t);
        }
    }

    // ---------- Schreiben (Sponge v2) ----------
    public static void save(File f, EditManager.Clip c) throws IOException {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (int i = 0; i < c.n; i++) {
            minX = Math.min(minX, c.rx[i]); minY = Math.min(minY, c.ry[i]); minZ = Math.min(minZ, c.rz[i]);
            maxX = Math.max(maxX, c.rx[i]); maxY = Math.max(maxY, c.ry[i]); maxZ = Math.max(maxZ, c.rz[i]);
        }
        int w = maxX - minX + 1, h = maxY - minY + 1, l = maxZ - minZ + 1;
        Map<String, Integer> pal = new LinkedHashMap<>();
        int[] grid = new int[w * h * l];
        Arrays.fill(grid, -1);
        for (int i = 0; i < c.n; i++) {
            String key = c.data[i].getAsString();
            int id = pal.computeIfAbsent(key, k -> pal.size());
            grid[((c.ry[i] - minY) * l + (c.rz[i] - minZ)) * w + (c.rx[i] - minX)] = id;
        }
        if (grid.length > 0 && Arrays.stream(grid).anyMatch(v -> v < 0)) {
            int air = pal.computeIfAbsent("minecraft:air", k -> pal.size());
            for (int i = 0; i < grid.length; i++) if (grid[i] < 0) grid[i] = air;
        }
        ByteArrayOutputStream bd = new ByteArrayOutputStream();
        for (int v : grid) { while ((v & ~0x7F) != 0) { bd.write((v & 0x7F) | 0x80); v >>>= 7; } bd.write(v); }
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(new FileOutputStream(f))))) {
            o.writeByte(10); o.writeUTF("Schematic");
            tag(o, 3, "Version"); o.writeInt(2);
            tag(o, 3, "DataVersion"); o.writeInt(4189);
            tag(o, 2, "Width"); o.writeShort(w);
            tag(o, 2, "Height"); o.writeShort(h);
            tag(o, 2, "Length"); o.writeShort(l);
            tag(o, 11, "Offset"); o.writeInt(3); o.writeInt(minX); o.writeInt(minY); o.writeInt(minZ);
            tag(o, 3, "PaletteMax"); o.writeInt(pal.size());
            tag(o, 10, "Palette");
            for (Map.Entry<String, Integer> e : pal.entrySet()) { tag(o, 3, e.getKey()); o.writeInt(e.getValue()); }
            o.writeByte(0);
            tag(o, 7, "BlockData"); byte[] arr = bd.toByteArray(); o.writeInt(arr.length); o.write(arr);
            o.writeByte(0);
        }
    }

    private static void tag(DataOutputStream o, int type, String name) throws IOException { o.writeByte(type); o.writeUTF(name); }
}
