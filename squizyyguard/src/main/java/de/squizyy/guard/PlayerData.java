package de.squizyy.guard;

import org.bukkit.Location;
import org.bukkit.block.Block;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.UUID;

/** Alle Laufzeitdaten eines Spielers. Wird nur vom Hauptthread benutzt. */
public final class PlayerData {
    public final UUID id;
    public final EnumMap<CheckType, Double> vl = new EnumMap<>(CheckType.class);
    public final ArrayDeque<String> history = new ArrayDeque<>();
    public int punishments;
    public long lastAlert;

    // ---- Schonfristen (Zeitstempel in ms)
    public long joined = System.currentTimeMillis();
    public long lastTeleport, lastVelocity, lastDamage, lastGlide, lastFlight, lastVehicle, lastGameMode, exemptUntil;

    // ---- Bewegung
    public Location lastSafe;
    public int airTicks, hover, gravStrikes, nofallStrikes, jesusTicks, noslowTicks, phaseTicks, speedStrikes;
    public double startY, lastDy, fallAcc;
    public long lastMoveMs, speedWinStart;
    public double speedWinDist;
    public long lastNano;
    public double timerBalance;

    // ---- Kampf
    public final ArrayDeque<Long> clicks = new ArrayDeque<>();
    public final ArrayDeque<Long> clickLog = new ArrayDeque<>();
    public final ArrayDeque<long[]> hits = new ArrayDeque<>();   // {zeit, entity-hash}
    public long lastDig;

    // ---- Welt
    public Block digBlock;
    public long digStart;
    public int lastBreakTick = -1, breaksThisTick;
    public final ArrayDeque<Long> places = new ArrayDeque<>();
    public final ArrayDeque<Long> breaks = new ArrayDeque<>();
    public int stone, ores;
    public long xrayStart = System.currentTimeMillis();

    public PlayerData(UUID id) { this.id = id; }

    public double vl(CheckType c) { return vl.getOrDefault(c, 0.0); }

    public void resetMovement() {
        airTicks = 0; hover = 0; gravStrikes = 0; nofallStrikes = 0; jesusTicks = 0; noslowTicks = 0; phaseTicks = 0;
        speedStrikes = 0; speedWinStart = 0; speedWinDist = 0; fallAcc = 0; timerBalance = 0; lastNano = 0;
    }
}
