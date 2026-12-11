package net.dvmn2.dsitplugin.api.event;

import net.dvmn2.dsitplugin.api.CrawlMethod;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired before a player starts crawling; cancel to prevent it. */
public final class PreCrawlEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final CrawlMethod method;
    private boolean cancelled;

    public PreCrawlEvent(Player player, CrawlMethod method) {
        this.player = player;
        this.method = method;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** Returns the player that is about to crawl. */
    public Player getPlayer() {
        return player;
    }

    /** Returns how the crawl is started. */
    public CrawlMethod getMethod() {
        return method;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
