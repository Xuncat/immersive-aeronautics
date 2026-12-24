package com.immersiveaeronautics.flight;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/** Saved initial conditions for the outward coast and return to the original pad. */
record BoosterSeparation(double lift, double speed, double drift) {
    private static final int COAST = 8;
    private static final int OUTWARD = 18;
    static final double DRIFT = 3.5;

    static BoosterSeparation start(double lift,double speed,int ceiling) {
        return new BoosterSeparation(lift,Math.clamp(speed,0,Math.max(0,2*(ceiling-lift)/COAST)),DRIFT);
    }

    private double apex() { return lift+speed*COAST/2; }

    int duration() { return COAST+Math.max(26,(int)Math.ceil(apex()*1.5)); }

    Vec3 position(BlockPos pad,Direction outward,int tick) {
        double height=tick<=COAST ? lift+speed*tick*(1-tick/(2.0*COAST))
                : apex()*(1-FlightSequence.ease((tick-COAST)/(double)(duration()-COAST)));
        double slide=drift*FlightSequence.ease(tick/(double)OUTWARD)
                *(1-FlightSequence.ease((tick-OUTWARD)/(double)(duration()-OUTWARD)));
        return Vec3.atBottomCenterOf(pad).add(outward.getStepX()*slide,height,outward.getStepZ()*slide);
    }

    CompoundTag save() {
        var tag=new CompoundTag();
        tag.putDouble("Lift",lift);
        tag.putDouble("Speed",speed);
        tag.putDouble("Drift",drift);
        return tag;
    }

    static BoosterSeparation read(CompoundTag tag) {
        return new BoosterSeparation(tag.getDouble("Lift"),tag.getDouble("Speed"),tag.getDouble("Drift"));
    }
}
