package net.dvmn2.dsitplugin;

import java.util.function.Supplier;

import net.dvmn2.dsitplugin.util.SeatGeometry;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;

/** Checks that decide whether a block or a location is acceptable for a seat. Main thread only. */
public final class SitRules {

    private static final double FOOT_PROBE_BLOCKS = 0.0625;
    private static final double MAX_SUPPORT_HEIGHT_BLOCKS = 1.25;
    private static final double DEFAULT_REACH_BLOCKS = 5.0;
    private static final double BLOCK_CENTRE = 0.5;

    private final Supplier<DSitSettings> settings;
    private final WorldRules worldRules;

    public SitRules(Supplier<DSitSettings> settings, WorldRules worldRules) {
        this.settings = settings;
        this.worldRules = worldRules;
    }

    public boolean isWorldAllowed(Player player) {
        return worldRules.isAllowed(player);
    }

    /** Returns true if the block type is listed as sittable and not blacklisted. */
    public boolean isSittable(Block block) {
        BlockData data = block.getBlockData();
        DSitSettings current = settings.get();
        return current.sit().materials().matches(data) && !current.materialBlacklist().matches(data);
    }

    /** Returns true if the block type is blacklisted. */
    public boolean isBlacklisted(Block block) {
        return settings.get().materialBlacklist().matches(block.getBlockData());
    }

    /** Returns true if the lower-part restriction allows the block. */
    public boolean isPartAllowed(Block block) {
        return !settings.get().sit().bottomPartOnly() || SeatGeometry.isLowerPart(block.getBlockData());
    }

    /** Returns true if the block above is passable or unsafe locations are allowed. */
    public boolean hasHeadroom(Block support) {
        return settings.get().allowUnsafeLocations() || support.getRelative(BlockFace.UP).isPassable();
    }

    /** Returns the block the player would sit on when using the command. */
    public Block supportBlock(Player player) {
        Block feet = player.getLocation().getBlock();
        if (!feet.isPassable()) {
            return feet;
        }
        return player.getLocation().subtract(0.0, FOOT_PROBE_BLOCKS, 0.0).getBlock();
    }

    /** Returns true if the command may seat the player on the support block. */
    public boolean isCommandSafe(Block support, boolean centered) {
        if (settings.get().allowUnsafeLocations()) {
            return true;
        }
        if (!support.getRelative(BlockFace.UP).isPassable()) {
            return false;
        }
        for (BoundingBox box : support.getCollisionShape().getBoundingBoxes()) {
            if (box.getMaxY() > MAX_SUPPORT_HEIGHT_BLOCKS) {
                return false;
            }
        }
        return !(centered && support.isPassable());
    }

    /** Returns true if the player is within the configured distance of the block centre (0 disables the limit). */
    public boolean isWithinDistance(Player player, Block block, double maxBlocks) {
        if (maxBlocks <= 0.0) {
            return true;
        }
        Location centre = block.getLocation().add(BLOCK_CENTRE, BLOCK_CENTRE, BLOCK_CENTRE);
        return player.getWorld().equals(centre.getWorld())
                && player.getLocation().distanceSquared(centre) <= maxBlocks * maxBlocks;
    }

    /** Returns true if the player really looks at the top face of the block within reach. */
    public boolean confirmsTopFaceHit(Player player, Block block) {
        AttributeInstance reach = player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
        double range = reach == null ? DEFAULT_REACH_BLOCKS : reach.getValue();
        RayTraceResult hit = player.getWorld().rayTraceBlocks(player.getEyeLocation(),
                player.getEyeLocation().getDirection(), range, FluidCollisionMode.NEVER, false);
        return hit != null && block.equals(hit.getHitBlock()) && hit.getHitBlockFace() == BlockFace.UP;
    }
}
