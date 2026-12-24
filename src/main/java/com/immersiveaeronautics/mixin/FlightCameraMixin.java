package com.immersiveaeronautics.mixin;

import com.immersiveaeronautics.client.FlightCinema;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class FlightCameraMixin {
    @Shadow protected abstract void setPosition(double x,double y,double z);
    @Shadow protected abstract void setRotation(float yaw,float pitch,float roll);
    @Shadow private boolean detached;

    @Inject(method="setup",at=@At("RETURN"))
    private void ia$view(BlockGetter level, Entity rider, boolean third, boolean reverse, float partial, CallbackInfo ci) {
        var shot=FlightCinema.camera(rider,partial);
        if (shot==null) return;
        detached=true;
        setPosition(shot.x(),shot.y(),shot.z());
        setRotation(shot.yaw(),shot.pitch(),0);
    }
}
