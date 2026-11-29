package de.xurosmp.goldenesgeschenk;

import java.util.Locale;

/** Seltenheitsstufen. */
public enum Rarity {
    COMMON, RARE, EPIC, LEGENDARY, MYTHIC;

    public String id() { return name().toLowerCase(Locale.ROOT); }

    public static Rarity fromId(String s) {
        if (s == null) return null;
        try { return valueOf(s.trim().toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { return null; }
    }
}
