package de.smpcore.edit;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Block-Muster: "stone", "30%stone,70%dirt", "oak_stairs[facing=north]", "hand". */
public final class Pattern {
    private final BlockData[] data;
    private final double[] cum;

    private Pattern(BlockData[] data, double[] cum) { this.data = data; this.cum = cum; }

    public BlockData pick(Random r) {
        if (data.length == 1) return data[0];
        double v = r.nextDouble() * cum[cum.length - 1];
        for (int i = 0; i < cum.length; i++) if (v < cum[i]) return data[i];
        return data[data.length - 1];
    }

    public static BlockData block(Player p, String tok) {
        if (tok.equalsIgnoreCase("hand")) {
            Material m = p.getInventory().getItemInMainHand().getType();
            if (!m.isBlock()) throw new IllegalArgumentException("In deiner Hand ist kein Block.");
            return m.createBlockData();
        }
        String t = tok.toLowerCase(Locale.ROOT);
        try {
            BlockData d = Bukkit.createBlockData(t);
            if (!d.getMaterial().isBlock()) throw new IllegalArgumentException("Kein Block: " + tok);
            return d;
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unbekannter Block: " + tok);
        }
    }

    public static Pattern parse(Player p, String s) {
        List<BlockData> d = new ArrayList<>();
        List<Double> w = new ArrayList<>();
        for (String tok : splitTop(s)) {
            if (tok.isEmpty()) continue;
            double weight = 1;
            int pc = tok.indexOf('%');
            if (pc > 0) {
                try { weight = Double.parseDouble(tok.substring(0, pc)); }
                catch (NumberFormatException e) { throw new IllegalArgumentException("Ungueltige Prozentzahl: " + tok); }
                tok = tok.substring(pc + 1);
            }
            d.add(block(p, tok));
            w.add(Math.max(0.0001, weight));
        }
        if (d.isEmpty()) throw new IllegalArgumentException("Kein Block angegeben.");
        double[] cum = new double[w.size()];
        double sum = 0;
        for (int i = 0; i < cum.length; i++) { sum += w.get(i); cum[i] = sum; }
        return new Pattern(d.toArray(new BlockData[0]), cum);
    }

    /** Kommas trennen, ausser innerhalb von [..] (Blockzustaende). */
    static List<String> splitTop(String s) {
        List<String> out = new ArrayList<>();
        int depth = 0, start = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '[') depth++;
            else if (c == ']') depth--;
            else if (c == ',' && depth == 0) { out.add(s.substring(start, i).trim()); start = i + 1; }
        }
        out.add(s.substring(start).trim());
        return out;
    }

    /** Filter fuer /replace und /count: "stone,dirt", "!air", "*". */
    public static final class Mask {
        private final boolean negate, any;
        private final List<Material> mats = new ArrayList<>();
        private final List<BlockData> exact = new ArrayList<>();

        private Mask(boolean negate, boolean any) { this.negate = negate; this.any = any; }

        public static Mask nonAir() {
            Mask m = new Mask(true, false);
            m.mats.add(Material.AIR); m.mats.add(Material.CAVE_AIR); m.mats.add(Material.VOID_AIR);
            return m;
        }

        public static Mask parse(Player p, String s) {
            boolean neg = s.startsWith("!");
            if (neg) s = s.substring(1);
            if (s.equals("*") || s.equalsIgnoreCase("any")) return new Mask(neg, true);
            Mask m = new Mask(neg, false);
            for (String tok : splitTop(s)) {
                if (tok.isEmpty()) continue;
                if (tok.equalsIgnoreCase("air")) {
                    m.mats.add(Material.AIR); m.mats.add(Material.CAVE_AIR); m.mats.add(Material.VOID_AIR);
                } else if (tok.indexOf('[') >= 0) {
                    m.exact.add(block(p, tok));
                } else {
                    m.mats.add(block(p, tok).getMaterial());
                }
            }
            if (m.mats.isEmpty() && m.exact.isEmpty()) throw new IllegalArgumentException("Kein Block angegeben.");
            return m;
        }

        public boolean test(BlockData d) {
            boolean hit = any || mats.contains(d.getMaterial());
            if (!hit) for (BlockData e : exact) if (d.matches(e)) { hit = true; break; }
            return hit != negate;
        }
    }
}
