package net.dvmn2.dsitplugin.packet;

import net.dvmn2.dsitplugin.Twin;
import net.dvmn2.dsitplugin.TwinFactory;
import net.dvmn2.dsitplugin.model.TwinSpec;
import org.bukkit.plugin.Plugin;

/** Creates packet-based twins. This class is only loaded when PacketEvents is present. */
public final class PacketTwinFactory implements TwinFactory {

    private final Plugin plugin;

    private PacketTwinFactory(Plugin plugin) {
        this.plugin = plugin;
    }

    /** Creates the factory. */
    public static TwinFactory of(Plugin plugin) {
        return new PacketTwinFactory(plugin);
    }

    @Override
    public Twin create(TwinSpec spec) {
        return new PacketTwin(plugin, spec);
    }
}
