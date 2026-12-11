package net.dvmn2.dsitplugin.api;

/** Personal per-player switches. */
public enum ToggleType {
    /** Sitting on blocks by right click. */
    SIT,
    /** Sitting on players, as the rider and as the target. */
    PLAYER_SIT,
    /** Automatic crawling (corridor and double sneak). */
    CRAWL
}
