package net.dvmn2.dsitplugin;

import net.dvmn2.dsitplugin.util.SeatGeometry;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Interaction;
import org.jetbrains.annotations.Nullable;

/**
 * Creates the invisible entities riders sit on. Seats on blocks are marker armor stands: the rider attaches at
 * the stand's position and the body follows the stand's yaw. Spacers between stacked players are Interaction
 * entities, which carry a rider at the top of their hitbox.
 */
public final class SeatFactory {

    /** Hitbox width of spacer entities, blocks. Kept small so the spacer is hard to click. */
    public static final float SPACER_BOX_WIDTH_BLOCKS = 0.1f;
    /** Hitbox height of spacer entities, blocks. The rider attaches at the top of the box. */
    public static final float SPACER_BOX_HEIGHT_BLOCKS = 0.05f;

    /** Hitbox width of grab anchors, blocks. */
    public static final float ANCHOR_BOX_WIDTH_BLOCKS = 0.1f;
    /**
     * Hitbox height of grab anchors, blocks. A seat entity mounted on the anchor sits at the top of the hitbox, so
     * this equals the seat alignment: the pose then rests exactly on the anchor position.
     */
    public static final float ANCHOR_BOX_HEIGHT_BLOCKS = (float) SeatGeometry.ALIGN_BLOCKS;

    private static final double MIN_MAX_HEALTH = 1.0;

    private final PluginKeys keys;

    public SeatFactory(PluginKeys keys) {
        this.keys = keys;
    }

    /**
     * Spawns a seat entity so that the rider attaches at the given point.
     *
     * @return the entity, or null if spawning was refused
     */
    public @Nullable ArmorStand spawnSeat(Location attach) {
        World world = attach.getWorld();
        if (world == null) {
            return null;
        }
        ArmorStand stand = world.spawn(attach, ArmorStand.class, spawned -> {
            spawned.setMarker(true);
            spawned.setVisible(false);
            spawned.setBasePlate(false);
            spawned.setGravity(false);
            spawned.setCollidable(false);
            spawned.setInvulnerable(true);
            spawned.setSilent(true);
            spawned.setPersistent(false);
            hideVehicleHealth(spawned);
            keys.mark(spawned, PluginKeys.Role.SEAT);
        });
        return stand.isValid() ? stand : null;
    }

    /**
     * Spawns a spacer entity at a location; it is meant to be mounted on a player.
     *
     * @return the entity, or null if spawning was refused
     */
    public @Nullable Interaction spawnSpacer(Location location) {
        World world = location.getWorld();
        if (world == null) {
            return null;
        }
        Interaction entity = world.spawn(location, Interaction.class, spawned -> {
            spawned.setInteractionWidth(SPACER_BOX_WIDTH_BLOCKS);
            spawned.setInteractionHeight(SPACER_BOX_HEIGHT_BLOCKS);
            spawned.setResponsive(false);
            spawned.setGravity(false);
            spawned.setInvulnerable(true);
            spawned.setSilent(true);
            spawned.setPersistent(false);
            keys.mark(spawned, PluginKeys.Role.SPACER);
        });
        return entity.isValid() ? entity : null;
    }

    /**
     * Spawns the anchor of a grab at a location. An external mover (a command, a datapack, another plugin) moves
     * it, and the grabbed player follows.
     *
     * @return the entity, or null if spawning was refused
     */
    public @Nullable Interaction spawnAnchor(Location location) {
        World world = location.getWorld();
        if (world == null) {
            return null;
        }
        Interaction entity = world.spawn(location, Interaction.class, spawned -> {
            spawned.setInteractionWidth(ANCHOR_BOX_WIDTH_BLOCKS);
            spawned.setInteractionHeight(ANCHOR_BOX_HEIGHT_BLOCKS);
            spawned.setResponsive(false);
            spawned.setGravity(false);
            spawned.setInvulnerable(true);
            spawned.setSilent(true);
            spawned.setPersistent(false);
            keys.mark(spawned, PluginKeys.Role.ANCHOR);
        });
        return entity.isValid() ? entity : null;
    }

    /**
     * The client draws a health bar for a living vehicle with at least 2 maximum health. With a maximum of 1 the
     * heart count rounds down to zero and nothing is drawn.
     */
    private static void hideVehicleHealth(ArmorStand stand) {
        AttributeInstance maxHealth = stand.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.setBaseValue(MIN_MAX_HEALTH);
            stand.setHealth(MIN_MAX_HEALTH);
        }
    }
}
