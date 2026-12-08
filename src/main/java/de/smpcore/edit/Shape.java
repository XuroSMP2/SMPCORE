package de.smpcore.edit;

/** Eine Form (Quader, Kugel, Zylinder ...) = Begrenzungsquader + Test, ob ein Block dazugehoert. */
public final class Shape {
    public interface Test { boolean at(int x, int y, int z); }

    public final int x0, y0, z0, x1, y1, z1;
    private final Test test;

    private Shape(int x0, int y0, int z0, int x1, int y1, int z1, Test test) {
        this.x0 = x0; this.y0 = y0; this.z0 = z0; this.x1 = x1; this.y1 = y1; this.z1 = z1; this.test = test;
    }

    /** Anzahl Bloecke des Begrenzungsquaders (Obergrenze fuer die Groesse). */
    public long bbox() { return (long) (x1 - x0 + 1) * (y1 - y0 + 1) * (z1 - z0 + 1); }

    public Positions positions() {
        Positions p = new Positions();
        for (int y = y0; y <= y1; y++)
            for (int z = z0; z <= z1; z++)
                for (int x = x0; x <= x1; x++)
                    if (test.at(x, y, z)) p.add(x, y, z);
        return p;
    }

    public static Shape cuboid(int[] s) {
        return new Shape(s[0], s[1], s[2], s[3], s[4], s[5], (x, y, z) -> true);
    }

    public static Shape walls(int[] s) {
        return new Shape(s[0], s[1], s[2], s[3], s[4], s[5],
                (x, y, z) -> x == s[0] || x == s[3] || z == s[2] || z == s[5]);
    }

    public static Shape faces(int[] s) {
        return new Shape(s[0], s[1], s[2], s[3], s[4], s[5],
                (x, y, z) -> x == s[0] || x == s[3] || z == s[2] || z == s[5] || y == s[1] || y == s[4]);
    }

    /** Das Innere ohne die aeusserste Schicht. */
    public static Shape interior(int[] s) {
        return new Shape(s[0] + 1, s[1] + 1, s[2] + 1, s[3] - 1, s[4] - 1, s[5] - 1, (x, y, z) -> true);
    }

    public static Shape sphere(int cx, int cy, int cz, int r, boolean hollow) {
        double out = (r + 0.5) * (r + 0.5), in = (r - 0.5) * (r - 0.5);
        return new Shape(cx - r, cy - r, cz - r, cx + r, cy + r, cz + r, (x, y, z) -> {
            double d = (x - cx) * (x - cx) + (y - cy) * (y - cy) + (z - cz) * (z - cz);
            return d <= out && (!hollow || d > in);
        });
    }

    /** Zylinder: Boden bei cy, nach oben height Bloecke hoch. */
    public static Shape cylinder(int cx, int cy, int cz, int r, int height, boolean hollow) {
        double out = (r + 0.5) * (r + 0.5), in = (r - 0.5) * (r - 0.5);
        int top = cy + height - 1;
        return new Shape(cx - r, cy, cz - r, cx + r, top, cz + r, (x, y, z) -> {
            double d = (x - cx) * (x - cx) + (z - cz) * (z - cz);
            if (d > out) return false;
            if (!hollow) return true;
            return d > in || y == cy || y == top;
        });
    }
}
