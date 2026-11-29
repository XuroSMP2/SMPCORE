package de.xurosmp.goldenesgeschenk;

import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/** Merkt sich von Spielern platzierte/verschobene Erze (im Chunk gespeichert), damit sie keine Drops geben (Farm-Exploit). */
public final class PlacedBlocks {
    private final NamespacedKey key;

    public PlacedBlocks(GoldenesGeschenk plugin) { key = new NamespacedKey(plugin, "placed_ores"); }

    private static long pack(Block b) { return ((long) (b.getY() + 64) << 8) | ((long) (b.getZ() & 15) << 4) | (b.getX() & 15); }

    public void mark(Block b) {
        Chunk c = b.getChunk();
        PersistentDataContainer pdc = c.getPersistentDataContainer();
        long[] old = pdc.get(key, PersistentDataType.LONG_ARRAY);
        long v = pack(b);
        if (old != null) for (long l : old) if (l == v) return;
        long[] n = old == null ? new long[1] : java.util.Arrays.copyOf(old, old.length + 1);
        n[n.length - 1] = v;
        pdc.set(key, PersistentDataType.LONG_ARRAY, n);
    }

    /** true, wenn der Block als "platziert" markiert war (Markierung wird dabei entfernt). */
    public boolean consume(Block b) {
        Chunk c = b.getChunk();
        PersistentDataContainer pdc = c.getPersistentDataContainer();
        long[] old = pdc.get(key, PersistentDataType.LONG_ARRAY);
        if (old == null) return false;
        long v = pack(b);
        int idx = -1;
        for (int i = 0; i < old.length; i++) if (old[i] == v) { idx = i; break; }
        if (idx < 0) return false;
        if (old.length == 1) pdc.remove(key);
        else {
            long[] n = new long[old.length - 1];
            for (int i = 0, j = 0; i < old.length; i++) if (i != idx) n[j++] = old[i];
            pdc.set(key, PersistentDataType.LONG_ARRAY, n);
        }
        return true;
    }
}
