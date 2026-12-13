package net.dvmn2.dsitplugin.model;

import net.dvmn2.dsitplugin.Twin;

/** Runtime state of one pose: the twin shown to other players and the player flags to restore. Main thread only. */
public final class PoseState {

    private final Twin twin;
    private final boolean wasInvisible;
    private final boolean wasGlowing;
    private final boolean sleepingIgnoredChanged;
    private long lastSnoreTick = Long.MIN_VALUE / 2;

    public PoseState(Twin twin, boolean wasInvisible, boolean wasGlowing, boolean sleepingIgnoredChanged) {
        this.twin = twin;
        this.wasInvisible = wasInvisible;
        this.wasGlowing = wasGlowing;
        this.sleepingIgnoredChanged = sleepingIgnoredChanged;
    }

    public Twin getTwin() {
        return twin;
    }

    public boolean isInvisibleBefore() {
        return wasInvisible;
    }

    public boolean isGlowingBefore() {
        return wasGlowing;
    }

    /** Returns true if the plugin made the player ignored for night skipping and must undo it. */
    public boolean hasChangedSleepingIgnored() {
        return sleepingIgnoredChanged;
    }

    public long getLastSnoreTick() {
        return lastSnoreTick;
    }

    public void setLastSnoreTick(long tick) {
        this.lastSnoreTick = tick;
    }
}
