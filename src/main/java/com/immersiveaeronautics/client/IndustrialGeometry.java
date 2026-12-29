package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.machine.MachineKind;
import com.immersiveaeronautics.multiblock.IndustrialMultiblock;
import com.immersiveaeronautics.multiblock.IndustrialPort;
import com.immersiveaeronautics.multiblock.IndustrialBody;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static com.immersiveaeronautics.client.IndustrialGeometry.Surface.*;

/** Static metalwork, in sixteenths of a block. Front is +Z, as in the IE templates. */
public final class IndustrialGeometry {
    enum Surface {
        // Standalone blower keeps its own legacy finishes.
        STEEL("formed_part"), FRAME("formed_part",0x999999), BLACK("formed_part",0x484747),
        RIM("ptfe",0xaaaaa3), BLADE("ptfe",0xc2c3b9), BRASS("ptfe",0xcf9542),
        COPPER("engineering_plastic",0xbc6441), BLUE("ptfe",0x3887bb), AMBER("ptfe",0xf39b32),
        IE_PORT(PortGeometry.COMPONENTS),
        CAP_IN(ResourceLocation.parse("immersiveengineering:block/metal_device/capacitor_mv_side_in")),
        CAP_OUT(ResourceLocation.parse("immersiveengineering:block/metal_device/capacitor_mv_side_out")),
        IN_N(Direction.NORTH), IN_S(Direction.SOUTH), IN_E(Direction.EAST), IN_W(Direction.WEST),
        STOCK_FRAME(0), STOCK_STEEL(1), ENAMEL(2), CERAMIC(3), STOCK_COPPER(4), STOCK_BRASS(5), STOCK_BLACK(6), LINER(7),
        GRILLE(8), FABRIC(9), THREAD(10), DARK(11), RED(12), STOCK_BLUE(13), STOCK_AMBER(14), STOCK_RIM(15),
        BRONZE(4,0xcd995d), PE(10,0xffedca), GOLD_THREAD(10,0xffc553),
        WIRE(10,0xa6afbd), MESH(9,0xb1bac4), HEMP(9,0xb6996e), GOLD_CLOTH(9,0xffc353),
        FAN("formed/fan"), COMPRESSOR("formed/compressor_body"), EXCHANGER("formed/exchanger_body"),
        TERMINAL("formed/power"), CONTROL("formed/signal"), SIGNAL_ON("formed/signal_on");

        final ResourceLocation id;
        final int tint, swatch;
        final Direction face;
        Surface(ResourceLocation id) { this(id,0xffffff,-1,null); }
        Surface(Direction face) { this(PortGeometry.COMPONENTS,0xffffff,-1,face); }
        Surface(String name,int tint) { this(texture(name),tint,-1,null); }
        Surface(String name) { this(texture(name)); }
        Surface(int stock) { this(stock,0xffffff); }
        Surface(int stock,int tint) { this(texture("formed/workshop"),tint,stock,null); }
        Surface(ResourceLocation id,int tint,int swatch,Direction face) {
            this.id=id;
            this.tint=0xff000000|tint;
            this.swatch=swatch;
            this.face=face;
        }
        private static ResourceLocation texture(String name) {
            return ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID,"block/"+name);
        }
        Region cut(double w,double h) {
            if(w>128.001 || h>64.001 || swatch<0) throw new IllegalArgumentException(name()+" "+w+" x "+h);
            float u=(swatch%2)*.5f,v=(swatch/2)*.125f;
            return new Region(u,v,u+(float)w/256,v+(float)h/512);
        }
    }

    record Region(float au, float av, float bu, float bv, float cu, float cv, float du, float dv) {
        Region(float left, float top, float right, float bottom) {
            this(left,bottom,right,bottom,right,top,left,top);
        }
    }
    record Face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 normal, Region region) {}
    private record Drive(IndustrialBody.Drum axis, IndustrialGeometry mesh, float speed) {}

    private final List<Drive> drives=new ArrayList<>();
    private IndustrialGeometry shuttle, reed, belts, filaments;
    private IndustrialGeometry[] heddles, warp;
    private final Map<Surface,List<Face>> mesh = new EnumMap<>(Surface.class);
    private static final Map<IndustrialMultiblock,IndustrialGeometry> MODELS = Map.of(
            IAMultiblocks.COMPRESSOR, new IndustrialGeometry(IAMultiblocks.COMPRESSOR),
            IAMultiblocks.HEAT_EXCHANGER, new IndustrialGeometry(IAMultiblocks.HEAT_EXCHANGER),
            IAMultiblocks.SPINNER, new IndustrialGeometry(IAMultiblocks.SPINNER),
            IAMultiblocks.LOOM, new IndustrialGeometry(IAMultiblocks.LOOM),
            IAMultiblocks.REACTOR_PE, new IndustrialGeometry(IAMultiblocks.REACTOR_PE),
            IAMultiblocks.REACTOR_PTFE, new IndustrialGeometry(IAMultiblocks.REACTOR_PTFE));

    static {
        // Only the fixed shell belongs to this mesh. Shafts and textile
        // mechanisms have separate transforms and must keep their own faces.
        for (var model : MODELS.values()) IndustrialFaces.trim(model.mesh);
    }

    IndustrialGeometry() {}
    private IndustrialGeometry(IndustrialMultiblock template) {
        SheetGeometry.build(this,template);
        if(template.kind()==MachineKind.COMPRESSOR || template.kind()==MachineKind.HEAT_EXCHANGER) return;
        for(var d:IndustrialBody.model(template).drums()) {
            boolean loom=template.kind()==MachineKind.LOOM;
            float speed=switch(d.finish()) {
                case MOTION -> loom?3.5f:9;
                case GUIDE -> loom?3:-15;
                case WEB, SPOOL, ROLLER -> loom?3.5f:9;
                default -> 0;
            };
            Surface finish=switch(d.finish()){
                case WEB -> FABRIC;
                case SPOOL -> THREAD;
                case GUIDE -> loom?THREAD:STOCK_RIM;
                case MOTION -> template.corrosionResistant()?STOCK_STEEL:STOCK_COPPER;
                default -> SheetGeometry.stock(d.finish());
            };
            if(speed==0) drum(d,finish);
            else {
                var rotor=new IndustrialGeometry();
                rotor.drum(d,finish);
                // A brass key makes the rotation legible on the two short couplings.
                if(d.finish()==IndustrialBody.Finish.MOTION) {
                    if(loom) {
                        for(int side:new int[]{-1,1}) {
                            int y=side>0?25:17, z=side>0?42:34;
                            rotor.box(STOCK_STEEL,79,y,39,80,y+4,41);
                            rotor.box(STOCK_STEEL,79,22,z,80,24,z+4);
                        }
                    }
                    else rotor.box(STOCK_BRASS,23,53,28,25,56,28.5);
                }
                drives.add(new Drive(d,rotor,speed));
            }
        }
        if(template.kind()==MachineKind.SPINNER) spinner();
        if(template.kind()==MachineKind.LOOM) loom();
        template.ports().forEach((pos,port)->{
            if(port.type()!=IndustrialPort.Type.ITEM) return;
            if(belts==null) belts=new IndustrialGeometry();
            int x=pos.getX()*16, y=pos.getY()*16, z=pos.getZ()*16;
            for(int i=0;i<12;i+=4) belts.box(STOCK_RIM,x+i,y+2,z+2,x+i+.7,y+2.4,z+14);
        });
    }

    private void spinner() {
        filaments=new IndustrialGeometry();
        for(int i=0;i<8;i++) {
            int x=17+2*i;
            box(THREAD,x,32,30,x+.55,37,30.5);
            filaments.box(PE,x,36,30.5,x+.55,36.8,30.75);
            double end=20.25+i;
            quad(THREAD,v(end,27,38),v(end+.6,27,38),v(x+.55,32,30.5),v(x,32,30.5));
        }
    }

    private void loom() {
        // Two opposed harnesses open the shed for each pass. Beat only at the ends.
        heddles=new IndustrialGeometry[]{new IndustrialGeometry(),new IndustrialGeometry()};
        warp=new IndustrialGeometry[]{new IndustrialGeometry(),new IndustrialGeometry()};
        for(int i=0;i<2;i++) {
            var bank=heddles[i];
            bank.box(STOCK_FRAME,14,35,18+i*2,66,36,19+i*2);
            for(int x=15+2*i;x<65;x+=4) {
                // The rear ends stay on the warp beam as the two heddle frames rise and fall.
                warp[i].quad(THREAD,v(x,31,14),v(x+.8,31,14),v(x+.8,36,18),v(x,36,18));
                bank.quad(THREAD,v(x,36,18),v(x+.8,36,18),v(x+.8,36,32),v(x,36,32));
                warp[i].quad(THREAD,v(x,31,34),v(x+.8,31,34),v(x+.8,36,32),v(x,36,32));
            }
        }
        shuttle=new IndustrialGeometry();
        shuttle.box(STOCK_COPPER,-4,35,26,4,37,29);
        shuttle.box(STOCK_BRASS,-3,35.3,29,3,36.7,30);
        reed=new IndustrialGeometry();
        reed.box(BRONZE,14,30,32,66,32,34);
        for(int x=15;x<65;x+=2) reed.box(STOCK_RIM,x+1,32,33,x+1.5,35,33.5);
        // Terminate inside the inscribed radius, including when a flat faces the fabric.
        quad(FABRIC,v(16,28,40),v(64,28,40),v(64,31,34),v(16,31,34));
    }

    private void animate(PoseStack pose,MultiBufferSource buffers,int light,int overlay,float ticks,Surface cloth) {
        for (var drive:drives) {
            var d=drive.axis;
            double x=d.horizontal()?0:d.a()/16., y=d.horizontal()?d.a()/16.:0, z=d.depth()/16.;
            pose.pushPose();
            pose.translate(x,y,z);
            pose.mulPose((d.horizontal()?Axis.XP:Axis.YP).rotationDegrees(ticks*drive.speed));
            pose.translate(-x,-y,-z);
            drive.mesh.renderMesh(pose,buffers,light,overlay,false,cloth,ticks);
            pose.popPose();
        }
        if(filaments!=null) {
            pose.pushPose();
            pose.translate(0,-(ticks%8)/32.,0);
            filaments.renderMesh(pose,buffers,light,overlay,false);
            pose.popPose();
        }
        if(shuttle!=null) {
            double phase=ticks*Math.PI/12, swing=Math.cos(phase);
            double lift=3*Math.clamp(Math.sin(phase)*2.5,-1,1);
            for(int i=0;i<2;i++) {
                pose.pushPose();
                double rise=i==0?lift:-lift;
                pose.translate(0,rise/16,0);
                heddles[i].renderMesh(pose,buffers,light,overlay,false,cloth,ticks);
                pose.popPose();
                // Anchor the warp ends at the cloth while the opposite edge follows the heddle.
                pose.pushPose();
                pose.translate(0,31/16.,0);
                pose.scale(1,(float)(1+rise/5),1);
                pose.translate(0,-31/16.,0);
                warp[i].renderMesh(pose,buffers,light,overlay,false,cloth,ticks);
                pose.popPose();
            }
            pose.pushPose();
            pose.translate((40-25*swing)/16,0,0);
            shuttle.renderMesh(pose,buffers,light,overlay,false);
            pose.popPose();
            pose.pushPose();
            pose.translate(0,0,2*Math.pow(swing,8)/16);
            reed.renderMesh(pose,buffers,light,overlay,false);
            pose.popPose();
        }
        if(belts!=null) {
            pose.pushPose();
            pose.translate((ticks%4)/16.,0,0);
            belts.renderMesh(pose,buffers,light,overlay,false);
            pose.popPose();
        }
    }

    static Vec3 v(double x, double y, double z) {
        return new Vec3(x/16,y/16,z/16);
    }

    void quad(Surface s, Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
        quad(s,a,b,c,d,s.swatch<0?null:s.cut(16*a.distanceTo(b),16*a.distanceTo(d)));
    }

    void quad(Surface s, Vec3 a, Vec3 b, Vec3 c, Vec3 d, Region region) {
        Vec3 normal = b.subtract(a).cross(d.subtract(a)).normalize();
        mesh.computeIfAbsent(s, k -> new ArrayList<>()).add(new Face(a,b,c,d,normal,region));
    }

    private void front(Surface s, double x, double y, double z, double x1, double y1) {
        quad(s,v(x,y,z),v(x1,y,z),v(x1,y1,z),v(x,y1,z));
    }

    private void back(Surface s, double x, double y, double z, double x1, double y1) {
        front(s,x1,y,z,x,y1);
    }

    private void top(Surface s, double x, double y, double z, double x1, double z1) {
        quad(s,v(x,y,z1),v(x1,y,z1),v(x1,y,z),v(x,y,z));
    }

    void box(Surface s, double x, double y, double z, double x1, double y1, double z1) {
        front(s,x,y,z1,x1,y1);
        back(s,x,y,z,x1,y1);
        top(s,x,y1,z,x1,z1);
        top(s,x,y,z1,x1,z);
        quad(s,v(x,y,z),v(x,y,z1),v(x,y1,z1),v(x,y1,z));
        quad(s,v(x1,y,z1),v(x1,y,z),v(x1,y1,z),v(x1,y1,z1));
    }

    private static Vec3 ring(boolean horizontal, double length, double x, double z, double radius, int index) {
        double angle = (index+.5)*Math.PI/4;
        double a = x+radius*Math.sin(angle), b = z+radius*Math.cos(angle);
        return horizontal ? v(length,b,a) : v(a,length,b);
    }

    private void drum(IndustrialBody.Drum axis,Surface s) {
        boolean horizontal=axis.horizontal();
        int from=axis.start(),to=axis.end();
        double x=horizontal?axis.depth():axis.a(), z=horizontal?axis.a():axis.depth();
        Vec3 first=horizontal?v(from,z,x):v(x,from,z);
        Vec3 last=horizontal?v(to,z,x):v(x,to,z);
        for(int i=0;i<8;i++) {
            var a=ring(horizontal,from,x,z,axis.radius(),i);
            var b=ring(horizontal,from,x,z,axis.radius(),i+1);
            var c=ring(horizontal,to,x,z,axis.radius(),i+1);
            var d=ring(horizontal,to,x,z,axis.radius(),i);
            quad(s,a,b,c,d);
            cap(s,first,b,a,horizontal);
            cap(s,last,d,c,horizontal);
        }
    }

    private void cap(Surface s,Vec3 center,Vec3 a,Vec3 b,boolean horizontal) {
        var uv=s.cut(32,32);
        float u=uv.bu(),v=uv.av();
        float ua=u+(float)(a.z-center.z)/16,ub=u+(float)(b.z-center.z)/16;
        float va=v+(float)(horizontal?center.y-a.y:center.x-a.x)/32;
        float vb=v+(float)(horizontal?center.y-b.y:center.x-b.x)/32;
        quad(s,center,a,a,b,new Region(u,v,ua,va,ua,va,ub,vb));
    }

    public static void draw(IndustrialMultiblock template, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        draw(template, pose, buffers, light, overlay, false);
    }

    public static void draw(IndustrialMultiblock template, PoseStack pose, MultiBufferSource buffers, int light, int overlay, boolean powered) {
        draw(template,pose,buffers,light,overlay,powered,Direction.EAST,0,FABRIC,0,true);
    }

    public static void draw(IndustrialMultiblock template, PoseStack pose, MultiBufferSource buffers, int light, int overlay, boolean powered, Direction outlet, float ticks, Surface cloth, float fraction, boolean charged) {
        if (template instanceof com.immersiveaeronautics.multiblock.WorkshopMultiblock workshop) {
            WorkshopGeometry.draw(workshop,pose,buffers,light,overlay,outlet,ticks,cloth,fraction,charged);
            return;
        }
        var model=MODELS.get(template);
        model.renderMesh(pose,buffers,light,overlay,powered,cloth,ticks,outlet);
        if(template==IAMultiblocks.COMPRESSOR) {
            CompressorGeometry.drawFans(pose,buffers,light,overlay,ticks);
            return; // Its manifold housings include the pipe faces.
        }
        if(template==IAMultiblocks.HEAT_EXCHANGER) {
            ExchangerGeometry.draw(pose,buffers,light,overlay,fraction);
            return;
        }
        model.animate(pose,buffers,light,overlay,ticks,cloth);
    }

    void renderMesh(PoseStack pose, MultiBufferSource buffers, int light, int overlay, boolean powered) {
        renderMesh(pose,buffers,light,overlay,powered,FABRIC,0);
    }

    private void renderMesh(PoseStack pose, MultiBufferSource buffers, int light, int overlay, boolean powered, Surface cloth, float ticks) {
        renderMesh(pose,buffers,light,overlay,powered,cloth,ticks,null);
    }

    private void renderMesh(PoseStack pose, MultiBufferSource buffers,int light,int overlay,boolean powered,Surface cloth,float ticks,Direction outlet) {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        var matrix = pose.last();
        mesh.forEach((base, faces) -> {
            // Change only the web and filaments. Rollers, casing and manual previews keep their finishes.
            var surface=switch(base){
                case THREAD -> cloth==GOLD_CLOTH?GOLD_THREAD:cloth==MESH?WIRE:base;
                case FABRIC -> cloth;
                case CONTROL -> powered?SIGNAL_ON:base;
                default -> base;
            };
            var sprite = atlas.apply(surface.id);
            float u0=sprite.getU0(),u1=sprite.getU1();
            if(surface==FAN){
                // Same 16 px face at every angle. Five blades advance one pitch in ten ticks.
                int frame=(int)(ticks*1.6f)%16;
                u0=sprite.getU(frame/16f);
                u1=sprite.getU((frame+1)/16f);
            }
            float v0=sprite.getV0(),v1=sprite.getV1();
            for (var face : faces) {
                Region r=face.region;
                // Reactor flange faces are built from the blue (input) patch. Orange sits one row below.
                float offset=surface.face!=null && surface.face==outlet ? 16/128f:0;
                vertex(buffer,matrix,surface,face.a,face.normal,
                        r==null?u0:sprite.getU(r.au),r==null?v1:sprite.getV(r.av+offset),light,overlay);
                vertex(buffer,matrix,surface,face.b,face.normal,
                        r==null?u1:sprite.getU(r.bu),r==null?v1:sprite.getV(r.bv+offset),light,overlay);
                vertex(buffer,matrix,surface,face.c,face.normal,
                        r==null?u1:sprite.getU(r.cu),r==null?v0:sprite.getV(r.cv+offset),light,overlay);
                vertex(buffer,matrix,surface,face.d,face.normal,
                        r==null?u0:sprite.getU(r.du),r==null?v0:sprite.getV(r.dv+offset),light,overlay);
            }
        });
    }

    private static void vertex(VertexConsumer target, PoseStack.Pose matrix, Surface s, Vec3 point, Vec3 normal,
                               float u, float v, int light, int overlay) {
        target.addVertex(matrix,(float)point.x,(float)point.y,(float)point.z).setColor(s.tint)
                .setUv(u,v).setOverlay(overlay).setLight(light).setNormal(matrix,(float)normal.x,(float)normal.y,(float)normal.z);
    }
}
