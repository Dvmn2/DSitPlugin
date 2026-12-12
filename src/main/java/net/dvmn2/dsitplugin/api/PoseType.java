package net.dvmn2.dsitplugin.api;

/** Poses other players see. Poses need the PacketEvents plugin. */
public enum PoseType {
    /** Lying on the back. */
    LAY,
    /** Lying on the back with the legs raised. */
    LEGS_UP,
    /** Lying face down, as when swimming. */
    BELLYFLOP,
    /** Spinning, as after a riptide throw. */
    SPIN
}
