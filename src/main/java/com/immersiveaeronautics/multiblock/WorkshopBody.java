package com.immersiveaeronautics.multiblock;

import com.immersiveaeronautics.machine.MachineKind;
import com.immersiveaeronautics.multiblock.IndustrialBody.Box;
import com.immersiveaeronautics.multiblock.IndustrialBody.Drum;
import com.immersiveaeronautics.multiblock.IndustrialBody.Finish;
import com.immersiveaeronautics.multiblock.IndustrialBody.Model;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

import static com.immersiveaeronautics.multiblock.IndustrialBody.Finish.*;

/** Fixed assemblies and shaft envelopes, in template coordinates. +Z is the operator side. */
final class WorkshopBody {
    private final List<Box> boxes=new ArrayList<>();
    private final List<Drum> drums=new ArrayList<>();

    static Model build(IndustrialMultiblock t) {
        var b=new WorkshopBody();
        boolean vessel=t.kind()==MachineKind.REACTOR;
        int width=t.getSize(null).getX()*16, center=width/2;
        // Cut the deck around the controls so the visible labels never coincide with a beam.
        Finish floor=vessel?PLINTH:PLANKS;
        b.box(floor,0,0,0,center-8,8,48);
        b.box(floor,center+8,0,0,width,8,48);
        b.box(floor,center-8,0,vessel?9:0,center+8,8,39);
        b.box(CONTROL,center-8,0,39,center+8,16,48);
        if (vessel) b.box(POWER,center-8,0,0,center+8,16,9);
        else {
            b.box(POWER,center-8,41,0,center+8,48,16);
            b.box(GIRDER,center-6,16,3,center+6,41,13);
            b.box(VENT,center-5,25,2,center+5,38,3);
        }
        IndustrialBody.manifolds(b.boxes,t);
        t.ports().forEach((p,port)->{
            if(port.type()==IndustrialPort.Type.ITEM)
                b.conveyor(p.getX()*16,p.getY()*16,p.getZ()*16,port.face()==Direction.WEST);
        });
        switch(t.kind()) {
            case SPINNER -> b.spinner();
            case LOOM -> b.loom();
            case REACTOR -> b.reactor(t.corrosionResistant());
            default -> throw new IllegalArgumentException();
        }
        return new Model(b.boxes,b.drums);
    }

    private void box(Finish f,int x,int y,int z,int X,int Y,int Z) {
        boxes.add(new Box(f,x,y,z,X,Y,Z));
    }

    private void conveyor(int x,int y,int z,boolean in) {
        box(RUBBER,x,y,z,x+16,y+2,z+16);
        for(int edge:new int[]{z,z+14}) {
            box(GIRDER,x,y+2,edge,x+16,y+3,edge+2);
            box(in?BELT_IN:BELT_OUT,x+4,y+3,edge,x+12,y+4,edge+2);
            box(ALLOY,x+2,y+3,edge,x+4,y+10,edge+2);
            box(ALLOY,x+12,y+3,edge,x+14,y+10,edge+2);
        }
        box(GIRDER,x+1,y+10,z,x+15,y+12,z+16);
        int inner=in?x+14:x;
        box(DEEP,inner,y+2,z+2,inner+2,y+10,z+14);
    }

    private void bed(int x,int width) {
        box(GIRDER,x,8,2,x+width,10,46);
        for(int z:new int[]{4,34}) {
            box(ALLOY,x+2,10,z,x+width-2,15,z+10);
            box(GIRDER,x+1,15,z,x+width-1,16,z+10);
        }
    }

    private void reactor(boolean cold) {
        // Feet stop below the body. Free the entire upper circumference for the pressure jacket.
        Finish band=cold?ALLOY:TUBE, shell=cold?ENAMEL:ALLOY;
        for(int x:new int[]{4,34}) {
            bed(x,10);
            for(int z:new int[]{6,35}) {
                box(GIRDER,x+2,16,z,x+8,25,z+7);
                box(band,x+1,25,z-1,x+9,27,z+8);
                int footX=x==4?9:32, footZ=z==6?10:31;
                box(GIRDER,footX,26,footZ,footX+7,28,footZ+7);
            }
        }
        box(GIRDER,12,9,10,36,16,38);
        box(ALLOY,16,16,13,32,26,35);
        box(GIRDER,19,16,34,29,24,42);
        box(VENT,20,17,42,28,23,43);
        tank(GIRDER,24,28,14);
        tank(band,28,30,20);
        tank(shell,30,44,19);
        // Inspection strip on the front bevel, clear of the pipe coupling.
        box(GIRDER,33,31,35,37,43,40);
        box(LINING,34,32,40,36,42,41);
        for(int y:new int[]{31,41}) box(band,33,y,40,37,y+2,42);
        for(int y:new int[]{34,37,40}) box(ALLOY,36,y,40,37,y+1,41);
        tank(cold?LINING:PORCELAIN,44,45,19.5);
        tank(band,45,47,20.5);
        tank(GIRDER,47,48,18);
        for(int x:new int[]{11,34}) for(int z:new int[]{11,34})
            box(UNION,x,47,z,x+3,48,z+3);
        // Four independent tie bars follow the cross-shaped top layer, leaving its corners clear.
        tank(shell,48,51,12);
        for(int a:new int[]{7,32}) {
            box(band,21,48,a,27,50,a+9);
            box(band,a,48,21,a+9,50,27);
        }
        tank(GIRDER,51,52,9);
        tank(SHAFT,52,57,2.5);
        tank(MOTION,53,56,4.5);
        for(int x:new int[]{17,29}) box(ALLOY,x,52,21,x+2,57,27);
        tank(GIRDER,57,58,8);
        if(cold) {
            // A separate cold-side return loop and short, ribbed reduction head.
            for(int x:new int[]{8,36}) {
                box(ALLOY,x,50,22,x+4,58,26);
                box(UNION,x-1,55,21,x+5,57,27);
            }
            box(ALLOY,12,57,22,17,59,26);
            box(ALLOY,31,57,22,36,59,26);
            tank(ENAMEL,58,63,7);
            for(int y:new int[]{59,61,63}) tank(ALLOY,y,y+1,8);
        } else {
            tank(PAINT,58,63,6.5);
            tank(GIRDER,63,64,6);
            for(int x:new int[]{19,22,25,28}) box(GIRDER,x,58,29,x+1,63,31);
        }
    }

    private void tank(Finish f,int y,int top,double radius) {
        drums.add(new Drum(f,false,y,top,24,24,radius));
    }

    private void spinner() {
        for(int x:new int[]{2,34}) {
            bed(x,12);
            box(GIRDER,x,16,2,x+12,42,15);
            box(VENT,x+1,21,1,x+11,36,2);
            box(ALLOY,x,42,2,x+12,45,15);
            box(COOLING,x+1,45,3,x+11,46,13);
            box(ALLOY,x+2,28,15,x+10,41,23);
        }
        box(GIRDER,14,10,4,34,16,14);
        // The left feed riser goes up to the die. The draw head fits behind the empty front row.
        box(TUBE,8,20,21,13,42,26);
        for(int y:new int[]{27,38}) box(UNION,7,y,20,14,y+2,27);
        box(TUBE,13,41,21,27,45,26);
        box(PAINT,12,41,16,39,47,22);
        box(GIRDER,18,42,12,30,45,16);
        box(ALLOY,13,40,22,37,44,31);
        box(UNION,15,38,24,33,40,31);
        for(int x=17;x<32;x+=2) box(UNION,x,37,28,x+1,38,31);
        box(DEEP,14,28,16,34,40,19);
        box(GIRDER,12,30,19,16,36,31);
        box(GIRDER,32,30,19,36,36,31);
        drums.add(new Drum(GUIDE,true,15,33,32,28,3));
        // Narrow bearing forks and a cantilevered spool above the redstone cabinet.
        box(GIRDER,5,13,29,43,15,34);
        box(ALLOY,13,15,31,35,16,42);
        for(int x:new int[]{16,29}) {
            box(PAINT,x,16,31,x+3,29,43);
            box(UNION,x,20,43,x+3,25,44);
        }
        drums.add(new Drum(ROLLER,true,18,30,22,38,2));
        drums.add(new Drum(SPOOL,true,20,28,22,38,5.5));
        for(int x:new int[]{19,28}) drums.add(new Drum(UNION,true,x,x+1,22,38,6));
        box(TUBE,36,28,25,41,33,30);
        box(TUBE,36,33,23,41,36,30);
        box(UNION,35,30,24,42,32,31);
    }

    private void loom() {
        // Rear warp beam, front take-up and an open shed between two cast cheek frames.
        for(int x:new int[]{3,65}) {
            bed(x,12);
            box(ENAMEL,x,16,32,x+12,32,44);
            box(GIRDER,x+1,32,33,x+11,35,43);
            box(UNION,x+3,20,44,x+9,26,45);
            box(GIRDER,x+4,21,45,x+8,25,46);
            box(ALLOY,x+5,22,46,x+7,24,47);
            box(ALLOY,x+2,16,4,x+10,43,15);
            box(GIRDER,x+3,33,12,x+9,37,41);
            box(TUBE,x+4,37,17,x+8,42,21);
            box(GIRDER,x+2,41,10,x+10,44,20);
        }
        box(GIRDER,14,12,5,66,17,13);
        box(ALLOY,6,42,13,74,46,18);
        box(TUBE,11,40,16,69,42,19);
        box(GIRDER,13,26,18,67,29,31);
        box(GIRDER,14,38,32,66,40,34);
        for(int x:new int[]{10,66}) box(UNION,x,37,31,x+4,40,35);
        for(int x:new int[]{14,60}) box(GIRDER,x,16,20,x+6,26,29);
        box(ALLOY,33,16,14,47,26,28);
        box(GIRDER,34,15,10,46,19,15);
        for(int x:new int[]{13,48}) drums.add(new Drum(GUIDE,true,x,x+19,32,9,7));
        drums.add(new Drum(ROLLER,true,11,69,23,40,2));
        drums.add(new Drum(WEB,true,16,64,23,40,6));
        for(int x:new int[]{14,64}) drums.add(new Drum(UNION,true,x,x+2,23,40,6.5));
        // Exposed right-hand flywheel with a keyed hub on the take-up shaft.
        drums.add(new Drum(GIRDER,true,77,78,23,40,7));
        drums.add(new Drum(MOTION,true,78,79,23,40,6));
        drums.add(new Drum(UNION,true,79,80,23,40,2));
    }
}
