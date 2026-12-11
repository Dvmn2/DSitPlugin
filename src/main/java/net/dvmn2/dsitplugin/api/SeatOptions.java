package net.dvmn2.dsitplugin.api;

import org.jetbrains.annotations.Nullable;

/**
 * Parameters of a seat created through the API.
 *
 * @param offsetX  X shift of the seat point, blocks
 * @param offsetY  Y shift of the seat point, blocks
 * @param offsetZ  Z shift of the seat point, blocks
 * @param centered true to seat at the block centre, false to keep the entity's own horizontal position
 * @param forced   true to ignore the "bottom part only" restriction
 * @param yaw      fixed seat yaw in degrees, or null to follow the sitting entity
 */
public record SeatOptions(double offsetX, double offsetY, double offsetZ,
                          boolean centered, boolean forced, @Nullable Float yaw) {

    private static final double MAX_OFFSET_BLOCKS = 16.0;

    public SeatOptions {
        offsetX = clamp(offsetX);
        offsetY = clamp(offsetY);
        offsetZ = clamp(offsetZ);
        if (yaw != null && !Float.isFinite(yaw)) {
            yaw = null;
        }
    }

    /** Returns centred, non-forced options with no offset that follow the entity's yaw. */
    public static SeatOptions defaults() {
        return new SeatOptions(0.0, 0.0, 0.0, true, false, null);
    }

    /** Returns a copy with the given offsets. */
    public SeatOptions withOffset(double x, double y, double z) {
        return new SeatOptions(x, y, z, centered, forced, yaw);
    }

    /** Returns a copy with the given centring mode. */
    public SeatOptions withCentered(boolean value) {
        return new SeatOptions(offsetX, offsetY, offsetZ, value, forced, yaw);
    }

    /** Returns a copy with the given forced mode. */
    public SeatOptions withForced(boolean value) {
        return new SeatOptions(offsetX, offsetY, offsetZ, centered, value, yaw);
    }

    /** Returns a copy with the given fixed yaw; null makes the seat follow the entity. */
    public SeatOptions withYaw(@Nullable Float value) {
        return new SeatOptions(offsetX, offsetY, offsetZ, centered, forced, value);
    }

    private static double clamp(double value) {
        if (Double.isNaN(value)) {
            return 0.0;
        }
        return Math.max(-MAX_OFFSET_BLOCKS, Math.min(MAX_OFFSET_BLOCKS, value));
    }
}
