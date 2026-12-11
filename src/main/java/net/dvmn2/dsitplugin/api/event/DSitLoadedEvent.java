package net.dvmn2.dsitplugin.api.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired after the plugin finished loading or reloading its configuration. */
public final class DSitLoadedEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    public DSitLoadedEvent() {
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
