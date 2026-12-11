package net.dvmn2.dsitplugin.api.event;

import net.dvmn2.dsitplugin.api.Seat;
import net.dvmn2.dsitplugin.api.StopReason;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired before a seat is removed; cancellation is honoured only if the reason is cancellable. */
public final class PreGetUpEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Seat seat;
    private final StopReason reason;
    private boolean cancelled;

    public PreGetUpEvent(Seat seat, StopReason reason) {
        this.seat = seat;
        this.reason = reason;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** Returns the seat that is about to be removed. */
    public Seat getSeat() {
        return seat;
    }

    /** Returns why the seat is removed. */
    public StopReason getReason() {
        return reason;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel && reason.isCancellable();
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
