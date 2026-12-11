package net.dvmn2.dsitplugin.util;

/** Angle helpers. */
public final class Angles {

    private static final float FULL_TURN_DEGREES = 360.0f;
    private static final float HALF_TURN_DEGREES = 180.0f;

    private Angles() {
    }

    /** Wraps an angle into the range [-180, 180). */
    public static float wrapDegrees(float degrees) {
        float wrapped = degrees % FULL_TURN_DEGREES;
        if (wrapped >= HALF_TURN_DEGREES) {
            wrapped -= FULL_TURN_DEGREES;
        }
        if (wrapped < -HALF_TURN_DEGREES) {
            wrapped += FULL_TURN_DEGREES;
        }
        return wrapped;
    }
}
