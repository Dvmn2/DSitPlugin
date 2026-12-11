package net.dvmn2.dsitplugin.api;

/** Outcome of a crawl request. */
public enum CrawlResult {
    /** The player now crawls. */
    SUCCESS,
    /** The player was crawling and stopped. */
    STOPPED,
    /** A listener cancelled the request. */
    CANCELLED,
    /** The player cannot crawl right now. */
    NOT_NOW,
    /** The world is not allowed. */
    WORLD_DENIED
}
