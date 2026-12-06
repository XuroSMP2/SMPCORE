package de.xurosmp.stafflogin;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Wird ausgeloest, wenn sich eine Person erfolgreich angemeldet hat (auch per Session). SMPCore & Co. koennen darauf lauschen. */
public final class StaffAuthEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final boolean session;

    public StaffAuthEvent(Player player, boolean session) { this.player = player; this.session = session; }
    public Player getPlayer() { return player; }
    /** true = automatisch per Session (gleiche IP), false = mit Passwort */
    public boolean viaSession() { return session; }

    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
