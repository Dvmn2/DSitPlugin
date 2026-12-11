package net.dvmn2.dsitplugin.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired before a player sits on another player; cancel to prevent it. */
public final class PrePlayerSitEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player rider;
    private final Player target;
    private boolean cancelled;

    public PrePlayerSitEvent(Player rider, Player target) {
        this.rider = rider;
        this.target = target;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** Returns the player that is about to sit down. */
    public Player getRider() {
        return rider;
    }

    /** Returns the top player of the stack it would sit on. */
    public Player getTarget() {
        return target;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
