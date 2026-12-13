package net.dvmn2.dsitplugin.packet;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.world.BlockFace;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import io.github.retrooper.packetevents.util.SpigotReflectionUtil;
import net.dvmn2.dsitplugin.CeilingRenderer;
import net.dvmn2.dsitplugin.DSitSettings;
import net.dvmn2.dsitplugin.util.CrawlGeometry;
import net.dvmn2.dsitplugin.util.SeatGeometry;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Crawl ceiling made of a client-side closed shulker. The client snaps a shulker to the block grid (Y to whole
 * blocks, X and Z to the block centre), so a fractional height cannot be sent as a position. Instead the shulker
 * hangs from the top face of a whole block and its lid opens downwards: the lid extends the hitbox down by
 * 0.25 * (1 - cos(pi * peek)) blocks, up to 0.5. This class is only loaded when PacketEvents is present. Main
 * thread only.
 */
public final class ShulkerCeiling implements CeilingRenderer {

    // Entity metadata indices of a shulker in Minecraft 1.21.11.
    private static final int META_FLAGS = 0;
    private static final int META_SILENT = 4;
    private static final int META_NO_GRAVITY = 5;
    private static final int META_ATTACH_FACE = 16;
    private static final int META_PEEK = 17;

    private static final byte FLAG_INVISIBLE = 0x20;
    private static final double SWIM_CLEARANCE_BLOCKS = 0.01;
    private static final double CROUCH_OVERLAP_BLOCKS = 0.02;
    private static final double MAX_LID_EXTENSION_BLOCKS = 0.5;
    private static final double LID_EXTENSION_FACTOR = 4.0;
    private static final int MAX_RAW_PEEK = 100;

    private final Supplier<DSitSettings> settings;
    private final Map<UUID, Ghost> ghosts = new HashMap<>();

    private ShulkerCeiling(Supplier<DSitSettings> settings) {
        this.settings = settings;
    }

    /** Creates the renderer. */
    public static CeilingRenderer create(Supplier<DSitSettings> settings) {
        return new ShulkerCeiling(settings);
    }

    @Override
    public void update(Player player, Location feet, double scale) {
        Plan plan = CrawlGeometry.hasRealCeiling(feet, scale) ? null : plan(feet.getY(), scale);
        if (plan == null) {
            clear(player);
            return;
        }
        int blockX = feet.getBlockX();
        int blockZ = feet.getBlockZ();
        Ghost ghost = ghosts.get(player.getUniqueId());
        if (ghost == null) {
            spawn(player, blockX, plan, blockZ);
            return;
        }
        boolean moved = ghost.blockX != blockX || ghost.y != plan.y() || ghost.blockZ != blockZ;
        boolean lidChanged = ghost.peek != plan.peek();
        if (moved) {
            Packets.send(player, new WrapperPlayServerEntityTeleport(ghost.id,
                    new Vector3d(centreOf(blockX), plan.y(), centreOf(blockZ)), 0.0f, 0.0f, false));
        }
        if (lidChanged) {
            Packets.send(player, new WrapperPlayServerEntityMetadata(ghost.id, List.of(
                    new EntityData<>(META_PEEK, EntityDataTypes.BYTE, (byte) plan.peek()))));
        }
        ghost.set(blockX, plan.y(), blockZ, plan.peek());
    }

    @Override
    public void clear(Player player) {
        Ghost ghost = ghosts.remove(player.getUniqueId());
        if (ghost != null && player.isOnline()) {
            Packets.send(player, new WrapperPlayServerDestroyEntities(ghost.id));
        }
    }

    /**
     * Chooses the whole block height of the shulker and the lid opening so that its bottom lies above the swimming
     * hitbox and below the crouching hitbox top.
     *
     * @return the plan, or null if even a fully open lid cannot reach the range
     */
    private static @Nullable Plan plan(double feetY, double scale) {
        double low = feetY + CrawlGeometry.SWIM_HEIGHT_BLOCKS * scale + SWIM_CLEARANCE_BLOCKS;
        double high = feetY + CrawlGeometry.CROUCH_HEIGHT_BLOCKS * scale - CROUCH_OVERLAP_BLOCKS * scale;
        int y = (int) Math.ceil(low);
        if (y <= high) {
            return new Plan(y, 0);
        }
        double extension = y - high;
        if (extension > MAX_LID_EXTENSION_BLOCKS) {
            return null;
        }
        double progress = Math.acos(1.0 - LID_EXTENSION_FACTOR * extension) / Math.PI;
        return new Plan(y, (int) Math.round(progress * MAX_RAW_PEEK));
    }

    private void spawn(Player player, int blockX, Plan plan, int blockZ) {
        Ghost ghost = new Ghost(SpigotReflectionUtil.generateEntityId());
        ghost.set(blockX, plan.y(), blockZ, plan.peek());
        ghosts.put(player.getUniqueId(), ghost);
        Packets.send(player, new WrapperPlayServerSpawnEntity(ghost.id, Optional.of(UUID.randomUUID()),
                EntityTypes.SHULKER, new Vector3d(centreOf(blockX), plan.y(), centreOf(blockZ)),
                0.0f, 0.0f, 0.0f, 0, Optional.of(new Vector3d(0, 0, 0))));
        Packets.send(player, new WrapperPlayServerEntityMetadata(ghost.id, List.of(
                new EntityData<>(META_FLAGS, EntityDataTypes.BYTE, flagsOf(settings.get().crawl().debugShowCeiling())),
                new EntityData<>(META_SILENT, EntityDataTypes.BOOLEAN, true),
                new EntityData<>(META_NO_GRAVITY, EntityDataTypes.BOOLEAN, true),
                new EntityData<>(META_ATTACH_FACE, EntityDataTypes.BLOCK_FACE, BlockFace.UP),
                new EntityData<>(META_PEEK, EntityDataTypes.BYTE, (byte) plan.peek()))));
    }

    private static byte flagsOf(boolean visible) {
        return visible ? 0 : FLAG_INVISIBLE;
    }

    /** Whole block height of the shulker and the raw lid opening, 0 to 100. */
    private static double centreOf(int block) {
        return block + SeatGeometry.BLOCK_CENTER;
    }

    private record Plan(int y, int peek) {
    }

    /** What the client currently has. */
    private static final class Ghost {

        private final int id;
        private int blockX;
        private int y;
        private int blockZ;
        private int peek;

        Ghost(int id) {
            this.id = id;
        }

        void set(int blockX, int y, int blockZ, int peek) {
            this.blockX = blockX;
            this.y = y;
            this.blockZ = blockZ;
            this.peek = peek;
        }
    }
}
