package net.dvmn2.dsitplugin.api;

/** Why a seat, a player stack link or a crawl was stopped. */
public enum StopReason {
    /** The supporting block was broken, burnt, exploded or replaced. */
    BLOCK_BREAK(true, true),
    /** The entity took damage. */
    DAMAGE(true, true),
    /** The environment forbids the activity (water, flight). Crawl only. */
    ENVIRONMENT(true, false),
    /** The entity chose to get up (sneak, repeated command, left a corridor). */
    GET_UP(true, true),
    /** The entity mounted another vehicle or another seat. */
    SWITCH(true, false),
    /** Another player removed the entity from the seat or the stack. */
    KICKED(true, true),
    /** The entity died. */
    DEATH(false, false),
    /** The player switched to spectator mode. PlayerSit only. */
    GAMEMODE_CHANGE(false, false),
    /** The plugin was reloaded or disabled, or the seat or its vehicle disappeared. */
    PLUGIN(false, true),
    /** Another plugin stopped the seat, the stack link or the crawl through the API. */
    API(true, true),
    /** The entity was teleported. */
    TELEPORT(false, false),
    /** The player left the server. */
    DISCONNECT(false, true);

    private final boolean cancellable;
    private final boolean movesEntity;

    StopReason(boolean cancellable, boolean movesEntity) {
        this.cancellable = cancellable;
        this.movesEntity = movesEntity;
    }

    /** Returns true if listeners of the "pre" event may cancel the stop. */
    public boolean isCancellable() {
        return cancellable;
    }

    /** Returns true if the entity is moved to the stand-up position after a seat is removed. */
    public boolean movesEntity() {
        return movesEntity;
    }
}
