package de.xurosmp.stafflogin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * StaffLogin: Mods, Admins und Owner muessen sich mit /login anmelden, bevor sie irgendetwas tun koennen.
 * Arbeitet mit SMPCore zusammen (Raenge aus ranks.yml, StaffAuthEvent) und ist von aussen ueber
 * {@link #isAuthenticated(Player)} abfragbar.
 */
public final class StaffLogin extends JavaPlugin {
    private static StaffLogin instance;
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private AuthStore store;
    private final SmpHook hook = new SmpHook();
    /** Eingeloggte Personen dieser Sitzung. */
    private final Set<UUID> authed = ConcurrentHashMap.newKeySet();
    /** Gesperrte (noch nicht eingeloggte) Personen -> Zeitpunkt des Beitritts. */
    private final Map<UUID, Long> restricted = new ConcurrentHashMap<>();
    private final Map<String, Integer> failures = new ConcurrentHashMap<>();
    private final Map<String, Long> lockedUntil = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        store = new AuthStore(this);
        store.load();
        getServer().getPluginManager().registerEvents(new AuthListener(this), this);
        AuthCommands cmds = new AuthCommands(this);
        for (String c : new String[]{"login", "register", "changepassword", "logout", "stafflogin"}) {
            var pc = getCommand(c);
            if (pc != null) { pc.setExecutor(cmds); pc.setTabCompleter(cmds); }
        }
        if (getConfig().getBoolean("hide-passwords-in-log", true)) {
            try { LogFilter.install(); } catch (Throwable t) { getLogger().warning("Log-Filter nicht aktiv: " + t); }
        }
        Bukkit.getScheduler().runTaskTimer(this, this::tick, 40L, 100L);
        for (Player p : Bukkit.getOnlinePlayers()) handleJoin(p);   // nach /reload
        getLogger().info("StaffLogin aktiv (" + store.all().size() + " Konten, SMPCore: " + (hook.present() ? "ja" : "nein") + ").");
    }

    @Override
    public void onDisable() {
        for (UUID id : new ArrayList<>(restricted.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) unrestrict(p);
        }
    }

    // ---------- API ----------
    public static StaffLogin get() { return instance; }

    /** true, wenn die Person kein Login braucht oder schon eingeloggt ist. */
    public static boolean isAuthenticated(Player p) {
        return instance == null || !instance.requiresLogin(p) || instance.authed.contains(p.getUniqueId());
    }

    AuthStore store() { return store; }

    // ---------- Wer muss sich einloggen? ----------
    boolean requiresLogin(Player p) {
        if (getConfig().getBoolean("require-for-ops", true) && p.isOp()) return true;
        if (p.hasPermission("stafflogin.required")) return true;
        String rank = hook.rankId(p.getUniqueId());
        return rank != null && getConfig().getStringList("required-ranks").stream().anyMatch(r -> r.equalsIgnoreCase(rank));
    }

    boolean isRestricted(Player p) { return restricted.containsKey(p.getUniqueId()); }
    boolean isAuthed(Player p) { return authed.contains(p.getUniqueId()); }

    // ---------- Beitritt / Sitzung ----------
    void handleJoin(Player p) {
        if (!requiresLogin(p)) return;
        UUID id = p.getUniqueId();
        AuthStore.Account a = store.get(id);
        long sessionMs = getConfig().getLong("session-minutes", 10) * 60_000L;
        if (a != null && !a.hash().isEmpty() && sessionMs > 0 && a.ip().equals(ip(p)) && System.currentTimeMillis() - a.last() <= sessionMs) {
            authed.add(id);
            msg(p, "<green>Willkommen zurück! Du wurdest automatisch angemeldet <dark_gray>(gleiche IP).");
            log("SESSION " + p.getName() + " " + ip(p));
            notifyStaff("<gray>" + p.getName() + " <green>angemeldet <dark_gray>(Session)", p);
            Bukkit.getPluginManager().callEvent(new StaffAuthEvent(p, true));
            return;
        }
        restrict(p);
    }

    void restrict(Player p) {
        authed.remove(p.getUniqueId());
        if (restricted.putIfAbsent(p.getUniqueId(), System.currentTimeMillis()) == null && getConfig().getBoolean("blindness", true))
            p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, Integer.MAX_VALUE, 0, false, false, false));
        remind(p);
    }

    void unrestrict(Player p) {
        restricted.remove(p.getUniqueId());
        p.removePotionEffect(PotionEffectType.BLINDNESS);
        p.clearTitle();
    }

    void complete(Player p, boolean register) {
        authed.add(p.getUniqueId());
        failures.remove(p.getUniqueId().toString());
        failures.remove(ip(p));
        unrestrict(p);
        store.touch(p.getUniqueId(), p.getName(), ip(p));
        p.sendActionBar(Component.empty());
        p.showTitle(Title.title(MM.deserialize("<green><bold>Angemeldet"), MM.deserialize("<gray>Willkommen, " + p.getName()),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(1200), Duration.ofMillis(400))));
        msg(p, register ? "<green>Passwort gespeichert und angemeldet." : "<green>Erfolgreich angemeldet.");
        log((register ? "REGISTER " : "LOGIN ") + p.getName() + " " + ip(p));
        notifyStaff("<gray>" + p.getName() + " <green>hat sich angemeldet.", p);
        Bukkit.getPluginManager().callEvent(new StaffAuthEvent(p, false));
    }

    void logout(Player p) {
        restrict(p);
        log("LOGOUT " + p.getName());
        notifyStaff("<gray>" + p.getName() + " <red>hat sich abgemeldet.", p);
    }

    void quit(Player p) {
        if (authed.remove(p.getUniqueId())) store.touch(p.getUniqueId(), p.getName(), ip(p));
        restricted.remove(p.getUniqueId());
    }

    // ---------- Fehlversuche ----------
    /** @return Restminuten der Sperre, 0 = nicht gesperrt */
    long lockMinutes(Player p) {
        long now = System.currentTimeMillis();
        long until = Math.max(lockedUntil.getOrDefault(p.getUniqueId().toString(), 0L), lockedUntil.getOrDefault(ip(p), 0L));
        return until > now ? (until - now) / 60_000L + 1 : 0;
    }

    /** Zaehlt einen Fehlversuch. @return true, wenn die Person jetzt gesperrt/gekickt wird */
    boolean fail(Player p) {
        int max = Math.max(1, getConfig().getInt("max-attempts", 5));
        int n = failures.merge(p.getUniqueId().toString(), 1, Integer::sum);
        failures.merge(ip(p), 1, Integer::sum);
        log("FAIL " + p.getName() + " " + ip(p) + " (" + n + "/" + max + ")");
        notifyStaff("<red>Falsches Passwort für <white>" + p.getName() + " <dark_gray>(" + n + "/" + max + ", " + ip(p) + ")", p);
        if (n >= max) {
            long until = System.currentTimeMillis() + getConfig().getLong("lockout-minutes", 5) * 60_000L;
            lockedUntil.put(p.getUniqueId().toString(), until);
            lockedUntil.put(ip(p), until);
            failures.remove(p.getUniqueId().toString());
            failures.remove(ip(p));
            log("LOCK " + p.getName() + " " + ip(p));
            notifyStaff("<dark_red><bold>" + p.getName() + " <red>wurde nach zu vielen Fehlversuchen gesperrt (" + ip(p) + ").", p);
            Bukkit.getScheduler().runTask(this, () -> p.kick(MM.deserialize("<red>Zu viele falsche Passwörter.\n<gray>Bitte warte " + getConfig().getLong("lockout-minutes", 5) + " Minuten.")));
            return true;
        }
        return false;
    }

    int attemptsLeft(Player p) { return Math.max(0, getConfig().getInt("max-attempts", 5) - failures.getOrDefault(p.getUniqueId().toString(), 0)); }

    // ---------- Wiederkehrende Aufgabe ----------
    private void tick() {
        long timeout = getConfig().getLong("timeout-seconds", 60) * 1000L;
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            if (authed.contains(id)) continue;
            if (!restricted.containsKey(id)) {
                if (requiresLogin(p)) restrict(p);   // z. B. frisch befoerdert
                continue;
            }
            if (timeout > 0 && now - restricted.get(id) > timeout) {
                p.kick(MM.deserialize("<red>Login-Zeit abgelaufen.\n<gray>Bitte komm wieder rein und melde dich mit /login an."));
                continue;
            }
            remind(p);
        }
    }

    void remind(Player p) {
        boolean reg = !store.has(p.getUniqueId());
        String cmd = reg ? "/register <Passwort> <Passwort>" : "/login <Passwort>";
        p.sendActionBar(MM.deserialize("<yellow>" + cmd));
        p.showTitle(Title.title(MM.deserialize(reg ? "<gold><bold>Passwort festlegen" : "<red><bold>Staff-Login"), MM.deserialize("<gray>" + cmd),
                Title.Times.times(Duration.ZERO, Duration.ofSeconds(7), Duration.ofMillis(300))));
        if (reg) msg(p, "<gold>Willkommen im Team! <gray>Lege dein Passwort fest: <white>/register <Passwort> <Passwort> <dark_gray>(mind. " + getConfig().getInt("min-password-length", 8) + " Zeichen)");
        else msg(p, "<gray>Bitte melde dich an: <white>/login <Passwort>");
    }

    // ---------- Hilfen ----------
    String ip(Player p) {
        InetSocketAddress a = p.getAddress();
        return a == null || a.getAddress() == null ? "?" : a.getAddress().getHostAddress();
    }

    void msg(org.bukkit.command.CommandSender to, String text) {
        to.sendMessage(MM.deserialize(getConfig().getString("messages.prefix", "<gray>") + text));
    }

    void notifyStaff(String text, Player except) {
        if (!getConfig().getBoolean("notify-staff", true)) return;
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(except) || !o.hasPermission("stafflogin.notify") || (requiresLogin(o) && !authed.contains(o.getUniqueId()))) continue;
            msg(o, text);
        }
    }

    Set<UUID> authedSet() { return authed; }

    void log(String line) {
        try {
            getDataFolder().mkdirs();
            try (FileWriter w = new FileWriter(new File(getDataFolder(), "logins.log"), true)) {
                w.write(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + " " + line + "\n");
            }
        } catch (IOException ignored) {}
    }
}
