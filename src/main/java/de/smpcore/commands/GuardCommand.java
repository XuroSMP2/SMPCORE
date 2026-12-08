package de.smpcore.commands;

import de.smpcore.SMPCore;
import de.smpcore.edit.EditManager;
import de.smpcore.guard.Flags;
import de.smpcore.guard.GuardManager;
import de.smpcore.guard.Region;
import de.smpcore.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** /rg (Alias /region): Regionen anlegen, Flags setzen, Besitzer/Mitglieder verwalten. */
public final class GuardCommand implements TabExecutor {
    private static final List<String> SUBS = List.of("define", "redefine", "remove", "list", "info", "here", "flag", "flags",
            "addowner", "removeowner", "addmember", "removemember", "priority", "tp", "select", "bypass", "help");
    private static final List<String> OPEN = List.of("info", "here", "list", "flags", "help");
    private static final List<String> NEEDS_REGION = List.of("redefine", "remove", "info", "flag", "addowner", "removeowner",
            "addmember", "removemember", "priority", "tp", "select");

    private final SMPCore plugin;
    private final GuardManager g;

    public GuardCommand(SMPCore plugin, GuardManager g) { this.plugin = plugin; this.g = g; }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        String sub = a.length == 0 ? "help" : a[0].toLowerCase(Locale.ROOT);
        if (!OPEN.contains(sub) && !s.hasPermission("smpcore.guard")) { Msg.error(s, "Keine Rechte."); return true; }
        try {
            run(s, sub, a.length == 0 ? new String[0] : Arrays.copyOfRange(a, 1, a.length));
        } catch (IllegalArgumentException e) {
            Msg.error(s, Msg.esc(e.getMessage() == null ? "Fehler" : e.getMessage()));
        }
        return true;
    }

    private Player player(CommandSender s) {
        if (s instanceof Player p) return p;
        throw new IllegalArgumentException("Nur im Spiel.");
    }

    private Region region(String name) {
        Region r = g.get(name);
        if (r == null) throw new IllegalArgumentException("Region '" + name + "' gibt es nicht.");
        return r;
    }

    private static String arg(String[] a, int i, String usage) {
        if (a.length <= i) throw new IllegalArgumentException("Benutzung: " + usage);
        return a[i];
    }

    private static String nameOf(UUID id) {
        String n = Bukkit.getOfflinePlayer(id).getName();
        return n == null ? id.toString().substring(0, 8) : n;
    }

    private static UUID idOf(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online.getUniqueId();
        OfflinePlayer off = Bukkit.getOfflinePlayerIfCached(name);
        if (off == null) throw new IllegalArgumentException("Spieler '" + name + "' kennt der Server nicht (war noch nie online).");
        return off.getUniqueId();
    }

    private void run(CommandSender s, String sub, String[] a) {
        switch (sub) {
            case "define" -> {
                Player p = player(s);
                String name = arg(a, 0, "/rg define <Name> [Besitzer...]").toLowerCase(Locale.ROOT);
                if (!name.matches("[a-z0-9_\\-]{1,32}")) throw new IllegalArgumentException("Name: nur a-z, 0-9, _ und - (max. 32 Zeichen).");
                if (g.get(name) != null) throw new IllegalArgumentException("Die Region gibt es schon (/rg redefine).");
                EditManager.Session es = plugin.edit().session(p);
                int[] sel = es.sel(p);
                boolean global = name.equals(Region.GLOBAL);
                if (sel == null && !global) throw new IllegalArgumentException("Wähle erst einen Bereich mit //wand (Pos 1 und 2).");
                Region r = g.create(name, p.getWorld().getName());
                if (sel != null) r.setBounds(sel);
                for (int i = 1; i < a.length; i++) r.owners.add(idOf(a[i]));
                g.changed();
                Msg.ok(s, "Region <white>" + r.name + " <green>erstellt" + (global ? "" : " (" + r.volume() + " Blöcke)") + ". <gray>Setze Flags mit /rg flag.");
            }
            case "redefine" -> {
                Player p = player(s);
                Region r = region(arg(a, 0, "/rg redefine <Name>"));
                int[] sel = plugin.edit().session(p).sel(p);
                if (sel == null) throw new IllegalArgumentException("Wähle erst einen Bereich mit //wand.");
                if (r.global()) throw new IllegalArgumentException("Die globale Region hat keine Grenzen.");
                r.world = p.getWorld().getName();
                r.setBounds(sel);
                g.changed();
                Msg.ok(s, "Region <white>" + r.name + " <green>neu gesetzt (" + r.volume() + " Blöcke).");
            }
            case "remove" -> {
                String n = arg(a, 0, "/rg remove <Name>");
                region(n);
                g.remove(n);
                Msg.ok(s, "Region <white>" + Msg.esc(n) + " <green>gelöscht.");
            }
            case "list" -> {
                List<Region> l = new ArrayList<>(g.all());
                if (s instanceof Player p && !(a.length > 0 && a[0].equalsIgnoreCase("all"))) {
                    String w = p.getWorld().getName();
                    l.removeIf(r -> !r.world.equals(w));
                }
                if (l.isEmpty()) { Msg.send(s, "<gray>Keine Regionen."); return; }
                Msg.send(s, "<gold>Regionen <gray>(" + l.size() + "): <white>" + l.stream()
                        .map(r -> r.name + (r.priority != 0 ? "<gray>(" + r.priority + ")<white>" : "")).collect(Collectors.joining(", ")));
            }
            case "here" -> {
                Player p = player(s);
                List<Region> rs = g.at(p.getLocation());
                if (rs.isEmpty()) { Msg.send(s, "<gray>Hier ist keine Region."); return; }
                for (Region r : rs) Msg.send(s, "<gold>" + r.name + " <gray>(Priorität " + r.priority + ") " + flagLine(r));
                boolean can = g.can(p, p.getLocation(), "build");
                Msg.send(s, can ? "<green>Du darfst hier bauen." : "<red>Du darfst hier nicht bauen.");
            }
            case "info" -> {
                Region r;
                if (a.length > 0) r = region(a[0]);
                else {
                    List<Region> rs = g.at(player(s).getLocation());
                    if (rs.isEmpty()) throw new IllegalArgumentException("Hier ist keine Region. Benutzung: /rg info <Name>");
                    r = rs.get(0);
                }
                Msg.send(s, "<gold><bold>" + r.name + "</bold> <gray>· Welt " + r.world + " · Priorität " + r.priority);
                if (!r.global()) s.sendMessage(Msg.c("<gray>Bereich: <white>" + r.minX + ", " + r.minY + ", " + r.minZ + " <gray>bis <white>"
                        + r.maxX + ", " + r.maxY + ", " + r.maxZ + " <gray>(" + r.volume() + " Blöcke)"));
                s.sendMessage(Msg.c("<gray>Besitzer: <white>" + (r.owners.isEmpty() ? "-" : r.owners.stream().map(GuardCommand::nameOf).collect(Collectors.joining(", ")))));
                s.sendMessage(Msg.c("<gray>Mitglieder: <white>" + (r.members.isEmpty() ? "-" : r.members.stream().map(GuardCommand::nameOf).collect(Collectors.joining(", ")))));
                s.sendMessage(Msg.c("<gray>Flags: " + (r.flags.isEmpty() ? "<white>-" : flagLine(r))));
            }
            case "flag" -> {
                Region r = region(arg(a, 0, "/rg flag <Region> <Flag> <allow|deny|none|Text>"));
                String f = arg(a, 1, "/rg flag <Region> <Flag> <allow|deny|none|Text>").toLowerCase(Locale.ROOT);
                Flags.Def d = Flags.ALL.get(f);
                if (d == null) throw new IllegalArgumentException("Unbekanntes Flag. Alle: /rg flags");
                String v = arg(a, 2, "/rg flag " + r.name + " " + f + " " + (d.text() ? "<Text|none>" : "<allow|deny|none>"));
                if (a.length > 3 && d.text()) v = String.join(" ", Arrays.copyOfRange(a, 2, a.length));
                if (v.equalsIgnoreCase("none") || v.equalsIgnoreCase("clear")) {
                    r.flags.remove(f);
                    Msg.ok(s, "Flag <white>" + f + " <green>bei " + r.name + " entfernt.");
                } else if (d.text()) {
                    r.flags.put(f, v);
                    Msg.ok(s, "Flag <white>" + f + " <green>gesetzt.");
                } else {
                    String st = v.equalsIgnoreCase("allow") || v.equalsIgnoreCase("true") ? "allow"
                            : v.equalsIgnoreCase("deny") || v.equalsIgnoreCase("false") ? "deny" : null;
                    if (st == null) throw new IllegalArgumentException("Wert: allow, deny oder none.");
                    r.flags.put(f, st);
                    Msg.ok(s, "Flag <white>" + f + " <green>bei " + r.name + ": " + (st.equals("allow") ? "<green>allow" : "<red>deny"));
                }
                g.changed();
            }
            case "flags" -> {
                Msg.send(s, "<gold>Flags <gray>(/rg flag <Region> <Flag> <allow|deny|none>)");
                for (Flags.Def d : Flags.ALL.values())
                    s.sendMessage(Msg.c("<white>" + d.name() + " <gray>- " + d.desc()
                            + (d.text() ? " <dark_gray>(Text)" : d.protection() ? " <dark_gray>(Standard: nur Mitglieder)" : d.defaultAllow() ? " <dark_gray>(Standard: erlaubt)" : " <dark_gray>(Standard: aus)")));
            }
            case "addowner", "removeowner", "addmember", "removemember" -> {
                Region r = region(arg(a, 0, "/rg " + sub + " <Region> <Spieler...>"));
                if (a.length < 2) throw new IllegalArgumentException("Benutzung: /rg " + sub + " <Region> <Spieler...>");
                Set<UUID> set = sub.endsWith("owner") ? r.owners : r.members;
                for (int i = 1; i < a.length; i++) {
                    UUID id = idOf(a[i]);
                    if (sub.startsWith("add")) set.add(id); else set.remove(id);
                }
                g.changed();
                Msg.ok(s, "Region <white>" + r.name + " <green>aktualisiert.");
            }
            case "priority" -> {
                Region r = region(arg(a, 0, "/rg priority <Region> <Zahl>"));
                try { r.priority = Integer.parseInt(arg(a, 1, "/rg priority <Region> <Zahl>")); }
                catch (NumberFormatException e) { throw new IllegalArgumentException("Priorität muss eine Zahl sein."); }
                g.changed();
                Msg.ok(s, "Priorität von <white>" + r.name + " <green>= " + r.priority);
            }
            case "tp" -> {
                Player p = player(s);
                Region r = region(arg(a, 0, "/rg tp <Region>"));
                World w = Bukkit.getWorld(r.world);
                if (w == null || r.global()) throw new IllegalArgumentException("Dorthin kann man sich nicht teleportieren.");
                int cx = (r.minX + r.maxX) / 2, cz = (r.minZ + r.maxZ) / 2;
                int y = Math.max(r.minY, Math.min(r.maxY, w.getHighestBlockYAt(cx, cz) + 1));
                p.teleport(new Location(w, cx + 0.5, y, cz + 0.5, p.getLocation().getYaw(), p.getLocation().getPitch()));
                Msg.ok(s, "Teleportiert zu <white>" + r.name + "<green>.");
            }
            case "select" -> {
                Player p = player(s);
                Region r = region(arg(a, 0, "/rg select <Region>"));
                World w = Bukkit.getWorld(r.world);
                if (w == null || r.global()) throw new IllegalArgumentException("Diese Region kann man nicht auswählen.");
                EditManager.Session es = plugin.edit().session(p);
                es.world = w;
                es.p1 = new int[]{r.minX, r.minY, r.minZ};
                es.p2 = new int[]{r.maxX, r.maxY, r.maxZ};
                Msg.ok(s, "Region <white>" + r.name + " <green>ausgewählt (für //set, //copy ...).");
            }
            case "bypass" -> {
                Player p = player(s);
                if (!p.hasPermission("smpcore.guard.bypass")) throw new IllegalArgumentException("Keine Rechte.");
                boolean on = g.toggleBypass(p);
                Msg.ok(s, on ? "Bypass <green>an <gray>(du ignorierst alle Regionen)." : "Bypass <red>aus <gray>(du wirst wie ein normaler Spieler behandelt).");
            }
            default -> {
                Msg.send(s, "<gradient:#7cf:#a7f><bold>Regionen-Schutz</bold></gradient> <gray>(/rg, /region)");
                for (String l : new String[]{
                        "/rg define <Name> [Besitzer...] <gray>- Region aus der //wand-Auswahl",
                        "/rg redefine|remove|select|tp <Name>",
                        "/rg flag <Name> <Flag> <allow|deny|none|Text>  <gray>(/rg flags = Liste)",
                        "/rg addowner|removeowner|addmember|removemember <Name> <Spieler...>",
                        "/rg priority <Name> <Zahl>",
                        "/rg info [Name], /rg here, /rg list [all]",
                        "/rg bypass <gray>- Schutz für dich an/aus (Team)",
                        "Globale Region einer Welt: /rg define __global__"})
                    s.sendMessage(Msg.c("<white>" + l));
            }
        }
    }

    private static String flagLine(Region r) {
        if (r.flags.isEmpty()) return "";
        return r.flags.entrySet().stream().map(e -> {
            String v = e.getValue();
            String col = v.equals("allow") ? "<green>" : v.equals("deny") ? "<red>" : "<yellow>";
            return "<white>" + e.getKey() + "<gray>=" + col + Msg.esc(v.length() > 20 ? v.substring(0, 20) + "…" : v);
        }).collect(Collectors.joining("<gray>, "));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        if (a.length == 1) return SUBS.stream().filter(x -> x.startsWith(a[0].toLowerCase(Locale.ROOT))).toList();
        String sub = a[0].toLowerCase(Locale.ROOT);
        String cur = a[a.length - 1].toLowerCase(Locale.ROOT);
        if (a.length == 2 && NEEDS_REGION.contains(sub))
            return g.all().stream().map(r -> r.name).filter(x -> x.toLowerCase(Locale.ROOT).startsWith(cur)).toList();
        if (sub.equals("flag") && a.length == 3)
            return Flags.ALL.keySet().stream().filter(x -> x.startsWith(cur)).toList();
        if (sub.equals("flag") && a.length == 4) {
            Flags.Def d = Flags.ALL.get(a[2].toLowerCase(Locale.ROOT));
            List<String> v = d != null && d.text() ? List.of("none") : List.of("allow", "deny", "none");
            return v.stream().filter(x -> x.startsWith(cur)).toList();
        }
        if (sub.equals("list") && a.length == 2) return List.of("all");
        if ((sub.equals("define") && a.length >= 3) || (sub.endsWith("owner") || sub.endsWith("member")) && a.length >= 3)
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(x -> x.toLowerCase(Locale.ROOT).startsWith(cur)).toList();
        return List.of();
    }
}
