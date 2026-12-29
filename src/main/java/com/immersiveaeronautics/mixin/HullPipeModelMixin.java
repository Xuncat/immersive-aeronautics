package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.client.models.obj.callback.block.PipeCallbacks;
import com.immersiveaeronautics.client.HullFittings;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(value = PipeCallbacks.class, remap = false)
abstract class HullPipeModelMixin {
    @Inject(method = "modifyQuads(Lblusunrize/immersiveengineering/client/models/obj/callback/block/PipeCallbacks$Key;Ljava/util/List;)Ljava/util/List;",
            at = @At("RETURN"))
    private void ia$flanges(PipeCallbacks.Key key, List<BakedQuad> quads, CallbackInfoReturnable<List<BakedQuad>> result) {
        if (key.cover() == IAContent.CABIN_WALL.get())
            for (Direction side : Direction.values()) if (key.hasActiveConnection(side))
                new HullFittings(result.getReturnValue(), side, 0).flange();
    }
}
