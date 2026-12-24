package com.immersiveaeronautics.multiblock;

import com.immersiveaeronautics.multiblock.IndustrialBody.Box;
import com.immersiveaeronautics.multiblock.IndustrialBody.Drum;
import com.immersiveaeronautics.multiblock.IndustrialBody.Finish;

import java.util.List;

/** Fixed compressor parts in sixteenths of a block. */
public final class CompressorBody {
    private CompressorBody() {}

    // Match the half-block steel plinth of IE's mixer and refinery. Ports stay on their block grid.
    private static final int DECK_HEIGHT = 8;
    public static final int FAN_BACK = 36, FAN_FRONT = 39;
    public static final List<Integer> FAN_CENTERS = List.of(24,56);
    public static final Drum RECEIVER = new Drum(Finish.CASING,true,17,63,DECK_HEIGHT+10,25,10.5);
    public static final Drum HEADER = new Drum(Finish.CASING,true,16,64,40,8,8.5);
    public static final List<Box> BOXES;

    static {
        var boxes = new java.util.ArrayList<Box>();
        IndustrialBody.manifolds(boxes,IAMultiblocks.COMPRESSOR);
        // The through-bolted sole plate supports the receiver saddles and the two outer pipe shoes.
        boxes.add(new Box(Finish.DECK,0,0,0,80,DECK_HEIGHT,48));
        for (int x : new int[]{0,64}) {
            for (int z : new int[]{17,27}) {
                boxes.add(new Box(Finish.TIMBER,x+3,DECK_HEIGHT+1,z,x+13,14,z+4));
                boxes.add(new Box(Finish.CAST,x+2,DECK_HEIGHT,z-1,x+14,DECK_HEIGHT+1,z+5));
                boxes.add(new Box(Finish.STEEL,x+2,14,z-1,x+14,16,z+5));
            }
        }
        for (int x : new int[]{16,48}) {
            boxes.add(new Box(Finish.TIMBER,x+3,DECK_HEIGHT+2,3,x+13,16,13));
            boxes.add(new Box(Finish.CAST,x+1,DECK_HEIGHT,1,x+15,DECK_HEIGHT+2,15));
            boxes.add(new Box(Finish.CAST,x+3,DECK_HEIGHT,17,x+13,DECK_HEIGHT+2,32));
            // Exposed risers meet the receiver below the fan housings.
            boxes.add(new Box(Finish.COPPER,x+6,10,30,x+10,14,37));
            boxes.add(new Box(Finish.BRASS,x+5,14,31,x+11,16,38));
        }
        // A continuous jacket between the pipe manifolds, with both fans in a single pressed cover.
        boxes.add(new Box(Finish.CASING,16,16,16,64,32,32));
        boxes.add(new Box(Finish.CAST,32,16,3,48,32,15));
        boxes.add(new Box(Finish.SHROUD,16,16,32,64,32,FAN_BACK));
        for (int x : FAN_CENTERS) {
            // Leave the swept opening clear. Only the fixed frame and bearing reach the lip.
            for (int y : new int[]{16,30})
                boxes.add(new Box(Finish.FAN_FRAME,x-8,y,FAN_BACK,x+8,y+2,FAN_FRONT));
            for (int u : new int[]{x-8,x+6})
                boxes.add(new Box(Finish.FAN_FRAME,u,18,FAN_BACK,u+2,30,FAN_FRONT));
            boxes.add(new Box(Finish.BEARING,x-2,22,FAN_BACK,x+2,26,FAN_FRONT));
        }
        // The upper receiver sits in two saddles above the coolant connections.
        for (int x : new int[]{21,55})
            boxes.add(new Box(Finish.CAST,x,32,3,x+4,36,14));
        boxes.add(new Box(Finish.RADIATOR,16,32,0,64,43,2));

        // Twin stepped heads with copper discharge loop and an offset finned motor.
        for(int x:new int[]{17,33}) {
            boxes.add(new Box(Finish.GIRDER,x,32,17,x+14,36,31));
            for(int y:new int[]{36,38,40}) {
                boxes.add(new Box(Finish.ALLOY,x+1,y,18,x+13,y+1,30));
                boxes.add(new Box(Finish.DEEP,x+2,y+1,19,x+12,y+2,29));
            }
            boxes.add(new Box(Finish.PAINT,x+1,42,18,x+13,44,30));
            boxes.add(new Box(Finish.UNION,x+4,44,21,x+10,45,27));
        }
        boxes.add(new Box(Finish.TUBE,22,45,22,42,48,26));
        boxes.add(new Box(Finish.TUBE,22,39,14,26,45,18));
        boxes.add(new Box(Finish.TUBE,22,45,16,26,48,22));
        boxes.add(new Box(Finish.UNION,21,42,15,27,44,18));
        boxes.add(new Box(Finish.ENAMEL,48,32,16,64,44,31));
        boxes.add(new Box(Finish.MOTOR,48,44,16,64,48,32));
        boxes.add(new Box(Finish.VENT,50,34,30,62,42,32));
        // Redstone pickup and separate pressure gauge on a short pedestal.
        boxes.add(new Box(Finish.CONTROL,32,DECK_HEIGHT,34,48,16,48));
        boxes.add(new Box(Finish.CAST,38,16,39,42,17,43));
        boxes.add(new Box(Finish.COPPER,39,17,40,41,19,42));
        boxes.add(new Box(Finish.BRASS,38,19,39,42,20,43));
        boxes.add(new Box(Finish.CAST,37,22,FAN_BACK,43,28,39));
        // A ten-pixel gauge body with the enamel face one pixel behind its brass lip.
        boxes.add(new Box(Finish.DIAL,35,22,39,45,28,42));
        for (int x : new int[]{35,44})
            boxes.add(new Box(Finish.BEZEL,x,22,42,x+1,28,43));
        for (int y : new int[]{20,29}) {
            boxes.add(new Box(Finish.DIAL,37,y,39,43,y+1,42));
            boxes.add(new Box(Finish.BEZEL,37,y,42,43,y+1,43));
        }
        for (int y : new int[]{21,28}) {
            boxes.add(new Box(Finish.DIAL,36,y,39,44,y+1,42));
            for (int x : new int[]{36,43})
                boxes.add(new Box(Finish.BEZEL,x,y,42,x+1,y+1,43));
        }
        BOXES = List.copyOf(boxes);
    }
}
