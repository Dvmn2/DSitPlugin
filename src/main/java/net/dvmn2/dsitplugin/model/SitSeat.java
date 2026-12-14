package net.dvmn2.dsitplugin.model;

import net.dvmn2.dsitplugin.api.PoseType;
import net.dvmn2.dsitplugin.api.Seat;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * A seat on a block: the sitting entity, the invisible seat entity and the geometry. A seat with an anchor is
 * locked (a grab): the seat entity rides the anchor instead of staying on a block, and the seat can be ended only
 * by reasons for which {@code StopReason#releasesGrab()} is true. Main thread only.
 */
public final class SitSeat implements Seat {

    private final LivingEntity entity;
    private final ArmorStand seatEntity;
    private final Location returnLocation;
    private final long createdMillis;
    private final boolean rotating;
    private final @Nullable PoseType poseType;
    private final @Nullable Interaction anchor;
    private Block block;
    private BlockKey key;
    private BlockData snapshot;
    private Location seatLocation;
    private Location standLocation;
    private long graceUntilTick;
    private @Nullable PoseState poseState;

    public SitSeat(LivingEntity entity, ArmorStand seatEntity, Block block, Location seatLocation,
                   Location standLocation, Location returnLocation, boolean rotating, long createdMillis,
                   @Nullable PoseType poseType, @Nullable Interaction anchor) {
        this.entity = entity;
        this.seatEntity = seatEntity;
        this.block = block;
        this.key = BlockKey.of(block);
        this.snapshot = block.getBlockData();
        this.seatLocation = seatLocation;
        this.standLocation = standLocation;
        this.returnLocation = returnLocation;
        this.rotating = rotating;
        this.createdMillis = createdMillis;
        this.poseType = poseType;
        this.anchor = anchor;
    }

    @Override
    public LivingEntity getEntity() {
        return entity;
    }

    /** Returns the block the entity sits on; for a locked seat, the block the seat entity is in now. */
    @Override
    public Block getBlock() {
        return anchor == null ? block : seatEntity.getLocation().getBlock();
    }

    /** Returns the point the entity is attached to; for a locked seat, where the seat entity is now. */
    @Override
    public Location getSeatLocation() {
        return anchor == null ? seatLocation.clone() : seatEntity.getLocation();
    }

    @Override
    public Location getReturnLocation() {
        return returnLocation.clone();
    }

    @Override
    public long getCreatedMillis() {
        return createdMillis;
    }

    @Override
    public @Nullable PoseType getPoseType() {
        return poseType;
    }

    /** Returns true if the entity is in a pose rather than sitting. */
    public boolean isPose() {
        return poseType != null;
    }

    /** Returns the runtime state of the pose, or null for a normal seat. */
    public @Nullable PoseState getPoseState() {
        return poseState;
    }

    public void setPoseState(@Nullable PoseState poseState) {
        this.poseState = poseState;
    }

    /** Returns true if the seat belongs to a grab: it follows an anchor and ignores the usual ways of getting up. */
    public boolean isLocked() {
        return anchor != null;
    }

    /** Returns the anchor of a locked seat, or null for a seat on a block. */
    public @Nullable Interaction getAnchor() {
        return anchor;
    }

    public ArmorStand getSeatEntity() {
        return seatEntity;
    }

    public BlockKey getKey() {
        return key;
    }

    /** Returns true if the seat entity copies the yaw of the sitting entity every tick. */
    public boolean isRotating() {
        return rotating;
    }

    /** Returns the block data the seat was created on (or last accepted). */
    public BlockData getSnapshot() {
        return snapshot;
    }

    public void setSnapshot(BlockData snapshot) {
        this.snapshot = snapshot;
    }

    /** Returns a copy of the position the entity is moved to when it gets up (without yaw and pitch). */
    public Location getStandLocation() {
        return standLocation.clone();
    }

    /** Returns the tick before which block validation is skipped (a piston just moved the block). */
    public long getGraceUntilTick() {
        return graceUntilTick;
    }

    public void setGraceUntilTick(long tick) {
        this.graceUntilTick = tick;
    }

    /** Moves the seat geometry to another block by the block difference. */
    public void relocate(Block newBlock) {
        int dx = newBlock.getX() - block.getX();
        int dy = newBlock.getY() - block.getY();
        int dz = newBlock.getZ() - block.getZ();
        seatLocation = seatLocation.clone().add(dx, dy, dz);
        standLocation = standLocation.clone().add(dx, dy, dz);
        block = newBlock;
        key = BlockKey.of(newBlock);
    }
}
