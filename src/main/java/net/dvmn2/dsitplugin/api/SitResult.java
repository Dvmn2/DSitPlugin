package net.dvmn2.dsitplugin.api;

/** Outcome of a sit request. {@link DSitApi#sit} only returns SUCCESS, CANCELLED or FAILED. */
public enum SitResult {
    /** The entity now sits. */
    SUCCESS,
    /** The entity was sitting and got up. */
    STOPPED,
    /** A listener cancelled the request. */
    CANCELLED,
    /** The entity cannot sit right now (state, toggle, distance). */
    NOT_NOW,
    /** The world is not allowed. */
    WORLD_DENIED,
    /** The location is blacklisted or unsafe. */
    LOCATION_DENIED,
    /** The block is occupied and the actor may not kick the occupants. */
    OCCUPIED,
    /** The seat entity could not be created or mounted. */
    FAILED
}
