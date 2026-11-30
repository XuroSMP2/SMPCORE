package de.xurosmp.goldenesgeschenk;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Laedt messages.yml (MiniMessage) und ersetzt Platzhalter. */
public final class Messages {
    public static final MiniMessage MM = MiniMessage.miniMessage();
    private final GoldenesGeschenk plugin;
    private YamlConfiguration cfg = new YamlConfiguration();

    public Messages(GoldenesGeschenk plugin) { this.plugin = plugin; }

    public void load() {
        File f = new File(plugin.getDataFolder(), "messages.yml");
        if (!f.exists()) plugin.saveResource("messages.yml", false);
        cfg = YamlConfiguration.loadConfiguration(f);
        InputStream in = plugin.getResource("messages.yml");
        if (in != null) {
            try (InputStreamReader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                cfg.setDefaults(YamlConfiguration.loadConfiguration(r));
            } catch (IOException ignored) { }
        }
    }

    public String raw(String key) { return cfg.getString(key, "<red>Fehlende Nachricht: " + key); }

    public static String esc(String s) { return MM.escapeTags(s == null ? "" : s); }

    public static String fill(String s, Object... kv) {
        for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace("{" + kv[i] + "}", String.valueOf(kv[i + 1]));
        return s;
    }

    /** Nachricht ohne Prefix. */
    public Component c(String key, Object... kv) { return MM.deserialize(fill(raw(key), kv)); }

    /** Nachricht mit Prefix. */
    public Component p(String key, Object... kv) { return MM.deserialize(raw("prefix") + fill(raw(key), kv)); }

    public void send(CommandSender to, String key, Object... kv) { to.sendMessage(p(key, kv)); }

    public void sendPlain(CommandSender to, String key, Object... kv) { to.sendMessage(c(key, kv)); }

    public static String time(long seconds) {
        if (seconds < 0) seconds = 0;
        long d = seconds / 86400, h = (seconds % 86400) / 3600, m = (seconds % 3600) / 60, s = seconds % 60;
        if (d > 0) return String.format("%dT %02d:%02d:%02d", d, h, m, s);
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%02d:%02d", m, s);
    }

    /** Dauer in Minuten als Text, z.B. "3 Wochen", "2 Tage 4 Std.", "30 Min.". */
    public static String duration(long minutes) {
        long d = minutes / 1440, h = (minutes % 1440) / 60, m = minutes % 60;
        if (d >= 7 && d % 7 == 0 && h == 0 && m == 0) return (d / 7) + (d / 7 == 1 ? " Woche" : " Wochen");
        StringBuilder sb = new StringBuilder();
        if (d > 0) sb.append(d).append(d == 1 ? " Tag " : " Tage ");
        if (h > 0) sb.append(h).append(" Std. ");
        if (m > 0 || sb.length() == 0) sb.append(m).append(" Min.");
        return sb.toString().trim();
    }
}
