package net.dvmn2.dsitplugin.api.event;

import net.dvmn2.dsitplugin.api.CrawlMethod;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired after a player started crawling. */
public final class CrawlEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final CrawlMethod method;

    public CrawlEvent(Player player, CrawlMethod method) {
        this.player = player;
        this.method = method;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** Returns the crawling player. */
    public Player getPlayer() {
        return player;
    }

    /** Returns how the crawl was started. */
    public CrawlMethod getMethod() {
        return method;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
