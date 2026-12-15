package net.dvmn2.dsitplugin;

import net.dvmn2.dsitplugin.api.PoseType;
import net.dvmn2.dsitplugin.api.SeatOptions;
import net.dvmn2.dsitplugin.api.SitResult;
import net.dvmn2.dsitplugin.api.StopReason;
import net.dvmn2.dsitplugin.api.ToggleType;
import net.dvmn2.dsitplugin.api.event.GetUpEvent;
import net.dvmn2.dsitplugin.api.event.PoseEvent;
import net.dvmn2.dsitplugin.api.event.PoseStopEvent;
import net.dvmn2.dsitplugin.api.event.PreGetUpEvent;
import net.dvmn2.dsitplugin.api.event.PrePoseEvent;
import net.dvmn2.dsitplugin.api.event.PrePoseStopEvent;
import net.dvmn2.dsitplugin.api.event.PreSitEvent;
import net.dvmn2.dsitplugin.api.event.SitEvent;
import net.dvmn2.dsitplugin.model.BlockKey;
import net.dvmn2.dsitplugin.model.SitSeat;
import net.dvmn2.dsitplugin.storage.ToggleStore;
import net.dvmn2.dsitplugin.util.Angles;
import net.dvmn2.dsitplugin.util.SeatGeometry;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Owns every seat on blocks, including poses (a pose is a seat with a pose type): creation, removal, validation
 * and the per-tick upkeep. Main thread only, except the read-only lookups by entity id ({@link #getSeat(UUID)},
 * {@link #hasSeat}, {@link #isSitting}, {@link #isPosing}), which are safe from any thread (PlaceholderAPI).
 */
public final class SitManager {

    private static final long TICK_PERIOD_TICKS = 1L;
    private static final int VALIDATE_INTERVAL_TICKS = 10;
    private static final float ROTATION_EPSILON_DEGREES = 1.0f;
    private static final int PISTON_GRACE_TICKS = 6;

    /**
     * Extra inputs of a sit request that are not part of the public options.
     *
     * @param anchor        horizontal position for a non-centred seat, or null
     * @param feetY         Y of the feet for a non-centred seat, or null
     * @param kickOccupants true to remove the current occupants of the block first
     * @param pose          the pose to show, or null for a normal seat
     */
    public record SitContext(@Nullable Vector anchor, @Nullable Double feetY, boolean kickOccupants,
                             @Nullable PoseType pose) {

        public static final SitContext NONE = new SitContext(null, null, false, null);

        /** Returns a context for a pose without extra inputs. */
        public static SitContext ofPose(PoseType pose) {
            return new SitContext(null, null, false, pose);
        }
    }

    private final Plugin plugin;
    private final Supplier<DSitSettings> settings;
    private final PluginKeys keys;
    private final SeatFactory factory;
    private final OperationGuard guard;
    private final ToggleStore toggles;
    private final SitRules rules;
    private final PoseEffects effects;
    private final Predicate<Player> isCrawling;
    private final Map<UUID, SitSeat> byEntity = new ConcurrentHashMap<>();
    private final Map<BlockKey, Set<SitSeat>> byBlock = new HashMap<>();
    private final Set<UUID> seatEntityIds = new HashSet<>();
    private @Nullable BukkitTask task;
    private long tickCounter;

    public SitManager(Plugin plugin, Supplier<DSitSettings> settings, PluginKeys keys, SeatFactory factory,
                      OperationGuard guard, ToggleStore toggles, SitRules rules, PoseEffects effects,
                      Predicate<Player> isCrawling) {
        this.plugin = plugin;
        this.settings = settings;
        this.keys = keys;
        this.factory = factory;
        this.guard = guard;
        this.toggles = toggles;
        this.rules = rules;
        this.effects = effects;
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

    /** Returns a copy of the seats on a block, poses included. */
    public List<SitSeat> getSeats(Block block) {
        Set<SitSeat> seats = byBlock.get(BlockKey.of(block));
        return seats == null ? List.of() : List.copyOf(seats);
    }

    /** Returns true if the entity has a seat of any kind, a pose included. */
    public boolean hasSeat(UUID entityId) {
        return byEntity.containsKey(entityId);
    }

    /** Returns true if the entity sits on a block and is not in a pose. */
    public boolean isSitting(UUID entityId) {
        SitSeat seat = byEntity.get(entityId);
        return seat != null && !seat.isPose();
    }

    /** Returns true if the entity is in a pose. */
    public boolean isPosing(UUID entityId) {
        SitSeat seat = byEntity.get(entityId);
        return seat != null && seat.isPose();
    }

    /** Returns true if a seat of the given kind (pose or normal) is on the block. */
    public boolean isOccupied(Block block, boolean pose) {
        for (SitSeat seat : getSeats(block)) {
            if (seat.isPose() == pose) {
                return true;
            }
        }
        return false;
    }

    /** Seats an entity on a block or puts a player into a pose, firing the pre and post events. */
    public SitResult sit(LivingEntity entity, Block block, SeatOptions options, SitContext context) {
        if (isLocked(entity.getUniqueId())) {
            return SitResult.CANCELLED;
        }
        PoseType pose = context.pose();
        if (pose != null && (!(entity instanceof Player) || !effects.isAvailable())) {
            return SitResult.FAILED;
        }
        if (callPreStart(entity, block, pose)) {
            return SitResult.CANCELLED;
        }
        // What affects the current seat of the entity comes last, so a vetoed kick leaves the entity where it was.
        // The occupants are kicked first: the entity itself may be one of them.
        if (context.kickOccupants() && !kickOccupants(block, pose != null)) {
            return SitResult.CANCELLED;
        }
        SitSeat old = byEntity.get(entity.getUniqueId());
        if (old != null && !stop(old, StopReason.SWITCH, false)) {
            return SitResult.CANCELLED;
        }
        double bonus = settings.get().sit().materials().bonus(block.getBlockData());
        Location entityLocation = entity.getLocation();
        SeatGeometry.Placement placement = SeatGeometry.compute(block, bonus, options, entityLocation.getYaw(),
                context.anchor(), context.feetY(), pose == null);
        ArmorStand seatEntity = factory.spawnSeat(placement.attach());
        if (seatEntity == null) {
            return SitResult.FAILED;
        }
        if (!guard.test(entity, () -> seatEntity.addPassenger(entity))) {
            seatEntity.remove();
            return SitResult.FAILED;
        }
        SitSeat seat = new SitSeat(entity, seatEntity, block, placement.attach(), placement.stand(),
                entityLocation.clone(), placement.rotating(), System.currentTimeMillis(), pose, null);
        register(seat);
        if (pose != null && !beginPose(seat, (Player) entity, placement, options)) {
            unregister(seat);
            guard.run(entity, seatEntity::remove);
            return SitResult.FAILED;
        }
        showHint(entity);
        callStarted(seat);
        return SitResult.SUCCESS;
    }

    /**
     * Puts a player into a locked seat that follows an anchor: a pose, or plain sitting if the pose is null. The
     * seat entity rides the anchor, so whatever moves the anchor carries the player, and the twin of a pose is
     * moved with it by {@link PoseEffects#relocate}. The seat is not registered on a block, so block changes,
     * pistons and kicks do not touch it. The caller owns the anchor.
     *
     * @return SUCCESS, CANCELLED (the previous seat could not be ended) or FAILED
     */
    public SitResult grab(Player player, Interaction anchor, @Nullable PoseType pose) {
        if (pose != null && !effects.isAvailable()) {
            return SitResult.FAILED;
        }
        SitSeat old = byEntity.get(player.getUniqueId());
        if (old != null && !stop(old, StopReason.SWITCH, false)) {
            return SitResult.CANCELLED;
        }
        Location base = anchor.getLocation();
        Location attach = base.clone().add(0.0, SeatGeometry.ALIGN_BLOCKS, 0.0);
        Location look = player.getLocation();
        attach.setYaw(look.getYaw());
        attach.setPitch(0.0f);
        ArmorStand seatEntity = factory.spawnSeat(attach);
        if (seatEntity == null) {
            return SitResult.FAILED;
        }
        if (!guard.test(seatEntity, () -> anchor.addPassenger(seatEntity))
                || !guard.test(player, () -> seatEntity.addPassenger(player))) {
            seatEntity.remove();
            return SitResult.FAILED;
        }
        SitSeat seat = new SitSeat(player, seatEntity, base.getBlock(), attach, base.clone(), look.clone(), true,
                System.currentTimeMillis(), pose, anchor);
        register(seat);
        if (pose != null && !effects.begin(seat, player, attach, base.getY())) {
            unregister(seat);
            guard.run(player, seatEntity::remove);
            return SitResult.FAILED;
        }
        callStarted(seat);
        return SitResult.SUCCESS;
    }

    /** Returns true if the entity is held by a grab: its seat ignores every way of getting up but a release. */
    public boolean isLocked(UUID entityId) {
        SitSeat seat = byEntity.get(entityId);
        return seat != null && seat.isLocked();
    }

    /** Handles the sit command: toggles the seat of the player or creates one under the feet. */
    public SitResult sitFromCommand(Player player) {
        return startFromCommand(player, null);
    }

    /** Handles a pose command: toggles the pose of the player or starts one under the feet. */
    public SitResult poseFromCommand(Player player, PoseType type) {
        return startFromCommand(player, type);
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
        if (!rules.hasHeadroom(block) || !rules.isPartAllowed(block) || !rules.isLookingAtTopFace(player, block)) {
            return SitResult.LOCATION_DENIED;
        }
        boolean kick = false;
        if (!current.allowMultiplePerBlock() && isOccupied(block, false)) {
            if (!player.hasPermission(Permissions.KICK_SIT)) {
                return SitResult.OCCUPIED;
            }
            kick = true;
        }
        SeatOptions options = SeatOptions.defaults().withCentered(current.centerOnBlock());
        return sit(player, block, options, new SitContext(clickPoint, null, kick, null));
    }

    /**
     * Removes a seat or a pose. The seat of a grabbed player is removed only for reasons with
     * {@link StopReason#releasesGrab()}; for any other reason nothing happens.
     *
     * @return false if a listener cancelled the stop or the seat is locked and the reason does not release it
     */
    public boolean stop(SitSeat seat, StopReason reason, boolean teleport) {
        if (byEntity.get(seat.getEntity().getUniqueId()) != seat) {
            return true;
        }
        if (seat.isLocked() && !reason.releasesGrab()) {
            return false;
        }
        if (callPreStop(seat, reason)) {
            return false;
        }
        unregister(seat);
        effects.end(seat);
        LivingEntity entity = seat.getEntity();
        guard.run(entity, () -> {
            seat.getSeatEntity().remove();
            if (teleport && reason.movesEntity() && entity.isValid()) {
                moveToStand(seat, entity);
            }
        });
        callStopped(seat, reason);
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

    /** Moves the seats of blocks pushed or pulled by a piston. Poses end instead of moving. */
    public void moveBlocks(List<Block> blocks, BlockFace direction) {
        // Collect first: a chain of pushed blocks must not carry a seat further each time it lands on the next block.
        Map<SitSeat, Block> targets = new LinkedHashMap<>();
        for (Block block : blocks) {
            Block target = block.getRelative(direction);
            for (SitSeat seat : getSeats(block)) {
                targets.put(seat, target);
            }
        }
        targets.forEach((seat, target) -> {
            if (seat.isPose()) {
                stop(seat, StopReason.BLOCK_BREAK, true);
            } else {
                relocate(seat, target);
            }
        });
    }

    /** Moves a seat to another block of the same world. Poses cannot be moved. */
    public boolean moveSeat(SitSeat seat, Block newBlock) {
        if (seat.isPose() || byEntity.get(seat.getEntity().getUniqueId()) != seat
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
        for (World world : plugin.getServer().getWorlds()) {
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

    private SitResult startFromCommand(Player player, @Nullable PoseType pose) {
        SitSeat existing = getSeat(player);
        if (existing != null) {
            if (existing.isLocked() || existing.getPoseType() != pose) {
                return SitResult.NOT_NOW;
            }
            return stop(existing, StopReason.GET_UP, true) ? SitResult.STOPPED : SitResult.CANCELLED;
        }
        if (pose != null && !effects.isAvailable()) {
            return SitResult.FAILED;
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
        if (!current.allowMultiplePerBlock() && isOccupied(support, pose != null)) {
            String kickPermission = pose != null ? Permissions.KICK_POSE : Permissions.KICK_SIT;
            if (!player.hasPermission(kickPermission)) {
                return SitResult.OCCUPIED;
            }
            kick = true;
        }
        Location location = player.getLocation();
        SeatOptions options = SeatOptions.defaults().withCentered(centered).withForced(true);
        SitContext context = new SitContext(location.toVector(), location.getY(), kick, pose);
        return sit(player, support, options, context);
    }

    private boolean beginPose(SitSeat seat, Player player, SeatGeometry.Placement placement, SeatOptions options) {
        Location attach = placement.attach();
        Location point = attach.clone().subtract(options.offsetX(), 0.0, options.offsetZ());
        double baseY = attach.getY() - SeatGeometry.ALIGN_BLOCKS - options.offsetY();
        return effects.begin(seat, player, point, baseY);
    }

    private void relocate(SitSeat seat, Block newBlock) {
        removeFromBlock(seat);
        seat.relocate(newBlock);
        byBlock.computeIfAbsent(seat.getKey(), key -> new HashSet<>()).add(seat);
        seat.setGraceUntilTick(tickCounter + PISTON_GRACE_TICKS);
        LivingEntity entity = seat.getEntity();
        ArmorStand seatEntity = seat.getSeatEntity();
        Location target = seat.getSeatLocation();
        target.setYaw(seatEntity.getLocation().getYaw());
        guard.run(entity, () -> {
            seatEntity.removePassenger(entity);
            seatEntity.teleport(target);
            seatEntity.addPassenger(entity);
        });
    }

    private boolean kickOccupants(Block block, boolean pose) {
        for (SitSeat other : getSeats(block)) {
            if (other.isPose() == pose && !stop(other, StopReason.KICKED, true)) {
                return false;
            }
        }
        return true;
    }

    private void moveToStand(SitSeat seat, LivingEntity entity) {
        Location current = entity.getLocation();
        Location target;
        if (seat.isLocked()) {
            // The anchor was moved, so the place the grab started at means nothing; stay where the anchor is.
            Interaction anchor = seat.getAnchor();
            target = anchor != null && anchor.isValid() ? anchor.getLocation() : current.clone();
        } else {
            target = settings.get().getUp().returnToOrigin() ? seat.getReturnLocation() : seat.getStandLocation();
        }
        target.setYaw(current.getYaw());
        target.setPitch(current.getPitch());
        entity.teleport(target, PlayerTeleportEvent.TeleportCause.PLUGIN);
    }

    private void register(SitSeat seat) {
        byEntity.put(seat.getEntity().getUniqueId(), seat);
        if (!seat.isLocked()) {
            byBlock.computeIfAbsent(seat.getKey(), key -> new HashSet<>()).add(seat);
        }
        seatEntityIds.add(seat.getSeatEntity().getUniqueId());
    }

    private void unregister(SitSeat seat) {
        byEntity.remove(seat.getEntity().getUniqueId());
        removeFromBlock(seat);
        seatEntityIds.remove(seat.getSeatEntity().getUniqueId());
    }

    private void removeFromBlock(SitSeat seat) {
        Set<SitSeat> seats = byBlock.get(seat.getKey());
        if (seats != null) {
            seats.remove(seat);
            if (seats.isEmpty()) {
                byBlock.remove(seat.getKey());
            }
        }
    }

    private void showHint(LivingEntity entity) {
        if (entity instanceof Player player && settings.get().showHints()) {
            player.sendActionBar(Lang.get(Lang.Key.HINT_GET_UP, player));
        }
    }

    private void call(Event event) {
        plugin.getServer().getPluginManager().callEvent(event);
    }

    /** Fires the "before" event of a seat or pose start; returns true if it was cancelled. */
    private boolean callPreStart(LivingEntity entity, Block block, @Nullable PoseType pose) {
        if (pose != null) {
            PrePoseEvent event = new PrePoseEvent((Player) entity, block, pose);
            call(event);
            return event.isCancelled();
        }
        PreSitEvent event = new PreSitEvent(entity, block);
        call(event);
        return event.isCancelled();
    }

    private void callStarted(SitSeat seat) {
        call(seat.isPose() ? new PoseEvent(seat) : new SitEvent(seat));
    }

    /** Fires the "before" event of a stop; returns true if the stop must be abandoned. */
    private boolean callPreStop(SitSeat seat, StopReason reason) {
        if (seat.isPose()) {
            PrePoseStopEvent event = new PrePoseStopEvent(seat, reason);
            call(event);
            return reason.isCancellable() && event.isCancelled();
        }
        PreGetUpEvent event = new PreGetUpEvent(seat, reason);
        call(event);
        return reason.isCancellable() && event.isCancelled();
    }

    private void callStopped(SitSeat seat, StopReason reason) {
        call(seat.isPose() ? new PoseStopEvent(seat, reason) : new GetUpEvent(seat, reason));
    }

    private void tick() {
        tickCounter++;
        if (byEntity.isEmpty()) {
            return;
        }
        boolean validate = tickCounter % VALIDATE_INTERVAL_TICKS == 0;
        for (SitSeat seat : new ArrayList<>(byEntity.values())) {
            LivingEntity entity = seat.getEntity();
            StopReason failure = seat.isLocked() ? StopReason.RELEASE : StopReason.PLUGIN;
            if (!seat.getSeatEntity().isValid() || !entity.isValid()) {
                stop(seat, failure, entity.isValid());
                continue;
            }
            if (seat.isRotating()) {
                rotate(seat);
            }
            if (seat.isPose() && !effects.tick(seat, tickCounter)) {
                stop(seat, failure, true);
                continue;
            }
            if (validate && !seat.isLocked() && tickCounter >= seat.getGraceUntilTick()) {
                validateBlock(seat);
            }
        }
    }

    private void rotate(SitSeat seat) {
        float yaw = seat.getEntity().getLocation().getYaw();
        float seatYaw = seat.getSeatEntity().getLocation().getYaw();
        if (Math.abs(Angles.wrapDegrees(yaw - seatYaw)) > ROTATION_EPSILON_DEGREES) {
            seat.getSeatEntity().setRotation(yaw, 0.0f);
        }
    }

    private void validateBlock(SitSeat seat) {
        if (!settings.get().getUp().onBlockBreak()) {
            return;
        }
        BlockData current = seat.getBlock().getBlockData();
        if (!current.equals(seat.getSnapshot()) && !stop(seat, StopReason.BLOCK_BREAK, true)) {
            seat.setSnapshot(current);
        }
    }
}
