package com.immersiveaeronautics.multiblock;

import com.immersiveaeronautics.multiblock.IndustrialBody.Box;

import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

import static com.immersiveaeronautics.multiblock.IndustrialBody.Finish.*;

/** Plate-fin exchanger. Dimensions include the port recesses in the 55-cell template. */
public final class ExchangerBody {
    private ExchangerBody() {}
    public static final List<Box> BOXES;
    static {
        var b=new ArrayList<Box>();
        b.add(new Box(DECK,0,0,0,48,8,48));
        b.add(new Box(DECK,64,0,0,112,8,48));
        b.add(new Box(DECK,48,0,9,64,8,39));
        b.add(new Box(POWER,48,0,0,64,16,9));
        b.add(new Box(CONTROL,48,0,39,64,16,48));
        b.add(new Box(PLATE,48,16,39,64,39,46));
        b.add(new Box(CAST,52,19,46,60,33,47));
        b.add(new Box(GAUGE,53,20,47,59,32,48));

        b.add(new Box(CORE,24,14,10,88,41,38));
        for(int y=14;y<41;y+=3) {
            b.add(new Box(FIN,24,y,38,88,y+2,39));
            for(int x:new int[]{24,48,80})
                b.add(new Box(FIN,x,y,9,x+(x==48?16:8),y+2,10));
        }
        b.add(new Box(PLATE,16,12,9,96,14,39));
        b.add(new Box(PLATE,16,41,9,96,45,39));
        for(int x:new int[]{32,64}) b.add(new Box(PLATE,x,18,2,x+16,41,10));
        for(int x:new int[]{16,88}) b.add(new Box(PLATE,x,14,9,x+8,41,39));
        // Full-height collectors sit behind the one-pixel socket flanges.
        for(int x:new int[]{2,96}) {
            b.add(new Box(ENAMEL,x,18,16,x+14,42,30));
            b.add(new Box(ALLOY,x,42,16,x+14,44,32));
            for(int y:new int[]{20,37}) {
                b.add(new Box(GIRDER,x+1,y,30,x+13,y+2,31));
                for(int dx:new int[]{2,10}) b.add(new Box(ALLOY,x+dx,y,31,x+dx+2,y+2,32));
            }
        }
        b.add(new Box(PLATE,9,14,16,16,18,32));
        b.add(new Box(PLATE,96,14,16,103,18,32));
        for(int x:new int[]{22,90}) {
            b.add(new Box(BAND,x-6,8,2,x+6,10,46));
            b.add(new Box(PLATE,x-6,10,5,x+6,12,43));
            b.add(new Box(BAND,x-3,45,7,x+3,47,41));
            for(int z:new int[]{7,39}) b.add(new Box(BAND,x-3,12,z,x+3,45,z+2));
            for(int z:new int[]{5,41}) {
                b.add(new Box(BAND,x-6,12,z,x+6,17,z+2));
                for(int dx:new int[]{-5,3}) for(int i=0;i<3;i++){
                    int start=z==5?4-i:43+i;
                    b.add(new Box(PLATE,x+dx,10,start,x+dx+2,16-2*i,start+1));
                }
            }
            for(int z:new int[]{6,41}) b.add(new Box(STEEL,x-1,37,z,x+1,39,z+1));
        }
        // Two separate coolant headers bend round the back of the core, terminating on
        // opposite sides of the centre seam. Keep the pressure bands and the cap clear.
        for (int x:new int[]{32,64}) {
            b.add(new Box(UNION,x+4,41,3,x+12,43,9));
            b.add(new Box(TUBE,x+6,43,4,x+10,47,8));
            int a=x==32?38:74;
            b.add(new Box(TUBE,x==32?27:a,44,4,x==32?a:85,47,8));
            b.add(new Box(TUBE,x==32?27:81,45,8,x==32?31:85,47,17));
            b.add(new Box(UNION,x==32?26:80,45,14,x==32?32:86,48,18));
        }
        // Staggered copper U-bends pick up pairs of fins at the end plates.
        for(int x:new int[]{25,81}) for(int y:new int[]{18,26,34}) {
            b.add(new Box(TUBE,x+1,y,38,x+5,y+2,44));
            b.add(new Box(TUBE,x+1,y+5,38,x+5,y+7,44));
            b.add(new Box(TUBE,x+1,y+2,42,x+5,y+5,44));
        }
        IndustrialBody.manifolds(b,IAMultiblocks.HEAT_EXCHANGER);
        BOXES=List.copyOf(b);
    }

    static void nozzle(List<Box> b,int x,int z,Direction side) {
        if(side==Direction.NORTH) b.add(new Box(MANIFOLD,x+2,18,1,x+14,30,2));
        else {
            int edge=side==Direction.WEST?1:110;
            b.add(new Box(MANIFOLD,edge,18,18,edge+1,30,30));
        }
    }
}
