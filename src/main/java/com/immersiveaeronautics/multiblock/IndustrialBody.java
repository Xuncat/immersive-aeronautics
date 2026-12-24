package com.immersiveaeronautics.multiblock;

import com.immersiveaeronautics.machine.MachineBlock;
import com.immersiveaeronautics.machine.MachineKind;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Solids shared by rendering, selection and collision. Units are 1/16 block. */
public final class IndustrialBody {
    private IndustrialBody() {}

    public enum Finish {
        DECK, TIMBER, CAST, STEEL, COPPER, BRASS, MANIFOLD, SOCKET, MARKER, TAB, CASING, RADIATOR,
        HEAD, MOTOR, SHROUD, FAN_FRAME, BEARING, DIAL, BEZEL, CONTROL,
        CORE, FIN, PLATE, BAND, GAUGE, POWER,
        // Stock finishes cut from the workshop sheet, independent of the part's dimensions.
        GIRDER, ALLOY, ENAMEL, PORCELAIN, TUBE, UNION, RUBBER, LINING, VENT, WEB,
        DEEP, PAINT, PLINTH, PLANKS, BELT_IN, BELT_OUT, ROLLER, SHAFT, MOTION, GUIDE, SPOOL, COOLING
    }
    public record Box(Finish finish, int x, int y, int z, int x1, int y1, int z1) {}

    /** Octagon about X (a = height) or Y (a = lateral position), with a flat top. */
    public record Drum(Finish finish, boolean horizontal, int start, int end, int a, int depth, double radius) {}
    public record Model(List<Box> boxes, List<Drum> drums) {
        public Model {
            boxes=List.copyOf(boxes);
            drums=List.copyOf(drums);
        }
    }

    private static final Map<IndustrialMultiblock,Model> MODELS = new ConcurrentHashMap<>();
    public static Model model(IndustrialMultiblock template) {
        return MODELS.computeIfAbsent(template,t -> t instanceof WorkshopMultiblock workshop ? workshop.body() : switch(t.kind()) {
            case COMPRESSOR -> new Model(CompressorBody.BOXES,List.of(CompressorBody.RECEIVER,CompressorBody.HEADER));
            case HEAT_EXCHANGER -> new Model(ExchangerBody.BOXES,List.of());
            case REACTOR, LOOM, SPINNER -> WorkshopBody.build(t);
            default -> throw new IllegalArgumentException(t.getUniqueName().toString());
        });
    }

    static void manifolds(List<Box> boxes, IndustrialMultiblock template) {
        template.ports().forEach((pos,port) -> {
            if (port.type()==IndustrialPort.Type.FLUID)
                manifold(boxes,pos.getX()*16,pos.getY()*16,pos.getZ()*16,port.face(),template.kind());
        });
    }

    private static void manifold(List<Box> boxes, int x, int y, int z, Direction face, MachineKind kind) {
        // Recess the housing, keeping the socket and badge exactly on the pipe mating plane.
        boolean rear=face==Direction.NORTH, west=face==Direction.WEST;
        if (kind==MachineKind.HEAT_EXCHANGER) ExchangerBody.nozzle(boxes,x,z,face);
        else if (kind!=MachineKind.COMPRESSOR) {
            // Only the thin flange and shoulder reach the outer wall of the cell.
            if (face.getAxis()==Direction.Axis.Z) {
                int lip=rear?z+1:z+13;
                boxes.add(new Box(Finish.MANIFOLD,x+2,y+2,lip,x+14,y+14,lip+2));
                boxes.add(new Box(Finish.UNION,x+4,y+4,rear?z+3:z+7,x+12,y+12,rear?z+9:z+13));
            } else {
                int lip=west?x+1:x+13;
                boxes.add(new Box(Finish.MANIFOLD,lip,y+2,z+2,lip+2,y+14,z+14));
                boxes.add(new Box(Finish.UNION,west?x+3:x+7,y+4,z+4,west?x+9:x+13,y+12,z+12));
            }
        }
        else boxes.add(new Box(Finish.MANIFOLD,west?x+1:x,y,rear?z+1:z,
                face==Direction.EAST?x+15:x+16,y+16,z+16));
        int edge=west ? x : x+15;
        record Strip(Finish finish, int u, int y, int width, int height) {}
        for (var s : List.of(new Strip(Finish.SOCKET,4,4,8,1), new Strip(Finish.SOCKET,4,11,8,1),
                new Strip(Finish.SOCKET,4,5,1,6), new Strip(Finish.SOCKET,11,5,1,6),
                new Strip(Finish.MARKER,6,12,4,2), new Strip(Finish.TAB,4,14,8,2))) {
            int plane=rear?z:z+15;
            boxes.add(face.getAxis()==Direction.Axis.Z ? new Box(s.finish,x+s.u,y+s.y,plane,x+s.u+s.width,y+s.y+s.height,plane+1)
                    : new Box(s.finish,edge,y+s.y,z+s.u,edge+1,y+s.y+s.height,z+s.u+s.width));
        }
    }

    private record Cell(IndustrialMultiblock template, int x, int y, int z, Direction right, Direction front) {}
    private static final Map<Cell,VoxelShape> CACHE = new ConcurrentHashMap<>();

    public static VoxelShape shape(FormedPartBlockEntity part) {
        return shape(part.master(),part.getBlockPos());
    }

    public static VoxelShape shape(MachineBlockEntity master, BlockPos pos) {
        if (master==null || !master.kind().industrial()) return null;
        var template=IAMultiblocks.formedTemplate(master);
        if (template==null) return null;
        var front = master.getBlockState().getValue(MachineBlock.FACING);
        var right = IAMultiblocks.mirrored(master) ? front.getClockWise() : front.getCounterClockWise();
        var offset = pos.subtract(master.getBlockPos());
        var center = template.getMasterFromOriginOffset();
        var cell = new Cell(template,center.getX()+offset.getX()*right.getStepX()+offset.getZ()*right.getStepZ(), center.getY()+offset.getY(),
                center.getZ()+offset.getX()*front.getStepX()+offset.getZ()*front.getStepZ(), right, front);
        return CACHE.computeIfAbsent(cell, IndustrialBody::build);
    }

    private static VoxelShape build(Cell cell) {
        var pieces = new java.util.ArrayList<VoxelShape>();
        Model model=model(cell.template);
        for (var b : model.boxes) add(pieces,cell,b.x,b.y,b.z,b.x1,b.y1,b.z1);
        // Sample each bevel at strip midpoints, at most half a texel off the rendered diagonal.
        for (var d : model.drums) {
            double r=d.radius*Math.cos(Math.PI/8), s=d.radius*Math.sin(Math.PI/8);
            int along=d.horizontal?cell.x:cell.y;
            int across=d.horizontal?cell.y:cell.x;
            if (d.end<=16*along || d.start>=16*(along+1) || d.a+r<=16*across || d.a-r>=16*(across+1)
                    || d.depth+r<=16*cell.z || d.depth-r>=16*(cell.z+1)) continue;
            strip(pieces,cell,d,-s,s,r);
            int count=(int)Math.ceil(r-s);
            for (int i=0;i<count;i++) {
                double lo=s+(r-s)*i/count, hi=s+(r-s)*(i+1)/count;
                double half=Math.max(s,r+s-(lo+hi)/2);
                strip(pieces,cell,d,lo,hi,half);
                strip(pieces,cell,d,-hi,-lo,half);
            }
        }
        return Shapes.or(Shapes.empty(), pieces.toArray(VoxelShape[]::new));
    }

    private static void strip(List<VoxelShape> out, Cell c, Drum d, double lo, double hi, double half) {
        if (d.horizontal) add(out,c,d.start,d.a+lo,d.depth-half,d.end,d.a+hi,d.depth+half);
        else add(out,c,d.a+lo,d.start,d.depth-half,d.a+hi,d.end,d.depth+half);
    }

    private static void add(List<VoxelShape> out, Cell c, double x, double y, double z,
                            double x1, double y1, double z1) {
        x=Math.max(0,x-16*c.x); y=Math.max(0,y-16*c.y); z=Math.max(0,z-16*c.z);
        x1=Math.min(16,x1-16*c.x); y1=Math.min(16,y1-16*c.y); z1=Math.min(16,z1-16*c.z);
        if (x>=x1 || y>=y1 || z>=z1) return;
        if (c.right.getAxisDirection()==Direction.AxisDirection.NEGATIVE) {
            double old=x; x=16-x1; x1=16-old;
        }
        if (c.front.getAxisDirection()==Direction.AxisDirection.NEGATIVE) {
            double old=z; z=16-z1; z1=16-old;
        }
        out.add(c.front.getAxis()==Direction.Axis.Z ? Block.box(x,y,z,x1,y1,z1) : Block.box(z,y,x,z1,y1,x1));
    }
}
