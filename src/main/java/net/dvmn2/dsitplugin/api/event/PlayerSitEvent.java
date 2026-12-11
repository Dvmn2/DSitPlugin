package net.dvmn2.dsitplugin.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired after a player sat on another player. */
public final class PlayerSitEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player rider;
    private final Player target;

    public PlayerSitEvent(Player rider, Player target) {
        this.rider = rider;
        this.target = target;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** Returns the player that sat down. */
    public Player getRider() {
        return rider;
    }

    /** Returns the player it sits on. */
    public Player getTarget() {
        return target;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
