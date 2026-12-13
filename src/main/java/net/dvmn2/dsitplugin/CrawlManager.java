package net.dvmn2.dsitplugin;

import net.dvmn2.dsitplugin.api.CrawlMethod;
import net.dvmn2.dsitplugin.api.CrawlResult;
import net.dvmn2.dsitplugin.api.StopReason;
import net.dvmn2.dsitplugin.api.ToggleType;
import net.dvmn2.dsitplugin.api.event.CrawlEvent;
import net.dvmn2.dsitplugin.api.event.CrawlStopEvent;
import net.dvmn2.dsitplugin.api.event.PreCrawlEvent;
import net.dvmn2.dsitplugin.api.event.PreCrawlStopEvent;
import net.dvmn2.dsitplugin.model.CrawlState;
import net.dvmn2.dsitplugin.storage.ToggleStore;
import net.dvmn2.dsitplugin.util.CorridorProbe;
import net.dvmn2.dsitplugin.util.CrawlGeometry;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Owns crawling players. A crawl keeps the swimming pose with a client-side ceiling above the player's head, so
 * the client does not stand up. The ceiling never exists on the server. Main thread only, except
 * {@link #isCrawling(UUID)}, which is safe from any thread (PlaceholderAPI).
 */
public final class CrawlManager {

    private static final double NANOS_PER_MILLI = 1_000_000.0;
    private static final long ARM_DELAY_TICKS = 1L;

    private final Plugin plugin;
    private final Supplier<DSitSettings> settings;
    private final ToggleStore toggles;
    private final WorldRules worldRules;
    private final CeilingRenderer ceiling;
    private final Map<UUID, CrawlState> states = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastSneakNanos = new HashMap<>();

    public CrawlManager(Plugin plugin, Supplier<DSitSettings> settings, ToggleStore toggles, WorldRules worldRules,
                        CeilingRenderer ceiling) {
        this.plugin = plugin;
        this.settings = settings;
        this.toggles = toggles;
        this.worldRules = worldRules;
        this.ceiling = ceiling;
    }

    /** Stops every crawl. */
    public void shutdown() {
        for (UUID id : new ArrayList<>(states.keySet())) {
            Player player = plugin.getServer().getPlayer(id);
            if (player != null) {
                stop(player, StopReason.PLUGIN);
            }
        }
        states.clear();
        lastSneakNanos.clear();
    }

    public boolean isCrawling(UUID player) {
        return states.containsKey(player);
    }

    public boolean isCrawling(Player player) {
        return states.containsKey(player.getUniqueId());
    }

    /** Returns the crawl state of a player, or null. */
    public @Nullable CrawlState stateOf(Player player) {
        return states.get(player.getUniqueId());
    }

    /** Forgets per-player data that is not tied to an active crawl. */
    public void forget(UUID player) {
        lastSneakNanos.remove(player);
    }

    /** Handles the crawl command: toggles the crawl of the player. */
    public CrawlResult crawlFromCommand(Player player) {
        if (isCrawling(player)) {
            return stop(player, StopReason.GET_UP) ? CrawlResult.STOPPED : CrawlResult.CANCELLED;
        }
        if (!canCrawlNow(player)) {
            return CrawlResult.NOT_NOW;
        }
        if (!worldRules.isAllowed(player)) {
            return CrawlResult.WORLD_DENIED;
        }
        return start(player, CrawlMethod.COMMAND);
    }

    /** Handles a sneak press that may start a crawl automatically. */
    public void onSneakPressed(Player player) {
        DSitSettings.Crawl crawl = settings.get().crawl();
        if ((!crawl.corridor() && !crawl.doubleSneak()) || isCrawling(player)
                || !player.hasPermission(Permissions.CRAWL_SNEAK)
                || !toggles.get(ToggleType.CRAWL, player.getUniqueId())
                || !canCrawlNow(player) || !worldRules.isAllowed(player)) {
            return;
        }
        if (crawl.doubleSneak() && player.getLocation().getPitch() >= crawl.doubleSneakPitchDegrees()) {
            if (registerDoubleSneak(player, crawl.doubleSneakWindowMs())) {
                start(player, CrawlMethod.DOUBLE_SNEAK);
            }
            return;
        }
        if (crawl.corridor() && CorridorProbe.isCorridorAhead(player)) {
            start(player, CrawlMethod.CORRIDOR);
        }
    }

    /** Starts a crawl; fires the events and reports the result. */
    public CrawlResult start(Player player, CrawlMethod method) {
        if (isCrawling(player)) {
            return CrawlResult.NOT_NOW;
        }
        PreCrawlEvent pre = new PreCrawlEvent(player, method);
        plugin.getServer().getPluginManager().callEvent(pre);
        if (pre.isCancelled()) {
            return CrawlResult.CANCELLED;
        }
        CrawlState state = new CrawlState(player.getUniqueId(), method);
        states.put(player.getUniqueId(), state);
        player.setSwimming(true);
        ceiling.update(player, player.getLocation(), CrawlGeometry.scaleOf(player));
        if (settings.get().showHints()) {
            player.sendActionBar(Lang.get(Lang.Key.HINT_GET_UP, player));
        }
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> arm(state), ARM_DELAY_TICKS);
        plugin.getServer().getPluginManager().callEvent(new CrawlEvent(player, method));
        return CrawlResult.SUCCESS;
    }

    /**
     * Stops a crawl.
     *
     * @return false only if a listener cancelled the stop
     */
    public boolean stop(Player player, StopReason reason) {
        CrawlState state = states.get(player.getUniqueId());
        if (state == null) {
            return true;
        }
        PreCrawlStopEvent pre = new PreCrawlStopEvent(player, reason);
        plugin.getServer().getPluginManager().callEvent(pre);
        if (reason.isCancellable() && pre.isCancelled()) {
            return false;
        }
        states.remove(player.getUniqueId());
        ceiling.clear(player);
        player.setSwimming(false);
        plugin.getServer().getPluginManager().callEvent(new CrawlStopEvent(player, reason));
        return true;
    }

    /** Handles a movement of a crawling player. */
    public void onMove(Player player, Location to) {
        CrawlState state = states.get(player.getUniqueId());
        if (state == null) {
            return;
        }
        if (isBadEnvironment(player)) {
            stop(player, StopReason.ENVIRONMENT);
            return;
        }
        ceiling.update(player, to, CrawlGeometry.scaleOf(player));
        if (state.isArmed() && state.getMethod() == CrawlMethod.CORRIDOR) {
            trackCorridor(player, state, to);
        }
    }

    private void arm(CrawlState state) {
        if (states.get(state.getPlayer()) != state) {
            return;
        }
        state.arm();
        Player player = plugin.getServer().getPlayer(state.getPlayer());
        if (player != null && isBadEnvironment(player)) {
            stop(player, StopReason.ENVIRONMENT);
        }
    }

    private void trackCorridor(Player player, CrawlState state, Location to) {
        Block feet = to.getBlock();
        if (!feet.getRelative(BlockFace.UP).isPassable()) {
            state.markEnteredCorridor();
            return;
        }
        if (state.hasEnteredCorridor() || !CorridorProbe.isCorridorAhead(player)) {
            stop(player, StopReason.GET_UP);
        }
    }

    private boolean registerDoubleSneak(Player player, int windowMs) {
        long now = System.nanoTime();
        Long previous = lastSneakNanos.put(player.getUniqueId(), now);
        if (previous != null && (now - previous) / NANOS_PER_MILLI <= windowMs) {
            lastSneakNanos.remove(player.getUniqueId());
            return true;
        }
        return false;
    }

    private boolean canCrawlNow(Player player) {
        return player.isValid() && player.isOnGround() && player.getVehicle() == null && !player.isSleeping()
                && !player.isInWater() && !player.isFlying() && player.getGameMode() != GameMode.SPECTATOR;
    }

    private boolean isBadEnvironment(Player player) {
        return player.isInWater() || player.isFlying() || player.isGliding()
                || player.getGameMode() == GameMode.SPECTATOR;
    }
}
