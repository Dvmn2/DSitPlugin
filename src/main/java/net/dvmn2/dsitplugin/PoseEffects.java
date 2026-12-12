package net.dvmn2.dsitplugin;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.logging.Level;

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

/**
 * Everything a pose does besides seating: hides the real player, shows the twin, applies the side effects
 * (rest reset, night skipping, snoring, nausea) and undoes them. Main thread only.
 */
public final class PoseEffects {

    private static final long TICKS_PER_DAY = 24000L;
    private static final long NIGHT_START_TICK = 12500L;
    private static final long NIGHT_END_TICK = 23500L;
    private static final long SNORE_INTERVAL_TICKS = 90L;
    private static final float SNORE_VOLUME = 1.5f;
    private static final float SNORE_PITCH = 0.5f;
    private static final int NAUSEA_DURATION_TICKS = 120;
    private static final int NAUSEA_AMPLIFIER = 2;

    private final Plugin plugin;
    private final Supplier<DSitSettings> settings;
    private final @Nullable TwinFactory factory;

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
            plugin.getLogger().log(Level.SEVERE, "Could not create the pose twin; is PacketEvents compatible?", ex);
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

    /** Runs the per-tick work of a pose. */
    public void tick(SitSeat seat, long tick) {
        PoseState state = seat.poseState();
        if (state == null || !(seat.getEntity() instanceof Player player)) {
            return;
        }
        if (!player.isInvisible()) {
            player.setInvisible(true);
        }
        player.sendEquipmentChange(player, emptyEquipment());
        state.twin().tick(tick);
        snore(seat, state, player, tick);
    }

    /** Ends the effects of a pose and restores the player. */
    public void end(SitSeat seat) {
        PoseState state = seat.poseState();
        if (state == null) {
            return;
        }
        seat.setPoseState(null);
        state.twin().destroy();
        if (!(seat.getEntity() instanceof Player player) || !player.isOnline()) {
            return;
        }
        player.setInvisible(state.wasInvisible());
        if (state.wasGlowing()) {
            player.setGlowing(true);
        }
        if (state.sleepingIgnoredChanged()) {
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
        if (time % SNORE_INTERVAL_TICKS != 0 || tick - state.lastSnoreTick() < SNORE_INTERVAL_TICKS) {
            return;
        }
        state.setLastSnoreTick(tick);
        Location point = seat.getSeatLocation();
        point.getWorld().playSound(point, Sound.ENTITY_FOX_SLEEP, SoundCategory.PLAYERS, SNORE_VOLUME, SNORE_PITCH);
    }

    private static Map<EquipmentSlot, ItemStack> emptyEquipment() {
        Map<EquipmentSlot, ItemStack> items = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : visibleSlots()) {
            items.put(slot, new ItemStack(Material.AIR));
        }
        return items;
    }

    private static Map<EquipmentSlot, ItemStack> realEquipment(Player player) {
        PlayerInventory inventory = player.getInventory();
        Map<EquipmentSlot, ItemStack> items = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : visibleSlots()) {
            items.put(slot, inventory.getItem(slot));
        }
        return items;
    }

    private static EquipmentSlot[] visibleSlots() {
        return new EquipmentSlot[] {EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD,
                EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    }
}
