package net.dvmn2.dsitplugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.bukkit.entity.Entity;

/**
 * Tracks entities that the plugin itself is mounting, dismounting or teleporting, so that listeners
 * can tell plugin operations from foreign ones. Main thread only.
 */
public final class OperationGuard {

    private final Map<UUID, Integer> depth = new HashMap<>();

    /** Runs an action while the entity is marked as being handled by the plugin. */
    public void run(Entity entity, Runnable action) {
        UUID id = entity.getUniqueId();
        depth.merge(id, 1, Integer::sum);
        try {
            action.run();
        } finally {
            depth.computeIfPresent(id, (key, value) -> value == 1 ? null : value - 1);
        }
    }

    /** Runs a boolean operation while the entity is marked and returns its result. */
    public boolean test(Entity entity, BooleanSupplier action) {
        boolean[] result = new boolean[1];
        run(entity, () -> result[0] = action.getAsBoolean());
        return result[0];
    }

    /** Returns true if the plugin is currently operating on the entity. */
    public boolean isActive(UUID id) {
        return depth.containsKey(id);
    }
}
