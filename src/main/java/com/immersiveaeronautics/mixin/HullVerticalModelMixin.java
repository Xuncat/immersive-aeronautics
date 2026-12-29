package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.api.tool.conveyor.IConveyorModelRender;
import blusunrize.immersiveengineering.client.render.conveyor.VerticalConveyorRender;
import blusunrize.immersiveengineering.common.blocks.metal.conveyors.VerticalConveyor;
import com.immersiveaeronautics.client.HullFittings;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = VerticalConveyorRender.class, remap = false)
abstract class HullVerticalModelMixin {
    @Inject(method = "addCoverQuads", at = @At("RETURN"))
    private void ia$curtains(List<BakedQuad> mesh, IConveyorModelRender.RenderContext<?> context,
                             boolean[] walls, RenderType layer, CallbackInfo ci) {
        if (context.getCover() != IAContent.CABIN_WALL.get() || layer != null && layer != RenderType.cutout()) return;
        Direction front = context.getFacing();
        new HullFittings(mesh, Direction.UP, 0, front).curtain();
        var belt = context.instance();
        if (belt == null || !VerticalConveyor.renderBottomBelt(belt.getBlockEntity(), front)) {
            new HullFittings(mesh, Direction.DOWN, 0, front).curtain();
            return;
        }
        if (VerticalConveyor.isInwardConveyor(belt.getBlockEntity(), front.getOpposite()))
            new HullFittings(mesh, front.getOpposite(), 0).curtain();
        if (!walls[0]) new HullFittings(mesh, front.getCounterClockWise(), 0).curtain();
        if (!walls[1]) new HullFittings(mesh, front.getClockWise(), 0).curtain();
    }
}
