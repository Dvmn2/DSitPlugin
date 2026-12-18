package net.dvmn2.dsitplugin.packet;

import com.destroystokyo.paper.ClientOption;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.github.retrooper.packetevents.protocol.attribute.Attributes;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.pose.EntityPose;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.TextureProperty;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityAnimation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityStatus;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoRemove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAttributes;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import io.github.retrooper.packetevents.util.SpigotReflectionUtil;
import net.dvmn2.dsitplugin.Twin;
import net.dvmn2.dsitplugin.api.PoseType;
import net.dvmn2.dsitplugin.model.TwinSpec;
import net.dvmn2.dsitplugin.util.Angles;
import net.dvmn2.dsitplugin.util.CrawlGeometry;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffectType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The copy of a posing player that exists only in packets. The real player stays on the server in a seat; the
 * viewers do not get it (see {@link RealPlayerFilter}) and see this twin in the pose instead. This class is only loaded when PacketEvents is
 * present. Main thread only.
 */
final class PacketTwin implements Twin {

    // Entity metadata indices of Minecraft 1.21.11. Keep them in one place: they shift between versions.
    private static final int META_FLAGS = 0;
    private static final int META_POSE = 6;
    private static final int META_HAND_STATES = 8;
    private static final int META_SLEEPING_POSITION = 14;
    // Index 15 (main hand) is not sent: since 1.21.9 it has its own HUMANOID_ARM type, and a byte there makes the
    // client disconnect with an "Invalid entity data item type" error. The twin always holds items in the right hand.
    private static final int META_SKIN_PARTS = 16;

    // Armor stand metadata, used for the vehicle of LEGS_UP (a marker armor stand has no size).
    private static final int META_ARMOR_STAND_FLAGS = 15;
    private static final byte ARMOR_STAND_MARKER = 0x10;

    private static final byte FLAG_INVISIBLE = 0x20;
    private static final byte FLAG_GLOWING = 0x40;
    private static final byte HAND_STATE_SPIN_ATTACK = 0x04;
    private static final int DAMAGE_STATUS = 2;

    private static final double LAY_OFFSET_BLOCKS = 0.1125;
    private static final double BELLYFLOP_OFFSET_BLOCKS = -0.19;
    private static final double FLOOR_CORRECTION_BLOCKS = 3.0 / 512.0;
    private static final float HEAD_LIMIT_DEGREES = 45.0f;
    private static final float SPIN_PITCH_DEGREES = -90.0f;
    private static final float STEPS_PER_TURN = 256.0f;
    private static final float DEGREES_PER_TURN = 360.0f;
    private static final long POSE_RESEND_FIRST_TICKS = 1L;
    private static final long RESEND_FIRST_TICKS = 2L;
    private static final long POSE_RESEND_SECOND_TICKS = 3L;
    private static final long RESEND_SECOND_TICKS = 4L;
    private static final double CHUNK_BLOCKS = 16.0;
    private static final int CHUNK_SHIFT = 4;
    // The fake bed of a lying twin must stay in a chunk the viewer has loaded, so a twin that moved farther than
    // this from its bed column is shown again around a new bed. Blocks.
    private static final double BED_REBASE_DISTANCE_BLOCKS = 8.0;
    // The appearance (equipment, skin layers, invisibility) changes rarely, so it is checked every few ticks.
    // The viewers (a player may vanish or leave) the rotation and the position resends are handled per tick.
    private static final long SLOW_UPDATE_INTERVAL_TICKS = 5L;

    private final Plugin plugin;
    private final Player player;
    private final int realId;
    private final RealPlayerFilter filter;
    private final PoseType type;
    private final World world;
    private final Location seatLocation;
    private final BlockFace direction;
    private final boolean glowing;
    private final double scale;
    private double twinY;
    private double vehicleY;
    private final float bodyYaw;
    private final float vehicleYaw;
    private final float headReferenceYaw;
    private final double radiusSquared;
    private final int twinId = SpigotReflectionUtil.generateEntityId();
    private final UUID twinUuid = UUID.randomUUID();
    private final int vehicleId = SpigotReflectionUtil.generateEntityId();
    private final UUID vehicleUuid = UUID.randomUUID();
    private final Bed bedData;
    private final Map<UUID, Long> shown = new HashMap<>();
    private final ItemStack[] lastEquipment = new ItemStack[6];
    private Location bedLocation;
    private long clock;
    private long lastShownClock;
    private int lastHeadStep = Integer.MIN_VALUE;
    private int lastPitchStep = Integer.MIN_VALUE;
    private int lastSkinParts = -1;
    private boolean lastInvisible;
    private boolean destroyed;

    PacketTwin(Plugin plugin, TwinSpec spec, RealPlayerFilter filter) {
        this.plugin = plugin;
        this.filter = filter;
        this.player = spec.player();
        this.realId = player.getEntityId();
        this.type = spec.type();
        this.world = spec.world();
        this.direction = spec.direction();
        this.glowing = spec.glowing();
        this.scale = CrawlGeometry.scaleOf(player);
        this.seatLocation = new Location(world, spec.x(), spec.baseY(), spec.z());
        this.twinY = twinHeight(spec.baseY());
        // A sleeping rider has no vehicle attachment offset (unlike a standing one, 0.6 x scale), so it hangs at the
        // vehicle's position and the vehicle is placed exactly where the lying body must be.
        this.vehicleY = twinY;
        this.bodyYaw = type == PoseType.SPIN ? 0.0f : Angles.yawOf(direction);
        this.vehicleYaw = vehicleYawOf(direction);
        // A rider's head is measured from the vehicle's yaw, not from the bed axis.
        this.headReferenceYaw = type == PoseType.LEGS_UP ? vehicleYaw : bodyYaw;
        double radius = world.getSimulationDistance() * CHUNK_BLOCKS;
        this.radiusSquared = radius * radius;
        this.bedLocation = bedColumnOf(spec.x(), spec.z());
        this.bedData = (Bed) Material.WHITE_BED.createBlockData();
        bedData.setPart(Bed.Part.HEAD);
        bedData.setFacing(direction.getOppositeFace());
        this.lastInvisible = player.hasPotionEffect(PotionEffectType.INVISIBILITY);
        this.lastSkinParts = skinParts();
        ItemStack[] items = currentItems(player.getInventory());
        for (int i = 0; i < items.length; i++) {
            lastEquipment[i] = items[i] == null ? null : items[i].clone();
        }
        syncViewers();
    }

    @Override
    public void tick(long tick) {
        if (destroyed) {
            return;
        }
        clock++;
        boolean slowUpdate = clock % SLOW_UPDATE_INTERVAL_TICKS == 0;
        syncViewers();
        updateRotation();
        if (slowUpdate) {
            updateAppearance();
        }
        resendPositions();
    }

    @Override
    public void moveTo(double x, double baseY, double z) {
        if (destroyed || (x == seatLocation.getX() && baseY == seatLocation.getY() && z == seatLocation.getZ())) {
            return;
        }
        seatLocation.setX(x);
        seatLocation.setY(baseY);
        seatLocation.setZ(z);
        twinY = twinHeight(baseY);
        vehicleY = twinY;
        if (isSleeping() && isFarFromBed()) {
            rebase();
            return;
        }
        for (UUID id : shown.keySet()) {
            Player viewer = Bukkit.getPlayer(id);
            if (viewer != null) {
                sendPosition(viewer);
            }
        }
        // A teleport does not carry the head angle, so the next tick sends it again.
        lastHeadStep = Integer.MIN_VALUE;
        lastPitchStep = Integer.MIN_VALUE;
    }

    @Override
    public void showDamage() {
        broadcast(() -> new WrapperPlayServerEntityStatus(twinId, DAMAGE_STATUS));
    }

    @Override
    public void showSwing(boolean mainHand) {
        WrapperPlayServerEntityAnimation.EntityAnimationType animation = mainHand
                ? WrapperPlayServerEntityAnimation.EntityAnimationType.SWING_MAIN_ARM
                : WrapperPlayServerEntityAnimation.EntityAnimationType.SWING_OFF_HAND;
        broadcast(() -> new WrapperPlayServerEntityAnimation(twinId, animation));
    }

    @Override
    public void destroy() {
        destroyed = true;
        for (UUID id : new ArrayList<>(shown.keySet())) {
            Player viewer = Bukkit.getPlayer(id);
            if (viewer != null) {
                hide(viewer);
            }
        }
        shown.clear();
        filter.clear(realId);
    }

    private double twinHeight(double base) {
        return switch (type) {
            case LAY, LEGS_UP -> base + (LAY_OFFSET_BLOCKS + FLOOR_CORRECTION_BLOCKS) * scale;
            case BELLYFLOP -> base + (BELLYFLOP_OFFSET_BLOCKS + FLOOR_CORRECTION_BLOCKS) * scale;
            case SPIN -> base;
        };
    }

    private Location bedColumnOf(double x, double z) {
        return new Location(world, Math.floor(x), world.getMinHeight(), Math.floor(z));
    }

    private boolean isFarFromBed() {
        double dx = seatLocation.getX() - (bedLocation.getX() + 0.5);
        double dz = seatLocation.getZ() - (bedLocation.getZ() + 0.5);
        return dx * dx + dz * dz > BED_REBASE_DISTANCE_BLOCKS * BED_REBASE_DISTANCE_BLOCKS;
    }

    /** Hides the twin from everyone, puts the bed under the new position and shows the twin again. */
    private void rebase() {
        for (UUID id : new ArrayList<>(shown.keySet())) {
            Player viewer = Bukkit.getPlayer(id);
            if (viewer != null) {
                hide(viewer);
            }
        }
        shown.clear();
        bedLocation = bedColumnOf(seatLocation.getX(), seatLocation.getZ());
        syncViewers();
    }

    private static float vehicleYawOf(BlockFace face) {
        return switch (face) {
            case WEST -> 180.0f;
            case EAST -> 0.0f;
            case NORTH -> 90.0f;
            default -> 270.0f;
        };
    }

    private boolean isSleeping() {
        return type == PoseType.LAY || type == PoseType.LEGS_UP;
    }

    // ---------- viewers ----------

    private void syncViewers() {
        for (Player candidate : world.getPlayers()) {
            if (!shown.containsKey(candidate.getUniqueId()) && isEligible(candidate)) {
                show(candidate);
            }
        }
        for (UUID id : new ArrayList<>(shown.keySet())) {
            Player viewer = Bukkit.getPlayer(id);
            if (viewer == null) {
                shown.remove(id);
                filter.remove(realId, id);
            } else if (!isStillEligible(viewer)) {
                hide(viewer);
            }
        }
    }

    private boolean isEligible(Player candidate) {
        return candidate.equals(player) || (candidate.canSee(player) && isInRange(candidate));
    }

    /** A viewer keeps the twin only while it can see the player (vanish) and is in range. */
    private boolean isStillEligible(Player viewer) {
        return viewer.equals(player) || (viewer.canSee(player) && isInRange(viewer));
    }

    private boolean isInRange(Player viewer) {
        return viewer.getWorld().equals(world) && viewer.getLocation().distanceSquared(seatLocation) <= radiusSquared;
    }

    private void show(Player viewer) {
        if (isSleeping()) {
            viewer.sendBlockChange(bedLocation, bedData);
        }
        UserProfile profile = new UserProfile(twinUuid, player.getName(), textures());
        WrapperPlayServerPlayerInfoUpdate.PlayerInfo info = new WrapperPlayServerPlayerInfoUpdate.PlayerInfo(
                profile, false, 0, GameMode.SURVIVAL, null, null);
        Packets.send(viewer, new WrapperPlayServerPlayerInfoUpdate(WrapperPlayServerPlayerInfoUpdate.Action.ADD_PLAYER,
                List.of(info)));
        if (type == PoseType.LEGS_UP) {
            Packets.send(viewer, spawnPacket(vehicleId, vehicleUuid, EntityTypes.ARMOR_STAND, vehicleY, 0.0f,
                    vehicleYaw, 0.0f));
            Packets.send(viewer, new WrapperPlayServerEntityMetadata(vehicleId, List.of(
                    new EntityData<>(META_FLAGS, EntityDataTypes.BYTE, FLAG_INVISIBLE),
                    new EntityData<>(META_ARMOR_STAND_FLAGS, EntityDataTypes.BYTE, ARMOR_STAND_MARKER))));
        }
        Packets.send(viewer, spawnPacket(twinId, twinUuid, EntityTypes.PLAYER, twinY, initialPitch(),
                headReferenceYaw, headReferenceYaw));
        Packets.send(viewer, new WrapperPlayServerEntityMetadata(twinId, initialMetadata()));
        Packets.send(viewer, new WrapperPlayServerUpdateAttributes(twinId, List.of(
                new WrapperPlayServerUpdateAttributes.Property(Attributes.SCALE, scale, new ArrayList<>()))));
        Packets.send(viewer, new WrapperPlayServerEntityEquipment(twinId, equipment()));
        if (type == PoseType.LEGS_UP) {
            Packets.send(viewer, new WrapperPlayServerSetPassengers(vehicleId, new int[] {twinId}));
        }
        if (!viewer.equals(player)) {
            conceal(viewer);
        }
        shown.put(viewer.getUniqueId(), clock);
        lastShownClock = clock;
    }

    private void hide(Player viewer) {
        shown.remove(viewer.getUniqueId());
        Packets.send(viewer, new WrapperPlayServerPlayerInfoRemove(twinUuid));
        if (type == PoseType.LEGS_UP) {
            Packets.send(viewer, new WrapperPlayServerDestroyEntities(twinId, vehicleId));
        } else {
            Packets.send(viewer, new WrapperPlayServerDestroyEntities(twinId));
        }
        if (isSleeping() && viewer.getWorld().equals(world) && isBedChunkLoaded()) {
            viewer.sendBlockChange(bedLocation, bedLocation.getBlock().getBlockData());
        }
        if (!viewer.equals(player)) {
            reveal(viewer);
        }
    }

    /** Removes the real player from the viewer's client and keeps the server from sending it again. */
    private void conceal(Player viewer) {
        filter.add(realId, viewer.getUniqueId());
        Packets.send(viewer, new WrapperPlayServerDestroyEntities(realId));
    }

    /**
     * Lets the viewer get the real player again. The server never noticed the concealment, so it has to be made to
     * spawn the entity anew: hiding and showing it in the same tick does that. This needs the plugin to be enabled;
     * while it is being disabled the viewer gets the real player when it comes into range again.
     */
    private void reveal(Player viewer) {
        filter.remove(realId, viewer.getUniqueId());
        if (plugin.isEnabled() && viewer.isOnline()) {
            viewer.hideEntity(plugin, player);
            viewer.showEntity(plugin, player);
        }
    }

    /** Reading a block of an unloaded chunk would load it, so a bed that is left behind is not restored then. */
    private boolean isBedChunkLoaded() {
        return world.isChunkLoaded(bedLocation.getBlockX() >> CHUNK_SHIFT, bedLocation.getBlockZ() >> CHUNK_SHIFT);
    }

    private void broadcast(Supplier<PacketWrapper<?>> packet) {
        for (UUID id : shown.keySet()) {
            Player viewer = Bukkit.getPlayer(id);
            if (viewer != null) {
                Packets.send(viewer, packet.get());
            }
        }
    }

    // ---------- packets ----------

    private WrapperPlayServerSpawnEntity spawnPacket(int id, UUID uuid, EntityType entityType,
                                                     double y, float pitch, float yaw, float headYaw) {
        return new WrapperPlayServerSpawnEntity(id, Optional.of(uuid), entityType,
                new Vector3d(seatLocation.getX(), y, seatLocation.getZ()), pitch, yaw, headYaw, 0,
                Optional.of(new Vector3d(0.0, 0.0, 0.0)));
    }

    private List<TextureProperty> textures() {
        List<TextureProperty> textures = new ArrayList<>();
        for (ProfileProperty property : player.getPlayerProfile().getProperties()) {
            textures.add(new TextureProperty(property.getName(), property.getValue(), property.getSignature()));
        }
        return textures;
    }

    private List<EntityData<?>> initialMetadata() {
        List<EntityData<?>> data = new ArrayList<>();
        data.add(new EntityData<>(META_FLAGS, EntityDataTypes.BYTE, flags()));
        data.add(new EntityData<>(META_POSE, EntityDataTypes.ENTITY_POSE, poseOf(type)));
        if (isSleeping()) {
            data.add(new EntityData<>(META_SLEEPING_POSITION, EntityDataTypes.OPTIONAL_BLOCK_POSITION,
                    Optional.of(new Vector3i(bedLocation.getBlockX(), bedLocation.getBlockY(),
                            bedLocation.getBlockZ()))));
        }
        if (type == PoseType.SPIN) {
            data.add(new EntityData<>(META_HAND_STATES, EntityDataTypes.BYTE, HAND_STATE_SPIN_ATTACK));
        }
        data.add(new EntityData<>(META_SKIN_PARTS, EntityDataTypes.BYTE, (byte) skinParts()));
        return data;
    }

    private static EntityPose poseOf(PoseType type) {
        return switch (type) {
            case LAY, LEGS_UP -> EntityPose.SLEEPING;
            case BELLYFLOP -> EntityPose.SWIMMING;
            case SPIN -> EntityPose.SPIN_ATTACK;
        };
    }

    private byte flags() {
        byte flags = 0;
        if (player.hasPotionEffect(PotionEffectType.INVISIBILITY)) {
            flags |= FLAG_INVISIBLE;
        }
        if (glowing) {
            flags |= FLAG_GLOWING;
        }
        return flags;
    }

    private int skinParts() {
        return player.getClientOption(ClientOption.SKIN_PARTS).getRaw();
    }

    private float initialPitch() {
        return switch (type) {
            case SPIN -> SPIN_PITCH_DEGREES;
            case BELLYFLOP -> 0.0f;
            default -> player.getLocation().getPitch();
        };
    }

    private List<Equipment> equipment() {
        PlayerInventory inventory = player.getInventory();
        ItemStack[] items = currentItems(inventory);
        List<Equipment> list = new ArrayList<>();
        EquipmentSlot[] slots = {EquipmentSlot.MAIN_HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HELMET,
                EquipmentSlot.CHEST_PLATE, EquipmentSlot.LEGGINGS, EquipmentSlot.BOOTS};
        for (int i = 0; i < slots.length; i++) {
            list.add(new Equipment(slots[i], convert(items[i])));
        }
        return list;
    }

    private static ItemStack[] currentItems(PlayerInventory inventory) {
        return new ItemStack[] {inventory.getItemInMainHand(), inventory.getItemInOffHand(), inventory.getHelmet(),
                inventory.getChestplate(), inventory.getLeggings(), inventory.getBoots()};
    }

    private static com.github.retrooper.packetevents.protocol.item.ItemStack convert(@Nullable ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return com.github.retrooper.packetevents.protocol.item.ItemStack.EMPTY;
        }
        return SpigotConversionUtil.fromBukkitItemStack(item);
    }

    // ---------- per-tick updates ----------

    private void updateRotation() {
        if (type == PoseType.SPIN) {
            return;
        }
        Location look = player.getLocation();
        float head;
        float pitch;
        float bodyForPacket;
        if (type == PoseType.BELLYFLOP) {
            head = look.getYaw();
            pitch = 0.0f;
            bodyForPacket = look.getYaw();
        } else {
            float relative = Angles.wrapDegrees(look.getYaw() - bodyYaw);
            head = headReferenceYaw + Math.max(-HEAD_LIMIT_DEGREES, Math.min(HEAD_LIMIT_DEGREES, relative));
            pitch = look.getPitch();
            bodyForPacket = headReferenceYaw;
        }
        int headStep = Math.round(head * STEPS_PER_TURN / DEGREES_PER_TURN);
        int pitchStep = Math.round(pitch * STEPS_PER_TURN / DEGREES_PER_TURN);
        if (headStep == lastHeadStep && pitchStep == lastPitchStep) {
            return;
        }
        lastHeadStep = headStep;
        lastPitchStep = pitchStep;
        broadcast(() -> new WrapperPlayServerEntityRotation(twinId, bodyForPacket, pitch, true));
        broadcast(() -> new WrapperPlayServerEntityHeadLook(twinId, head));
    }

    private void updateAppearance() {
        ItemStack[] items = currentItems(player.getInventory());
        boolean equipmentChanged = false;
        for (int i = 0; i < items.length; i++) {
            if (!Objects.equals(items[i], lastEquipment[i])) {
                equipmentChanged = true;
                lastEquipment[i] = items[i] == null ? null : items[i].clone();
            }
        }
        if (equipmentChanged) {
            broadcast(() -> new WrapperPlayServerEntityEquipment(twinId, equipment()));
        }
        int skin = skinParts();
        boolean invisible = player.hasPotionEffect(PotionEffectType.INVISIBILITY);
        if (skin != lastSkinParts || invisible != lastInvisible) {
            lastSkinParts = skin;
            lastInvisible = invisible;
            broadcast(() -> new WrapperPlayServerEntityMetadata(twinId, List.of(
                    new EntityData<>(META_FLAGS, EntityDataTypes.BYTE, flags()),
                    new EntityData<>(META_SKIN_PARTS, EntityDataTypes.BYTE, (byte) skin))));
        }
    }

    /**
     * A client places a sleeping entity at the bed position right after spawn, and resets the pose of an entity
     * that starts riding. So the position is sent again twice, and for LEGS_UP the pose is sent again after the
     * entity was put on its vehicle.
     */
    private void resendPositions() {
        if (!isSleeping() || clock - lastShownClock > RESEND_SECOND_TICKS) {
            return;
        }
        for (Map.Entry<UUID, Long> entry : shown.entrySet()) {
            long age = clock - entry.getValue();
            Player viewer = Bukkit.getPlayer(entry.getKey());
            if (viewer == null) {
                continue;
            }
            if (type == PoseType.LEGS_UP && (age == POSE_RESEND_FIRST_TICKS || age == POSE_RESEND_SECOND_TICKS)) {
                Packets.send(viewer, new WrapperPlayServerEntityMetadata(twinId, poseMetadata()));
            }
            if (age == RESEND_FIRST_TICKS || age == RESEND_SECOND_TICKS) {
                sendPosition(viewer);
            }
        }
    }

    /** Teleports the twin (and the vehicle of LEGS_UP) to the current position for one viewer. */
    private void sendPosition(Player viewer) {
        if (type == PoseType.LEGS_UP) {
            Packets.send(viewer, new WrapperPlayServerEntityTeleport(vehicleId,
                    new Vector3d(seatLocation.getX(), vehicleY, seatLocation.getZ()), vehicleYaw, 0.0f, false));
        }
        Packets.send(viewer, new WrapperPlayServerEntityTeleport(twinId,
                new Vector3d(seatLocation.getX(), twinY, seatLocation.getZ()), positionYaw(), initialPitch(),
                false));
    }

    private float positionYaw() {
        return type == PoseType.BELLYFLOP ? player.getLocation().getYaw() : headReferenceYaw;
    }

    private List<EntityData<?>> poseMetadata() {
        List<EntityData<?>> data = new ArrayList<>();
        data.add(new EntityData<>(META_POSE, EntityDataTypes.ENTITY_POSE, poseOf(type)));
        data.add(new EntityData<>(META_SLEEPING_POSITION, EntityDataTypes.OPTIONAL_BLOCK_POSITION,
                Optional.of(new Vector3i(bedLocation.getBlockX(), bedLocation.getBlockY(), bedLocation.getBlockZ()))));
        return data;
    }
}
