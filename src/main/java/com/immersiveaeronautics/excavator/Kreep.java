package com.immersiveaeronautics.excavator;

import blusunrize.immersiveengineering.api.excavator.MineralVein;
import blusunrize.immersiveengineering.common.IESaveData;
import com.immersiveaeronautics.ImmersiveAeronautics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

public final class Kreep {
    public static final ResourceLocation MINERAL = ResourceLocation.fromNamespaceAndPath(
            ImmersiveAeronautics.MOD_ID, "mineral/ia_kreep");

    public interface Assayed {
        RareEarthComposition ia$composition();
        void ia$setComposition(RareEarthComposition composition);
    }

    private Kreep() {}

    public static RareEarthComposition assay(ServerLevel level, MineralVein vein) {
        var assayed = (Assayed)vein;
        if (assayed.ia$composition() == null) {
            var pos = vein.getPos();
            long seed = level.getSeed() ^ ChunkPos.asLong(pos.x(), pos.z())
                    ^ Long.rotateLeft(level.dimension().location().hashCode(), 19) ^ MINERAL.hashCode();
            assayed.ia$setComposition(RareEarthComposition.roll(seed));
            IESaveData.markInstanceDirty();
        }
        return assayed.ia$composition();
    }
}
