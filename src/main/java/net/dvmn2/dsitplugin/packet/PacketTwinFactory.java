package net.dvmn2.dsitplugin.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import net.dvmn2.dsitplugin.Twin;
import net.dvmn2.dsitplugin.TwinFactory;
import net.dvmn2.dsitplugin.model.TwinSpec;
import org.bukkit.plugin.Plugin;

/** Creates packet-based twins. This class is only loaded when PacketEvents is present. */
public final class PacketTwinFactory implements TwinFactory {

    private final Plugin plugin;
    private final RealPlayerFilter filter = new RealPlayerFilter();
    private final PacketListenerCommon registration;

    private PacketTwinFactory(Plugin plugin) {
        this.plugin = plugin;
        this.registration = PacketEvents.getAPI().getEventManager()
                .registerListener(filter, PacketListenerPriority.NORMAL);
    }

    /** Creates the factory and starts filtering the packets of posing players. */
    public static TwinFactory of(Plugin plugin) {
        return new PacketTwinFactory(plugin);
    }

    @Override
    public Twin create(TwinSpec spec) {
        return new PacketTwin(plugin, spec, filter);
    }

    @Override
    public void close() {
        PacketEvents.getAPI().getEventManager().unregisterListener(registration);
    }
}
