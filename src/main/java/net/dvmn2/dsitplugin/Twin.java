package net.dvmn2.dsitplugin;

/** The copy of a posing player that other players see. Implemented on top of packets. Main thread only. */
public interface Twin {

    /** Advances the twin by one tick: viewer synchronisation, rotation, equipment, skin settings. */
    void tick(long tick);

    /** Plays the damage animation on the twin. */
    void showDamage();

    /** Plays an arm swing on the twin. */
    void showSwing(boolean mainHand);

    /** Removes the twin from every viewer and restores what it replaced. */
    void destroy();
}
