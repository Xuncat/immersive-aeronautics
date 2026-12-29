package com.immersiveaeronautics.client;

import com.immersiveaeronautics.fluid.ThermalFluidTank;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import static com.immersiveaeronautics.client.PanelArt.*;

/** Pixel coordinates are shared by the machine screens and JEI. Use IE's own skin at runtime. */
final class IndustrialArt {
    private static final ResourceLocation GLASS=ResourceLocation.fromNamespaceAndPath("immersiveengineering","refinery/tank_overlay");
    private static final int SHADOW=0xFF222121, METAL=0xFF98948F, TRACK=0xFF343232, FILL=0xFFEEEBE4;

    private IndustrialArt(){}

    static void background(GuiGraphics g,int w,int h,boolean inventory) {
        // Tile a clean strip above the refinery tanks. Keep the original rim and inventory seam.
        int bottom=h-(inventory?5:6);
        for(int y=6;y<bottom;y+=11) {
            int rows=Math.min(11,bottom-y);
            g.blit(REFINERY,0,y,0,9,6,rows);
            g.blit(REFINERY,w-6,y,170,9,6,rows);
            for(int x=6;x<w-6;x+=48)
                g.blit(REFINERY,x,y,54,6,Math.min(48,w-6-x),rows);
        }
        // The settler panel extends past the 176 px refinery frame. Tile only plain rivets.
        g.blit(REFINERY,0,0,0,0,Math.min(168,w-8),6);
        for(int x=168;x<w-8;x+=48) g.blit(REFINERY,x,0,24,0,Math.min(48,w-8-x),6);
        g.blit(REFINERY,w-8,0,168,0,8,6);
        if(inventory) {
            int shoulder=(w-176)/2;
            if(shoulder>0) {
                g.blit(REFINERY,0,bottom,shoulder,6,0f,6f,shoulder,-6,256,256);
                g.blit(REFINERY,w-shoulder,bottom,shoulder,6,176f-shoulder,6f,shoulder,-6,256,256);
            }
            g.blit(REFINERY,shoulder,bottom,0,72,176,94);
        } else {
            // Mirror the top edge to close standalone panels without a wooden tray.
            g.blit(REFINERY,0,h-6,w-8,6,0f,6f,w-8,-6,256,256);
            g.blit(REFINERY,w-8,h-6,8,6,168f,6f,8,-6,256,256);
        }
    }

    private static void marker(GuiGraphics g,int x,int y,int color) {
        g.fill(x-2,y-2,x+3,y,0xFF302E2A);
        g.fill(x-1,y-2,x+2,y,color);
        g.fill(x-1,y-1,x+2,y,0x48000000);
    }

    static void slot(GuiGraphics g,int x,int y,int color) {
        g.blit(REFINERY,x,y,132,14,18,18);
        marker(g,x+9,y,color);
    }

    static void tank(GuiGraphics g,int x,int y,int w,int h,ThermalFluidTank tank,int color) {
        bevel(g,x,y,w,h,SHADOW,METAL,0xFF232223);
        fluid(g,x+1,y+1,w-2,h-2,tank.getFluid(),tank.getCapacity());
        if(h>=29) {
            RenderSystem.enableBlend();
            g.blitSprite(GLASS,x,y,w,h);
            RenderSystem.disableBlend();
        } else {
            g.fill(x+3,y+1,x+4,y+h-1,0x35FFFFFF);
            g.fill(x+w-3,y+1,x+w-1,y+h-1,0x33000000);
            for(int i=4;i<h-2;i+=4)g.fill(x+1,y+i,x+(i%8==0?5:3),y+i+1,0xA0101015);
        }
        marker(g,x+w/2,y,color);
    }

    static void warning(GuiGraphics g,int x,int y) {
        for(int i=0;i<11;i++) {
            int a=i*3/5;
            g.fill(x-a,y-5+i,x+a+1,y-4+i,0xFF312A22);
            if(i>1 && i<10)g.fill(x-a+1,y-5+i,x+a,y-4+i,0xFFFFB027);
        }
        g.fill(x,y-1,x+1,y+2,SHADOW);
        g.fill(x,y+3,x+1,y+4,SHADOW);
    }

    static void arrow(GuiGraphics g,int x,int y,int length,int progress,int duration) {
        int fill=duration<=0?0:Math.clamp((length-1L)*progress/duration,0,length-1);
        int head=length<20?7:10;
        int stem=length-head, height=length<20?2:3;
        g.fill(x,y-height-1,x+stem,y+height+2,SHADOW);
        g.fill(x,y+height+1,x+stem,y+height+2,METAL);
        g.fill(x,y-height,x+stem,y+height+1,TRACK);
        if(fill>0)g.fill(x,y-height,x+Math.min(fill,stem),y+height+1,FILL);
        for(int i=stem;i<length;i++) {
            int d=length-1-i;
            g.fill(x+i,y-d-1,x+i+1,y+d+1,SHADOW);
            g.fill(x+i,y+d+1,x+i+1,y+d+2,METAL);
            if(d>0)g.fill(x+i,y-d,x+i+1,y+d+1,i<fill?FILL:TRACK);
        }
    }

    // The three feeds, trunk and arrow form a single recessed silhouette. Outline
    // its union once so the joins have neither internal highlights nor gaps.
    private record Run(int x,int y,int end,int color) {}
    private static final class LoomTrack {
        static final int START=36, TIP=102;
        final java.util.List<Run> runs=new java.util.ArrayList<>();

        LoomTrack(int feeds) {
            for(int y=13;y<=63;y++) {
                int start=START, last=0;
                for(int x=START;x<=TIP+2;x++) {
                    int color=0;
                    if(inside(feeds,x,y))color=TRACK;
                    else if(inside(feeds,x,y+1) || inside(feeds,x+1,y))color=SHADOW;
                    else if(inside(feeds,x,y-1) || inside(feeds,x-1,y))color=METAL;
                    if(color!=last) {
                        if(last!=0)runs.add(new Run(start,y,x,last));
                        last=color;
                        start=x;
                    }
                }
            }
        }

        private static boolean inside(int feeds,int x,int y) {
            if(x<START || x>TIP)return false;
            int dy=y-38;
            if(x>=92)return Math.abs(dy)<=TIP-x;
            if(x>=65)return Math.abs(dy)<=3;
            // Outer feeds turn inwards at 45 degrees. Maintain their visual
            // weight along the diagonal and taper into the central throat.
            int offset=Math.min(20,65-x);
            int half=x<=45?2:3;
            return Math.abs(dy+offset)<=half
                    || feeds>=2 && Math.abs(dy)<=2
                    || feeds==3 && Math.abs(dy-offset)<=half;
        }
    }

    private static final LoomTrack[] LOOM_TRACKS={new LoomTrack(1),new LoomTrack(2),new LoomTrack(3)};

    static void loomChannels(GuiGraphics g,int feeds,int progress,int duration) {
        int fill=LoomTrack.START;
        if(duration>0)fill+=Math.clamp((long)(LoomTrack.TIP+1-LoomTrack.START)*progress/duration,0,LoomTrack.TIP+1-LoomTrack.START);
        for(var run:LOOM_TRACKS[feeds-1].runs) {
            g.fill(run.x,run.y,run.end,run.y+1,run.color);
            if(run.color==TRACK && fill>run.x)
                g.fill(run.x,run.y,Math.min(fill,run.end),run.y+1,FILL);
        }
    }

    // Two pulleys and the belt above the compressor's horizontal receiver.
    static void compression(GuiGraphics g,int progress,int duration) {
        for(int y:new int[]{13,27}) g.fill(58,y,91,y+2,SHADOW);
        for(int x:new int[]{58,91}) {
            for(int dy=-7;dy<=7;dy++) {
                int r=(int)Math.sqrt(56-dy*dy);
                g.fill(x-r,21+dy,x+r+1,22+dy,SHADOW);
                if(r>=3) g.fill(x-r+2,21+dy,x+r-1,22+dy,TRACK);
            }
            for(int spoke=0;spoke<4;spoke++) {
                double angle=spoke*Math.PI/2+progress*Math.PI/20;
                for(int i=2;i<=5;i++) {
                    int px=x+(int)Math.round(i*Math.cos(angle)),py=21+(int)Math.round(i*Math.sin(angle));
                    g.fill(px,py,px+1,py+1,METAL);
                }
            }
            g.fill(x-2,19,x+3,24,SHADOW);
            g.fill(x-1,20,x+2,23,0xFFBD874B);
        }
        arrow(g,40,39,72,progress,duration);
    }

    // Fill the plate pack in process order. The lower circuit carries coolant.
    static void exchanger(GuiGraphics g,int progress,int duration) {
        int filled=duration>0?Math.clamp(32L*progress/duration,0,32):0;
        for(int y:new int[]{21,40}) {
            g.fill(37,y,71,y+4,SHADOW);
            g.fill(37,y+1,71,y+3,0xFF925B3C);
        }
        for(int i=0;i<8;i++) {
            int x=38+4*i;
            g.fill(x,17,x+4,47,SHADOW);
            g.fill(x,17,x+1,46,METAL);
            g.fill(x+1,18,x+3,46,filled>4*i?FILL:TRACK);
        }
        arrow(g,72,32,16,progress,duration);
    }

    // Spinneret, three drawn filaments and the take-up spool.
    static void spinning(GuiGraphics g,int progress,int duration) {
        bevel(g,50,28,8,21,SHADOW,METAL,TRACK);
        int end=duration>0?Math.clamp(36L*progress/duration,0,36):0;
        for(int y:new int[]{33,38,43}) {
            g.fill(56,y-1,94,y+2,SHADOW);
            g.fill(57,y,93,y+1,METAL);
            if(end>0) g.fill(57,y,57+end,y+1,FILL);
        }
        bevel(g,93,29,11,19,SHADOW,METAL,TRACK);
        for(int y=30;y<47;y+=2) g.fill(94,y,103,y+1,y>=47-end/2?FILL:METAL);
        for(int y:new int[]{26,47}) bevel(g,90,y,17,4,SHADOW,METAL,0xFF926845);
    }

    static void snow(GuiGraphics g,int x,int y) {
        g.fill(x-4,y,x+5,y+1,0xFFBCEAFA);
        g.fill(x,y-4,x+1,y+5,0xFFBCEAFA);
        for(int i=-3;i<=3;i++){
            g.fill(x+i,y+i,x+i+1,y+i+1,0xFFA5D9FC);
            g.fill(x-i,y+i,x-i+1,y+i+1,0xFFA5D9FC);
        }
        g.fill(x,y,x+1,y+1,0xFFFFFFFF);
    }

    static void redstone(GuiGraphics g,int x,int y,boolean powered) {
        well(g,x,y,13,13);
        g.fill(x+6,y+5,x+7,y+10,0xFF8E361F);
        g.fill(x+4,y+9,x+9,y+10,0xFFD08B55);
        g.fill(x+4,y+3,x+9,y+7,powered?0xFFFF3D1B:0xFF9C3F31);
        g.fill(x+5,y+3,x+7,y+4,powered?0xFFFFFFBD:0xFFEEA57F);
    }

    enum Icon { INTAKE, AUTO, LOCKED, ALERT }

    static final class IconButton extends Button {
        Icon icon;

        IconButton(int x,int y,Icon icon,Component name,OnPress action) {
            super(x,y,14,14,name,action,DEFAULT_NARRATION);
            this.icon=icon;
        }

        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            int x=getX(),y=getY();
            boolean highlight=isHoveredOrFocused() && active;
            bevel(g,x,y,14,14,highlight?GOLD:SHADOW,METAL,SHADOW);
            bevel(g,x+1,y+1,12,12,active?0xFFA29E93:0xFF6A6866,TRACK,
                    highlight?0xFF746956:active?0xFF575350:0xFF474545);
            int ink=active?WHITE:0xFF898887;
            if(icon==Icon.ALERT) {
                warning(g,x+2,y+2);
            } else if(icon==Icon.AUTO || icon==Icon.LOCKED) {
                boolean locked=icon==Icon.LOCKED;
                int metal=locked?GOLD:ink;
                int shackle=x+(locked?4:6);
                g.fill(shackle+1,y+2,shackle+5,y+3,metal);
                g.fill(shackle,y+3,shackle+1,y+6,metal);
                g.fill(shackle+5,y+3,shackle+6,y+(locked?6:5),metal);
                g.fill(x+3,y+6,x+11,y+11,metal);
                g.fill(x+6,y+7,x+8,y+10,SHADOW);
            } else if(icon==Icon.INTAKE) {
                g.fill(x+5,y+3,x+8,y+5,ink);
                g.fill(x+8,y+5,x+11,y+8,ink);
                g.fill(x+6,y+8,x+9,y+11,ink);
                g.fill(x+3,y+6,x+6,y+9,ink);
                g.fill(x+5,y+5,x+9,y+9,ink);
                g.fill(x+6,y+6,x+8,y+8,SHADOW);
            }
        }
    }
}
