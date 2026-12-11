package net.dvmn2.dsitplugin.api;

/** How a crawl was started. */
public enum CrawlMethod {
    /** The crawl command. */
    COMMAND,
    /** Sneaking in front of a one-block-high passage. */
    CORRIDOR,
    /** Sneaking twice quickly while looking down. */
    DOUBLE_SNEAK
}
