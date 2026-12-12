package net.dvmn2.dsitplugin.util;

import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

/** Hitbox heights of the player poses, used to place the crawl ceiling. */
public final class CrawlGeometry {

    /** Height of the swimming hitbox at scale 1, blocks. */
    public static final double SWIM_HEIGHT_BLOCKS = 0.6;
    /** Height of the crouching hitbox at scale 1, blocks. */
    public static final double CROUCH_HEIGHT_BLOCKS = 1.5;
    /** The probe point is this far below the crouching hitbox top, blocks. */
    public static final double PROBE_MARGIN_BLOCKS = 0.01;

    private static final double MIN_SCALE = 0.0625;
    private static final double MAX_SCALE = 16.0;

    private CrawlGeometry() {
    }

    /** Returns the scale attribute of the player, clamped to the range the game allows. */
    public static double scaleOf(Player player) {
        AttributeInstance attribute = player.getAttribute(Attribute.SCALE);
        double scale = attribute == null ? 1.0 : attribute.getValue();
        return Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
    }

    /** Returns the Y of the point just below the crouching hitbox top, where a real ceiling blocks crouching. */
    public static double probeY(Location feet, double scale) {
        return feet.getY() + CROUCH_HEIGHT_BLOCKS * scale - PROBE_MARGIN_BLOCKS;
    }

    /** Returns true if a real block already covers the point above the player, so no ceiling is needed. */
    public static boolean hasRealCeiling(Location feet, double scale) {
        double probeY = probeY(feet, scale);
        Block block = feet.getWorld().getBlockAt(feet.getBlockX(), (int) Math.floor(probeY), feet.getBlockZ());
        Location origin = block.getLocation();
        for (BoundingBox box : block.getCollisionShape().getBoundingBoxes()) {
            if (box.shift(origin).contains(feet.getX(), probeY, feet.getZ())) {
                return true;
            }
        }
        return false;
    }
}
