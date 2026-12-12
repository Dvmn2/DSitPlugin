package net.dvmn2.dsitplugin.api.event;

import net.dvmn2.dsitplugin.api.PoseType;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired before a player goes into a pose; cancel to prevent it. */
public final class PrePoseEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final Block block;
    private final PoseType type;
    private boolean cancelled;

    public PrePoseEvent(Player player, Block block, PoseType type) {
        this.player = player;
        this.block = block;
        this.type = type;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** Returns the player. */
    public Player getPlayer() {
        return player;
    }

    /** Returns the block under the pose. */
    public Block getBlock() {
        return block;
    }

    /** Returns the pose. */
    public PoseType getType() {
        return type;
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
