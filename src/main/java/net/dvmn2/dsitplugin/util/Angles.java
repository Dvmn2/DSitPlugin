package net.dvmn2.dsitplugin.util;

import org.bukkit.block.BlockFace;

/** Angle helpers. */
public final class Angles {

    private static final float FULL_TURN_DEGREES = 360.0f;
    private static final float HALF_TURN_DEGREES = 180.0f;
    private static final float SECTOR_EDGE_DEGREES = 45.0f;
    private static final float SECTOR_FAR_EDGE_DEGREES = 135.0f;

    private Angles() {
    }

    /** Returns the compass side a yaw points to: south [-45, 45), west [45, 135), east [-135, -45), else north. */
    public static BlockFace cardinalOf(float yaw) {
        float wrapped = wrapDegrees(yaw);
        if (wrapped >= -SECTOR_EDGE_DEGREES && wrapped < SECTOR_EDGE_DEGREES) {
            return BlockFace.SOUTH;
        }
        if (wrapped >= SECTOR_EDGE_DEGREES && wrapped < SECTOR_FAR_EDGE_DEGREES) {
            return BlockFace.WEST;
        }
        if (wrapped >= -SECTOR_FAR_EDGE_DEGREES && wrapped < -SECTOR_EDGE_DEGREES) {
            return BlockFace.EAST;
        }
        return BlockFace.NORTH;
    }

    /** Returns the yaw of a compass side: south 0, west 90, north 180, east -90. */
    public static float yawOf(BlockFace face) {
        return switch (face) {
            case WEST -> 90.0f;
            case NORTH -> 180.0f;
            case EAST -> -90.0f;
            default -> 0.0f;
        };
    }

    /** Wraps an angle into the range [-180, 180). */
    public static float wrapDegrees(float degrees) {
        float wrapped = degrees % FULL_TURN_DEGREES;
        if (wrapped >= HALF_TURN_DEGREES) {
            wrapped -= FULL_TURN_DEGREES;
        }
        if (wrapped < -HALF_TURN_DEGREES) {
            wrapped += FULL_TURN_DEGREES;
        }
        return wrapped;
    }
}
