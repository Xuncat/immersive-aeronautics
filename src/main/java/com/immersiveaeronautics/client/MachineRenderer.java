package com.immersiveaeronautics.client;

import net.minecraft.core.registries.BuiltInRegistries;
import com.immersiveaeronautics.machine.MachineBlock;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.machine.MachineKind;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.multiblock.VehicleHatch;
import com.immersiveaeronautics.multiblock.SpacecraftMultiblock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

/** One model per formed master. Its parts can span multiple sections. */
public final class MachineRenderer implements BlockEntityRenderer<MachineBlockEntity> {
    public MachineRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public boolean shouldRenderOffScreen(MachineBlockEntity machine) {
        return machine.isFormed();
    }

    @Override
    public AABB getRenderBoundingBox(MachineBlockEntity machine) {
        if (!machine.isFormed()) return new AABB(machine.getBlockPos());
        if (machine.kind() != MachineKind.SPACECRAFT) {
            int radius = machine.kind()==MachineKind.SETTLER ? 4 : 3;
            return new AABB(machine.getBlockPos()).inflate(radius,3,radius);
        }
        int radiusY = SpacecraftMultiblock.layout(machine) == SpacecraftMultiblock.Layout.CARGO ? 19 : 15;
        return new AABB(machine.getBlockPos()).inflate(6,radiusY,6);
    }

    @Override
    public int getViewDistance() { return 192; }

    @Override
    public void render(MachineBlockEntity machine, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light, int overlay) {
        var template = IAMultiblocks.formedTemplate(machine);
        if (template == null || machine.getLevel() == null) return;
        // The buried controller receives almost no skylight. Sample the exposed cap instead.
        var layout = SpacecraftMultiblock.layout(machine);
        BlockPos pivot = template instanceof SpacecraftMultiblock v ? v.pivot(layout) : template.getMasterFromOriginOffset();
        int height = template==IAMultiblocks.BOOSTER && layout!=SpacecraftMultiblock.Layout.PAIRED
                ? 8 : template == IAMultiblocks.SPACECRAFT && layout != SpacecraftMultiblock.Layout.CARGO
                ? 28 : template.getSize(template==IAMultiblocks.LEGACY_SETTLER ? null : machine.getLevel()).getY();
        BlockPos cap = machine.getBlockPos().above(height - pivot.getY());
        int exterior = LevelRenderer.getLightColor(machine.getLevel(), cap);
        int lit = LightTexture.pack(Math.max(7,LightTexture.block(exterior)),LightTexture.sky(exterior));
        pose.pushPose();
        // IE rotates/mirrors block centres about the template origin, not block corners.
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-machine.getBlockState().getValue(MachineBlock.FACING).toYRot()));
        if (IAMultiblocks.mirrored(machine)) pose.scale(-1,1,1);
        pose.translate(-pivot.getX()-.5,-pivot.getY(),-pivot.getZ()-.5);
        if (template instanceof SpacecraftMultiblock vehicle)
            HullGeometry.draw(vehicle,pose,buffers,lit,overlay,layout,
                    VehicleHatch.progress(machine,partialTick));
        else IndustrialGeometry.draw(template,pose,buffers,lit,overlay,machine.powered(),
                machine.reactorOutlet(),
                machine.driveTicks(partialTick), textile(machine),
                machine.duration()==0?0:machine.workTicks(partialTick)/machine.duration(),
                machine.settler()!=null ? !machine.settler().charge(machine).isEmpty()
                        : machine.kind()==MachineKind.BREEDER && !machine.inputTank(0).isEmpty());
        pose.popPose();
    }

    private static IndustrialGeometry.Surface textile(MachineBlockEntity machine) {
        if (!machine.kind().textile()) return IndustrialGeometry.Surface.FABRIC;
        var batch=machine.activeRecipe();
        var output=machine.inventory().getStackInSlot(4);
        String id=batch!=null && !batch.itemResults().isEmpty() ? batch.itemResults().getFirst().item()
                : BuiltInRegistries.ITEM.getKey(output.getItem()).toString();
        return switch(id) {
            case "immersive_aeronautics:aramid_fiber","immersive_aeronautics:aramid_fabric" -> IndustrialGeometry.Surface.GOLD_CLOTH;
            case "immersive_aeronautics:steel_mesh" -> IndustrialGeometry.Surface.MESH;
            case "immersiveengineering:hemp_fabric" -> IndustrialGeometry.Surface.HEMP;
            default -> IndustrialGeometry.Surface.FABRIC;
        };
    }
}
