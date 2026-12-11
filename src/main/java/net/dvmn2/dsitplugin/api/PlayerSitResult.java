package net.dvmn2.dsitplugin.api;

/** Outcome of a request to sit on a player. */
public enum PlayerSitResult {
    /** The rider now sits on the target stack. */
    SUCCESS,
    /** A listener cancelled the request. */
    CANCELLED,
    /** The rider and the target are the same player. */
    SELF_BUSY,
    /** The target is invalid or already in the rider's passenger tree. */
    INVALID_TARGET,
    /** The spacer entity could not be created or mounted. */
    FAILED
}
