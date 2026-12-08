package de.smpcore.guard;

import java.util.LinkedHashMap;
import java.util.Map;

/** Alle Region-Flags. State-Flags: allow/deny, Text-Flags: freier Text (MiniMessage). */
public final class Flags {
    public record Def(String name, boolean text, boolean defaultAllow, boolean protection, String desc) {}

    public static final Map<String, Def> ALL = new LinkedHashMap<>();

    private static void state(String n, boolean def, boolean prot, String d) { ALL.put(n, new Def(n, false, def, prot, d)); }
    private static void text(String n, String d) { ALL.put(n, new Def(n, true, true, false, d)); }

    static {
        // Schutz-Flags: ohne Eintrag duerfen nur Besitzer/Mitglieder; allow oeffnet es fuer alle, deny sperrt auch Mitglieder
        state("build", true, true, "Bauen (Abbauen + Platzieren)");
        state("block-break", true, true, "Bloecke abbauen");
        state("block-place", true, true, "Bloecke platzieren");
        state("interact", true, true, "Rechtsklick auf Dinge, Tiere, Rahmen, Ruestungsstaender");
        state("use", true, true, "Tueren, Knoepfe, Hebel, Druckplatten benutzen");
        state("chest-access", true, true, "Kisten, Faesser, Ofen und Co. oeffnen");
        state("lighter", true, true, "Feuer legen (Feuerzeug, Feuerkugel)");
        // normale Flags: ohne Eintrag erlaubt
        state("pvp", true, false, "Spieler duerfen sich schlagen");
        state("mob-damage", true, false, "Monster verletzen Spieler");
        state("mob-spawning", true, false, "Mobs spawnen");
        state("mob-grief", true, false, "Mobs veraendern Bloecke (Enderman, Wither)");
        state("creeper-explosion", true, false, "Creeper-Explosionen zerstoeren Bloecke");
        state("tnt", true, false, "TNT zerstoert Bloecke");
        state("explosions", true, false, "Andere Explosionen zerstoeren Bloecke");
        state("fire-spread", true, false, "Feuer breitet sich aus / verbrennt Bloecke");
        state("leaf-decay", true, false, "Laub verfaellt");
        state("fall-damage", true, false, "Fallschaden");
        state("hunger", true, false, "Hunger sinkt");
        state("invincible", false, false, "Spieler sind unverwundbar (allow)");
        state("item-drop", true, false, "Items wegwerfen");
        state("item-pickup", true, false, "Items aufheben");
        state("enderpearl", true, false, "Enderperlen / Chorusfrucht-Teleport");
        state("entry", true, false, "Betreten (deny = nur Mitglieder)");
        state("exit", true, false, "Verlassen (deny = nur Mitglieder)");
        text("greeting", "Nachricht beim Betreten");
        text("farewell", "Nachricht beim Verlassen");
        text("deny-message", "Eigene Sperr-Nachricht statt der Standard-Meldung");
    }

    private Flags() { }
}
