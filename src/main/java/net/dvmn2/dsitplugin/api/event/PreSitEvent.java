package net.dvmn2.dsitplugin.api.event;

import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired before an entity sits on a block; cancel to prevent it. */
public final class PreSitEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final LivingEntity entity;
    private final Block block;
    private boolean cancelled;

    public PreSitEvent(LivingEntity entity, Block block) {
        this.entity = entity;
        this.block = block;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** Returns the entity that is about to sit. */
    public LivingEntity getEntity() {
        return entity;
    }

    /** Returns the block it would sit on. */
    public Block getBlock() {
        return block;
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
