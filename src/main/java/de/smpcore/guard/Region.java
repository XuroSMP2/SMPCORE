package de.smpcore.guard;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Eine geschuetzte Region (Quader) oder die globale Region einer Welt (__global__). */
public final class Region {
    public static final String GLOBAL = "__global__";

    public final String name;
    public String world;
    public int minX, minY, minZ, maxX, maxY, maxZ;
    public int priority;
    public int radius;          // > 0: runde Zone um (cx, cz) statt Quader (nur automatische Zonen)
    public int cx, cz;
    public boolean passive;     // nur Flags, keine Mitglieder-Regel (Bauschutz)
    public final Set<UUID> owners = new HashSet<>();
    public final Set<UUID> members = new HashSet<>();
    public final Map<String, String> flags = new LinkedHashMap<>();

    public Region(String name, String world) { this.name = name; this.world = world; }

    public boolean global() { return name.equals(GLOBAL); }

    public void setBounds(int[] s) {
        minX = s[0]; minY = s[1]; minZ = s[2]; maxX = s[3]; maxY = s[4]; maxZ = s[5];
    }

    public boolean contains(int x, int y, int z) {
        if (global()) return true;
        if (radius > 0) {
            long dx = x - cx, dz = z - cz;
            return dx * dx + dz * dz <= (long) radius * radius && y >= minY && y <= maxY;
        }
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    public boolean isMember(UUID id) { return owners.contains(id) || members.contains(id); }

    public long volume() { return global() ? 0 : (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1); }

    public Set<String> flagNames() { return new HashSet<>(flags.keySet()); }
}
