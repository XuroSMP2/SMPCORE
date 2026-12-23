package de.smpcore.util;

import java.awt.Color;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Regenbogen-Text für Prefixe: {rainbow:VIP} wird zu einzeln gefärbten Buchstaben (phase 0..1 dreht die Farben). */
public final class Rainbow {
    private static final Pattern P = Pattern.compile("\\{rainbow:([^}]*)\\}");
    private Rainbow() {}

    public static String apply(String s, double phase) {
        Matcher m = P.matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find()) m.appendReplacement(out, Matcher.quoteReplacement(text(m.group(1), phase)));
        m.appendTail(out);
        return out.toString();
    }

    public static String text(String t, double phase) {
        StringBuilder b = new StringBuilder();
        int n = Math.max(1, t.length());
        for (int i = 0; i < t.length(); i++) {
            float h = (float) (((double) i / n + phase) % 1.0);
            Color c = Color.getHSBColor(h, 0.85f, 1f);
            b.append(String.format("<#%02X%02X%02X>", c.getRed(), c.getGreen(), c.getBlue())).append(t.charAt(i));
        }
        return b.toString();
    }
}
