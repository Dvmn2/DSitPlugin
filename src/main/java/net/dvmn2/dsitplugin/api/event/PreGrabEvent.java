package net.dvmn2.dsitplugin.api.event;

import net.dvmn2.dsitplugin.api.PoseType;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.Nullable;

/** Fired before a player is grabbed; cancel to prevent it. */
public final class PreGrabEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final @Nullable PoseType pose;
    private boolean cancelled;

    public PreGrabEvent(Player player, @Nullable PoseType pose) {
        this.player = player;
        this.pose = pose;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** Returns the player that is about to be grabbed. */
    public Player getPlayer() {
        return player;
    }

    /** Returns the pose the player would be held in, or null if the player would be held sitting. */
    public @Nullable PoseType getPose() {
        return pose;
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
