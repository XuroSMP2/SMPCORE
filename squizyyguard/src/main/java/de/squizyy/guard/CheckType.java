package de.squizyy.guard;

/** Alle Pruefungen. {@code key} ist der Name in der config.yml unter checks.&lt;key&gt;. */
public enum CheckType {
    FLY("fly", "Fly", "Bewegung"),
    SPEED("speed", "Speed", "Bewegung"),
    NOFALL("nofall", "NoFall", "Bewegung"),
    JESUS("jesus", "Jesus", "Bewegung"),
    STEP("step", "Step", "Bewegung"),
    TIMER("timer", "Timer", "Bewegung"),
    NOSLOW("noslow", "NoSlow", "Bewegung"),
    PHASE("phase", "Phase", "Bewegung"),
    BADPACKET("badpacket", "BadPacket", "Bewegung"),
    REACH("reach", "Reach", "Kampf"),
    KILLAURA("killaura", "KillAura", "Kampf"),
    MULTIAURA("multiaura", "MultiAura", "Kampf"),
    AUTOCLICK("autoclick", "AutoClick", "Kampf"),
    FASTBREAK("fastbreak", "FastBreak", "Welt"),
    NUKER("nuker", "Nuker", "Welt"),
    SCAFFOLD("scaffold", "Scaffold", "Welt"),
    FASTPLACE("fastplace", "FastPlace", "Welt"),
    XRAY("xray", "XRay", "Welt");

    public final String key, display, category;

    CheckType(String key, String display, String category) {
        this.key = key; this.display = display; this.category = category;
    }
}
