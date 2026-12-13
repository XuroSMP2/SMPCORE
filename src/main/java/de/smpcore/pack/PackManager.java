package de.smpcore.pack;

import de.smpcore.SMPCore;
import de.smpcore.util.Msg;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Resource-Pack: wird Java-Spielern automatisch geschickt. Wer es geladen hat, sieht Icons/Logo als Pack-Glyphen
 * (Scoreboard, TAB-Header), alle anderen (z.B. Bedrock) sehen die Unicode-Fallbacks.
 */
public final class PackManager {
    private final SMPCore plugin;
    private final Set<UUID> loaded = new HashSet<>();

    private String lastSig = "";

    public PackManager(SMPCore plugin) { this.plugin = plugin; }

    private String signature() { return enabled() ? plugin.getConfig().getString(key("url"), "") + "|" + plugin.getConfig().getString(key("sha1"), "") : ""; }

    /** Nach /smpcore reload: Hat sich Pack-URL oder SHA-1 geaendert, bekommen alle Online-Spieler das neue Pack sofort. */
    public void onReload() {
        String sig = signature();
        if (!lastSig.isEmpty() && !sig.equals(lastSig) && !sig.isEmpty()) {
            loaded.clear();
            plugin.getLogger().info("[Pack] Pack geaendert - schicke es allen Online-Spielern neu.");
            for (Player p : plugin.getServer().getOnlinePlayers()) send(p);
        }
        lastSig = sig;
    }

    /** Beim Beitritt merken, welches Pack gerade aktiv ist. */
    public void remember() { if (lastSig.isEmpty()) lastSig = signature(); }

    /** In der Weihnachtssaison (27.11.-06.01.) wird – falls eingetragen – das Weihnachts-Pack statt des normalen geschickt. */
    private boolean xmasPack() {
        return plugin.getConfig().getBoolean("resourcepack.xmas.enabled", false)
                && !plugin.getConfig().getString("resourcepack.xmas.url", "").isBlank()
                && plugin.xmas() != null && plugin.xmas().seasonActive();
    }

    private String key(String leaf) { return "resourcepack." + (xmasPack() ? "xmas." : "") + leaf; }

    public boolean enabled() {
        return xmasPack() || (plugin.getConfig().getBoolean("resourcepack.enabled", false)
                && !plugin.getConfig().getString(key("url"), "").isBlank());
    }

    public boolean isBedrock(Player p) {
        String pre = plugin.getConfig().getString("bedrock-prefix", ".");
        return !pre.isEmpty() && p.getName().startsWith(pre);
    }

    /** Diagnose fuer /smpcore packinfo. */
    public void info(Player p) {
        boolean x = xmasPack();
        Msg.send(p, "<gold>Pack-Info <gray>(Variante: <white>" + (x ? "Weihnachten" : "Normal") + "<gray>, aktiv: <white>" + enabled() + "<gray>)");
        p.sendMessage(Msg.c("<gray> URL: <white>" + plugin.getConfig().getString(key("url"), "-")));
        p.sendMessage(Msg.c("<gray> SHA-1: <white>" + plugin.getConfig().getString(key("sha1"), "-")));
        p.sendMessage(Msg.c("<gray> Server sieht dein Pack als geladen: " + (has(p) ? "<green>ja" : "<red>nein") + (isBedrock(p) ? " <dark_gray>(Bedrock-Name)" : "")));
        p.sendMessage(Msg.c("<gray> Test-Zeichen: <white>\uE000 \uE001 \uE002 \uE003 \uE100 \uE101 \uE102"));
        p.sendMessage(Msg.c("<dark_gray> Siehst du bei den Test-Zeichen Kästchen, kennt dein Client die Schrift des Packs nicht."));
        p.sendMessage(Msg.c("<dark_gray> Mit /smpcore packsend wird das Pack erneut geschickt."));
    }

    public boolean has(Player p) { return loaded.contains(p.getUniqueId()); }
    public void mark(Player p, boolean ok) { if (ok) loaded.add(p.getUniqueId()); else loaded.remove(p.getUniqueId()); }
    public void forget(Player p) { loaded.remove(p.getUniqueId()); }

    public void send(Player p) {
        if (!enabled() || isBedrock(p)) return;
        remember();
        try {
            p.setResourcePack(plugin.getConfig().getString(key("url"), ""),
                    hex(plugin.getConfig().getString(key("sha1"), "")),
                    Msg.c(plugin.getConfig().getString("resourcepack.prompt", "")),
                    plugin.getConfig().getBoolean("resourcepack.force", false));
        } catch (Exception ex) {
            plugin.getLogger().warning("Resource-Pack konnte nicht gesendet werden: " + ex.getMessage());
        }
    }

    private static byte[] hex(String s) {
        if (s == null || s.length() != 40) return null;
        try {
            byte[] b = new byte[20];
            for (int i = 0; i < 20; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
            return b;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static final java.util.Map<String, String> DEFAULT_GLYPHS = java.util.Map.ofEntries(
            java.util.Map.entry("logo", "\uE100"), java.util.Map.entry("sblogo", "\uE101"), java.util.Map.entry("divider", "\uE102"), java.util.Map.entry("panel", "\uE103"), java.util.Map.entry("back", "\uE110"), java.util.Map.entry("pad", "\uE111"), java.util.Map.entry("pad4", "\uE112"),
            java.util.Map.entry("money", "\uE000"), java.util.Map.entry("gems", "\uE001"), java.util.Map.entry("stars", "\uE002"),
            java.util.Map.entry("kills", "\uE003"), java.util.Map.entry("deaths", "\uE004"), java.util.Map.entry("clan", "\uE005"),
            java.util.Map.entry("ping", "\uE006"), java.util.Map.entry("keyall", "\uE007"), java.util.Map.entry("time", "\uE008"));

    /** Glyph aus der Config. Leer (z. B. weil der Editor das Zeichen verschluckt hat) -> eingebauter Standard; "\\uE000" als Text wird umgewandelt. */
    private String glyph(String path) {
        String g = plugin.getConfig().getString(path + ".glyph", "");
        if (g != null && g.contains("\\u")) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\\\u([0-9a-fA-F]{4})").matcher(g);
            StringBuilder sb = new StringBuilder();
            while (m.find()) m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1), 16))));
            m.appendTail(sb);
            g = sb.toString();
        }
        if (g == null || g.isBlank()) g = DEFAULT_GLYPHS.getOrDefault(path.substring(path.lastIndexOf('.') + 1), "");
        return g.trim();
    }

    private String pick(Player p, String path) {
        String glyph = glyph(path);
        String fallback = plugin.getConfig().getString(path + ".fallback", "");
        boolean use = plugin.getConfig().getBoolean("resourcepack.use-glyphs", true);
        return use && has(p) && !glyph.isEmpty() ? "<white>" + glyph + "</white>" : fallback;
    }

    public String logo(Player p) { return pick(p, "resourcepack.logo"); }
    public String icon(Player p, String key) { return pick(p, "resourcepack.icons." + key); }

    /** Ersetzt %logo% und %i_<name>% je nachdem, ob der Spieler das Pack geladen hat. */
    public String apply(String line, Player p) {
        if (line.indexOf('%') < 0) return line;
        String out = line.replace("%logo%", logo(p));
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("resourcepack.icons");
        if (s != null) for (String k : s.getKeys(false)) out = out.replace("%i_" + k + "%", icon(p, k));
        return out;
    }
}
