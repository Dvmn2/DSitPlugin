package net.dvmn2.dsitplugin;

/** The copy of a posing player that other players see. Implemented on top of packets. Main thread only. */
public interface Twin {

    /** Advances the twin by one tick: viewer synchronisation, rotation, equipment, skin settings. */
    void tick(long tick);

    /**
     * Moves the twin to a new supporting position, as when the anchor of a grab moves. Cheap to call every tick:
     * nothing is sent if the position did not change.
     *
     * @param x     X of the pose centre
     * @param baseY height of the supporting surface
     * @param z     Z of the pose centre
     */
    void moveTo(double x, double baseY, double z);

    /** Plays the damage animation on the twin. */
    void showDamage();

    /** Plays an arm swing on the twin. */
    void showSwing(boolean mainHand);

    /** Removes the twin from every viewer and restores what it replaced. */
    void destroy();
}
