package de.smpcore.commands;

import de.smpcore.SMPCore;
import de.smpcore.npc.NpcManager;
import de.smpcore.npc.NpcManager.Npc;
import de.smpcore.util.Msg;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** /npc: NPCs anlegen, benennen, mit Klick-Aktionen versehen. */
public final class NpcCommand implements TabExecutor {
    private static final List<String> SUBS = List.of("create", "remove", "list", "info", "tp", "movehere", "name", "type",
            "hand", "lookat", "glow", "baby", "scale", "cooldown", "action", "help");
    private static final List<String> ACTIONS = List.of("player", "console", "message", "sound");

    private final SMPCore plugin;
    private final NpcManager npcs;

    public NpcCommand(SMPCore plugin, NpcManager npcs) { this.plugin = plugin; this.npcs = npcs; }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!s.hasPermission("smpcore.npc")) { Msg.error(s, "Keine Rechte."); return true; }
        try {
            run(s, a.length == 0 ? "help" : a[0].toLowerCase(Locale.ROOT), a.length == 0 ? new String[0] : Arrays.copyOfRange(a, 1, a.length));
        } catch (IllegalArgumentException e) {
            Msg.error(s, Msg.esc(e.getMessage() == null ? "Fehler" : e.getMessage()));
        }
        return true;
    }

    private Player player(CommandSender s) {
        if (s instanceof Player p) return p;
        throw new IllegalArgumentException("Nur im Spiel.");
    }

    private Npc npc(String id) {
        Npc n = npcs.get(id);
        if (n == null) throw new IllegalArgumentException("NPC '" + id + "' gibt es nicht (/npc list).");
        return n;
    }

    private static String arg(String[] a, int i, String usage) {
        if (a.length <= i) throw new IllegalArgumentException("Benutzung: " + usage);
        return a[i];
    }

    private static boolean onOff(String v, String usage) {
        if (v.equalsIgnoreCase("on") || v.equalsIgnoreCase("an") || v.equalsIgnoreCase("true")) return true;
        if (v.equalsIgnoreCase("off") || v.equalsIgnoreCase("aus") || v.equalsIgnoreCase("false")) return false;
        throw new IllegalArgumentException("Benutzung: " + usage);
    }

    private void run(CommandSender s, String sub, String[] a) {
        switch (sub) {
            case "create" -> {
                Player p = player(s);
                String id = arg(a, 0, "/npc create <id> [Typ]").toLowerCase(Locale.ROOT);
                if (!id.matches("[a-z0-9_\\-]{1,24}")) throw new IllegalArgumentException("ID: nur a-z, 0-9, _ und - (max. 24 Zeichen).");
                if (npcs.get(id) != null) throw new IllegalArgumentException("Die ID gibt es schon.");
                EntityType t = EntityType.VILLAGER;
                if (a.length > 1) t = type(a[1]);
                Location l = p.getLocation();
                l.setX(l.getBlockX() + 0.5); l.setZ(l.getBlockZ() + 0.5);
                npcs.create(id, l, t);
                Msg.ok(s, "NPC <white>" + id + " <green>erstellt. <gray>Weiter: /npc name " + id + " <Name>, /npc action add " + id + " player shop");
            }
            case "remove" -> {
                String id = arg(a, 0, "/npc remove <id>");
                npc(id);
                npcs.remove(id);
                Msg.ok(s, "NPC <white>" + Msg.esc(id) + " <green>gelöscht.");
            }
            case "list" -> {
                if (npcs.all().isEmpty()) { Msg.send(s, "<gray>Noch keine NPCs. /npc create <id>"); return; }
                Msg.send(s, "<gold>NPCs <gray>(" + npcs.all().size() + "): <white>" + npcs.all().stream().map(n -> n.id).collect(Collectors.joining(", ")));
            }
            case "info" -> {
                Npc n = npc(arg(a, 0, "/npc info <id>"));
                Msg.send(s, "<gold><bold>" + n.id + "</bold> <gray>· " + n.type + " · Welt " + n.world + " · " + Math.round(n.x) + ", " + Math.round(n.y) + ", " + Math.round(n.z));
                s.sendMessage(Msg.c("<gray>Name: <white>" + (n.name == null ? "-" : n.name)));
                s.sendMessage(Msg.c("<gray>Schaut Spieler an: <white>" + n.lookat + " <gray>· Leuchten: <white>" + n.glow + " <gray>· Baby: <white>" + n.baby
                        + " <gray>· Größe: <white>" + n.scale + " <gray>· Item: <white>" + (n.hand == null ? "-" : n.hand) + " <gray>· Cooldown: <white>" + (n.cooldown / 1000.0) + "s"));
                if (n.actions.isEmpty()) s.sendMessage(Msg.c("<gray>Aktionen: <white>-"));
                for (int i = 0; i < n.actions.size(); i++) s.sendMessage(Msg.c("<gray>" + (i + 1) + ". <white>" + Msg.esc(n.actions.get(i))));
            }
            case "tp" -> {
                Player p = player(s);
                Location l = npc(arg(a, 0, "/npc tp <id>")).location();
                if (l == null) throw new IllegalArgumentException("Die Welt des NPCs ist nicht geladen.");
                p.teleport(l);
                Msg.ok(s, "Teleportiert.");
            }
            case "movehere" -> {
                Player p = player(s);
                Npc n = npc(arg(a, 0, "/npc movehere <id>"));
                Location l = p.getLocation();
                n.world = l.getWorld().getName();
                n.x = l.getX(); n.y = l.getY(); n.z = l.getZ(); n.yaw = l.getYaw(); n.pitch = l.getPitch();
                npcs.update(n);
                Msg.ok(s, "NPC <white>" + n.id + " <green>zu dir verschoben.");
            }
            case "name" -> {
                Npc n = npc(arg(a, 0, "/npc name <id> <Name|none>"));
                if (a.length < 2) throw new IllegalArgumentException("Benutzung: /npc name <id> <Name|none> (MiniMessage möglich)");
                String v = String.join(" ", Arrays.copyOfRange(a, 1, a.length));
                n.name = v.equalsIgnoreCase("none") ? null : v;
                npcs.update(n);
                Msg.ok(s, "Name gesetzt.");
            }
            case "type" -> {
                Npc n = npc(arg(a, 0, "/npc type <id> <Typ>"));
                n.type = type(arg(a, 1, "/npc type <id> <Typ>"));
                npcs.update(n);
                Msg.ok(s, "Typ: <white>" + n.type);
            }
            case "hand" -> {
                Npc n = npc(arg(a, 0, "/npc hand <id> [Material|none]"));
                if (a.length > 1) {
                    if (a[1].equalsIgnoreCase("none")) n.hand = null;
                    else {
                        Material m = Material.matchMaterial(a[1]);
                        if (m == null || m.isAir()) throw new IllegalArgumentException("Unbekanntes Material.");
                        n.hand = m.name();
                    }
                } else {
                    Material m = player(s).getInventory().getItemInMainHand().getType();
                    n.hand = m.isAir() ? null : m.name();
                }
                npcs.update(n);
                Msg.ok(s, "Item in der Hand: <white>" + (n.hand == null ? "keins" : n.hand));
            }
            case "lookat" -> {
                Npc n = npc(arg(a, 0, "/npc lookat <id> <on|off>"));
                n.lookat = onOff(arg(a, 1, "/npc lookat <id> <on|off>"), "/npc lookat <id> <on|off>");
                npcs.update(n);
                Msg.ok(s, "Schaut Spieler an: <white>" + n.lookat);
            }
            case "glow" -> {
                Npc n = npc(arg(a, 0, "/npc glow <id> <on|off>"));
                n.glow = onOff(arg(a, 1, "/npc glow <id> <on|off>"), "/npc glow <id> <on|off>");
                npcs.update(n);
                Msg.ok(s, "Leuchten: <white>" + n.glow);
            }
            case "baby" -> {
                Npc n = npc(arg(a, 0, "/npc baby <id> <on|off>"));
                n.baby = onOff(arg(a, 1, "/npc baby <id> <on|off>"), "/npc baby <id> <on|off>");
                npcs.update(n);
                Msg.ok(s, "Baby: <white>" + n.baby);
            }
            case "scale" -> {
                Npc n = npc(arg(a, 0, "/npc scale <id> <0.1-10>"));
                try { n.scale = Math.max(0.1, Math.min(10, Double.parseDouble(arg(a, 1, "/npc scale <id> <0.1-10>")))); }
                catch (NumberFormatException e) { throw new IllegalArgumentException("Größe muss eine Zahl sein (0.1 - 10)."); }
                npcs.update(n);
                Msg.ok(s, "Größe: <white>" + n.scale);
            }
            case "cooldown" -> {
                Npc n = npc(arg(a, 0, "/npc cooldown <id> <Sekunden>"));
                try { n.cooldown = Math.max(0, (long) (Double.parseDouble(arg(a, 1, "/npc cooldown <id> <Sekunden>")) * 1000)); }
                catch (NumberFormatException e) { throw new IllegalArgumentException("Sekunden müssen eine Zahl sein."); }
                npcs.update(n);
                Msg.ok(s, "Cooldown: <white>" + (n.cooldown / 1000.0) + "s");
            }
            case "action" -> action(s, a);
            default -> {
                Msg.send(s, "<gradient:#7cf:#a7f><bold>NPC-System</bold></gradient> <gray>(/npc)");
                for (String l : new String[]{
                        "/npc create <id> [Typ] <gray>- NPC an deiner Position",
                        "/npc remove|info|tp|movehere <id>",
                        "/npc name <id> <Name|none> <gray>(MiniMessage)",
                        "/npc type <id> <Typ>, /npc hand <id> [Material|none]",
                        "/npc lookat|glow|baby <id> <on|off>, /npc scale <id> <Größe>",
                        "/npc cooldown <id> <Sekunden>",
                        "/npc action add <id> <player|console|message|sound> <Wert...>",
                        "/npc action list|clear <id>, /npc action remove <id> <Nr>",
                        "<gray>Beispiel: <white>/npc action add shopnpc player shop",
                        "<gray>%player% im Wert wird durch den Klicker ersetzt."})
                    s.sendMessage(Msg.c("<white>" + l));
            }
        }
    }

    private void action(CommandSender s, String[] a) {
        String what = arg(a, 0, "/npc action <add|list|clear|remove> <id> ...").toLowerCase(Locale.ROOT);
        Npc n = npc(arg(a, 1, "/npc action " + what + " <id>"));
        switch (what) {
            case "add" -> {
                String type = arg(a, 2, "/npc action add <id> <player|console|message|sound> <Wert...>").toLowerCase(Locale.ROOT);
                if (!ACTIONS.contains(type)) throw new IllegalArgumentException("Typ: player, console, message oder sound.");
                if (a.length < 4) throw new IllegalArgumentException("Benutzung: /npc action add <id> " + type + " <Wert...>");
                n.actions.add(type + ":" + String.join(" ", Arrays.copyOfRange(a, 3, a.length)));
                npcs.update(n);
                Msg.ok(s, "Aktion hinzugefügt (" + n.actions.size() + ").");
            }
            case "list" -> {
                if (n.actions.isEmpty()) { Msg.send(s, "<gray>Keine Aktionen."); return; }
                for (int i = 0; i < n.actions.size(); i++) s.sendMessage(Msg.c("<gray>" + (i + 1) + ". <white>" + Msg.esc(n.actions.get(i))));
            }
            case "clear" -> { n.actions.clear(); npcs.update(n); Msg.ok(s, "Alle Aktionen gelöscht."); }
            case "remove" -> {
                int i;
                try { i = Integer.parseInt(arg(a, 2, "/npc action remove <id> <Nr>")); }
                catch (NumberFormatException e) { throw new IllegalArgumentException("Nr muss eine Zahl sein."); }
                if (i < 1 || i > n.actions.size()) throw new IllegalArgumentException("Es gibt nur " + n.actions.size() + " Aktionen.");
                n.actions.remove(i - 1);
                npcs.update(n);
                Msg.ok(s, "Aktion entfernt.");
            }
            default -> throw new IllegalArgumentException("Benutzung: /npc action <add|list|clear|remove> <id> ...");
        }
    }

    private static EntityType type(String s) {
        try {
            EntityType t = EntityType.valueOf(s.toUpperCase(Locale.ROOT));
            if (NpcManager.allowedType(t)) return t;
        } catch (IllegalArgumentException ignored) { }
        throw new IllegalArgumentException("Typ '" + s + "' geht nicht. Beispiele: villager, zombie, iron_golem, armor_stand, wandering_trader, cat.");
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        if (!s.hasPermission("smpcore.npc")) return List.of();
        String cur = a[a.length - 1].toLowerCase(Locale.ROOT);
        if (a.length == 1) return SUBS.stream().filter(x -> x.startsWith(cur)).toList();
        String sub = a[0].toLowerCase(Locale.ROOT);
        List<String> ids = npcs.all().stream().map(n -> n.id).toList();
        if (sub.equals("action")) {
            if (a.length == 2) return List.of("add", "list", "clear", "remove").stream().filter(x -> x.startsWith(cur)).toList();
            if (a.length == 3) return ids.stream().filter(x -> x.startsWith(cur)).toList();
            if (a.length == 4 && a[1].equalsIgnoreCase("add")) return ACTIONS.stream().filter(x -> x.startsWith(cur)).toList();
            return List.of();
        }
        if (a.length == 2 && !sub.equals("create") && !sub.equals("list") && !sub.equals("help"))
            return ids.stream().filter(x -> x.startsWith(cur)).toList();
        if (a.length == 3 && (sub.equals("create") || sub.equals("type"))) {
            List<String> out = new ArrayList<>();
            for (EntityType t : EntityType.values()) if (NpcManager.allowedType(t) && t.name().toLowerCase(Locale.ROOT).startsWith(cur)) out.add(t.name().toLowerCase(Locale.ROOT));
            return out;
        }
        if (a.length == 3 && List.of("lookat", "glow", "baby").contains(sub)) return List.of("on", "off");
        return List.of();
    }
}
