package net.dvmn2.dsitplugin;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Interaction;
import org.jetbrains.annotations.Nullable;

/**
 * Creates the invisible entities riders sit on. An Interaction entity carries a rider at the top of its hitbox, so
 * the seat height is controlled by {@link #BOX_HEIGHT_BLOCKS}.
 */
public final class SeatFactory {

    /** Hitbox width of seat entities, blocks. Kept small so the seat is hard to click. */
    public static final float BOX_WIDTH_BLOCKS = 0.1f;
    /** Hitbox height of seat entities, blocks. The rider attaches at the top of the box. */
    public static final float BOX_HEIGHT_BLOCKS = 0.05f;

    private final PluginKeys keys;

    public SeatFactory(PluginKeys keys) {
        this.keys = keys;
    }

    /**
     * Spawns a seat entity so that the rider attaches at the given point.
     *
     * @return the entity, or null if spawning was refused
     */
    public @Nullable Interaction spawnSeat(Location attach) {
        Location location = attach.clone().subtract(0.0, BOX_HEIGHT_BLOCKS, 0.0);
        return spawn(location, PluginKeys.Role.SEAT);
    }

    /**
     * Spawns a spacer entity at a location; it is meant to be mounted on a player.
     *
     * @return the entity, or null if spawning was refused
     */
    public @Nullable Interaction spawnSpacer(Location location) {
        return spawn(location, PluginKeys.Role.SPACER);
    }

    private @Nullable Interaction spawn(Location location, PluginKeys.Role role) {
        World world = location.getWorld();
        if (world == null) {
            return null;
        }
        Interaction entity = world.spawn(location, Interaction.class, spawned -> {
            spawned.setInteractionWidth(BOX_WIDTH_BLOCKS);
            spawned.setInteractionHeight(BOX_HEIGHT_BLOCKS);
            spawned.setResponsive(false);
            spawned.setGravity(false);
            spawned.setInvulnerable(true);
            spawned.setSilent(true);
            spawned.setPersistent(false);
            keys.mark(spawned, role);
        });
        return entity.isValid() ? entity : null;
    }
}
