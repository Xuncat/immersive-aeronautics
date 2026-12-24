package com.immersiveaeronautics.client;

import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

public final class TankVent {
    private TankVent() {}

    public static void emit(Level level, BlockPos pos, int sign, FluidStack fluid) {
        boolean gas=IAFluids.isGas(fluid);
        int tint=IClientFluidTypeExtensions.of(fluid.getFluid()).getTintColor(fluid);
        var random=level.random;
        double x=pos.getX()+.5, y=pos.getY()+.5+sign*.54, z=pos.getZ()+.5;
        for(int i=0;i<5;i++){
            var particle=Minecraft.getInstance().particleEngine.createParticle(
                    gas?ParticleTypes.SMOKE:ParticleTypes.FALLING_WATER,
                    x+random.nextGaussian()*.07,y,z+random.nextGaussian()*.07,0,0,0);
            if(particle==null)continue;
            particle.setColor((tint>>16&255)/255f,(tint>>8&255)/255f,(tint&255)/255f);
            particle.setParticleSpeed(random.nextGaussian()*.035,sign*(.09+random.nextDouble()*.09),
                    random.nextGaussian()*.035);
        }
        if(random.nextInt(4)==0)
            level.playLocalSound(x,y,z,gas?SoundEvents.FIRE_EXTINGUISH:SoundEvents.GENERIC_SPLASH,
                    SoundSource.BLOCKS,.12f,1.5f,false);
    }
}
