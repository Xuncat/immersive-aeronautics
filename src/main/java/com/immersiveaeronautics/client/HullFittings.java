package com.immersiveaeronautics.client;

import blusunrize.immersiveengineering.client.utils.ModelUtils;
import blusunrize.immersiveengineering.common.util.chickenbones.Matrix4;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.List;

/** Additional geometry baked into IE's own cached pipe and conveyor meshes. */
public final class HullFittings {
    private final List<BakedQuad> mesh;
    private final Direction face;
    private final int rise;
    private final Direction belt;
    private final TextureAtlasSprite sheet;

    public HullFittings(List<BakedQuad> mesh, Direction face, int rise) {
        this(mesh, face, rise, Direction.NORTH);
    }

    public HullFittings(List<BakedQuad> mesh, Direction face, int rise, Direction belt) {
        this.belt = belt;
        this.mesh = mesh;
        this.face = face;
        this.rise = rise;
        sheet = sheetTexture();
    }

    public static TextureAtlasSprite sheetTexture() {
        return Minecraft.getInstance().getBlockRenderer().getBlockModelShaper()
                .getBlockModel(IAContent.CABIN_WALL.get().defaultBlockState()).getParticleIcon(ModelData.EMPTY);
    }

    public void flange() {
        // Rubber backing, pressed steel flange, compression collar and four studs.
        box(1, 1, 0, 15, 15, .25, .24f);
        box(1.5, 1.5, .25, 14.5, 14.5, .8, .67f);
        box(3, 3, .8, 13, 13, 1.2, .28f);
        box(3.5, 3.5, 1.2, 12.5, 12.5, 1.6, .54f);
        for (int u : new int[]{2, 13}) for (int v : new int[]{2, 13})
            box(u, v, .8, u+1, v+1, 1.35, .96f);
    }

    public void curtain() {
        box(.25, 2, 0, 1.5, 12, .45, .52f);
        box(14.5, 2, 0, 15.75, 12, .45, .52f);
        box(.25, 12, 0, 15.75, 14, .7, .72f);
        for (int u : new int[]{1, 7, 14}) box(u, 12.5, .7, u+1, 13.5, 1, .97f);
        box(1, 2, -1, 15, 12, -.7, .105f);
        for (int i = 0; i < 7; i++) {
            int u = 1 + 2*i;
            box(u+.12, 2.15, -.7, u+1.88, 12, -.18, i%2 == 0 ? .52f : .41f);
        }
    }

    private Vec3 point(double u, double v, double depth) {
        double n = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 16+depth : -depth;
        return switch (face.getAxis()) {
            case X -> new Vec3(n, v+rise, u);
            case Y -> {
                double offset = belt.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 16-v : v;
                yield belt.getAxis() == Direction.Axis.X ? new Vec3(offset, n, u) : new Vec3(u, n, offset);
            }
            case Z -> new Vec3(u, v+rise, n);
        };
    }

    // Face-local pixels. Translate after UV generation so raised parts stay within the atlas sprite.
    private void box(double u, double v, double d, double endU, double endV, double endD, float shade) {
        Vec3 a = point(u, v, d), b = point(endU, endV, endD);
        Vec3 lo = new Vec3(Math.min(a.x,b.x), Math.min(a.y,b.y), Math.min(a.z,b.z)).scale(1./16);
        Vec3 size = new Vec3(Math.abs(a.x-b.x), Math.abs(a.y-b.y), Math.abs(a.z-b.z)).scale(1./16);
        var matrix = new Matrix4().translate(lo.x, lo.y, lo.z);
        mesh.addAll(ModelUtils.createBakedBox(Vec3.ZERO, size, matrix, Direction.NORTH,
                side -> sheet, new float[]{shade, shade, shade, 1}));
    }
}
