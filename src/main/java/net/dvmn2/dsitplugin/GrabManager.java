package net.dvmn2.dsitplugin;

import net.dvmn2.dsitplugin.api.GrabResult;
import net.dvmn2.dsitplugin.api.PoseType;
import net.dvmn2.dsitplugin.api.SitResult;
import net.dvmn2.dsitplugin.api.StopReason;
import net.dvmn2.dsitplugin.api.event.GrabEvent;
import net.dvmn2.dsitplugin.api.event.GrabReleaseEvent;
import net.dvmn2.dsitplugin.api.event.PreGrabEvent;
import net.dvmn2.dsitplugin.model.SitSeat;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Owns the grabs: players held in a pose by an invisible {@link Interaction} anchor. The anchor is spawned at the
 * feet of the player and never moves by itself; whatever moves it (a command, a datapack, another plugin) carries
 * the player and the twin. The seat entity rides the anchor and the player rides the seat entity, so the server
 * moves the player with the anchor, and the per-tick upkeep only keeps that chain intact and moves the twin.
 *
 * <p>The seat of a grabbed player is a locked seat of {@link SitManager}: it ignores sneaking, damage, commands,
 * the API and teleports. A grab ends when the anchor is removed, on {@link #release}, death, disconnect or
 * shutdown. Every end goes through the stop of the seat, and {@link #onSeatStopped} then removes the anchor.
 * Main thread only.
 */
public final class GrabManager {

    private static final long TICK_PERIOD_TICKS = 1L;

    private record Grab(Interaction anchor, World world) {
    }

    private final Plugin plugin;
    private final PluginKeys keys;
    private final OperationGuard guard;
    private final SeatFactory factory;
    private final SitManager sit;
    private final PlayerSitManager playerSit;
    private final CrawlManager crawl;
    private final PoseEffects poses;
    private final Map<UUID, Grab> grabs = new HashMap<>();
    private final Set<UUID> anchorIds = new HashSet<>();
    private @Nullable BukkitTask task;

    public GrabManager(Plugin plugin, PluginKeys keys, OperationGuard guard, SeatFactory factory, SitManager sit,
                       PlayerSitManager playerSit, CrawlManager crawl, PoseEffects poses) {
        this.plugin = plugin;
        this.keys = keys;
        this.guard = guard;
        this.factory = factory;
        this.sit = sit;
        this.playerSit = playerSit;
        this.crawl = crawl;
        this.poses = poses;
    }

    /** Removes anchors left by a previous run and starts the upkeep task. */
    public void start() {
        cleanupOrphans();
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, TICK_PERIOD_TICKS,
                TICK_PERIOD_TICKS);
    }

    /** Stops the task and releases every grabbed player. Must run before {@link SitManager#shutdown()}. */
    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (UUID id : new ArrayList<>(grabs.keySet())) {
            Player player = plugin.getServer().getPlayer(id);
            if (player != null) {
                release(player);
            } else {
                forget(id);
            }
        }
        cleanupOrphans();
    }

    /** Returns true if the player is held by a grab. */
    public boolean isGrabbed(UUID player) {
        return grabs.containsKey(player);
    }

    /** Returns the anchor of the player, or null if the player is not grabbed. */
    public @Nullable Interaction getAnchor(UUID player) {
        Grab grab = grabs.get(player);
        return grab == null ? null : grab.anchor();
    }

    /**
     * Holds a player in a pose, or sitting if the pose is null, at an anchor spawned at the player's feet. A
     * previous grab of the player is replaced; a seat, a stack, a crawl or a foreign vehicle is ended first.
     */
    public GrabResult grab(Player player, @Nullable PoseType type) {
        if (type != null && !poses.isAvailable()) {
            return GrabResult.UNAVAILABLE;
        }
        if (!player.isOnline() || !player.isValid() || player.isDead()
                || player.getGameMode() == GameMode.SPECTATOR) {
            return GrabResult.INVALID_TARGET;
        }
        PreGrabEvent pre = new PreGrabEvent(player, type);
        call(pre);
        if (pre.isCancelled()) {
            return GrabResult.CANCELLED;
        }
        release(player);
        if (!playerSit.stopAll(player, StopReason.SWITCH) || !crawl.stop(player, StopReason.SWITCH)) {
            return GrabResult.CANCELLED;
        }
        if (!leaveForeignVehicle(player)) {
            return GrabResult.FAILED;
        }
        Interaction anchor = factory.spawnAnchor(player.getLocation());
        if (anchor == null) {
            return GrabResult.FAILED;
        }
        SitResult result = sit.grab(player, anchor, type);
        if (result != SitResult.SUCCESS) {
            anchor.remove();
            return result == SitResult.CANCELLED ? GrabResult.CANCELLED : GrabResult.FAILED;
        }
        grabs.put(player.getUniqueId(), new Grab(anchor, anchor.getWorld()));
        anchorIds.add(anchor.getUniqueId());
        call(new GrabEvent(player, type, anchor));
        return GrabResult.SUCCESS;
    }

    /**
     * Releases a grabbed player and removes the anchor.
     *
     * @return true if the player was grabbed
     */
    public boolean release(Player player) {
        UUID id = player.getUniqueId();
        if (!grabs.containsKey(id)) {
            return false;
        }
        SitSeat seat = sit.getSeat(player);
        if (seat != null && seat.isLocked()) {
            sit.stop(seat, StopReason.RELEASE, true);
        }
        // Normally the stop already ended the grab through onSeatStopped; this covers a seat that was missing.
        if (grabs.containsKey(id)) {
            finish(player, StopReason.RELEASE);
        }
        return true;
    }

    /** Called after the seat of a player ended, for any reason: removes the anchor if the player was grabbed. */
    public void onSeatStopped(Player player, StopReason reason) {
        if (grabs.containsKey(player.getUniqueId())) {
            finish(player, reason);
        }
    }

    /** Removes the entity if it was created by the plugin as an anchor and no grab owns it. */
    public void removeIfOrphan(Entity entity) {
        if (keys.roleOf(entity) == PluginKeys.Role.ANCHOR && !anchorIds.contains(entity.getUniqueId())) {
            entity.remove();
        }
    }

    private boolean leaveForeignVehicle(Player player) {
        Entity vehicle = player.getVehicle();
        // A seat of the plugin is ended by SitManager#grab, which also restores everything the seat changed.
        if (vehicle == null || keys.isMarked(vehicle)) {
            return true;
        }
        return player.leaveVehicle() && player.getVehicle() == null;
    }

    private void finish(Player player, StopReason reason) {
        if (forget(player.getUniqueId())) {
            call(new GrabReleaseEvent(player, reason));
        }
    }

    /** Drops the record of a grab and removes its anchor; returns false if there was none. */
    private boolean forget(UUID player) {
        Grab grab = grabs.remove(player);
        if (grab == null) {
            return false;
        }
        anchorIds.remove(grab.anchor().getUniqueId());
        grab.anchor().remove();
        return true;
    }

    private void call(Event event) {
        plugin.getServer().getPluginManager().callEvent(event);
    }

    private void tick() {
        if (grabs.isEmpty()) {
            return;
        }
        for (Map.Entry<UUID, Grab> entry : new ArrayList<>(grabs.entrySet())) {
            Player player = plugin.getServer().getPlayer(entry.getKey());
            if (player == null) {
                forget(entry.getKey());
                continue;
            }
            Grab grab = entry.getValue();
            Interaction anchor = grab.anchor();
            SitSeat seat = sit.getSeat(player);
            if (seat == null || !seat.isLocked() || !anchor.isValid() || !anchor.getWorld().equals(grab.world())) {
                release(player);
                continue;
            }
            keepMounted(player, seat.getSeatEntity(), anchor);
            if (!poses.relocate(seat, anchor.getLocation())) {
                release(player);
            }
        }
    }

    /** Puts the seat entity back on the anchor and the player back on the seat entity if something removed them. */
    private void keepMounted(Player player, ArmorStand stand, Interaction anchor) {
        if (!anchor.equals(stand.getVehicle())) {
            guard.run(stand, () -> anchor.addPassenger(stand));
        }
        if (!stand.equals(player.getVehicle())) {
            guard.run(player, () -> stand.addPassenger(player));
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
