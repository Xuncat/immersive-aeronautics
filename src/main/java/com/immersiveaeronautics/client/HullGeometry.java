package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.multiblock.IndustrialPort;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.multiblock.SpacecraftMultiblock;
import com.immersiveaeronautics.multiblock.SpacecraftMultiblock.Layout;
import com.immersiveaeronautics.multiblock.VehicleHatch;
import net.minecraft.core.BlockPos;
import java.util.Map;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Shared by the world and the formed manual preview. Coordinates are measured from the hull axis. */
public final class HullGeometry {
    private enum Finish {
        SKIN("formed_part", 0xffffff),
        FLUTED("sheetmetal_aerospace_alloy", 0xe3e7e5),
        WALL("cabin_wall", 0xffffff),
        RIM("formed_part", 0x5c6569),
        SEAL("formed_part", 0x25292c),
        PAINT("cabin_wall", 0xff592b),
        BRASS("cabin_wall", 0xffbe64),
        LAMP("cabin_wall", 0x50faff),
        PANEL("formed/compressor", 0xffffff),
        HEADER("formed/hatch", 0xffffff),
        CONTROL("formed/redstone", 0xffffff),
        MOUNT("formed/mount", 0xffffff),
        GLASS("reinforced_aviation_glass", 0xd2f9ff);

        final ResourceLocation texture;
        final int tint;

        Finish(String name, int tint) {
            this.texture = ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "block/" + name);
            this.tint = tint;
        }
    }

    private record Face(Finish finish, Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 normal) {}

    // Long flat faces take a full block fitting. The short bevels remain visible at game scale.
    private static final double[][] MAIN = {
            {-.5,1},{.5,1},{.81,.81},{1,.5},{1,-.5},{.81,-.81},
            {.5,-1},{-.5,-1},{-.81,-.81},{-1,-.5},{-1,.5},{-.81,.81}
    };
    private static final double[][] SECONDARY = {
            {-.46,1},{.46,1},{1,.46},{1,-.46},{.46,-1},{-.46,-1},{-1,-.46},{-1,.46}
    };
    private static final double SILL = 15.16;
    private static final double[][] WIDE = {
            {-.56,1},{.56,1},{1,.56},{1,-.56},{.56,-1},{-.56,-1},{-1,-.56},{-1,.56}
    };
    private static final HullGeometry CARGO_SHIP = new HullGeometry(true, Layout.CARGO);
    private static final HullGeometry SHIP = new HullGeometry(true, Layout.PAIRED);
    private static final HullGeometry BOOSTER = new HullGeometry(false, Layout.PAIRED);
    private static final HullGeometry SINGLE_SHIP = new HullGeometry(true, Layout.SINGLE);
    private static final HullGeometry SINGLE_BOOSTER = new HullGeometry(false, Layout.SINGLE);
    private static final HullGeometry OLD_SHIP = new HullGeometry(true, Layout.ORIGINAL);
    private static final HullGeometry OLD_BOOSTER = new HullGeometry(false, Layout.ORIGINAL);
    private final Map<BlockPos,IndustrialPort> ports;
    private final double cx,cz;
    private final List<Face> faces = new ArrayList<>();
    private final List<Face> panes = new ArrayList<>();
    private final List<Face> leaf = new ArrayList<>();
    private final double[][] section;
    private final boolean upgraded;

    private HullGeometry(boolean cabin, Layout layout) {
        boolean pointed = layout == Layout.CARGO;
        boolean paired = pointed || layout == Layout.PAIRED;
        this.upgraded = layout != Layout.ORIGINAL;
        ports = (cabin ? IAMultiblocks.SPACECRAFT : IAMultiblocks.BOOSTER).fittings(layout);
        cx = cabin ? 3 : paired ? 2 : 1.5;
        cz = cabin ? 5 : paired ? 3 : 2.5;
        section = cabin ? MAIN : paired ? WIDE : SECONDARY;
        if (cabin) {
            band(0,2.45,0,0,Finish.SEAL);
            band(0,2.45,.38,2.84,Finish.RIM);
            band(.38,2.84,2.60,2.84,Finish.FLUTED);
            band(2.60,2.84,2.91,2.84,Finish.PAINT);
            band(2.91,2.84,3.18,2.91,Finish.RIM);
            barrel(3.18,12.80,2.88,5,Finish.SKIN);
            for (double y : new double[]{3.18,7.76,12.56}) seam(y,2.88);
            band(12.80,2.88,13.52,2.96,Finish.FLUTED);
            band(13.52,2.96,13.82,2.96,Finish.PAINT);
            band(13.82,2.96,14,2.94,Finish.RIM);
            band(14,2.94,15,2.94,Finish.WALL);
            if (!upgraded) band(15,2.94,SILL,2.94,Finish.WALL);
            windowRow(upgraded ? 15 : SILL,17.45);
            barrel(17.45,19.55,2.94,2,Finish.WALL);
            windowRow(19.55,21.55);
            band(21.55,2.94,21.77,2.94,Finish.RIM);
            band(21.77,2.94,23.28,2.12,Finish.WALL);
            band(23.28,2.12,23.54,2.12,Finish.PAINT);
            double neckTop = pointed ? 23.54 + 3.0 : 25.16;
            band(23.54,2.12,neckTop,2.12,Finish.FLUTED);
            seam(neckTop-.25,2.12);
            if (pointed) {
                band(neckTop,2.12,28.08,1.64,Finish.WALL);
                band(28.08,1.64,30.02,.74,Finish.SKIN);
                band(30.02,.74,30.27,.61,Finish.PAINT);
                band(30.27,.61,31.06,.18,Finish.RIM);
                band(31.06,.18,31.38,0,Finish.BRASS);
            } else {
                band(25.16,2.12,26.22,1.53,Finish.WALL);
                band(26.22,1.53,27.26,.76,Finish.SKIN);
                band(27.26,.76,27.83,.30,Finish.RIM);
                band(27.83,.30,28,.22,Finish.PAINT);
                band(28,.22,28,0,Finish.SEAL);
            }

            for (int s : new int[]{-1,1}) {
                for (int side : new int[]{-1,1}) {
                    // Plated vertical rails with riveted bronze clamps.
                    double x = s*2.32, z = side*2.32;
                    box(x-.095,3.36,z-.095,x+.095,13.40,z+.095,Finish.RIM);
                    for (double y : new double[]{3.45,5.52,7.84,10.28,12.64})
                        box(x-.14,y,z-.14,x+.14,y+.14,z+.14,Finish.BRASS);
                    if (upgraded) fin(s*1.5,side,2.68,4.94,4.92,.35);
                }
                double xSide = s*2.93;
                box(xSide-.10,15.28,-.47,xSide+.10,21.55,.47,Finish.RIM);
                for (int i=0; i<5; i++) {
                    double y=15.6+i*1.18;
                    box(xSide-.14,y,-.34,xSide+.14,y+.84,.34,Finish.FLUTED);
                }
            }
            if (upgraded) hatch();
            cabin();
            if (pointed) cargoLocker();
        } else if (paired) {
            wideBooster();
        } else {
            band(0,.92,0,0,Finish.SEAL);
            band(0,.92,.50,1.30,Finish.RIM);
            band(.50,1.30,2.18,1.32,Finish.FLUTED);
            band(2.18,1.32,2.44,1.32,Finish.PAINT);
            barrel(2.44,6.10,1.32,3,Finish.SKIN);
            seam(2.44,1.32);
            seam(5.75,1.32);
            band(6.10,1.32,6.92,1.30,Finish.FLUTED);
            band(6.92,1.30,7.12,1.05,Finish.RIM);
            band(7.12,1.05,7.86,.26,Finish.SKIN);
            band(7.86,.26,8,.20,Finish.PAINT);
            band(8,.20,8,0,Finish.RIM);
            for (int s : new int[]{-1,1}) {
                if (upgraded) fin(0,s,1.18,2.46,2.94,.26);
                for (int side : new int[]{-1,1}) {
                    double x = .96*s, z = .96*side;
                    box(x-.07,2.54,z-.07,x+.07,5.85,z+.07,Finish.RIM);
                }
            }
        }
        if (paired && cabin) {
            // The rear face sits between the two tail fins, flush with the pipe cells.
            box(-1.15,.78,-2.975,1.15,2.17,-2.72,Finish.RIM);
            box(-1.08,.84,-2.988,1.08,.96,-2.95,Finish.PAINT);
            for (int s : new int[]{-1,1})
                box(s*1.07-.045,.86,-2.99,s*1.07+.045,2.10,-2.94,Finish.BRASS);
        } else if (cabin && upgraded) {
            // Flanges sit behind the input sockets. Their outer faces meet the adjacent pipe.
            double edge = cabin ? 3 : 1.5, width = cabin ? 1 : .5;
            box(-edge+.025,.78,-width-.14,-edge+.27,2.17,width+.14,Finish.RIM);
            box(-edge+.012,.84,-width-.08,-edge+.05,.96,width+.08,Finish.PAINT);
            for (int s : new int[]{-1,1})
                box(-edge+.012,.86,s*(width+.07)-.045,-edge+.06,2.10,s*(width+.07)+.045,Finish.BRASS);
        }
        if (upgraded) portFaces(cabin, paired);
    }

    private void wideBooster() {
        band(0,1.27,0,0,Finish.SEAL);
        band(0,1.27,.48,1.78,Finish.RIM);
        band(.48,1.78,2.28,1.80,Finish.FLUTED);
        band(2.28,1.80,2.57,1.80,Finish.PAINT);
        barrel(2.57,9.04,1.80,4,Finish.SKIN);
        for (double y : new double[]{2.57,6.02,8.74}) seam(y,1.80);
        band(9.04,1.80,9.92,1.82,Finish.FLUTED);
        band(9.92,1.82,10.15,1.65,Finish.RIM);
        band(10.15,1.65,10.31,1.48,Finish.PAINT);
        band(10.31,1.48,11.82,.32,Finish.SKIN);
        band(11.82,.32,12,.20,Finish.RIM);
        band(12,.20,12,0,Finish.SEAL);
        for (int s : new int[]{-1,1}) {
            fin(0,s,1.69,2.96,2.96,.34);
            for (int t : new int[]{-1,1}) {
                double x=1.40*s, z=1.40*t;
                box(x-.08,2.62,z-.08,x+.08,9.86,z+.08,Finish.RIM);
                for (double y : new double[]{2.88,4.44,6.06,8.44,9.60})
                    box(x-.11,y,z-.11,x+.11,y+.12,z+.11,Finish.BRASS);
            }
        }
        // A recessed companion panel spans the second engineering block by the trigger.
        box(-1.06,8.995,1.72,.01,10.03,1.96,Finish.SEAL);
        plane(Finish.PANEL,-1,9,0,10,1.985);
    }

    /** The booster rear duplicates its front panel visually. Interaction stays at the real trigger. */
    private void portFaces(boolean main, boolean paired) {
        ports.forEach((pos,port)->{
            double x=pos.getX()-cx, y=pos.getY(), z=pos.getZ()-cz;
            if (port.type()==IndustrialPort.Type.REDSTONE) {
                // The hatch header spans the panel on the left and the trigger on the right.
                double left=main?x-1:x;
                double depth=z+1;
                box(left-.07,y-.025,depth-.26,x+1.07,y+1.06,depth-.025,Finish.SEAL);
                plane(main?Finish.HEADER:Finish.CONTROL,left,y+(main ? .04 : 0),x+1,y+1,depth);
            } else if (port.type()==IndustrialPort.Type.SIDE_MOUNT) {
                int sign=port.face().getStepX();
                double edge=x+(sign>0?1:0);
                double inner=edge-sign*(paired ? .35 : main ? .16 : .23);
                if (paired) {
                    // A single clamp housing, with a retaining lip and brass pin on each end.
                    double end=z<0 ? -1.10 : 1.10;
                    if (z<0) box(Math.min(inner,edge-sign*.04),y-.10,-1.12,
                            Math.max(inner,edge-sign*.04),y+1.10,1.12,Finish.SEAL);
                    // The pin ends touch at the shared block boundary, the surrounding plates are recessed.
                    box(Math.min(inner,edge),y+.28,end-.085,
                            Math.max(inner,edge),y+.72,end+.085,Finish.BRASS);
                    inner=edge-sign*.039;
                }
                double rim=edge-sign*.022;
                double from=paired && z==0 ? 0 : z-.045, to=paired && z==-1 ? 0 : z+1.045;
                box(Math.min(inner,rim),y-.045,from,Math.max(inner,rim),y+1.045,to,Finish.RIM);
                // A slight recess keeps two joined mounting faces from occupying the same plane.
                double px=edge-sign*.006;
                double a=sign<0?z:z+1, b=sign<0?z+1:z;
                face(Finish.MOUNT,new Vec3(px,y,a),new Vec3(px,y,b),new Vec3(px,y+1,b),new Vec3(px,y+1,a));
            }
        });
    }

    private void seam(double y, double r) {
        band(y,r,y+.055,r+.095,Finish.SEAL);
        band(y+.055,r+.095,y+.195,r+.095,Finish.RIM);
        band(y+.195,r+.095,y+.24,r,Finish.SKIN);
    }

    private void barrel(double bottom, double top, double r, int rows, Finish finish) {
        double step = (top-bottom)/rows;
        for (int i=0; i<rows; i++) band(bottom+i*step,r,bottom+(i+1)*step,r,finish);
    }

    private Vec3 rim(int index, double y, double radius) {
        double[] v = section[index % section.length];
        return new Vec3(v[0]*radius,y,v[1]*radius);
    }

    private void band(double bottom, double r0, double top, double r1, Finish finish) {
        for (int i=0; i<section.length; i++) segment(i,bottom,r0,top,r1,finish);
    }

    private void segment(int i, double y0, double r0, double y1, double r1, Finish finish) {
        face(finish, rim(i,y0,r0), rim(i+1,y0,r0), rim(i+1,y1,r1), rim(i,y1,r1));
    }

    private void windowRow(double low, double high) {
        for (int i=0; i<section.length; i++)
            if (i != 0 && i != section.length/2) segment(i,low,2.94,high,2.94,Finish.WALL);
        for (int sign : new int[]{-1,1}) {
            if (upgraded && low == 15 && sign == 1) continue;
            double z = 2.94*sign;
            reveal(1.47,low,high,z, 1.38,low+.12,high-.12,z+sign*.10,Finish.RIM);
            reveal(1.38,low+.12,high-.12,z+sign*.10,1.32,low+.18,high-.18,z+sign*.10,Finish.BRASS);
            reveal(1.32,low+.18,high-.18,z+sign*.10,1.25,low+.25,high-.25,z,Finish.SEAL);
            plane(Finish.GLASS,-1.25,low+.25,1.25,high-.25,z);
            reveal(1.25,low+.25,high-.25,z,1.18,low+.29,high-.29,z-sign*.10,Finish.RIM);
            reveal(1.18,low+.29,high-.29,z-sign*.10,1.10,low+.16,high-.16,sign*1.32,Finish.FLUTED);
            reveal(1.10,low+.16,high-.16,sign*1.32,1.18,low+.08,high-.08,sign*1.22,Finish.RIM);
        }
    }

    // A plate web, a thick strip of paint and the continuous rail along its swept edge.
    private void fin(double x, int side, double root, double tip, double height, double w) {
        double z0 = side*root, z1 = side*tip;
        double end = height > 4 ? 1.56 : 1.25;
        finStrip(x,w,z0,z1,.15,.15,.38,.38,Finish.RIM);
        finStrip(x,w,z0,z1,.38,.38,height-.58,end-.52,Finish.FLUTED);
        finStrip(x,w,z0,z1,height-.58,end-.52,height-.27,end-.23,Finish.PAINT);
        finStrip(x,w+.05,z0,z1,height-.27,end-.23,height,end,Finish.RIM);
        double inner = side*(root+.39);
        box(x-w-.045,.27,Math.min(z0,inner),x+w+.045,height-.32,Math.max(z0,inner),Finish.RIM);
        for (int sign : new int[]{-1,1}) {
            double bx = x+sign*(w+.05);
            for (double y : new double[]{.54,height-.85})
                box(bx-.03,y,side*(root+.31)-.07,bx+.03,y+.13,side*(root+.31)+.07,Finish.BRASS);
        }
    }

    private void finStrip(double x, double w, double z, double end, double bottom, double endBottom,
                          double top, double endTop, Finish finish) {
        Vec3 a = new Vec3(x-w,bottom,z), b = new Vec3(x+w,bottom,z);
        Vec3 c = new Vec3(x+w,top,z), d = new Vec3(x-w,top,z);
        Vec3 e = new Vec3(x-w,endBottom,end), f = new Vec3(x+w,endBottom,end);
        Vec3 g = new Vec3(x+w,endTop,end), h = new Vec3(x-w,endTop,end);
        face(finish,a,e,h,d);
        face(finish,f,b,c,g);
        face(finish,e,f,g,h);
        face(finish,d,h,g,c);
        if (bottom == .15) face(finish,a,b,f,e);
        face(finish,b,a,d,c);
    }

    private void hatch() {
        // The cabin has two layers of wall. Leave a real 2x2 tunnel from the deck to the exterior.
        box(-1.47,16.993,1.21,1.47,17.45,2.96,Finish.RIM);
        box(-1.47,16.988,2.95,1.47,17.035,3.006,Finish.SEAL);
        box(-1.20,18.08,2.93,1.20,18.21,3.01,Finish.PAINT);
        box(-1,14.94,1.2,1,15.003,3,Finish.FLUTED);
        for (int sign : new int[]{-1,1}) {
            double x=1.24*sign;
            box(VehicleHatch.frame(sign<0),Finish.RIM);
            for (double z : new double[]{1.18,2.99}) {
                box(x-.15,15.05,z-.035,x+.15,16.94,z+.035,Finish.FLUTED);
                box(x-.12,15.88,z-.06,x+.12,16.24,z+.06,Finish.SEAL);
                box(x-.07,15.96,z-.07,x+.07,16.16,z+.07,Finish.LAMP);
            }
        }
        // Cache one leaf. The other is its reflection, both slide into the sides of the hull.
        int start = faces.size();
        box(VehicleHatch.LEAF,Finish.SEAL);
        for (double z : new double[]{2.35,2.58}) {
            box(.045,15.05,z-.03,.96,16.95,z+.03,Finish.WALL);
            box(.08,15.13,z-.04,.9,15.32,z+.04,Finish.PAINT);
            box(.08,16.37,z-.04,.9,16.80,z+.04,Finish.RIM);
            box(.19,16.48,z-.055,.79,16.69,z+.055,Finish.SEAL);
            box(.14,15.65,z-.09,.24,16.14,z+.09,Finish.BRASS);
        }
        leaf.addAll(faces.subList(start, faces.size()));
        faces.subList(start, faces.size()).clear();
    }

    /** Connect two rectangular openings, keeping the aperture free of opaque faces. */
    private void reveal(double w0, double y0, double t0, double z0, double w1, double y1, double t1, double z1, Finish f) {
        Vec3 a = new Vec3(-w0,y0,z0), b = new Vec3(w0,y0,z0), c = new Vec3(w0,t0,z0), d = new Vec3(-w0,t0,z0);
        Vec3 e = new Vec3(-w1,y1,z1), g = new Vec3(w1,y1,z1), h = new Vec3(w1,t1,z1), i = new Vec3(-w1,t1,z1);
        face(f,a,b,g,e);
        face(f,b,c,h,g);
        face(f,c,d,i,h);
        face(f,d,a,e,i);
    }

    private void cargoLocker() {
        // Inset into the wall, aligned with the two clickable block faces.
        box(1.05,15,-1.04,1.30,16.02,1.04,Finish.RIM);
        box(1.03,15.04,-.99,1.06,15.98,.99,Finish.SEAL);
        for (int side : new int[]{-1,1}) {
            double z = side*.485;
            box(1,15.08,z-.46,1.04,15.94,z+.46,Finish.WALL);
            box(.99,15.76,z-.46,1,15.84,z+.46,Finish.PAINT);
            for (int i=0;i<3;i++) {
                double y = 15.21 + i*.085;
                box(.985,y,z-.21,1,y+.035,z+.21,Finish.RIM);
            }
            for (double y : new double[]{15.14,15.67})
                box(.97,y,side*.86-.055,1,y+.075,side*.86+.055,Finish.RIM);
        }
        box(.96,15.36,-.16,1.01,15.73,.16,Finish.SEAL);
        box(.925,15.42,-.105,.97,15.59,.105,Finish.BRASS);
        box(.945,15.64,-.075,.96,15.68,.075,Finish.LAMP);
    }

    private void cabin() {
        box(-1.26,14.88,-1.22,1.26,15,1.22,Finish.RIM);
        box(-1.26,25,-1.22,1.26,25.1,1.22,Finish.WALL);
        for (int side : new int[]{-1,1}) {
            double z = side*1.22;
            if (!upgraded) plane(Finish.WALL,-1.26,15,1.26,SILL,z);
            plane(Finish.WALL,-1.26,17.45,1.26,19.55,z);
            plane(Finish.WALL,-1.26,21.55,1.26,25,z);
            double x = side*1.26;
            for (int y = 15; y < 25; y+=2)
                face(Finish.WALL,new Vec3(x,y,-1.22),new Vec3(x,y,1.22),
                        new Vec3(x,y+2,1.22),new Vec3(x,y+2,-1.22));
            box(-.92,17.63,Math.min(z,z-side*.08),.92,17.80,Math.max(z,z-side*.08),Finish.LAMP);
        }
        box(.08,16.08,-1.23,.92,16.88,-.96,Finish.RIM);
        plane(Finish.PANEL,.14,16.15,.86,16.81,-.951);
    }

    private void plane(Finish f, double x, double y, double right, double top, double z) {
        face(f,new Vec3(x,y,z),new Vec3(right,y,z),new Vec3(right,top,z),new Vec3(x,top,z));
    }

    private void box(AABB bounds, Finish finish) {
        box(bounds.minX,bounds.minY,bounds.minZ,bounds.maxX,bounds.maxY,bounds.maxZ,finish);
    }

    private void box(double x, double y, double z, double right, double top, double back, Finish f) {
        plane(f,x,y,right,top,back);
        plane(f,right,y,x,top,z);
        face(f,new Vec3(x,y,z),new Vec3(x,y,back),new Vec3(x,top,back),new Vec3(x,top,z));
        face(f,new Vec3(right,y,back),new Vec3(right,y,z),new Vec3(right,top,z),new Vec3(right,top,back));
        face(f,new Vec3(x,y,z),new Vec3(right,y,z),new Vec3(right,y,back),new Vec3(x,y,back));
        face(f,new Vec3(x,top,back),new Vec3(right,top,back),new Vec3(right,top,z),new Vec3(x,top,z));
    }

    private static Vec3 forward(Vec3 v) {
        return v.z < 0 ? new Vec3(v.x,v.y,0) : v;
    }

    private void face(Finish f, Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
        // Booster rails and facets crossing z=0 are centred. Keep their forward half
        // and reflect it with the same UVs. The template transform mirrors left/right.
        if (section != MAIN) {
            if (a.z<=0 && b.z<=0 && c.z<=0 && d.z<=0) return;
            a=forward(a);
            b=forward(b);
            c=forward(c);
            d=forward(d);
        }
        Vec3 normal = c.subtract(a).cross(d.subtract(b)).normalize();
        (f == Finish.GLASS ? panes : faces).add(new Face(f,a,b,c,d,normal));
    }

    public static void draw(SpacecraftMultiblock vehicle, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        draw(vehicle,pose,buffers,light,overlay,vehicle.hasCabin() ? Layout.CARGO : Layout.PAIRED,0);
    }

    public static void draw(SpacecraftMultiblock vehicle, PoseStack pose, MultiBufferSource buffers, int light,
                            int overlay, Layout layout, float openness) {
        HullGeometry mesh = switch (layout) {
            case CARGO -> CARGO_SHIP;
            case PAIRED -> vehicle.hasCabin() ? SHIP : BOOSTER;
            case SINGLE -> vehicle.hasCabin() ? SINGLE_SHIP : SINGLE_BOOSTER;
            case ORIGINAL -> vehicle.hasCabin() ? OLD_SHIP : OLD_BOOSTER;
        };
        pose.pushPose();
        pose.translate(mesh.cx,0,mesh.cz);
        // Resolve the current atlas at draw time so a resource reload cannot leave stale UVs.
        var atlas = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS);
        TextureAtlasSprite[] sprites = new TextureAtlasSprite[Finish.values().length];
        for (Finish f : Finish.values()) sprites[f.ordinal()] = atlas.getSprite(f.texture);
        var opaque = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        render(mesh.faces, pose.last(), opaque, sprites, light, overlay);
        if (!vehicle.hasCabin()) {
            pose.pushPose();
            pose.scale(1,1,-1);
            render(mesh.faces,pose.last(),opaque,sprites,light,overlay);
            pose.popPose();
        }
        if (!mesh.leaf.isEmpty()) for (int side : new int[]{1,-1}) {
            pose.pushPose();
            pose.scale(side,1,1);
            pose.translate(openness*VehicleHatch.SLIDE,0,0);
            render(mesh.leaf,pose.last(),opaque,sprites,light,overlay);
            pose.popPose();
        }
        pose.popPose();
        // Read the actual port cells so the rendered face always meets the adjacent IE pipe.
        mesh.ports.forEach((pos, port) -> {
            if (!vehicle.hasCabin() || !port.isFluidInput()) return;
            pose.pushPose();
            pose.translate(pos.getX(),pos.getY(),pos.getZ());
            PortGeometry.draw(pose,buffers,light,overlay,port);
            pose.popPose();
        });
        if (vehicle.hasCabin()) {
            var seat = vehicle.seatFromOrigin();
            pose.pushPose();
            pose.translate(seat.getX(),seat.getY(),seat.getZ());
            SeatGeometry.draw(pose,buffers,light,overlay,Direction.NORTH);
            pose.popPose();
            pose.pushPose();
            pose.translate(mesh.cx,0,mesh.cz);
            var glass = buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
            render(mesh.panes, pose.last(), glass, sprites, light, overlay);
            pose.popPose();
        }
    }

    private static void render(List<Face> faces, PoseStack.Pose pose, VertexConsumer buffer,
                               TextureAtlasSprite[] sprites, int light, int overlay) {
        for (Face f : faces) {
            TextureAtlasSprite sprite = sprites[f.finish.ordinal()];
            int brightness = f.finish == Finish.LAMP ? LightTexture.FULL_BRIGHT : light;
            vertex(buffer,pose,f,f.a,sprite.getU0(),sprite.getV1(),brightness,overlay);
            vertex(buffer,pose,f,f.b,sprite.getU1(),sprite.getV1(),brightness,overlay);
            vertex(buffer,pose,f,f.c,sprite.getU1(),sprite.getV0(),brightness,overlay);
            vertex(buffer,pose,f,f.d,sprite.getU0(),sprite.getV0(),brightness,overlay);
        }
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Face face, Vec3 p,
                               float u, float v, int light, int overlay) {
        Vec3 n = face.normal;
        buffer.addVertex(pose,(float)p.x,(float)p.y,(float)p.z).setColor(0xff000000 | face.finish.tint)
                .setUv(u,v).setOverlay(overlay).setLight(light).setNormal(pose,(float)n.x,(float)n.y,(float)n.z);
    }
}
