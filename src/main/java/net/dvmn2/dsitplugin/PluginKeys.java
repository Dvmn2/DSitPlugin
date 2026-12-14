package net.dvmn2.dsitplugin;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

/** Factory of persistent-data keys and helpers to mark and recognise entities created by the plugin. */
public final class PluginKeys {

    /** What a marked entity is used for. */
    public enum Role { SEAT, SPACER, ANCHOR }

    private final NamespacedKey roleKey;

    public PluginKeys(Plugin plugin) {
        this.roleKey = new NamespacedKey(plugin, "role");
    }

    /** Marks an entity with its role. */
    public void mark(Entity entity, Role role) {
        entity.getPersistentDataContainer().set(roleKey, PersistentDataType.STRING, role.name());
    }

    /** Returns the role of a marked entity, or null if the entity was not created by the plugin. */
    public @Nullable Role roleOf(Entity entity) {
        String value = entity.getPersistentDataContainer().get(roleKey, PersistentDataType.STRING);
        if (value == null) {
            return null;
        }
        try {
            return Role.valueOf(value);
        } catch (IllegalArgumentException ex) {
            // A foreign or corrupted value is treated as "not ours".
            return null;
        }
    }

    /** Returns true if the entity was created by the plugin. */
    public boolean isMarked(Entity entity) {
        return roleOf(entity) != null;
    }
}
