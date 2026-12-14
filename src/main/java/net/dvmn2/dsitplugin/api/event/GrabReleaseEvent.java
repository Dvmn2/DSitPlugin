package net.dvmn2.dsitplugin.api.event;

import net.dvmn2.dsitplugin.api.StopReason;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired after a grabbed player was released and the anchor removed. */
public final class GrabReleaseEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final StopReason reason;

    public GrabReleaseEvent(Player player, StopReason reason) {
        this.player = player;
        this.reason = reason;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** Returns the released player. */
    public Player getPlayer() {
        return player;
    }

    /** Returns why the grab ended: RELEASE, DEATH or DISCONNECT. */
    public StopReason getReason() {
        return reason;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
