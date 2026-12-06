package de.xurosmp.stafflogin;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

final class AuthCommands implements TabExecutor {
    private final StaffLogin pl;

    AuthCommands(StaffLogin pl) { this.pl = pl; }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        String n = c.getName().toLowerCase(Locale.ROOT);
        if (n.equals("stafflogin")) { admin(s, a); return true; }
        if (!(s instanceof Player p)) { pl.msg(s, "<red>Nur für Spieler."); return true; }
        if (!pl.requiresLogin(p)) { pl.msg(p, "<gray>Du musst dich nicht einloggen."); return true; }
        switch (n) {
            case "login" -> login(p, a);
            case "register" -> register(p, a);
            case "changepassword" -> change(p, a);
            case "logout" -> {
                if (!pl.isAuthed(p)) { pl.msg(p, "<red>Du bist nicht angemeldet."); return true; }
                pl.logout(p);
                pl.msg(p, "<gray>Abgemeldet. Mit <white>/login <Passwort> <gray>wieder anmelden.");
            }
            default -> { }
        }
        return true;
    }

    private void login(Player p, String[] a) {
        if (pl.isAuthed(p)) { pl.msg(p, "<gray>Du bist schon angemeldet."); return; }
        if (!pl.store().has(p.getUniqueId())) { pl.msg(p, "<yellow>Du hast noch kein Passwort. Nutze <white>/register <Passwort> <Passwort>"); return; }
        if (a.length < 1) { pl.msg(p, "<red>Nutzung: /login <Passwort>"); return; }
        long lock = pl.lockMinutes(p);
        if (lock > 0) { pl.msg(p, "<red>Du bist gesperrt. Noch ca. " + lock + " Minute(n)."); return; }
        String pw = String.join(" ", a);
        // PBKDF2 ist absichtlich langsam -> nicht auf dem Haupt-Thread
        Bukkit.getScheduler().runTaskAsynchronously(pl, () -> {
            boolean ok = pl.store().check(p.getUniqueId(), pw);
            Bukkit.getScheduler().runTask(pl, () -> {
                if (!p.isOnline()) return;
                if (ok) pl.complete(p, false);
                else if (!pl.fail(p)) pl.msg(p, "<red>Falsches Passwort. <gray>Noch <white>" + pl.attemptsLeft(p) + " <gray>Versuch(e).");
            });
        });
    }

    private boolean validate(Player p, String pw) {
        int min = Math.max(4, pl.getConfig().getInt("min-password-length", 8));
        if (pw.length() < min) { pl.msg(p, "<red>Das Passwort braucht mindestens " + min + " Zeichen."); return false; }
        if (pw.equalsIgnoreCase(p.getName())) { pl.msg(p, "<red>Das Passwort darf nicht dein Name sein."); return false; }
        if (pw.chars().distinct().count() < 4) { pl.msg(p, "<red>Das Passwort ist zu einfach."); return false; }
        return true;
    }

    private void register(Player p, String[] a) {
        if (pl.store().has(p.getUniqueId())) { pl.msg(p, "<red>Du hast schon ein Passwort. Nutze <white>/login <Passwort>"); return; }
        if (a.length != 2) { pl.msg(p, "<red>Nutzung: /register <Passwort> <Passwort> <dark_gray>(ohne Leerzeichen)"); return; }
        if (!a[0].equals(a[1])) { pl.msg(p, "<red>Die Passwörter sind nicht gleich."); return; }
        if (!validate(p, a[0])) return;
        Bukkit.getScheduler().runTaskAsynchronously(pl, () -> {
            pl.store().set(p.getUniqueId(), p.getName(), a[0], pl.ip(p));
            Bukkit.getScheduler().runTask(pl, () -> { if (p.isOnline()) pl.complete(p, true); });
        });
    }

    private void change(Player p, String[] a) {
        if (!pl.isAuthed(p)) { pl.msg(p, "<red>Melde dich zuerst an."); return; }
        if (a.length != 2) { pl.msg(p, "<red>Nutzung: /changepassword <altes> <neues>"); return; }
        if (!validate(p, a[1])) return;
        Bukkit.getScheduler().runTaskAsynchronously(pl, () -> {
            boolean ok = pl.store().check(p.getUniqueId(), a[0]);
            if (ok) pl.store().set(p.getUniqueId(), p.getName(), a[1], pl.ip(p));
            Bukkit.getScheduler().runTask(pl, () -> {
                if (!p.isOnline()) return;
                if (!ok) { pl.fail(p); pl.msg(p, "<red>Das alte Passwort stimmt nicht."); return; }
                pl.msg(p, "<green>Passwort geändert.");
                pl.log("CHANGEPW " + p.getName());
            });
        });
    }

    private void admin(CommandSender s, String[] a) {
        String sub = a.length == 0 ? "status" : a[0].toLowerCase(Locale.ROOT);
        boolean console = !(s instanceof Player);
        switch (sub) {
            case "reset" -> {
                if (!console && !s.hasPermission("stafflogin.reset")) { pl.msg(s, "<red>Keine Rechte. <gray>(Konsole oder stafflogin.reset)"); return; }
                if (a.length < 2) { pl.msg(s, "<red>Nutzung: /stafflogin reset <Name>"); return; }
                OfflinePlayer t = Bukkit.getOfflinePlayerIfCached(a[1]);
                UUID id = t != null ? t.getUniqueId() : null;
                if (id == null) for (UUID u : pl.store().all()) if (pl.store().get(u).name().equalsIgnoreCase(a[1])) id = u;
                if (id == null || !pl.store().remove(id)) { pl.msg(s, "<red>Kein Konto für " + a[1] + " gefunden."); return; }
                pl.authedSet().remove(id);
                Player on = Bukkit.getPlayer(id);
                if (on != null && pl.requiresLogin(on)) pl.restrict(on);
                pl.log("RESET " + a[1] + " durch " + s.getName());
                pl.msg(s, "<green>Passwort von " + a[1] + " gelöscht. Die Person legt beim nächsten Login mit /register ein neues fest.");
            }
            case "list" -> {
                if (!s.hasPermission("stafflogin.admin") && !console) { pl.msg(s, "<red>Keine Rechte."); return; }
                pl.msg(s, "<gold>Konten (" + pl.store().all().size() + "):");
                for (UUID u : pl.store().all()) pl.msg(s, "<gray> • <white>" + pl.store().get(u).name() + (pl.authedSet().contains(u) ? " <green>(online & angemeldet)" : ""));
            }
            case "reload" -> {
                if (!s.hasPermission("stafflogin.admin") && !console) { pl.msg(s, "<red>Keine Rechte."); return; }
                pl.reloadConfig();
                pl.store().load();
                pl.msg(s, "<green>StaffLogin neu geladen.");
            }
            default -> {
                if (!s.hasPermission("stafflogin.admin") && !console) { pl.msg(s, "<red>Keine Rechte."); return; }
                int wait = 0;
                for (Player p : Bukkit.getOnlinePlayers()) if (pl.isRestricted(p)) wait++;
                pl.msg(s, "<gold>StaffLogin <gray>– Konten: <white>" + pl.store().all().size() + "<gray>, wartet auf Login: <white>" + wait);
                pl.msg(s, "<dark_gray>/stafflogin list | reset <Name> | reload");
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> r = new ArrayList<>();
        if (c.getName().equalsIgnoreCase("stafflogin")) {
            if (a.length == 1) r.addAll(List.of("status", "list", "reset", "reload"));
            else if (a.length == 2 && a[0].equalsIgnoreCase("reset")) pl.store().all().forEach(u -> r.add(pl.store().get(u).name()));
            r.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(a[a.length - 1].toLowerCase(Locale.ROOT)));
        }
        return r;
    }
}
