package net.dvmn2.dsitplugin;

import org.bukkit.entity.Player;

import java.util.function.Supplier;

/** Decides whether the plugin features are allowed in the world of a player. Main thread only. */
public final class WorldRules {

    private final Supplier<DSitSettings> settings;

    public WorldRules(Supplier<DSitSettings> settings) {
        this.settings = settings;
    }

    /** Returns true if the player bypasses, or the world is not blacklisted and is whitelisted (or no whitelist). */
    public boolean isAllowed(Player player) {
        if (player.hasPermission(Permissions.BYPASS_WORLD)) {
            return true;
        }
        DSitSettings current = settings.get();
        String world = player.getWorld().getName();
        if (current.worldBlacklist().contains(world)) {
            return false;
        }
        return current.worldWhitelist().isEmpty() || current.worldWhitelist().contains(world);
    }
}
