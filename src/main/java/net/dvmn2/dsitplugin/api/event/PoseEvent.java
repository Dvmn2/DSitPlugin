package net.dvmn2.dsitplugin.api.event;

import net.dvmn2.dsitplugin.api.Seat;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired after a player went into a pose. */
public final class PoseEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Seat seat;

    public PoseEvent(Seat seat) {
        this.seat = seat;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** Returns the created seat; its pose type is set. */
    public Seat getSeat() {
        return seat;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
