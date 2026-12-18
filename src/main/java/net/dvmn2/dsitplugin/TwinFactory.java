package net.dvmn2.dsitplugin;

import net.dvmn2.dsitplugin.model.TwinSpec;

/** Creates twins. The only implementation uses PacketEvents and is loaded when that plugin is present. */
public interface TwinFactory {

    /** Creates a twin and shows it to the players around. */
    Twin create(TwinSpec spec);

    /** Releases what the factory registered, such as packet listeners. Called once, after the last twin ended. */
    void close();
}
