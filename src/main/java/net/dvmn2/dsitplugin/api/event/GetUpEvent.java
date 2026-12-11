package net.dvmn2.dsitplugin.api.event;

import net.dvmn2.dsitplugin.api.Seat;
import net.dvmn2.dsitplugin.api.StopReason;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired after a seat was removed. */
public final class GetUpEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Seat seat;
    private final StopReason reason;

    public GetUpEvent(Seat seat, StopReason reason) {
        this.seat = seat;
        this.reason = reason;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** Returns the removed seat. */
    public Seat getSeat() {
        return seat;
    }

    /** Returns why the seat was removed. */
    public StopReason getReason() {
        return reason;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
