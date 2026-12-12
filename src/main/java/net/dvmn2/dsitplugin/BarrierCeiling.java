package net.dvmn2.dsitplugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.dvmn2.dsitplugin.util.CrawlGeometry;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

/**
 * Crawl ceiling made of a client-side barrier block. A barrier is a full block, so its bottom is always at an
 * integer height: for scales below about 1.1 and under partial ceilings no height fits. Used when PacketEvents
 * is not installed. Main thread only.
 */
public final class BarrierCeiling implements CeilingRenderer {

    private static final double FLOAT_TOLERANCE_BLOCKS = 1.0E-6;

    private final BlockData barrierData = Material.BARRIER.createBlockData();
    private final Map<UUID, Location> barriers = new HashMap<>();

    @Override
    public void update(Player player, Location feet, double scale) {
        Location wanted = choose(feet, scale);
        Location current = barriers.get(player.getUniqueId());
        if (wanted == null ? current == null : wanted.equals(current)) {
            return;
        }
        clear(player);
        if (wanted != null) {
            player.sendBlockChange(wanted, barrierData);
            barriers.put(player.getUniqueId(), wanted);
        }
    }

    @Override
    public void clear(Player player) {
        Location barrier = barriers.remove(player.getUniqueId());
        if (barrier != null && barrier.getWorld() != null && barrier.getWorld().equals(player.getWorld())) {
            player.sendBlockChange(barrier, barrier.getBlock().getBlockData());
        }
    }

    /**
     * Picks the block for the barrier. Its bottom must be above the swimming hitbox and below the crouching
     * hitbox. Only passable blocks are replaced, so no visible block disappears.
     */
    private @Nullable Location choose(Location feet, double scale) {
        if (CrawlGeometry.hasRealCeiling(feet, scale)) {
            return null;
        }
        double swimTop = feet.getY() + CrawlGeometry.SWIM_HEIGHT_BLOCKS * scale;
        double probeY = CrawlGeometry.probeY(feet, scale);
        World world = feet.getWorld();
        double middle = (swimTop + probeY) / 2.0;
        Block best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int y = (int) Math.ceil(swimTop - FLOAT_TOLERANCE_BLOCKS); y <= probeY; y++) {
            Block candidate = world.getBlockAt(feet.getBlockX(), y, feet.getBlockZ());
            double distance = Math.abs(y - middle);
            if (candidate.isPassable() && distance < bestDistance) {
                best = candidate;
                bestDistance = distance;
            }
        }
        return best == null ? null : best.getLocation();
    }
}
