package net.dvmn2.dsitplugin;

import org.bukkit.Location;
import org.bukkit.entity.Player;

/** Draws the invisible client-side ceiling that keeps a crawling player in the swimming pose. */
public interface CeilingRenderer {

    /**
     * Places or moves the ceiling above the player.
     *
     * @param feet  position of the player's feet
     * @param scale value of the player's scale attribute
     */
    void update(Player player, Location feet, double scale);

    /** Removes the ceiling of the player. */
    void clear(Player player);
}
