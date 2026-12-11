package net.dvmn2.dsitplugin.api.event;

import net.dvmn2.dsitplugin.api.StopReason;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired before the stack links of a player are removed; cancellation is honoured only if the reason is cancellable. */
public final class PrePlayerGetOffEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final StopReason reason;
    private boolean cancelled;

    public PrePlayerGetOffEvent(Player player, StopReason reason) {
        this.player = player;
        this.reason = reason;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** Returns the player whose links are removed. */
    public Player getPlayer() {
        return player;
    }

    /** Returns why the links are removed. */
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
