package net.dvmn2.dsitplugin;

import net.dvmn2.dsitplugin.api.PoseType;
import net.dvmn2.dsitplugin.model.PoseState;
import net.dvmn2.dsitplugin.model.SitSeat;
import net.dvmn2.dsitplugin.model.TwinSpec;
import net.dvmn2.dsitplugin.util.Angles;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Statistic;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Everything a pose does besides seating: replaces the real player by the twin for the viewers, applies the side effects
 * (rest reset, night skipping, snoring, nausea) and undoes them. Main thread only.
 */
public final class PoseEffects {

    private static final long TICKS_PER_DAY = 24000L;
    private static final long NIGHT_START_TICK = 12500L;
    private static final long NIGHT_END_TICK = 23500L;
    private static final long SNORE_INTERVAL_TICKS = 90L;
    private static final float SNORE_VOLUME = 1.5f;
    private static final float SNORE_PITCH = 0.5f;
    // A sound with a volume above 1 is heard up to 16 blocks times the volume away.
    private static final double SNORE_RANGE_PER_VOLUME_BLOCKS = 16.0;
    private static final int NAUSEA_DURATION_TICKS = 120;
    private static final int NAUSEA_AMPLIFIER = 2;
    private static final EquipmentSlot[] VISIBLE_SLOTS = {EquipmentSlot.HAND, EquipmentSlot.OFF_HAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final Map<EquipmentSlot, ItemStack> EMPTY_EQUIPMENT = createEmptyEquipment();

    private final Plugin plugin;
    private final Supplier<DSitSettings> settings;
    private final @Nullable TwinFactory factory;
    private boolean failureLogged;

    public PoseEffects(Plugin plugin, Supplier<DSitSettings> settings, @Nullable TwinFactory factory) {
        this.plugin = plugin;
        this.settings = settings;
        this.factory = factory;
    }

    /** Returns true if twins can be created, that is, PacketEvents is installed. */
    public boolean isAvailable() {
        return factory != null;
    }

    /**
     * Starts the effects of a pose and attaches the state to the seat.
     *
     * @return false if the twin could not be created; nothing was changed in that case
     */
    public boolean begin(SitSeat seat, Player player, Location seatPoint, double baseY) {
        PoseType type = seat.getPoseType();
        if (factory == null || type == null) {
            return false;
        }
        boolean glowing = player.isGlowing();
        BlockFace direction = Angles.cardinalOf(player.getLocation().getYaw());
        TwinSpec spec = new TwinSpec(player, type, seatPoint.getWorld(), seatPoint.getX(), baseY, seatPoint.getZ(),
                direction, glowing);
        Twin twin;
        try {
            twin = factory.create(spec);
        } catch (RuntimeException ex) {
            logFailure("Could not create the pose twin; is PacketEvents compatible?", ex);
            return false;
        }
        boolean lying = type == PoseType.LAY || type == PoseType.LEGS_UP;
        boolean ignoredChanged = false;
        DSitSettings.Pose config = settings.get().pose();
        if (lying && config.resetRest()) {
            player.setStatistic(Statistic.TIME_SINCE_REST, 0);
        }
        if (lying && config.skipNight() && !player.isSleepingIgnored()) {
            player.setSleepingIgnored(true);
            ignoredChanged = true;
        }
        PoseState state = new PoseState(twin, player.isInvisible(), glowing, ignoredChanged);
        player.setInvisible(true);
        if (glowing) {
            player.setGlowing(false);
        }
        seat.setPoseState(state);
        return true;
    }

    /**
     * Runs the per-tick work of a pose.
     *
     * @return false if the twin failed and the pose must be ended
     */
    public boolean tick(SitSeat seat, long tick) {
        PoseState state = seat.getPoseState();
        if (state == null || !(seat.getEntity() instanceof Player player)) {
            return true;
        }
        if (!player.isInvisible()) {
            player.setInvisible(true);
        }
        try {
            player.sendEquipmentChange(player, EMPTY_EQUIPMENT);
            state.getTwin().tick(tick);
        } catch (RuntimeException ex) {
            logFailure("The pose twin failed; ending the pose", ex);
            return false;
        }
        snore(seat, state, player, tick);
        return true;
    }

    /**
     * Moves the twin of a pose to a new supporting position.
     *
     * @return false if the twin failed and the pose must be ended
     */
    public boolean relocate(SitSeat seat, Location base) {
        PoseState state = seat.getPoseState();
        if (state == null) {
            return true;
        }
        try {
            state.getTwin().moveTo(base.getX(), base.getY(), base.getZ());
        } catch (RuntimeException ex) {
            logFailure("The pose twin failed to follow; ending the pose", ex);
            return false;
        }
        return true;
    }

    /** Releases the twin factory. Call after every pose ended. */
    public void close() {
        if (factory != null) {
            factory.close();
        }
    }

    /** Ends the effects of a pose and restores the player. */
    public void end(SitSeat seat) {
        PoseState state = seat.getPoseState();
        if (state == null) {
            return;
        }
        seat.setPoseState(null);
        try {
            state.getTwin().destroy();
        } catch (RuntimeException ex) {
            logFailure("Could not remove the pose twin", ex);
        }
        if (!(seat.getEntity() instanceof Player player) || !player.isOnline()) {
            return;
        }
        player.setInvisible(state.isInvisibleBefore());
        if (state.isGlowingBefore()) {
            player.setGlowing(true);
        }
        if (state.hasChangedSleepingIgnored()) {
            player.setSleepingIgnored(false);
        }
        player.sendEquipmentChange(player, realEquipment(player));
        if (seat.getPoseType() == PoseType.SPIN && settings.get().pose().spinNausea()) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, NAUSEA_DURATION_TICKS,
                    NAUSEA_AMPLIFIER));
        }
    }

    private void snore(SitSeat seat, PoseState state, Player player, long tick) {
        DSitSettings.Pose config = settings.get().pose();
        PoseType type = seat.getPoseType();
        if (!config.snoringSounds() || (type != PoseType.LAY && type != PoseType.LEGS_UP)) {
            return;
        }
        long time = Math.floorMod(player.getPlayerTime(), TICKS_PER_DAY);
        if (config.snoringNightOnly() && (time < NIGHT_START_TICK || time > NIGHT_END_TICK)) {
            return;
        }
        if (tick - state.getLastSnoreTick() < SNORE_INTERVAL_TICKS) {
            return;
        }
        state.setLastSnoreTick(tick);
        // Only the players who can see the sleeper hear the snoring, so a vanished player stays unheard.
        Location point = seat.getSeatLocation();
        double range = SNORE_RANGE_PER_VOLUME_BLOCKS * SNORE_VOLUME;
        for (Player listener : point.getWorld().getPlayers()) {
            if ((listener.equals(player) || listener.canSee(player))
                    && listener.getLocation().distanceSquared(point) <= range * range) {
                listener.playSound(point, Sound.ENTITY_FOX_SLEEP, SoundCategory.PLAYERS, SNORE_VOLUME, SNORE_PITCH);
            }
        }
    }

    /** Logs a twin failure with the stack trace the first time and briefly afterwards. */
    private void logFailure(String message, RuntimeException ex) {
        if (failureLogged) {
            plugin.getLogger().log(Level.FINE, message, ex);
            return;
        }
        failureLogged = true;
        plugin.getLogger().log(Level.SEVERE, message + " (further failures are logged at FINE level)", ex);
    }

    private static Map<EquipmentSlot, ItemStack> createEmptyEquipment() {
        Map<EquipmentSlot, ItemStack> items = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : VISIBLE_SLOTS) {
            items.put(slot, new ItemStack(Material.AIR));
        }
        return Collections.unmodifiableMap(items);
    }

    private static Map<EquipmentSlot, ItemStack> realEquipment(Player player) {
        PlayerInventory inventory = player.getInventory();
        Map<EquipmentSlot, ItemStack> items = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : VISIBLE_SLOTS) {
            items.put(slot, inventory.getItem(slot));
        }
        return items;
    }
}
