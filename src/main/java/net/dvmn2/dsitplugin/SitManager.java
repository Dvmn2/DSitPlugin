package net.dvmn2.dsitplugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;

import net.dvmn2.dsitplugin.api.SeatOptions;
import net.dvmn2.dsitplugin.api.SitResult;
import net.dvmn2.dsitplugin.api.StopReason;
import net.dvmn2.dsitplugin.api.ToggleType;
import net.dvmn2.dsitplugin.api.event.GetUpEvent;
import net.dvmn2.dsitplugin.api.event.PreGetUpEvent;
import net.dvmn2.dsitplugin.api.event.PreSitEvent;
import net.dvmn2.dsitplugin.api.event.SitEvent;
import net.dvmn2.dsitplugin.model.BlockKey;
import net.dvmn2.dsitplugin.model.SitSeat;
import net.dvmn2.dsitplugin.storage.ToggleStore;
import net.dvmn2.dsitplugin.util.Angles;
import net.dvmn2.dsitplugin.util.SeatGeometry;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

/** Owns every seat on blocks: creation, removal, validation and the per-tick upkeep. Main thread only. */
public final class SitManager {

    private static final long TICK_PERIOD_TICKS = 1L;
    private static final int VALIDATE_INTERVAL_TICKS = 10;
    private static final int PISTON_GRACE_TICKS = 6;
    private static final float ROTATION_EPSILON_DEGREES = 1.0f;

    /**
     * Extra inputs of a sit request that are not part of the public options.
     *
     * @param anchor         horizontal position for a non-centred seat, or null
     * @param feetY          Y of the feet for a non-centred seat, or null
     * @param kickOccupants  true to remove the current occupants of the block first
     */
    public record SitContext(@Nullable Vector anchor, @Nullable Double feetY, boolean kickOccupants) {

        public static final SitContext NONE = new SitContext(null, null, false);
    }

    private final Plugin plugin;
    private final Supplier<DSitSettings> settings;
    private final SeatFactory factory;
    private final OperationGuard guard;
    private final ToggleStore toggles;
    private final SitRules rules;
    private final Predicate<Player> isCrawling;
    private final Map<UUID, SitSeat> byEntity = new HashMap<>();
    private final Map<BlockKey, Set<SitSeat>> byBlock = new HashMap<>();
    private final Set<UUID> seatEntityIds = new HashSet<>();
    private final PluginKeys keys;
    private BukkitTask task;
    private long tickCounter;

    public SitManager(Plugin plugin, Supplier<DSitSettings> settings, PluginKeys keys, SeatFactory factory,
                      OperationGuard guard, ToggleStore toggles, SitRules rules, Predicate<Player> isCrawling) {
        this.plugin = plugin;
        this.settings = settings;
        this.keys = keys;
        this.factory = factory;
        this.guard = guard;
        this.toggles = toggles;
        this.rules = rules;
        this.isCrawling = isCrawling;
    }

    /** Removes leftovers of a previous run and starts the upkeep task. */
    public void start() {
        cleanupOrphans();
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, TICK_PERIOD_TICKS,
                TICK_PERIOD_TICKS);
    }

    /** Stops the task and removes every seat. */
    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        stopAll(StopReason.PLUGIN, true);
        cleanupOrphans();
    }

    public @Nullable SitSeat getSeat(UUID entityId) {
        return byEntity.get(entityId);
    }

    public @Nullable SitSeat getSeat(Entity entity) {
        return byEntity.get(entity.getUniqueId());
    }

    /** Returns a copy of the seats on a block. */
    public List<SitSeat> getSeats(Block block) {
        Set<SitSeat> seats = byBlock.get(BlockKey.of(block));
        return seats == null ? List.of() : List.copyOf(seats);
    }

    /** Returns true if the entity sits on a block. */
    public boolean isSitting(UUID entityId) {
        return byEntity.containsKey(entityId);
    }

    public boolean isOccupied(Block block) {
        return byBlock.containsKey(BlockKey.of(block));
    }

    /** Returns true if the entity is a seat entity of an active seat. */
    public boolean isTrackedSeat(UUID seatEntityId) {
        return seatEntityIds.contains(seatEntityId);
    }

    /** Seats an entity on a block, firing the pre and post events. */
    public SitResult sit(LivingEntity entity, Block block, SeatOptions options, SitContext context) {
        PreSitEvent pre = new PreSitEvent(entity, block);
        plugin.getServer().getPluginManager().callEvent(pre);
        if (pre.isCancelled()) {
            return SitResult.CANCELLED;
        }
        SitSeat old = byEntity.get(entity.getUniqueId());
        if (old != null && !stop(old, StopReason.SWITCH, false)) {
            return SitResult.CANCELLED;
        }
        if (context.kickOccupants() && !kickOccupants(block)) {
            return SitResult.CANCELLED;
        }
        double bonus = settings.get().sit().materials().bonus(block.getBlockData());
        Location entityLocation = entity.getLocation();
        SeatGeometry.Placement placement = SeatGeometry.compute(block, bonus, options, entityLocation.getYaw(),
                context.anchor(), context.feetY());
        ArmorStand seatEntity = factory.spawnSeat(placement.attach());
        if (seatEntity == null) {
            return SitResult.FAILED;
        }
        if (!guard.test(entity, () -> seatEntity.addPassenger(entity))) {
            seatEntity.remove();
            return SitResult.FAILED;
        }
        SitSeat seat = new SitSeat(entity, seatEntity, block, placement.attach(), placement.stand(),
                entityLocation.clone(), placement.rotating(), System.currentTimeMillis());
        register(seat);
        showHint(entity);
        plugin.getServer().getPluginManager().callEvent(new SitEvent(seat));
        return SitResult.SUCCESS;
    }

    /** Handles the sit command: toggles the seat of the player or creates one under the feet. */
    public SitResult sitFromCommand(Player player) {
        SitSeat existing = getSeat(player);
        if (existing != null) {
            return stop(existing, StopReason.GET_UP, true) ? SitResult.STOPPED : SitResult.CANCELLED;
        }
        if (!player.isValid() || player.isSneaking() || !player.isOnGround() || player.getVehicle() != null
                || player.isSleeping() || isCrawling.test(player)) {
            return SitResult.NOT_NOW;
        }
        if (!rules.isWorldAllowed(player)) {
            return SitResult.WORLD_DENIED;
        }
        DSitSettings current = settings.get();
        Block support = rules.supportBlock(player);
        boolean centered = current.centerOnBlock();
        if (rules.isBlacklisted(support) || !rules.isCommandSafe(support, centered)) {
            return SitResult.LOCATION_DENIED;
        }
        boolean kick = false;
        if (!current.allowMultiplePerBlock() && isOccupied(support)) {
            if (!player.hasPermission(Permissions.KICK_SIT)) {
                return SitResult.OCCUPIED;
            }
            kick = true;
        }
        Location location = player.getLocation();
        SeatOptions options = SeatOptions.defaults().withCentered(centered).withForced(true);
        SitContext context = new SitContext(location.toVector(), location.getY(), kick);
        return sit(player, support, options, context);
    }

    /** Handles a right click on the top face of a block. */
    public SitResult sitFromClick(Player player, Block block, @Nullable Vector clickPoint) {
        DSitSettings current = settings.get();
        SitSeat existing = getSeat(player);
        boolean inRange = rules.isWithinDistance(player, block, current.sit().maxDistanceBlocks());
        if (!rules.isSittable(block) || !rules.isWorldAllowed(player) || !inRange
                || (existing != null && existing.getBlock().equals(block))
                || isCrawling.test(player) || !toggles.get(ToggleType.SIT, player.getUniqueId())) {
            return SitResult.NOT_NOW;
        }
        if (!rules.hasHeadroom(block) || !rules.isPartAllowed(block) || !rules.confirmsTopFaceHit(player, block)) {
            return SitResult.LOCATION_DENIED;
        }
        boolean kick = false;
        if (!current.allowMultiplePerBlock() && isOccupied(block)) {
            if (!player.hasPermission(Permissions.KICK_SIT)) {
                return SitResult.OCCUPIED;
            }
            kick = true;
        }
        SeatOptions options = SeatOptions.defaults().withCentered(current.centerOnBlock());
        return sit(player, block, options, new SitContext(clickPoint, null, kick));
    }

    /**
     * Removes a seat.
     *
     * @return false only if a listener cancelled the stop
     */
    public boolean stop(SitSeat seat, StopReason reason, boolean teleport) {
        if (byEntity.get(seat.getEntity().getUniqueId()) != seat) {
            return true;
        }
        PreGetUpEvent pre = new PreGetUpEvent(seat, reason);
        plugin.getServer().getPluginManager().callEvent(pre);
        if (reason.isCancellable() && pre.isCancelled()) {
            return false;
        }
        unregister(seat);
        LivingEntity entity = seat.getEntity();
        guard.run(entity, () -> {
            seat.seatEntity().remove();
            if (teleport && reason.movesEntity() && entity.isValid()) {
                moveToStand(seat, entity);
            }
        });
        plugin.getServer().getPluginManager().callEvent(new GetUpEvent(seat, reason));
        return true;
    }

    /**
     * Removes the seat of an entity, if any.
     *
     * @return false only if a listener cancelled the stop
     */
    public boolean stopFor(LivingEntity entity, StopReason reason, boolean teleport) {
        SitSeat seat = byEntity.get(entity.getUniqueId());
        return seat == null || stop(seat, reason, teleport);
    }

    /**
     * Handles a block that is about to disappear: removes the seats on it if the config says so.
     *
     * @return false if a listener refused to remove a seat, so the block change should be cancelled
     */
    public boolean releaseBlock(Block block) {
        if (!settings.get().getUp().onBlockBreak()) {
            return true;
        }
        for (SitSeat seat : getSeats(block)) {
            if (!stop(seat, StopReason.BLOCK_BREAK, true)) {
                return false;
            }
        }
        return true;
    }

    /** Moves the seats of blocks pushed or pulled by a piston. */
    public void moveBlocks(List<Block> blocks, BlockFace direction) {
        // Collect first: a chain of pushed blocks must not carry a seat further each time it lands on the next block.
        Map<SitSeat, Block> targets = new LinkedHashMap<>();
        for (Block block : blocks) {
            Block target = block.getRelative(direction);
            for (SitSeat seat : getSeats(block)) {
                targets.put(seat, target);
            }
        }
        targets.forEach(this::relocate);
    }

    /** Moves a seat to another block of the same world. */
    public boolean moveSeat(SitSeat seat, Block newBlock) {
        if (byEntity.get(seat.getEntity().getUniqueId()) != seat
                || !seat.getBlock().getWorld().equals(newBlock.getWorld())) {
            return false;
        }
        relocate(seat, newBlock);
        return true;
    }

    /** Removes every seat. */
    public void stopAll(StopReason reason, boolean teleport) {
        for (SitSeat seat : new ArrayList<>(byEntity.values())) {
            stop(seat, reason, teleport);
        }
    }

    /** Removes seat entities that no active seat owns. */
    public void cleanupOrphans() {
        for (World world : Bukkit.getWorlds()) {
            for (ArmorStand entity : world.getEntitiesByClass(ArmorStand.class)) {
                removeIfOrphan(entity);
            }
        }
    }

    /** Removes the entity if it was created by the plugin as a seat and no seat owns it. */
    public void removeIfOrphan(Entity entity) {
        if (keys.roleOf(entity) == PluginKeys.Role.SEAT && !seatEntityIds.contains(entity.getUniqueId())) {
            entity.remove();
        }
    }

    private void relocate(SitSeat seat, Block newBlock) {
        removeFromBlock(seat);
        seat.relocate(newBlock);
        byBlock.computeIfAbsent(seat.key(), key -> new HashSet<>()).add(seat);
        seat.setGraceUntilTick(tickCounter + PISTON_GRACE_TICKS);
        LivingEntity entity = seat.getEntity();
        ArmorStand seatEntity = seat.seatEntity();
        Location target = seat.getSeatLocation();
        target.setYaw(seatEntity.getLocation().getYaw());
        guard.run(entity, () -> {
            seatEntity.removePassenger(entity);
            seatEntity.teleport(target);
            seatEntity.addPassenger(entity);
        });
    }

    private boolean kickOccupants(Block block) {
        for (SitSeat other : getSeats(block)) {
            if (!stop(other, StopReason.KICKED, true)) {
                return false;
            }
        }
        return true;
    }

    private void moveToStand(SitSeat seat, LivingEntity entity) {
        Location target = settings.get().getUp().returnToOrigin()
                ? seat.getReturnLocation() : seat.standLocation().clone();
        Location current = entity.getLocation();
        target.setYaw(current.getYaw());
        target.setPitch(current.getPitch());
        entity.teleport(target, PlayerTeleportEvent.TeleportCause.PLUGIN);
    }

    private void register(SitSeat seat) {
        byEntity.put(seat.getEntity().getUniqueId(), seat);
        byBlock.computeIfAbsent(seat.key(), key -> new HashSet<>()).add(seat);
        seatEntityIds.add(seat.seatEntity().getUniqueId());
    }

    private void unregister(SitSeat seat) {
        byEntity.remove(seat.getEntity().getUniqueId());
        removeFromBlock(seat);
        seatEntityIds.remove(seat.seatEntity().getUniqueId());
    }

    private void removeFromBlock(SitSeat seat) {
        Set<SitSeat> seats = byBlock.get(seat.key());
        if (seats != null) {
            seats.remove(seat);
            if (seats.isEmpty()) {
                byBlock.remove(seat.key());
            }
        }
    }

    private void showHint(LivingEntity entity) {
        if (entity instanceof Player player && settings.get().showHints()) {
            player.sendActionBar(Lang.get(Lang.Key.HINT_GET_UP, player));
        }
    }

    private void tick() {
        tickCounter++;
        boolean validate = tickCounter % VALIDATE_INTERVAL_TICKS == 0;
        for (SitSeat seat : new ArrayList<>(byEntity.values())) {
            LivingEntity entity = seat.getEntity();
            if (!seat.seatEntity().isValid() || !entity.isValid()) {
                stop(seat, StopReason.PLUGIN, entity.isValid());
                continue;
            }
            if (seat.isRotating()) {
                rotate(seat);
            }
            if (validate && tickCounter >= seat.graceUntilTick()) {
                validateBlock(seat);
            }
        }
    }

    private void rotate(SitSeat seat) {
        float yaw = seat.getEntity().getLocation().getYaw();
        float seatYaw = seat.seatEntity().getLocation().getYaw();
        if (Math.abs(Angles.wrapDegrees(yaw - seatYaw)) > ROTATION_EPSILON_DEGREES) {
            seat.seatEntity().setRotation(yaw, 0.0f);
        }
    }

    private void validateBlock(SitSeat seat) {
        if (!settings.get().getUp().onBlockBreak()) {
            return;
        }
        BlockData current = seat.getBlock().getBlockData();
        if (!current.equals(seat.snapshot()) && !stop(seat, StopReason.BLOCK_BREAK, true)) {
            seat.setSnapshot(current);
        }
    }
}
