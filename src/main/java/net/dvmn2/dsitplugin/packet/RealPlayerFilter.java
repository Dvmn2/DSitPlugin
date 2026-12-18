package net.dvmn2.dsitplugin.packet;

import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps the real player of a pose away from the viewers who see its twin: the spawn packet of the real entity is
 * dropped for them. The server keeps believing the viewer tracks the entity, so Bukkit visibility
 * ({@code Player#canSee}) stays truthful for every plugin that looks at it (voice chat, chat, vanish).
 *
 * <p>Written from the main thread, read from the network threads: the maps are concurrent and every change is atomic.
 * Only loaded when PacketEvents is present.
 */
final class RealPlayerFilter implements PacketListener {

    private final Map<Integer, Set<UUID>> concealed = new ConcurrentHashMap<>();

    /** Starts dropping the spawn packets of the entity for the viewer. */
    void add(int entityId, UUID viewer) {
        concealed.compute(entityId, (id, viewers) -> {
            Set<UUID> result = viewers == null ? ConcurrentHashMap.newKeySet() : viewers;
            result.add(viewer);
            return result;
        });
    }

    /** Lets the spawn packets of the entity reach the viewer again. */
    void remove(int entityId, UUID viewer) {
        concealed.computeIfPresent(entityId, (id, viewers) -> {
            viewers.remove(viewer);
            return viewers.isEmpty() ? null : viewers;
        });
    }

    /** Forgets every viewer of the entity. */
    void clear(int entityId) {
        concealed.remove(entityId);
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (concealed.isEmpty() || event.getPacketType() != PacketType.Play.Server.SPAWN_ENTITY) {
            return;
        }
        User user = event.getUser();
        UUID viewer = user == null ? null : user.getUUID();
        if (viewer == null) {
            return;
        }
        Set<UUID> viewers = concealed.get(new WrapperPlayServerSpawnEntity(event).getEntityId());
        if (viewers != null && viewers.contains(viewer)) {
            event.setCancelled(true);
        }
    }
}
