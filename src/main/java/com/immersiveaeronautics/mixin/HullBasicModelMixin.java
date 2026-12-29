package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.api.tool.conveyor.ConveyorHandler.ConveyorDirection;
import blusunrize.immersiveengineering.api.tool.conveyor.ConveyorWall;
import blusunrize.immersiveengineering.api.tool.conveyor.IConveyorModelRender;
import blusunrize.immersiveengineering.client.render.conveyor.BasicConveyorRender;
import blusunrize.immersiveengineering.common.blocks.metal.conveyors.ConveyorBase;
import com.immersiveaeronautics.client.HullFittings;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.function.Function;

@Mixin(value = BasicConveyorRender.class, remap = false)
abstract class HullBasicModelMixin<T extends ConveyorBase> implements IConveyorModelRender<T> {
    // ModelConveyor emits only cutout and translucent. Its normal cover lookup skips solid walls.
    @Inject(method = "makeCoverTextureGetter", at = @At("HEAD"), cancellable = true)
    private static void ia$wallTexture(Block cover, RenderType layer,
                                      CallbackInfoReturnable<Function<Direction, TextureAtlasSprite>> result) {
        if (cover == IAContent.CABIN_WALL.get() && layer == RenderType.cutout()) {
            var sheet = HullFittings.sheetTexture();
            result.setReturnValue(side -> sheet);
        }
    }

    @Inject(method = "addCoverToQuads", at = @At("RETURN"))
    private void ia$curtains(List<BakedQuad> mesh, IConveyorModelRender.RenderContext<T> context,
                             RenderType layer, CallbackInfo ci) {
        if (context.getCover() != IAContent.CABIN_WALL.get() || layer != null && layer != RenderType.cutout()) return;
        Direction front = context.getFacing();
        var slope = context.getConveyorDirection();
        new HullFittings(mesh, front, slope == ConveyorDirection.UP ? 16 : 0).curtain();
        new HullFittings(mesh, front.getOpposite(), slope == ConveyorDirection.DOWN ? 16 : 0).curtain();
        for (var wall : ConveyorWall.values()) if (!shouldRenderWall(front, wall, context))
            new HullFittings(mesh, wall.getWallSide(front), 0).curtain();
    }
}
