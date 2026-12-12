package net.dvmn2.dsitplugin.model;

import net.dvmn2.dsitplugin.api.PoseType;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

/**
 * Everything needed to show a pose twin.
 *
 * @param player    the real player
 * @param type      the pose
 * @param world     world of the seat
 * @param x         seat X
 * @param baseY     height of the supporting surface plus the material bonus
 * @param z         seat Z
 * @param direction compass side the player faced when the pose started
 * @param glowing   true if the real player glowed and the twin must glow instead
 */
public record TwinSpec(Player player, PoseType type, World world, double x, double baseY, double z,
                       BlockFace direction, boolean glowing) {
}
