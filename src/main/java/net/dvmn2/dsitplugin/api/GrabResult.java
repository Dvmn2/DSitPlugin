package net.dvmn2.dsitplugin.api;

/** Outcome of a request to grab a player. */
public enum GrabResult {
    /** The player is now held in the pose by a grab anchor. */
    SUCCESS,
    /** A listener cancelled the request, or the previous state of the player could not be ended. */
    CANCELLED,
    /** Poses are unavailable because PacketEvents is not installed. */
    UNAVAILABLE,
    /** The player is offline, dead or in spectator mode. */
    INVALID_TARGET,
    /** The anchor or the seat entity could not be created or mounted. */
    FAILED
}
