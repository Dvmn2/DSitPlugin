package net.dvmn2.dsitplugin.util;

import net.dvmn2.dsitplugin.api.SeatOptions;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

/** Computes where a seat is placed and where the entity stands up. Stateless. */
public final class SeatGeometry {

    /**
     * Height of the seat point above the block surface, blocks. This is an initial calibration value: the seat
     * entity is placed so that the rider's hips sit at this point.
     */
    public static final double ALIGN_BLOCKS = 0.025;

    private static final double STAIR_OFFSET_BLOCKS = 0.123;
    private static final double STAIR_DROP_BLOCKS = 0.5;
    private static final double BLOCK_CENTER = 0.5;

    private SeatGeometry() {
    }

    /**
     * A computed seat.
     *
     * @param attach   point the rider is attached to, with the seat yaw
     * @param stand    position the entity is moved to when it gets up, before offsets
     * @param rotating true if the seat follows the rider's yaw
     */
    public record Placement(Location attach, Location stand, boolean rotating) {
    }

    /**
     * Computes the placement.
     *
     * @param block   the supporting block
     * @param bonus   seat height bonus of the block, blocks
     * @param options seat options
     * @param yaw     yaw of the sitting entity, degrees
     * @param anchor  horizontal position used when the seat is not centred, or null for the block centre
     * @param feetY   Y of the entity's feet used when the seat is not centred, or null to use the block top
     * @param stairGeometry true to use the stair seat for lower stairs (normal seats), false for flat poses
     */
    public static Placement compute(Block block, double bonus, SeatOptions options, float yaw,
                                    @Nullable Vector anchor, @Nullable Double feetY, boolean stairGeometry) {
        BlockData data = block.getBlockData();
        if (stairGeometry && data instanceof Stairs stairs && stairs.getHalf() == Bisected.Half.BOTTOM) {
            return stairs(block, stairs, bonus, options);
        }
        double x = block.getX() + BLOCK_CENTER;
        double z = block.getZ() + BLOCK_CENTER;
        double baseY = blockTop(block);
        if (!options.centered()) {
            if (anchor != null) {
                x = anchor.getX();
                z = anchor.getZ();
            }
            if (feetY != null) {
                baseY = feetY;
            }
        }
        boolean rotating = options.yaw() == null;
        float seatYaw = rotating ? yaw : options.yaw();
        Location stand = new Location(block.getWorld(), x, baseY, z);
        Location attach = new Location(block.getWorld(), x, baseY + bonus + ALIGN_BLOCKS, z, seatYaw, 0.0f);
        attach.add(options.offsetX(), options.offsetY(), options.offsetZ());
        return new Placement(attach, stand, rotating);
    }

    /** Returns true if the block is a stair with the open side down, which uses the stair geometry. */
    public static boolean isLowerStair(BlockData data) {
        return data instanceof Stairs stairs && stairs.getHalf() == Bisected.Half.BOTTOM;
    }

    /** Returns true for blocks a player may sit on when only the lower part is allowed. */
    public static boolean isLowerPart(BlockData data) {
        if (data instanceof Slab slab) {
            return slab.getType() == Slab.Type.BOTTOM;
        }
        if (data instanceof Stairs stairs) {
            return stairs.getHalf() == Bisected.Half.BOTTOM;
        }
        return true;
    }

    /** Returns the absolute top Y of the block shape; an empty shape counts as a full block. */
    public static double blockTop(Block block) {
        BoundingBox box = block.getBoundingBox();
        if (box.getVolume() <= 0.0) {
            return block.getY() + 1.0;
        }
        return box.getMaxY();
    }

    private static Placement stairs(Block block, Stairs stairs, double bonus, SeatOptions options) {
        BlockFace open = stairs.getFacing().getOppositeFace();
        Stairs.Shape shape = stairs.getShape();
        int unitX = open.getModX();
        int unitZ = open.getModZ();
        if (shape == Stairs.Shape.INNER_RIGHT || shape == Stairs.Shape.OUTER_RIGHT) {
            BlockFace side = clockwise(open);
            unitX += side.getModX();
            unitZ += side.getModZ();
        } else if (shape == Stairs.Shape.INNER_LEFT || shape == Stairs.Shape.OUTER_LEFT) {
            BlockFace side = clockwise(open).getOppositeFace();
            unitX += side.getModX();
            unitZ += side.getModZ();
        }
        float yaw = (float) Math.toDegrees(Math.atan2(-unitX, unitZ));
        double x = block.getX() + BLOCK_CENTER + unitX * STAIR_OFFSET_BLOCKS;
        double z = block.getZ() + BLOCK_CENTER + unitZ * STAIR_OFFSET_BLOCKS;
        double seatY = block.getY() + STAIR_DROP_BLOCKS + bonus + ALIGN_BLOCKS;
        Location attach = new Location(block.getWorld(), x, seatY, z, yaw, 0.0f);
        Location stand = new Location(block.getWorld(), x, block.getY() + 1.0, z);
        attach.add(options.offsetX(), options.offsetY(), options.offsetZ());
        return new Placement(attach, stand, false);
    }

    private static BlockFace clockwise(BlockFace face) {
        return switch (face) {
            case NORTH -> BlockFace.EAST;
            case EAST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.WEST;
            default -> BlockFace.NORTH;
        };
    }
}
