package net.dvmn2.dsitplugin.api.event;

import net.dvmn2.dsitplugin.api.StopReason;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired after the stack links of a player were removed. */
public final class PlayerGetOffEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final StopReason reason;

    public PlayerGetOffEvent(Player player, StopReason reason) {
        this.player = player;
        this.reason = reason;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** Returns the player whose links were removed. */
    public Player getPlayer() {
        return player;
    }

    /** Returns why the links were removed. */
    public StopReason getReason() {
        return reason;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
