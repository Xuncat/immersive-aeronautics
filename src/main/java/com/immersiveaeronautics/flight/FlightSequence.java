package com.immersiveaeronautics.flight;

/** All durations are in server ticks. Only interdimensional trips use this clock. */
public final class FlightSequence {
    public static final int COUNTDOWN = 80;
    public static final int IGNITION_LEAD = 12;
    public static final int PAD_SHOT = COUNTDOWN - IGNITION_LEAD;
    static final int LEGACY_CRUISE = 220;
    public static final int CRUISE = 600;
    public static final int APPROACH = 120;
    public static final int DIVE = APPROACH - 64;
    public static final int LANDING = 160;
    public static final int MAX_WAIT = 600;
    public static final int LIFTOFF_END = COUNTDOWN + 100;
    public static final int ENTRY_END = DIVE + 24;
    public static final int LEVEL_OUT = APPROACH + 48;
    public static final int LANDING_SHOT = APPROACH + LANDING - 56;

    public static int climb(int standardTicks) { return standardTicks * 2; }

    public static boolean exterior(boolean incoming,boolean earth,double time,int cruiseStart,boolean skipped) {
        if (skipped) return false;
        if (!incoming) return time>=PAD_SHOT && time<Math.min(LIFTOFF_END,cruiseStart);
        return earth && time>=DIVE && time<ENTRY_END
                || time>=LANDING_SHOT && time<APPROACH+LANDING;
    }

    public static float attitude(boolean earth,boolean incoming,double time) {
        return earth && incoming ? (float)(180*ease(time/DIVE)*(1-ease((time-ENTRY_END)/(LEVEL_OUT-ENTRY_END)))) : 0;
    }

    public static float heat(boolean earth,boolean incoming,double time) {
        if (!earth || !incoming) return 0;
        return (float)(ease((time-ENTRY_END)/32)*(1-ease((time-LEVEL_OUT)/(LANDING_SHOT-LEVEL_OUT))));
    }

    public static double descent(int elapsed,boolean earth) {
        return earth ? descent(elapsed) : 1-ease((elapsed-DIVE)/(double)(APPROACH+LANDING-DIVE));
    }

    public static double ascent(double progress, double reserve) {
        double t=Math.clamp(progress,0,1);
        return ease(t)+reserve*t*t*(1-t)*(1-t);
    }

    public static double ease(double fraction) {
        double t=Math.clamp(fraction,0,1);
        return t*t*(3-2*t);
    }

    public static float cameraBank(float cruiseTick, int cruiseDuration) {
        double phase = Math.clamp(cruiseTick / cruiseDuration, 0, 1);
        // Apollo 11's passive thermal roll was 0.3 degrees per second. Use it as a camera speed limit.
        double amplitude = .3 * cruiseDuration / (20 * 2 * Math.PI);
        return (float)(amplitude * (1 - Math.cos(2 * Math.PI * phase)));
    }

    public static double descent(int elapsed) {
        // Match vertical velocity where free fall hands off to powered braking.
        double diveTicks = APPROACH - DIVE;
        double fall = 3 * diveTicks / (2 * LANDING + 3 * diveTicks);
        if (elapsed < APPROACH) {
            double time = Math.max(0, elapsed - DIVE) / diveTicks;
            return 1 - fall * time * time;
        }
        double remaining = 1.0 - Math.clamp((elapsed - APPROACH) / (double) LANDING, 0, 1);
        return (1 - fall) * remaining * remaining * remaining;
    }

    static double legacyDescent(int elapsed) {
        double remaining = 1.0 - Math.clamp((elapsed - APPROACH) / (double) LANDING, 0, 1);
        return remaining * remaining;
    }

    private FlightSequence() {}
}
