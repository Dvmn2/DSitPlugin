package net.dvmn2.dsitplugin.packet;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import io.github.retrooper.packetevents.util.SpigotReflectionUtil;
import net.dvmn2.dsitplugin.CeilingRenderer;
import net.dvmn2.dsitplugin.DSitSettings;
import net.dvmn2.dsitplugin.util.CrawlGeometry;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * Crawl ceiling made of a client-side closed shulker. Unlike a block, a shulker can sit at any height, so it
 * fits under partial ceilings and at any player scale. The entity exists only on the client of the crawling
 * player. This class is only loaded when PacketEvents is present. Main thread only.
 */
public final class ShulkerCeiling implements CeilingRenderer {

    private static final int META_FLAGS = 0;
    private static final int META_SILENT = 4;
    private static final int META_NO_GRAVITY = 5;
    private static final byte FLAG_INVISIBLE = 0x20;
    /** The shulker bottom is this far below the crouching hitbox top at scale 1, blocks. */
    private static final double MARGIN_BELOW_CROUCH_BLOCKS = 0.1;
    private static final double MOVE_EPSILON_BLOCKS = 1.0E-3;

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
        if (CrawlGeometry.hasRealCeiling(feet, scale)) {
            clear(player);
            return;
        }
        double crouchTop = feet.getY() + CrawlGeometry.CROUCH_HEIGHT_BLOCKS * scale;
        double bottom = crouchTop - MARGIN_BELOW_CROUCH_BLOCKS * scale;
        Ghost ghost = ghosts.get(player.getUniqueId());
        if (ghost == null) {
            spawn(player, feet.getX(), bottom, feet.getZ());
        } else if (ghost.moved(feet.getX(), bottom, feet.getZ())) {
            ghost.set(feet.getX(), bottom, feet.getZ());
            Packets.send(player, new WrapperPlayServerEntityTeleport(ghost.id, new Vector3d(ghost.x, ghost.y, ghost.z),
                    0.0f, 0.0f, false));
        }
    }

    @Override
    public void clear(Player player) {
        Ghost ghost = ghosts.remove(player.getUniqueId());
        if (ghost != null && player.isOnline()) {
            Packets.send(player, new WrapperPlayServerDestroyEntities(ghost.id));
        }
    }

    private void spawn(Player player, double x, double y, double z) {
        Ghost ghost = new Ghost(SpigotReflectionUtil.generateEntityId());
        ghost.set(x, y, z);
        ghosts.put(player.getUniqueId(), ghost);
        Packets.send(player, new WrapperPlayServerSpawnEntity(ghost.id, Optional.of(UUID.randomUUID()),
                EntityTypes.SHULKER, new Vector3d(x, y, z), 0.0f, 0.0f, 0.0f, 0, Optional.of(new Vector3d(0, 0, 0))));
        Packets.send(player, new WrapperPlayServerEntityMetadata(ghost.id, List.of(
                new EntityData<>(META_FLAGS, EntityDataTypes.BYTE, flagsOf(settings.get().crawl().debugShowCeiling())),
                new EntityData<>(META_SILENT, EntityDataTypes.BOOLEAN, true),
                new EntityData<>(META_NO_GRAVITY, EntityDataTypes.BOOLEAN, true))));
    }

    private static byte flagsOf(boolean visible) {
        return visible ? 0 : FLAG_INVISIBLE;
    }

    /** Last position sent to the client. */
    private static final class Ghost {

        private final int id;
        private double x;
        private double y;
        private double z;

        Ghost(int id) {
            this.id = id;
        }

        void set(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        boolean moved(double newX, double newY, double newZ) {
            return Math.abs(newX - x) > MOVE_EPSILON_BLOCKS || Math.abs(newY - y) > MOVE_EPSILON_BLOCKS
                    || Math.abs(newZ - z) > MOVE_EPSILON_BLOCKS;
        }
    }
}
