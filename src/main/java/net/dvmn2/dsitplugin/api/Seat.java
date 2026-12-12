package net.dvmn2.dsitplugin.api;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/** Read-only view of a seat on a block. Getters return copies; values may change if a piston moves the seat. */
public interface Seat {

    /** Returns the sitting entity. */
    LivingEntity getEntity();

    /** Returns the block the entity sits on. */
    Block getBlock();

    /** Returns the point the entity is attached to. */
    Location getSeatLocation();

    /** Returns the location the entity had when it sat down. */
    Location getReturnLocation();

    /** Returns the creation time, milliseconds since the epoch. */
    long getCreatedMillis();

    /** Returns the pose of the entity, or null if it sits normally. */
    @Nullable PoseType getPoseType();
}
