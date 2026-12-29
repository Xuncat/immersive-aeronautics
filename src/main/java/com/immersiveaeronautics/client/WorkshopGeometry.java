package com.immersiveaeronautics.client;

import com.google.gson.reflect.TypeToken;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.multiblock.WorkshopMultiblock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

/** Shared by the in-world renderer and the formed preview in the projector. */
final class WorkshopGeometry {
    private record Group(String name, float[] vertices, float scroll) {}
    private static final Map<String,Group[]> MESHES = WorkshopMultiblock.readData("meshes",new TypeToken<>() {});
    private static final RenderType METAL = RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath(
            IAMultiblocks.MOD_ID,"textures/block/formed/workshop_preview.png"));

    static void draw(WorkshopMultiblock template, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
                     Direction outlet, float ticks, IndustrialGeometry.Surface cloth, float fraction, boolean charged) {
        var target = buffers.getBuffer(METAL);
        double pick = ticks*Math.PI/12;
        float lift = (float)(2.25*Math.sin(pick)/16);
        float traverse = (float)(4.75*Math.sin(angle(ticks,80))/16);
        float tension = (float)(.7*Math.sin(angle(ticks,40))/16);
        float progress = Math.clamp(fraction,0,1);
        float[] belt=null;
        for (var group : MESHES.get(template.modelId())) {
            if (group.name.equals("conveyor")) { belt=group.vertices; continue; }
            boolean phase=group.name.equals("settlerPhase");
            if(!charged && (phase || group.name.equals("settlerBath") || group.name.equals("vatWater")))continue;
            boolean plants=group.name.equals("seedlings");
            if(plants && progress<=0)continue;
            pose.pushPose();
            int tint = switch (group.name) {
                case "roll", "bobbin", "filament", "winding", "beam", "evenWarp", "oddWarp", "web" -> cloth.tint;
                default -> 0xffffffff;
            };
            // All drive positions depend on paid work time so a stalled machine holds its pose.
            switch (group.name) {
                case "flywheel" -> spin(pose,Axis.ZP,39,41,0,angle(ticks,-40));
                case "driver" -> spin(pose,Axis.ZP,17,41,0,angle(ticks,-18));
                case "topSeam", "bottomSeam" -> {
                    boolean top = group.name.equals("topSeam");
                    float travel = ticks%16/16;
                    if (!top) travel = 1-travel;
                    pose.translate(19.5*travel/16,(top?4.09:-4.09)*travel/16,0);
                }
                // Surface speeds follow the filament at about half a model pixel per tick.
                case "drawingRoll" -> spin(pose,Axis.XP,0,23,26,angle(ticks,40));
                case "idler" -> spin(pose,Axis.XP,0,17,26,angle(ticks,-36));
                case "lowerGuide" -> spin(pose,Axis.ZP,42,19,0,angle(ticks,40));
                case "upperGuide" -> spin(pose,Axis.ZP,49,30,0,angle(ticks,-40));
                case "bobbin" -> spin(pose,Axis.XP,0,22,29,angle(ticks,90));
                case "traverse" -> pose.translate(traverse,0,0);
                case "tensionBar" -> pose.translate(0,tension,0);
                case "coupling" -> spin(pose,Axis.YP,22,0,24,angle(ticks,40));
                case "settlerRotor" -> spin(pose,Axis.ZP,39,40,0,angle(ticks,-20));
                case "lineRotor" -> spin(pose,Axis.ZP,40,56,0,angle(ticks,-20));
                case "settlerPaddle" -> spin(pose,Axis.YP,23,0,24,angle(ticks,40));
                case "roll" -> spin(pose,Axis.XP,0,23,40,angle(ticks,120));
                case "beam" -> spin(pose,Axis.XP,0,32,9,angle(ticks,144));
                case "shuttle" -> pose.translate(1.4*(1-Math.cos(pick)),0,0);
                case "frontHeddles" -> pose.translate(0,lift,0);
                case "backHeddles" -> pose.translate(0,-lift,0);
                case "reed" -> pose.translate(0,0,.08*Math.pow(Math.cos(pick),8));
                case "gauge" -> pose.translate(0,progress*.6,0);
            }
            var matrix = pose.last();
            float[] data = group.vertices;
            boolean even = group.name.equals("evenWarp");
            float displacement = even ? lift : group.name.equals("oddWarp") ? -lift : 0;
            boolean winding=group.name.equals("winding");
            boolean filament=group.name.equals("filament");
            int period=winding||filament ? 16 : 30;
            float scroll=group.scroll*(1-ticks%period/period);
            for (int i=0; i<data.length; i+=8) {
                // Keep the pulley end pinned and carry both sides of the eye with its slide.
                float x=data[i];
                if (winding && x>60/16f) x+=traverse;
                float y = data[i+1];
                if (plants) y=24.5f/16 + (y-24.5f/16)*(.18f+.82f*progress);
                // Move just the lower edge of the upper phase, leaving the glass seals fixed.
                if (phase && Math.abs(y*16-22)<.01f) y+=(2-4*progress)/16;
                if (filament && Math.abs(y*16-21.5f)<.5f) y+=tension;
                if (displacement!=0 && Math.abs(data[i+2]*16-(even?24:26))<1) y+=displacement;
                target.addVertex(matrix,x,y,data[i+2]).setColor(tint)
                        .setUv(data[i+3],data[i+4]+scroll).setOverlay(overlay).setLight(light)
                        .setNormal(matrix,data[i+5],data[i+6],data[i+7]);
            }
            pose.popPose();
        }
        WorkshopFittings.draw(template,pose,buffers,light,overlay,outlet);
        if (belt!=null) WorkshopFittings.belt(belt,ticks,pose.last(),buffers,light,overlay);
    }

    // The controller rolls over at 36000 paid ticks. All periods divide that interval.
    private static float angle(float ticks, int period) {
        return (float)(Math.TAU*(ticks%period)/period);
    }

    private static void spin(PoseStack pose, Axis axis, double x, double y, double z, float radians) {
        pose.translate(x/16.,y/16.,z/16.);
        pose.mulPose(axis.rotation(radians));
        pose.translate(-x/16.,-y/16.,-z/16.);
    }
}
