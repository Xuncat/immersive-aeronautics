package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.machine.MachineKind;
import com.immersiveaeronautics.multiblock.WorkshopMultiblock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.ArrayList;
import java.util.List;

/** Borrow the installed IE fermenter's fittings, including the return faces of its pipe collars.
 * The item model is unsplit. No IE mesh or texture is packaged with this add-on. */
@EventBusSubscriber(modid = ImmersiveAeronautics.MOD_ID, value = Dist.CLIENT)
public final class WorkshopFittings {
    private static final ModelResourceLocation SOURCE = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath("immersiveengineering","item/fermenter"));
    private static final RenderType ATLAS = RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS);
    private static final ResourceLocation BELT = ResourceLocation.parse("immersiveengineering:block/conveyor/off");

    @SubscribeEvent
    public static void register(ModelEvent.RegisterAdditional event) {
        event.register(SOURCE);
    }

    // Mating planes in IE 12.4.2-194's local model coordinates, in sixteenths.
    private enum Fitting {
        IN(Direction.WEST,-16,8,-8, 48,16),
        OUT(Direction.EAST,16,8,8, 48,32),
        POWER(Direction.UP,-8,16,24, 0,64),
        CONTROL(Direction.SOUTH,24,8,32, 96,48);

        final Direction normal;
        final int x,y,z,u,v;
        List<BakedQuad> faces = List.of();

        Fitting(Direction normal, int x, int y, int z, int u, int v) {
            this.normal=normal;
            this.x=x; this.y=y; this.z=z;
            this.u=u; this.v=v;
        }

        boolean contains(BakedQuad face) {
            if (!face.getSprite().contents().name().equals(PortGeometry.COMPONENTS)) return false;
            int[] vertices=face.getVertices();
            for (int i=0; i<vertices.length; i+=vertices.length/4) {
                float dx=16*Float.intBitsToFloat(vertices[i])-x;
                float dy=16*Float.intBitsToFloat(vertices[i+1])-y;
                float dz=16*Float.intBitsToFloat(vertices[i+2])-z;
                boolean inside=switch(this) {
                    case IN, OUT -> Math.abs(dx)<=1.01 && Math.abs(dz)<=4.01 && dy>=-4.01 && dy<=9.01;
                    case POWER -> Math.abs(dy)<.01 && Math.abs(dx)<=8.01 && Math.abs(dz)<=8.01;
                    case CONTROL -> Math.abs(dz)<.01 && Math.abs(dx)<=8.01 && Math.abs(dy)<=8.01;
                };
                if (!inside) return false;
            }
            return true;
        }

        void render(PoseStack pose, VertexConsumer target, int light, int overlay) {
            boolean fluid=this==IN || this==OUT;
            if (faces.isEmpty()) {
                // A pack replacing the entire OBJ may change part locations. Keep the interface readable.
                if (fluid) pose.scale(14/16f,14/16f,1);
                var sprite=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(PortGeometry.COMPONENTS);
                for (int i=0; i<4; ++i) {
                    boolean right=i==1 || i==2, top=i>=2;
                    target.addVertex(pose.last(),right?.5f:-.5f,top?.5f:-.5f,0).setColor(0xffffffff)
                            .setUv(sprite.getU((u+(right?16:0))/128f),sprite.getV((v+(top?0:16))/128f))
                            .setOverlay(overlay).setLight(light).setNormal(pose.last(),0,0,1);
                }
                return;
            }
            // First align the source fitting to local +Z. Machine rotation and mirror are applied by MachineRenderer.
            if (normal==Direction.UP) pose.mulPose(Axis.XP.rotationDegrees(90));
            else pose.mulPose(Axis.YP.rotationDegrees(normal.toYRot()));
            pose.translate(-x/16.,-y/16.,-z/16.);
            for (var face:faces) {
                // IE's indicator spans y=13..17. Fit only its five faces into
                // the 6 x 3.5 recess in the top rail, keeping the pipe centred.
                boolean tab=fluid && Float.intBitsToFloat(face.getVertices()[1])>12.5f/16;
                if (tab) {
                    pose.pushPose();
                    pose.translate(0,12.5/16,z/16.);
                    pose.scale(1,3.5f/4,1.5f);
                    pose.translate(0,-13/16.,-z/16.);
                }
                target.putBulkData(pose.last(),face,1,1,1,1,light,overlay,false);
                if (tab) pose.popPose();
            }
        }
    }

    @SubscribeEvent
    public static void baked(ModelEvent.BakingCompleted event) {
        BakedModel model=event.getModels().get(SOURCE);
        var quads=new ArrayList<BakedQuad>();
        if (model!=null) {
            var random=RandomSource.create(0);
            quads.addAll(model.getQuads(null,null,random,ModelData.EMPTY,null));
            for (var side:Direction.values()) quads.addAll(model.getQuads(null,side,random,ModelData.EMPTY,null));
        }
        for (var part:Fitting.values()) {
            var selected=quads.stream().filter(part::contains).toList();
            int expected=part==Fitting.IN || part==Fitting.OUT ? 10 : 1;
            part.faces=selected.size()==expected ? selected : List.of();
            if (part.faces.isEmpty())
                ImmersiveAeronautics.LOGGER.warn("IE {} fitting has {} faces, expected {}. Using component panel.",part,selected.size(),expected);
            else ImmersiveAeronautics.LOGGER.debug("IE workshop fitting {} ready, {} faces",part,selected.size());
        }
    }

    static void fluidSocket(boolean inlet, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        (inlet ? Fitting.IN : Fitting.OUT).render(pose,buffers.getBuffer(ATLAS),light,overlay);
    }

    static void draw(WorkshopMultiblock template, PoseStack pose, MultiBufferSource buffers,
                     int light, int overlay, Direction outlet) {
        var target=buffers.getBuffer(ATLAS);
        template.ports().forEach((pos,port)->{
            Fitting part=switch(port.type()) {
                case FLUID -> (template.kind()==MachineKind.REACTOR
                        ? port.face()!=outlet : port.isFluidInput()) ? Fitting.IN : Fitting.OUT;
                case ENERGY -> Fitting.POWER;
                case REDSTONE -> Fitting.CONTROL;
                default -> null;
            };
            if (part==null) return;
            pose.pushPose();
            pose.translate(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5);
            pose.mulPose(Axis.YP.rotationDegrees(-port.face().toYRot()));
            pose.translate(0,0,.5);
            part.render(pose,target,light,overlay);
            pose.popPose();
        });
    }

    static void belt(float[] vertices, float ticks, PoseStack.Pose pose, MultiBufferSource buffers, int light, int overlay) {
        // IE's running sprite already advances every game tick. Scroll the static
        // one with the drive instead, so stops, partial ticks and restarts agree.
        var sprite=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(BELT);
        var target=buffers.getBuffer(ATLAS);
        for (int i=0; i<vertices.length; i+=32) {
            float left=vertices[i], right=vertices[i+8];
            float period=(right-left)*64; // 1/4 model pixel per paid tick
            float phase=(ticks%period)/period;
            float seam=left+(right-left)*phase;
            // Split at V=1 rather than sampling outside the atlas sprite. The
            // two outer edges remain flush with the casing for the entire cycle.
            for (int part=0; part<2; part++) {
                float x0=part==0?left:seam, x1=part==0?seam:right;
                if (x1<=x0) continue;
                float v0=part==0?1-phase:0, v1=part==0?1:1-phase;
                for (int j=i; j<i+32; j+=8) {
                    boolean start=vertices[j+4]==0;
                    target.addVertex(pose,start?x0:x1,vertices[j+1],vertices[j+2]).setColor(0xffffffff)
                            .setUv(sprite.getU(vertices[j+3]),sprite.getV(start?v0:v1))
                            .setOverlay(overlay).setLight(light).setNormal(pose,0,1,0);
                }
            }
        }
    }

    private WorkshopFittings() {}
}
