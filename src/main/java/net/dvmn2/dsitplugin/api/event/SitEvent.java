package net.dvmn2.dsitplugin.api.event;

import net.dvmn2.dsitplugin.api.Seat;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired after an entity sat on a block. */
public final class SitEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Seat seat;

    public SitEvent(Seat seat) {
        this.seat = seat;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** Returns the created seat. */
    public Seat getSeat() {
        return seat;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
