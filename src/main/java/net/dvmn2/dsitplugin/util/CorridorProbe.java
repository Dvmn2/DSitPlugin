package net.dvmn2.dsitplugin.util;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

/** Detects a one-block-high passage in front of a player. */
public final class CorridorProbe {

    private static final double WALL_DISTANCE_BLOCKS = 0.5;

    private CorridorProbe() {
    }

    /**
     * Returns true if the player stands at the edge of its block, looks along an axis and the block in front is
     * passable at foot level while the block above it is solid.
     */
    public static boolean isCorridorAhead(Player player) {
        Location location = player.getLocation();
        BlockFace direction = Angles.cardinalOf(location.getYaw());
        double probeX = location.getX() + direction.getModX() * WALL_DISTANCE_BLOCKS;
        double probeZ = location.getZ() + direction.getModZ() * WALL_DISTANCE_BLOCKS;
        if (Math.floor(probeX) == location.getBlockX() && Math.floor(probeZ) == location.getBlockZ()) {
            return false;
        }
        Block ahead = location.getBlock().getRelative(direction);
        return ahead.isPassable() && !ahead.getRelative(BlockFace.UP).isPassable();
    }
}
