package de.smpcore.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;

import java.util.regex.Pattern;

/** Farbcodes (&a, &l, &#rrggbb) für Chat und Amboss, abhängig von den Rang-Permissions. */
public final class ColorText {
    private static final Pattern HEX = Pattern.compile("&#[0-9a-fA-F]{6}");
    private static final Pattern COLOR = Pattern.compile("&[0-9a-fA-F]");
    private static final Pattern FORMAT = Pattern.compile("&[l-oL-O]");
    private static final Pattern BAD = Pattern.compile("&[kK]");
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder().character('&').hexColors().build();

    private ColorText() { }

    public record Allowed(boolean color, boolean format, boolean hex) {
        public boolean any() { return color || format || hex; }
    }

    public static Allowed chat(Player p) {
        boolean admin = p.hasPermission("smpcore.admin");
        return new Allowed(admin || p.hasPermission("smpcore.color.chat"), admin || p.hasPermission("smpcore.color.format"), admin || p.hasPermission("smpcore.color.hex"));
    }

    public static Allowed anvil(Player p) {
        boolean admin = p.hasPermission("smpcore.admin");
        return new Allowed(admin || p.hasPermission("smpcore.color.anvil"), admin || p.hasPermission("smpcore.color.anvil.format"), admin || p.hasPermission("smpcore.color.anvil.hex"));
    }

    /** Entfernt alle Codes, die der Spieler nicht nutzen darf, und wandelt den Rest in einen Text um. */
    public static Component parse(String text, Allowed a) {
        String s = BAD.matcher(text).replaceAll("");
        if (!a.hex()) s = HEX.matcher(s).replaceAll("");
        if (!a.color()) s = COLOR.matcher(s).replaceAll("");
        if (!a.format()) s = FORMAT.matcher(s).replaceAll("");
        if (!a.any()) s = s.replace("&r", "").replace("&R", "");
        return LEGACY.deserialize(s);
    }

    public static boolean hasCodes(String text) { return text != null && text.indexOf('&') >= 0; }
}
