package net.dvmn2.dsitplugin.util;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

/** Detects a one-block-high passage in front of a player. */
public final class CorridorProbe {

    private static final double WALL_DISTANCE_BLOCKS = 0.5;
    private static final float SECTOR_HALF_DEGREES = 45.0f;
    private static final float SECTOR_FULL_DEGREES = 90.0f;

    private CorridorProbe() {
    }

    /**
     * Returns true if the player stands at the edge of its block, looks along an axis and the block in front is
     * passable at foot level while the block above it is solid.
     */
    public static boolean isCorridorAhead(Player player) {
        Location location = player.getLocation();
        int[] direction = direction(location.getYaw());
        double probeX = location.getX() + direction[0] * WALL_DISTANCE_BLOCKS;
        double probeZ = location.getZ() + direction[1] * WALL_DISTANCE_BLOCKS;
        if (Math.floor(probeX) == location.getBlockX() && Math.floor(probeZ) == location.getBlockZ()) {
            return false;
        }
        Block ahead = location.getBlock().getRelative(direction[0], 0, direction[1]);
        return ahead.isPassable() && !ahead.getRelative(BlockFace.UP).isPassable();
    }

    /** Returns the horizontal unit step {x, z} of the compass sector the yaw points to. */
    static int[] direction(float yaw) {
        float wrapped = Angles.wrapDegrees(yaw);
        if (wrapped >= -SECTOR_HALF_DEGREES && wrapped < SECTOR_HALF_DEGREES) {
            return new int[] {0, 1};
        }
        if (wrapped >= SECTOR_HALF_DEGREES && wrapped < SECTOR_HALF_DEGREES + SECTOR_FULL_DEGREES) {
            return new int[] {-1, 0};
        }
        if (wrapped >= -SECTOR_HALF_DEGREES - SECTOR_FULL_DEGREES && wrapped < -SECTOR_HALF_DEGREES) {
            return new int[] {1, 0};
        }
        return new int[] {0, -1};
    }
}
