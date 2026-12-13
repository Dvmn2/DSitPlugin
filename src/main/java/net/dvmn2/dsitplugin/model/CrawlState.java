package net.dvmn2.dsitplugin.model;

import net.dvmn2.dsitplugin.api.CrawlMethod;

import java.util.UUID;

/** Runtime state of one crawling player. Main thread only. */
public final class CrawlState {

    private final UUID player;
    private final CrawlMethod method;
    private boolean armed;
    private boolean enteredCorridor;

    public CrawlState(UUID player, CrawlMethod method) {
        this.player = player;
        this.method = method;
    }

    public UUID getPlayer() {
        return player;
    }

    public CrawlMethod getMethod() {
        return method;
    }

    /** Returns true once the first tick passed; before that sneaking and movement are ignored. */
    public boolean isArmed() {
        return armed;
    }

    public void arm() {
        this.armed = true;
    }

    /** Returns true if the player was under a ceiling at least once (corridor method). */
    public boolean hasEnteredCorridor() {
        return enteredCorridor;
    }

    public void markEnteredCorridor() {
        this.enteredCorridor = true;
    }
}
