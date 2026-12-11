package net.dvmn2.dsitplugin.model;

import java.util.UUID;

import org.bukkit.block.Block;

/**
 * Position of a block, usable as a map key without holding the world.
 *
 * @param world world UID
 * @param x     block X
 * @param y     block Y
 * @param z     block Z
 */
public record BlockKey(UUID world, int x, int y, int z) {

    /** Creates the key of a block. */
    public static BlockKey of(Block block) {
        return new BlockKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
    }
}
