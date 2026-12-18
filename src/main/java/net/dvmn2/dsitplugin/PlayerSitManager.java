package net.dvmn2.dsitplugin;

import net.dvmn2.dsitplugin.api.PlayerSitResult;
import net.dvmn2.dsitplugin.api.StopReason;
import net.dvmn2.dsitplugin.api.event.PlayerGetOffEvent;
import net.dvmn2.dsitplugin.api.event.PlayerSitEvent;
import net.dvmn2.dsitplugin.api.event.PrePlayerGetOffEvent;
import net.dvmn2.dsitplugin.api.event.PrePlayerSitEvent;
import net.dvmn2.dsitplugin.model.PlayerLink;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/** Owns the stacks of players sitting on each other. Main thread only. */
public final class PlayerSitManager {

    private static final int PROTECT_TICKS = 2;
    private static final long VALIDATE_INTERVAL_TICKS = 20L;
    private static final int MAX_CHAIN_LENGTH = 64;

    private final Plugin plugin;
    private final Supplier<DSitSettings> settings;
    private final SeatFactory factory;
    private final PluginKeys keys;
    private final OperationGuard guard;
    private final SitManager sit;
    private final Map<UUID, PlayerLink> aboveByLower = new HashMap<>();
    private final Map<UUID, PlayerLink> belowByUpper = new HashMap<>();
    private final Set<UUID> spacerIds = new HashSet<>();
    private final Set<UUID> protectedPlayers = new HashSet<>();
    private @Nullable BukkitTask task;

    public PlayerSitManager(Plugin plugin, Supplier<DSitSettings> settings, PluginKeys keys, SeatFactory factory,
                            OperationGuard guard, SitManager sit) {
        this.plugin = plugin;
        this.settings = settings;
        this.keys = keys;
        this.factory = factory;
        this.guard = guard;
        this.sit = sit;
    }

    /** Removes leftovers of a previous run and starts the validation task. */
    public void start() {
        cleanupOrphans();
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::validate, VALIDATE_INTERVAL_TICKS,
                VALIDATE_INTERVAL_TICKS);
    }

    /** Stops the task and removes every link. */
    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (PlayerLink link : new ArrayList<>(aboveByLower.values())) {
            removeLink(link);
        }
        cleanupOrphans();
    }

    /** Returns true if the player sits on another player. */
    public boolean isRider(UUID player) {
        return belowByUpper.containsKey(player);
    }

    /** Returns true if somebody sits on the player. */
    public boolean hasRiders(UUID player) {
        return aboveByLower.containsKey(player);
    }

    /** Returns true if the player is part of any stack. */
    public boolean isInStack(UUID player) {
        return isRider(player) || hasRiders(player);
    }

    /** Returns true if the entity is a spacer of an active link. */
    public boolean isTrackedSpacer(UUID entityId) {
        return spacerIds.contains(entityId);
    }

    /** Returns true for a short period after the player got up, during which sneaking must not eject riders. */
    public boolean isProtected(UUID player) {
        return protectedPlayers.contains(player);
    }

    /** Returns the topmost player of the stack the target belongs to, or null if it cannot be resolved. */
    public @Nullable Player topOf(Player target) {
        UUID current = target.getUniqueId();
        for (int i = 0; i < MAX_CHAIN_LENGTH; i++) {
            PlayerLink link = aboveByLower.get(current);
            if (link == null) {
                return plugin.getServer().getEntity(current) instanceof Player player ? player : null;
            }
            current = link.upper();
        }
        return null;
    }

    /** Counts the players of the stack the target belongs to. */
    public int countStack(Player target) {
        return 1 + countChain(belowByUpper, target.getUniqueId(), true)
                + countChain(aboveByLower, target.getUniqueId(), false);
    }

    /** Counts the players sitting on the given player, directly or indirectly. */
    public int countRiders(Player player) {
        return countChain(aboveByLower, player.getUniqueId(), false);
    }

    /** Returns true if {@code lower} is somewhere in the vehicle chain of {@code entity}. */
    public static boolean isInVehicleChain(Entity entity, Entity lower) {
        Entity current = entity.getVehicle();
        for (int i = 0; current != null && i < MAX_CHAIN_LENGTH; i++) {
            if (current.equals(lower)) {
                return true;
            }
            current = current.getVehicle();
        }
        return false;
    }

    /** Seats the rider on top of the stack the target belongs to. */
    public PlayerSitResult sitOnPlayer(Player rider, Player target) {
        if (rider.getUniqueId().equals(target.getUniqueId())) {
            return PlayerSitResult.SELF_BUSY;
        }
        Player top = topOf(target);
        if (top == null || top.getUniqueId().equals(rider.getUniqueId())
                || isInVehicleChain(rider, top) || isInVehicleChain(top, rider)) {
            return PlayerSitResult.INVALID_TARGET;
        }
        if (!rider.canSee(top)) {
            // The top of the stack is vanished for the rider: sitting there would reveal it.
            return PlayerSitResult.INVALID_TARGET;
        }
        PrePlayerSitEvent pre = new PrePlayerSitEvent(rider, top);
        plugin.getServer().getPluginManager().callEvent(pre);
        if (pre.isCancelled()) {
            return PlayerSitResult.CANCELLED;
        }
        // A rider is either in a stack or on a block seat, never both (SitListener and PlayerSitListener keep the
        // two exclusive), so at most one of these two stops does any work and a veto cannot leave a half-done switch.
        if (!getOff(rider, StopReason.SWITCH) || !sit.stopFor(rider, StopReason.SWITCH, false)) {
            return PlayerSitResult.CANCELLED;
        }
        Interaction spacer = factory.spawnSpacer(top.getLocation());
        if (spacer == null) {
            return PlayerSitResult.FAILED;
        }
        if (!top.addPassenger(spacer) || !guard.test(rider, () -> spacer.addPassenger(rider))) {
            spacer.remove();
            return PlayerSitResult.FAILED;
        }
        PlayerLink link = new PlayerLink(top.getUniqueId(), rider.getUniqueId(), spacer.getUniqueId());
        aboveByLower.put(link.lower(), link);
        belowByUpper.put(link.upper(), link);
        spacerIds.add(link.spacer());
        if (settings.get().showHints()) {
            rider.sendActionBar(Lang.get(Lang.Key.HINT_GET_UP, rider));
        }
        plugin.getServer().getPluginManager().callEvent(new PlayerSitEvent(rider, top));
        return PlayerSitResult.SUCCESS;
    }

    /**
     * Removes the link that carries the player (the player gets off whoever it sits on).
     *
     * @return false only if a listener cancelled the stop
     */
    public boolean getOff(Player player, StopReason reason) {
        PlayerLink link = belowByUpper.get(player.getUniqueId());
        if (link == null) {
            return true;
        }
        PrePlayerGetOffEvent pre = new PrePlayerGetOffEvent(player, reason);
        plugin.getServer().getPluginManager().callEvent(pre);
        if (reason.isCancellable() && pre.isCancelled()) {
            return false;
        }
        Location destination = null;
        if (reason == StopReason.GET_UP) {
            protect(player.getUniqueId());
            if (settings.get().playerSit().returnToBottom()) {
                destination = bottomLocation(player);
            }
        }
        removeLink(link);
        if (destination != null) {
            Location target = destination;
            guard.run(player, () -> player.teleport(target, PlayerTeleportEvent.TeleportCause.PLUGIN));
        }
        plugin.getServer().getPluginManager().callEvent(new PlayerGetOffEvent(player, reason));
        return true;
    }

    /**
     * Removes the link above the player (whoever sits directly on the player falls off).
     *
     * @return false only if a listener cancelled the stop
     */
    public boolean eject(Player player, StopReason reason) {
        PlayerLink link = aboveByLower.get(player.getUniqueId());
        if (link == null) {
            return true;
        }
        PrePlayerGetOffEvent pre = new PrePlayerGetOffEvent(player, reason);
        plugin.getServer().getPluginManager().callEvent(pre);
        if (reason.isCancellable() && pre.isCancelled()) {
            return false;
        }
        removeLink(link);
        plugin.getServer().getPluginManager().callEvent(new PlayerGetOffEvent(player, reason));
        return true;
    }

    /**
     * Removes every link of the player with a single pair of events.
     *
     * @return false only if a listener cancelled the stop
     */
    public boolean stopAll(Player player, StopReason reason) {
        UUID id = player.getUniqueId();
        if (!isInStack(id)) {
            return true;
        }
        PrePlayerGetOffEvent pre = new PrePlayerGetOffEvent(player, reason);
        plugin.getServer().getPluginManager().callEvent(pre);
        if (reason.isCancellable() && pre.isCancelled()) {
            return false;
        }
        PlayerLink above = aboveByLower.get(id);
        PlayerLink below = belowByUpper.get(id);
        if (above != null) {
            removeLink(above);
        }
        if (below != null) {
            removeLink(below);
        }
        plugin.getServer().getPluginManager().callEvent(new PlayerGetOffEvent(player, reason));
        return true;
    }

    /** Removes the entity if it was created by the plugin as a spacer and no link owns it. */
    public void removeIfOrphan(Entity entity) {
        if (keys.roleOf(entity) == PluginKeys.Role.SPACER && !isTrackedSpacer(entity.getUniqueId())) {
            entity.remove();
        }
    }

    private int countChain(Map<UUID, PlayerLink> links, UUID start, boolean downwards) {
        int count = 0;
        UUID current = start;
        for (int i = 0; i < MAX_CHAIN_LENGTH; i++) {
            PlayerLink link = links.get(current);
            if (link == null) {
                break;
            }
            count++;
            current = downwards ? link.lower() : link.upper();
        }
        return count;
    }

    private Location bottomLocation(Player player) {
        Entity root = player;
        for (int i = 0; root.getVehicle() != null && i < MAX_CHAIN_LENGTH; i++) {
            root = root.getVehicle();
        }
        Location location = root.getLocation();
        Location current = player.getLocation();
        location.setYaw(current.getYaw());
        location.setPitch(current.getPitch());
        return location;
    }

    private void removeLink(PlayerLink link) {
        aboveByLower.remove(link.lower());
        belowByUpper.remove(link.upper());
        spacerIds.remove(link.spacer());
        Entity spacer = plugin.getServer().getEntity(link.spacer());
        if (spacer != null) {
            Entity rider = plugin.getServer().getEntity(link.upper());
            if (rider != null) {
                guard.run(rider, spacer::remove);
            } else {
                spacer.remove();
            }
        }
    }

    private void protect(UUID player) {
        protectedPlayers.add(player);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> protectedPlayers.remove(player), PROTECT_TICKS);
    }

    private void validate() {
        for (PlayerLink link : new ArrayList<>(aboveByLower.values())) {
            Entity spacer = plugin.getServer().getEntity(link.spacer());
            Entity lower = plugin.getServer().getEntity(link.lower());
            Entity upper = plugin.getServer().getEntity(link.upper());
            boolean healthy = spacer != null && spacer.isValid() && lower != null && lower.isValid()
                    && upper != null && upper.isValid() && upper.getVehicle() != null
                    && upper.getVehicle().getUniqueId().equals(link.spacer());
            if (!healthy) {
                removeLink(link);
            }
        }
    }

    private void cleanupOrphans() {
        for (World world : plugin.getServer().getWorlds()) {
            for (Interaction entity : world.getEntitiesByClass(Interaction.class)) {
                removeIfOrphan(entity);
            }
        }
    }
}
