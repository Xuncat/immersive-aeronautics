package com.immersiveaeronautics.client;

import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.multiblock.IndustrialBody;
import com.immersiveaeronautics.multiblock.IndustrialBody.Box;
import com.immersiveaeronautics.client.IndustrialGeometry.Surface;
import com.immersiveaeronautics.multiblock.IndustrialBody.Finish;
import com.immersiveaeronautics.multiblock.IndustrialMultiblock;
import com.immersiveaeronautics.multiblock.IndustrialPort;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import static com.immersiveaeronautics.client.IndustrialGeometry.Surface.COMPRESSOR;
import static com.immersiveaeronautics.client.IndustrialGeometry.Surface.CONTROL;
import static com.immersiveaeronautics.client.IndustrialGeometry.Surface.EXCHANGER;
import static com.immersiveaeronautics.client.IndustrialGeometry.Surface.TERMINAL;
import static com.immersiveaeronautics.client.IndustrialGeometry.v;

/** One texel per sixteenth. Both machines share the original manifold, socket and marker patches. */
final class SheetGeometry {
    private SheetGeometry() {}
    static final float WIDTH = 128, HEIGHT = 144;

    // One source pixel per sixteenth. Crop at the edge of the part, never across a sprite boundary.
    record Patch(int u, int v, IndustrialGeometry.Surface sheet) {
        Patch(int u, int v) { this(u,v,COMPRESSOR); }
        IndustrialGeometry.Region crop(int width, int height) {
            if (u<0 || v<0 || u+width>WIDTH || v+height>HEIGHT) throw new IllegalArgumentException("UV outside "+sheet);
            return new IndustrialGeometry.Region(u/WIDTH, v/HEIGHT, (u+width)/WIDTH, (v+height)/HEIGHT);
        }
    }

    private static final Patch DECK = new Patch(0,0), BEAM = new Patch(0,48);
    private static final Patch COOLER = new Patch(48,80), DRIVE = new Patch(80,48);
    private static final Patch UNDER = new Patch(48,112), FINS = new Patch(96,48);
    private static final Patch STEEL = new Patch(80,16), IRON = new Patch(96,16), WOOD = new Patch(112,16);
    private static final Patch PIPE = new Patch(80,32), COLLAR = new Patch(112,32);
    private static final Patch ELBOW = new Patch(96,32);
    private static final Patch WELL = new Patch(112,64);

    static void build(IndustrialGeometry mesh, IndustrialMultiblock template) {
        boolean exchanger=template==IAMultiblocks.HEAT_EXCHANGER;
        boolean reactor=template==IAMultiblocks.REACTOR_PE || template==IAMultiblocks.REACTOR_PTFE;
        for (Box b : IndustrialBody.model(template).boxes()) {
            var port=template.ports().get(new BlockPos(b.x()/16,b.y()/16,b.z()/16));
            int x=b.x(), y=b.y(), z=b.z(), X=b.x1(), Y=b.y1(), Z=b.z1();
            face(mesh,b,port,exchanger,reactor,Direction.SOUTH,v(x,y,Z),v(X,y,Z),v(X,Y,Z),v(x,Y,Z));
            face(mesh,b,port,exchanger,reactor,Direction.NORTH,v(X,y,z),v(x,y,z),v(x,Y,z),v(X,Y,z));
            face(mesh,b,port,exchanger,reactor,Direction.UP,v(x,Y,Z),v(X,Y,Z),v(X,Y,z),v(x,Y,z));
            face(mesh,b,port,exchanger,reactor,Direction.DOWN,v(x,y,z),v(X,y,z),v(X,y,Z),v(x,y,Z));
            face(mesh,b,port,exchanger,reactor,Direction.WEST,v(x,y,z),v(x,y,Z),v(x,Y,Z),v(x,Y,z));
            face(mesh,b,port,exchanger,reactor,Direction.EAST,v(X,y,Z),v(X,y,z),v(X,Y,z),v(X,Y,Z));
        }
        if (template==IAMultiblocks.COMPRESSOR) CompressorGeometry.receivers(mesh);
    }

    private static void face(IndustrialGeometry mesh, Box part, IndustrialPort port, boolean exchanger, boolean reactor, Direction side,
                             Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
        int w=side.getAxis()==Direction.Axis.X ? part.z1()-part.z() : part.x1()-part.x();
        int h=side.getAxis()==Direction.Axis.Y ? part.z1()-part.z() : part.y1()-part.y();
        boolean front=side==Direction.SOUTH, top=side==Direction.UP;
        // Reassemble one IE socket across the recessed housing, raised rim and badge.
        boolean tab=part.finish()==Finish.TAB;
        if (tab || ((part.finish()==Finish.MANIFOLD || part.finish()==Finish.SOCKET || part.finish()==Finish.MARKER)
                && side==port.face())) {
            int u=switch(port.face()) {
                case SOUTH -> part.x() & 15;
                case NORTH -> (-part.x1()) & 15;
                case EAST -> (-part.z1()) & 15;
                case WEST -> part.z() & 15;
                default -> throw new IllegalArgumentException("Unexpected pipe face "+side);
            };
            Surface surface=reactor ? switch(port.face()) {
                case NORTH -> Surface.IN_N;
                case SOUTH -> Surface.IN_S;
                case EAST -> Surface.IN_E;
                case WEST -> Surface.IN_W;
                default -> throw new IllegalArgumentException();
            } : Surface.IE_PORT;
            // Repeat the centre colour above the pipe collar. Preserve the underlying socket artwork.
            boolean input=reactor || port.isFluidInput();
            mesh.quad(surface,a,b,c,d,tab ? PortGeometry.fluidRegion(input,7,2,2,2)
                    : PortGeometry.fluidRegion(input,u,(-part.y1()) & 15,w,h));
            return;
        }
        if (part.finish()==Finish.PLANKS || part.finish()==Finish.PLINTH) {
            if (top) {
                boolean steel=part.finish()==Finish.PLINTH;
                int width=steel?112:80;
                int u=part.x()==32 ? width-w:part.x();
                mesh.quad(steel?EXCHANGER:COMPRESSOR,a,b,c,d,new Patch(u,part.z()).crop(w,h));
            } else if(side.getAxis().isVertical()) mesh.quad(Surface.STOCK_FRAME,a,b,c,d);
            else mesh.quad(COMPRESSOR,a,b,c,d,BEAM.crop(w,h));
            return;
        }
        if (part.finish()==Finish.COOLING && top) {
            mesh.quad(Surface.FAN,a,b,c,d);
            return;
        }
        // Two dark fan wells separated by a single steel panel.
        if (part.finish()==Finish.SHROUD && front) {
            mesh.quad(COMPRESSOR,a,a.add(1,0,0),d.add(1,0,0),d,WELL.crop(16,16));
            mesh.quad(COMPRESSOR,a.add(1,0,0),b.add(-1,0,0),c.add(-1,0,0),d.add(1,0,0),IRON.crop(16,16));
            mesh.quad(COMPRESSOR,b.add(-1,0,0),b,c,c.add(-1,0,0),WELL.crop(16,16));
            return;
        }
        if ((part.finish()==Finish.MOTOR && top) || (part.finish()==Finish.POWER && (part.y()==0?side==Direction.NORTH:top))) {
            mesh.quad(TERMINAL,a,b,c,d);
            return;
        }
        if (part.finish()==Finish.CONTROL && front) {
            mesh.quad(CONTROL,a,b,c,d,new IndustrialGeometry.Region(0,.5f-h/32f,1,.5f+h/32f));
            return;
        }
        Patch patch=switch (part.finish()) {
            case DECK -> !side.getAxis().isVertical() ? BEAM :
                    exchanger ? new Patch(part.x(),part.z(),EXCHANGER) : DECK;
            case TIMBER -> WOOD;
            case CAST, CONTROL, POWER -> IRON;
            case STEEL -> STEEL;
            case COPPER -> w>h ? ELBOW : PIPE;
            case BRASS -> COLLAR;
            case MANIFOLD -> (!exchanger && front && part.z()==16 ? new Patch(part.x(),96) : STEEL);
            case SOCKET, MARKER -> IRON;
            case CASING -> side.getAxis()==Direction.Axis.Y ? UNDER : new Patch(16,96);
            case SHROUD -> side.getAxis()==Direction.Axis.X ? IRON : UNDER;
            case FAN_FRAME -> front ? new Patch(112+part.x()%16,32-part.y1()) : IRON;
            case BEARING -> front ? new Patch(112,80) : IRON;
            case RADIATOR -> side==Direction.NORTH ? COOLER : UNDER;
            case HEAD -> side.getAxis().isVertical() ? STEEL : FINS;
            case MOTOR -> front ? DRIVE : STEEL;
            case FIN -> new Patch(part.x()-24,side.getAxis().isVertical()?60:56,EXCHANGER);
            case CORE, BAND -> new Patch(0,100,EXCHANGER);
            case PLATE -> new Patch(0,64,EXCHANGER);
            case GAUGE -> front ? new Patch(88,104,EXCHANGER) : IRON;
            case DIAL, BEZEL -> front ? new Patch(80+part.x()-35,30-part.y1()) : IRON;
            default -> null;
        };
        if(patch!=null) mesh.quad(patch.sheet(),a,b,c,d,patch.crop(w,h));
        else mesh.quad(stock(part.finish()),a,b,c,d);
    }

    static Surface stock(Finish f) {
        return switch(f) {
            case GIRDER, COOLING -> Surface.STOCK_FRAME;
            case ALLOY -> Surface.STOCK_STEEL;
            case ENAMEL -> Surface.ENAMEL;
            case PORCELAIN -> Surface.CERAMIC;
            case TUBE -> Surface.STOCK_COPPER;
            case UNION -> Surface.STOCK_BRASS;
            case RUBBER -> Surface.STOCK_BLACK;
            case LINING -> Surface.LINER;
            case VENT -> Surface.GRILLE;
            case DEEP -> Surface.DARK;
            case PAINT -> Surface.RED;
            case SHAFT, ROLLER -> Surface.STOCK_RIM;
            case BELT_IN -> Surface.STOCK_BLUE;
            case BELT_OUT -> Surface.STOCK_AMBER;
            default -> throw new IllegalArgumentException(f.name());
        };
    }
}
